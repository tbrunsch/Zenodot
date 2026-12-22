# Zenodot v2: Architecture

How the implementation of the [Concept](Concept.md) is structured. The [Extension Guide](ExtensionGuide.md) shows how
to add syntax, completions and tags.

The diagrams are Mermaid diagrams; GitHub renders them, IntelliJ needs the Mermaid support of its Markdown plugin.

## Modules

```mermaid
flowchart BT
    core["zenodot-core<br/><i>tokenizer, Pratt parser, statements,<br/>syntax tree, errors</i>"]
    java["zenodot-java<br/><i>Java grammar, resolution and evaluation,<br/>completion, tags, public API</i>"]
    hierarchy["custom-hierarchy-v2<br/><i>[parent#child]</i>"]
    directories["directory-completions-v2<br/><i>file paths in string literals</i>"]
    java --> core
    hierarchy --> java
    directories --> java
```

Each module has a test module: `zenodot-java-tests` (the ported tests of Zenodot 1 plus tests of the new features in
`dd.kms.zenodot.tests.v2`), `custom-hierarchy-v2-tests` and `directory-completions-v2-tests`. The core has its own
tests, among them `CalculatorDslTest`, a small DSL without any Java code.

## From text to result

Every request (evaluate, execute, compile, complete) goes through the same two steps: parse, then one or more runs
over the syntax tree.

```mermaid
flowchart LR
    text["text"] --> tokenizer["Tokenizer<br/>(token rules, skips trivia)"]
    tokenizer --> parser["Parser<br/>(prefix, infix and<br/>statement parselets)"]
    parser --> tree["syntax tree<br/>+ syntax errors"]
    tree --> run["Interpreter run<br/>(node handlers,<br/>completion providers)"]
    run --> result["value / completions /<br/>tagged constructs / errors"]
```

The parse step knows no types and no values. It always produces a complete tree: missing parts become an
`ErrorNode`, and the parser continues after an error. The run step resolves names, types and members, and evaluates
the nodes. It finds all its node handlers and completion providers in a `ResolverConfiguration`.

## Parsing core (`zenodot-core`)

| Package | Content |
|---|---|
| `tokens` | `Tokenizer`, `TokenRule`s (fixed text, identifiers, numbers, ...), `TokenContext`. The longest match wins; at equal length, fixed text (keywords, operators) wins over identifiers. Trivia (whitespace, comments) is skipped. |
| `grammar` | `Grammar` and `GrammarBuilder`: token rules plus parselets registered by their leading token. |
| `parser` | `Parser` (Pratt loop, statements, error reporting, backtracking with `mark`/`reset`), `ParseResult`, `Diagnostic`, `Diagnostics`. |
| `nodes` | `Node`, `AbstractNode`, `ErrorNode`, `IncompleteOperatorNode`, `SequenceNode`, `Nodes` (path to a position). |
| `parselets` | Reusable parselets and nodes: literals, names, parentheses, calls, expression statements. |
| `operators` | Unary and binary operator parselets and nodes, numeric operations for DSLs. |
| `eval` | `Scope` and a minimal `Evaluator` for DSLs that do not need the Java layer. |

### Pratt parsing

A grammar registers three kinds of parselets:

- **Prefix parselet**: starts an expression with a certain token: a literal, a name, `(`, `new`, a unary operator.
- **Infix parselet**: continues an already parsed expression with a token: binary operators, `.`, `[`, `(`, postfix
  `++`, `?`. It is registered with a binding power.
- **Statement parselet**: parses a statement that starts with a token (`if`, `while`, `{`, ...). A default statement
  parselet handles everything else (declarations and expression statements in Java).

The parser reads a prefix expression and then applies infix parselets as long as their binding power is higher than
the one the current expression is parsed with. Example `a.b(1) + 2 * c` with the Java binding powers (`.` 150,
`*` 120, `+` 110):

```mermaid
flowchart TD
    plus["BinaryOperationNode +"] --> call["MethodCallNode b(...)"]
    plus --> times["BinaryOperationNode *"]
    call --> a["NameNode a"]
    call --> b["NameNode b"]
    call --> one["LiteralNode 1"]
    times --> two["LiteralNode 2"]
    times --> c["NameNode c"]
```

### Errors in the parser

- A missing expression becomes an empty `ErrorNode`; a missing token is reported and not consumed.
- An error at the end of the text is marked as *incomplete*: the user may still be typing. Code completion ignores
  incomplete errors.
- If the text ends right after an operand with a word that starts an operator made of letters (`"abc" inst`), the
  parser creates an `IncompleteOperatorNode`, for which completion suggests `instanceof `.
- Of all errors (syntax and semantic), the one that starts furthest left is reported. At the same position a semantic
  error wins, because it explains more (in `a.b.c!` with an unknown `b`, the user learns about `b`).
- The API reports the error as `SyntaxException`, `SemanticException` or `EvaluationException`, all subclasses of
  `ParseException` (see Concept, "Public API"). Node handlers raise semantic errors as `NodeException`; the
  interpreter converts them. A `NodeException` raised in a lambda or method reference that Java code calls (e.g. a
  blocked access inside `forEach`) is passed through unwrapped, so the script cannot catch it.

## Resolution and evaluation (`zenodot-java`)

| Package | Content |
|---|---|
| `api` | Public API: `Parsers`, `ExpressionParser`, `CompiledExpression`, settings, results, and the extension API (`ZenodotExtension`, `ResolverBuilder`, `NodeHandler`, `EvaluationContext`, `CompletionProvider`, tags). |
| `syntax` | `JavaGrammar` (binding powers, all parselets), `JavaTokens`, `JavaLiterals`, and the Java node classes in `syntax.nodes`. |
| `impl.interpreter` | The run step: `Interpreter`, `Context`, `Policy`, `ExecutionBudget`, `JavaHandlers`, `Completions`, `Members`, `Executables`, `Operators`, `Types`, `Lambdas`, `MethodReferences`, `ResolverConfiguration`. |
| `impl.*`, `common` | Ported from Zenodot 1: class lookup, overload resolution, match ratings, reflection utilities, code completion classes. |

### Configuration

`ResolverConfiguration.get(settings)` builds the Java grammar and registers the Java node handlers and completion
providers. Then it applies the extensions of the settings in their order. The configuration is frozen afterwards and
cached per `ParserSettings` instance.

```mermaid
flowchart LR
    settings["ParserSettings<br/>(mode, imports,<br/>extensions)"] --> config["ResolverConfiguration"]
    javagrammar["JavaGrammar.builder()"] --> config
    javahandlers["JavaHandlers.register()"] --> config
    ext["extensions:<br/>configure(grammar, resolver)"] --> config
    config --> grammar["Grammar"]
    config --> handlers["node handlers,<br/>completion providers,<br/>tags, tag listeners"]
```

### Runs and policies

A run evaluates the tree with a `Context` that implements `EvaluationContext`. The `Policy` of the context decides
what the handlers compute:

| Run | evaluate values | execute side effects | use runtime types |
|---|---|---|---|
| Analysis, static typing | yes | no | no |
| Analysis, mixed typing | yes | no | yes |
| Analysis for compiling under dynamic typing (lenient) | yes | no | yes |
| Execution, static typing | yes | yes | no |
| Execution, mixed and dynamic typing | yes | yes | yes |
| Completion | like analysis; under dynamic typing like execution | | |
| Analysis of parts that may not run: loop and catch bodies, branches not taken, lambda bodies | no | no | no |

"Evaluate values" means side-effect-free values: literals, variables, fields, array elements. Method calls and
assignments are side effects. A value that is not computed is `Value.INDETERMINATE`; its declared type is still known.

`Interpreter.evaluate` first runs an analysis and reports its errors; only a text without errors is executed. So an
error at the end of the text prevents the side effects at its beginning. Under dynamic typing, a text without syntax
errors is executed directly, as in Zenodot 1.

```mermaid
sequenceDiagram
    participant API as ExpressionParser
    participant I as Interpreter
    participant P as Parser
    participant C as Context + handlers
    API->>I: evaluate(text, this)
    I->>P: parse
    P-->>I: tree + syntax errors
    I->>C: analysis run (no side effects)
    C-->>I: semantic errors
    alt errors
        I-->>API: SyntaxException or SemanticException (leftmost error)
    else no errors
        I->>C: execution run
        C-->>I: value
        I-->>API: value
    end
```

### Execution limits

Each `RunState` creates an `ExecutionBudget` from the `ExecutionLimits` of the settings, and the root context of the
run gets it. `Context.evaluate` calls `budget.step(...)` before it looks up the handler, so every node counts,
including nodes of extensions. When a limit is reached, the budget throws an `ExecutionAbortedError`; `Interpreter`
turns it into an `ExecutionAbortedException` at the end of the run and marks the budget as finished. A lambda whose
budget is finished gets a new one for each call from outside (`Lambdas.invokeBody`).

### Values

`Value` has a kind: an object (with declared type and maybe a setter for assignments), a type, a package or void.
Names are classified from left to right as variable, field, type or package (JLS 6.5.2), so `java.util.List.of(1)` is
the package `java`, the package `java.util`, the type `List` and a static method.

An `Expectation` carries what the parent expects: expected types (for ratings and lambdas), the `CallerContext` of
an argument (for string literal completions) and the parameter types of a lambda.

### Code completion

1. The interpreter looks for the completion target: the innermost node at the caret that has a completion provider
   (`NameNode`, `LiteralNode`, `ThisNode`, `ErrorNode`, `IncompleteOperatorNode` and nodes of extensions).
2. A completion run evaluates the tree as an analysis. When a handler reaches the target, it calls
   `completeIfTarget(node, qualifier, expectation)`; the context asks the providers and ends the run with the
   completions.
3. If the run does not reach the target, the errors before the caret are reported; incomplete errors and errors after
   the caret are ignored.

The handler passes what only it knows: the qualifier (`text` in `text.len`) and the expectation (the parameter types
of the method whose argument is being typed).

### Tags

The `Context` records tagged constructs (classes, fields, methods, constructors, node classes) during a run, with
their source range. Before each access in an execution run, it calls the tag listeners, which may block the access
by throwing an exception. Results carry the directly assigned tags; `Tags.getEffectiveTags` and
`Access.getTags(true)` add the tags they belong to.

## Behaviour changes compared to Zenodot 1

See also the list in [Findings](Findings.md#implementation-2026-12).

- The default characters of the custom hierarchy are `[`, `#`, `]` instead of `{`, `#`, `}`.
- Assignments of a reference value to a more specific type are accepted when a cast would be valid; the type is
  checked at runtime. Reason: generic types are erased (`String s = list.get(0)`).
- Method references match erased functional interfaces leniently: if no method matches strictly, a parameter that
  can be cast is accepted, and the cast is checked at runtime. So `map(String::length)` works although `apply` takes
  an `Object`. Several lenient matches are ambiguous under static and mixed typing; dynamic typing selects by the
  runtime classes of the arguments on each invocation.
- Lambdas implement only the functional method of their interface (plus `toString`, `hashCode` and `equals`); default
  methods are not supported. Lambda parameters without declared types get erased types.
- Compiling under dynamic typing runs an analysis without side effects; members that the declared type does not have
  are resolved when the compiled expression is executed.
- Number literals follow Java: hexadecimal, octal and binary literals and underscores. Zenodot 1 only knew decimal
  literals, so `010` is now 8 instead of an error.
- The parser classes of the old Zenodot (`TokenStream` and others) do not exist anymore; their tests were replaced by
  tests of the new tokenizer.

Kept from Zenodot 1 although Java rejects it: casts that unbox and narrow (`(int) doubleObject`), `instanceof` with
inconvertible reference types, and an `IllegalStateException` for a caret position outside the text.
