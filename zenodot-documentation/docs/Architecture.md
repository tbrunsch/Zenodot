# Zenodot v2: Architecture

How the implementation of the [Concept](../../zenodot-core/docs/Concept.md) is structured. The [Extension Guide](ExtensionGuide.md) shows how
to add syntax, completions and tags. The [Introduction](Introduction.md) explains the ideas; read it first.

This document is updated with every feature, the introduction only if one of its ideas or a limit changes.

The diagrams are Mermaid diagrams; GitHub renders them, IntelliJ needs the Mermaid support of its Markdown plugin.

## Modules

```mermaid
flowchart BT
    core["zenodot-core<br/><i>tokenizer, Pratt parser, statements,<br/>syntax tree, errors, evaluator,<br/>access listeners, tags, timeout</i>"]
    types["zenodot-java-types<br/><i>types with type arguments</i>"]
    java["zenodot-java<br/><i>Java grammar, resolution and evaluation,<br/>completion, public API</i>"]
    hierarchy["custom-hierarchy-v2<br/><i>[parent#child]</i>"]
    directories["directory-completions-v2<br/><i>file paths in string literals</i>"]
    tagfiles["tag-files-v2<br/><i>tags of Java members in a text file</i>"]
    types --> core
    java --> types
    java --> core
    hierarchy --> java
    directories --> java
    tagfiles --> java
```

`zenodot-documentation` contains this document and the examples of the documentation as tests. It depends on all modules.

Each module has a test module: `zenodot-java-tests`, `custom-hierarchy-v2-tests`, `directory-completions-v2-tests` and `tag-files-v2-tests`. The core has its own
tests, among them `CalculatorDslTest`, a small DSL without any Java code. `zenodot-java-types` has its own tests, too.

## From text to result

Every request (evaluate, execute, compile, complete) goes through the same two steps: parse, then one or more runs
over the syntax tree.

```mermaid
flowchart LR
    text["text"] --> tokenizer["Tokenizer<br/>(token rules, skips trivia)"]
    tokenizer --> parser["Parser<br/>(prefix, infix and<br/>statement parselets)"]
    parser --> tree["syntax tree<br/>+ syntax errors"]
    tree --> run["Interpreter run<br/>(node handlers,<br/>completion providers)"]
    run --> result["value / completions /<br/>construct uses / errors"]
```

The parse step knows no types and no values. It always produces a complete tree: missing parts become an
`ErrorNode`, and the parser continues after an error. The run step resolves names, types and members, and evaluates
the nodes. It finds all its node handlers and completion providers in a `ResolverConfiguration`.

## Parsing core (`zenodot-core`)

| Package | Content |
|---|---|
| `tokens` | `Tokenizer`, `TokenRule`s (fixed text, identifiers, numbers, ...), `TokenContext`. The longest match wins; at equal length, fixed text (keywords, operators) wins over identifiers, and otherwise the rule registered last. Trivia (whitespace, comments) is skipped. |
| `grammar` | `Grammar` and `GrammarBuilder`: token rules plus parselets registered by their leading token, and which statements belong to the header of a text (imports). |
| `parser` | `Parser` (Pratt loop, statements, error reporting, skipping wrong text with `skipTo`, `expectOrSkipTo` and `continueList`, backtracking with `mark`/`reset`), `ParseResult`, `Diagnostic`, `Diagnostics`. |
| `nodes` | `Node`, `AbstractNode`, `ErrorNode`, `IncompleteOperatorNode`, `SequenceNode`, `Nodes` (path to a position). |
| `parselets` | Reusable parselets and nodes: literals, names, parentheses, calls, expression statements. |
| `operators` | Unary and binary operator parselets and nodes, numeric operations for DSLs. |
| `eval` | `Scope`, a minimal `Evaluator` with `EvaluationRun` for DSLs that do not need the Java layer, and the timeout and the cancellation of runs (`RunGuard`, `Watchdog`, `ExecutionAbortedError`, `AbortReason`) and the calls of the access listeners (`AccessNotifier`), which the Java layer uses too. |
| `access` | `Tags` (with a pluggable inheritance rule), `ConstructUse`, `AccessKind`, `Access` and `AccessListener`: uses of constructs, their tags, and the listeners called before an access. `AccessTargets` finds further accesses an access causes, and `TagRules` evaluates general rules. `TagFile` reads tags from a text file. Used by the Java layer and by DSLs. |

### Pratt parsing

A grammar registers three kinds of parselets:

- **Prefix parselet**: starts an expression with a certain token: a literal, a name, `(`, `new`, a unary operator.
- **Infix parselet**: continues an already parsed expression with a token: binary operators, `.`, `[`, `(`, postfix
  `++`, `?`. It is registered with a binding power.
- **Statement parselet**: parses a statement that starts with a token (`if`, `while`, `{`, ...). A default statement
  parselet handles everything else (declarations and expression statements in Java).

A parselet can return `null` to decline the text. The parser then goes back to the token and tries the next candidate:
first the parselets for a contextual keyword, then those for the type of the token, each with the last registered one
first, and for statements finally the default parselet. An infix parselet that is registered with another binding power than the
previous one for the same token replaces it, so the previous one is no longer a candidate.

Mistakes of a language are not reported as errors of the text: `GrammarBuilder.build()` throws an exception if a parselet belongs
to a token type without a rule, and the parser does so if a parselet asks for a symbol that is not registered and cannot be read as
one token, e.g. `->`. A word such as `from` is not detected, because it can be read as a name. Java relies on this for `record`.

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

A parselet can parse an expression with a `ParseRestriction`, a construct that is not allowed there:
`parseExpression(restriction)` sets it, and the parselets of the construct ask `isRestricted(restriction)`. Parselets
parse operands with `parseExpression(bindingPower)`, which keeps the restriction, and nested expressions (in
parentheses, arguments, lambda bodies) with `parseExpression()`, which lifts it, as does `parseStatement`. Java parses
the label of a `case` with `NO_LAMBDA`, so that in `case 1 + B -> 10;` the `->` ends the label.

### Looking ahead and reading differently

A parselet that declines need not go back itself. The other cases need help of the parser:

- **`mark` and `reset`**: a parselet tries to read the text in one way, and goes back if that fails. `Parser.mark()` returns the state,
  and `Parser.reset(mark)` restores it, including the errors: what has been reported in between is discarded. `continueList` uses this
  to look for the closing bracket before it skips anything.
- **`setFailed` and `hasFailed`**: attempts can be nested, e.g. in `a < b < c < d`, where type arguments could start at each `<`. The parser
  remembers which ones have failed, so that they are not repeated.
- **`TokenContext`**: `peek` and `next` can read a token with other rules than those of the grammar. In `List<List<String>>`, the
  longest match at the end is the operator `>>`. The Java layer reads type arguments with a context in which `>` is always a token of
  its own.

### Errors in the parser

- A missing expression becomes an empty `ErrorNode`; a missing token is reported and not consumed.
- An error at the end of the text is marked as *incomplete*: the user may still be typing. Code completion ignores
  incomplete errors.
- If the caret or the end of the text comes right after an operand and the start of an operator made of letters
  (`"abc" inst`), the parser creates an `IncompleteOperatorNode`, for which completion suggests `instanceof `.
- Errors are `Diagnostic`s (syntax, semantic or evaluation). Of all errors, the one that starts furthest left is
  reported. At the same position a semantic or evaluation error wins, because it explains more (in `a.b.c!` with an
  unknown `b`, the user learns about `b`). `ParseException.getErrors()` lists all of them in this order.
- The API reports the error as `SyntaxException`, `SemanticException` or `EvaluationException`, all subclasses of
  `ParseException` (see Concept, "Public API"). Node handlers raise semantic errors as `NodeException`; the
  interpreter converts them. `Context.evaluateExtensionNode` turns other runtime exceptions in handlers of extensions into
  exceptions of the script. A `NodeException` raised in a lambda or method reference that Java code calls (e.g. a
  blocked access inside `forEach`) is passed through unwrapped, so the script cannot catch it. If the run has ended,
  `Lambdas.invoke` converts it into a `LambdaExecutionException`.

## Resolution and evaluation (`zenodot-java`)

| Package | Content |
|---|---|
| `api` | Public API: `Parsers`, `ExpressionParser` and `CodeParser` with their common base class `JavaParser`, `CompiledExpression`, settings, results, and the extension API (`ZenodotExtension`, `ResolverBuilder`, `NodeHandler`, `EvaluationContext`, `CompletionProvider`), and `PackageRef` and `JavaConstructs` for the constructs of Java scripts. |
| `syntax` | `JavaGrammar` (binding powers, all parselets), `Declarations` (methods, modifiers, unsupported declarations), `JavaTokens`, `JavaLiterals`, and the Java node classes in `syntax.nodes`. Statements after which the execution may not continue implement `StatementNode`. |
| `impl.interpreter` | The run step: `Interpreter`, `ParsedText`, `Context`, `Policy`, `JavaHandlers`, `Completions`, `Members`, `Executables`, `Operators`, `Types`, `Lambdas`, `LambdaBodies`, `PatternVariables`, `DefaultMethods`, `MethodReferences`, `ScriptMethods`, `ImportDeclarations`, `Constants`, `ResolverConfiguration`. |
| `impl.*`, `common` | `impl.common.Conversions`: which types can be converted, and the conversion of values. Also class lookup, overload resolution, match ratings, reflection utilities, code completion classes. |

### Configuration

`ResolverConfiguration` builds the Java grammar and registers the Java node handlers and completion providers. Then it applies the extensions of the settings in their order. The configuration is frozen afterwards and
kept by the `ParserSettings` (`getConfiguration()`). It also caches the classes found by name, because each run would
otherwise search the class path for each simple name in all packages imported on demand.

```mermaid
flowchart LR
    settings["ParserSettings<br/>(mode, imports,<br/>extensions)"] --> config["ResolverConfiguration"]
    javagrammar["JavaGrammar.builder()"] --> config
    javahandlers["JavaHandlers.register()"] --> config
    ext["extensions:<br/>configure(grammar, resolver)"] --> config
    config --> grammar["Grammar"]
    config --> handlers["node handlers,<br/>completion providers,<br/>tags, access listeners"]
```

### Runs and policies

A run evaluates the tree with a `Context` that implements `EvaluationContext`. The `Policy` of the context decides
what the handlers compute:

| Run | evaluate values | execute side effects | use runtime types |
|---|---|---|---|
| Analysis, static typing | no | no | no |
| Analysis, mixed typing | yes | no | yes |
| Analysis for `compile` and `getConstructs` under dynamic typing (lenient) | yes | no | yes |
| Execution, static typing | yes | yes | no |
| Execution, mixed and dynamic typing | yes | yes | yes |
| Completion, static typing | yes | no | no |
| Completion, mixed typing | yes | no | yes |
| Completion, dynamic typing | yes | yes | yes |
| Analysis of parts that may not run: loop and catch bodies, branches not taken, lambda bodies, methods | no | no | no |

Code always has static typing: the `Interpreter` of a `CodeParser` uses a copy of the settings with that mode. So
`ctx.getSettings().getEvaluationMode()` is always the mode of the run, for extensions as well. The `ResolverConfiguration`
is the one of the original settings, so the copy does not configure the extensions
again. The rows for mixed and dynamic typing only apply to expressions, including the statements in their lambda and
switch blocks.

Assignments change local variables in all runs, so that an analysis knows them, too. Two cases differ: in parts that may
not run, a variable gets an unknown value, and code that is known not to run (`Context.skipped()`, or types that an
execution determines) changes nothing. Constants are the exception to "evaluate values": Java's rules need them even where
only types are determined, e.g. for `byte b = -1;` (`Constants`).

Completion computes values in all modes, because completion providers get the values of the previous arguments.

"Evaluate values" means side-effect-free values: literals, variables, instance fields, array elements. `new int[n]` is
not evaluated in an analysis, because the script chooses the size. A string concatenation is only evaluated for strings and
boxed primitives, because `toString()` of other objects can do anything. Method calls and
assignments are side effects. Static fields are only read in runs with side effects, because reading one may
initialize its class (see [Constructs, tags and access listeners](#constructs-tags-and-access-listeners)). A value that is not computed is `Value.INDETERMINATE`; its declared type is still known.

If a known value makes an access fail, e.g. a field of `null` or an invalid index, then the analysis and the completion treat the
result as unknown. They cannot know whether the access takes place, so only the execution reports the exception.

A `ParsedText` is the parse result with everything its evaluation depends on: `this`, the variables, the expected type and the
`ResolutionCache`. A compiled text keeps it and exchanges only the values of `this` and the variables for each execution.

`Interpreter.evaluate` first runs an analysis and reports its errors; only a text without errors is executed. So an
error at the end of the text prevents the side effects at its beginning. Under dynamic typing, an expression
without syntax errors is executed directly.

Parser and handlers are recursive. If a text is nested too deeply, the parser reports a syntax error, and the tree is a single
`ErrorNode` that covers the whole text. `Interpreter` (or the `Evaluator` of the core) turns a `StackOverflowError` of a run into an
error of the text.

The `ResolutionCache` keeps results per node and key, e.g. the overloads that match the classes of the arguments. The
key contains everything the result depends on, so that the analysis and the execution of an evaluated text share one
cache, and so do the analysis and all executions of a compiled text.

```mermaid
sequenceDiagram
    participant API as JavaParser
    participant I as Interpreter
    participant P as Parser
    participant C as Context + handlers
    API->>I: evaluate(text, this)
    I->>P: parse
    P-->>I: tree + syntax errors
    I->>C: analysis run (no side effects)
    C-->>I: semantic errors
    alt errors
        I-->>API: SyntaxException or SemanticException (leftmost error, all errors listed)
    else no errors
        I->>C: execution run
        C-->>I: value
        I-->>API: value
    end
```

### Execution limits

Each run gets a `RunGuard` (`zenodot-core`) with the timeout of the settings from `RunGuard.run(timeout, body)`. This
is the only way to get a guard, and it is finished when the body ends. There are four callers: `Interpreter.run`, through which
all runs of the interpreter go, `Interpreter.parse`, `Lambdas.invoke` for calls after the run, and the core `Evaluator`. The `RunState` holds the guard, and
the root context of the run gets it. `Context.evaluate` calls `guard.step(...)` before it looks up the handler, so every node is a
step, including nodes of extensions. If the timeout has been exceeded or the thread has been interrupted, the step throws an
`ExecutionAbortedError`; `Interpreter` turns it into an `ExecutionAbortedException` at the end of the run.

The parser takes a step whenever it reads a token (`Parser.peek`). So the guard also ends its loops and repeated attempts, including those
of parselets of extensions. Without a guard, e.g. in tests, the parser is not limited.

**Watchdog:** if there is a timeout, the guard registers an alarm at the `Watchdog`, a daemon thread that all runs share and
that ends when it has not been needed for some seconds. The alarm first marks the guard (`timeoutExceeded`) and then interrupts
the thread of the run. So blocking code wakes up, and the run ends even if that code swallows the interrupt: the guard is
checked before each step, after each call of Java code (`checkTimeout`), and at the end of the run. Two rules are important:

- The alarm and the end of the run are synchronized, and the end clears the interrupt flag if the alarm has set it. So the thread
  is never interrupted after the run.
- A step reads the interrupt flag first and then `timeoutExceeded`. In the other order, the interrupt of the alarm could be
  taken for one of the host (`RunGuardTest.testEndAtTimeout`).

**Pause:** `AccessNotifier` calls the access listeners in `RunGuard.pauseTimeout`, because they may wait for the user. It cancels the alarm and registers a new one with the remaining time afterwards. An alarm that has already
started when it is cancelled is ignored during the pause, so a listener is never interrupted by the timeout (`RunGuardTest.testPauseAtTimeout`).

What a timeout cannot stop, and what an interrupt can damage, is described in the Javadoc of `RunGuard`. The scan of
the class path is not interrupted, because all later runs need its result. The run ends after it.

The guard remembers what has stopped the run: an abort, or an access that a listener has denied (`RunGuard.stop`).
Each further step and the end of the run throw it again. So it does not matter if a `finally` block, a `CompletableFuture` or
an iterator swallows the exception.

A lambda or method reference that is called after its run gets a new guard for each call from outside (`Lambdas.invoke`), so that
a denied access ends this call, but no later one. This guard has no timeout: the timeout limits the script, not what it returns.
A host can limit such calls itself with `RunGuard.run`.

In the core `Evaluator`, each `evaluate` call is an `EvaluationRun` with its own guard, and `EvaluationRun.evaluate` takes a
step before each node.

### Imports

Each `RunState` creates a `ClassDataProvider` from the imports of the settings and the class of `this`. The handler of
an `ImportNode` (`ImportDeclarations.evaluate`) resolves the imported name and adds the import to it, so the imports
of a script belong to the run, and a compiled script imports again on each execution. Each import carries its source
("imported by the settings", "imported by the script at position 0") for the messages about conflicts and
ambiguities.

- Class names: `Types.tryResolveNamePart` asks `ClassDataProvider.findImportedClasses`, which returns the classes of
  the first level that has one: primitive types, single-type imports, the package of `this`, imports on demand.
  Several classes on that level are an ambiguity error.
- Static members: `JavaHandlers.simpleName` looks for a statically imported field after locals and fields of
  `this`. `JavaHandlers.methodCall` searches the static imports only if the class of `this` has no method with that
  name; all imported methods with the name go through one overload resolution (`Members.callMethod` with a list of
  methods).

The parser accepts `import` only in the header of the text (`GrammarBuilder.headerStatement`,
`Parser.isInHeader`): a top-level statement preceded only by header statements. A misplaced import is reported and
parsed anyway.

### Methods of a script

`GeneralizedExecutable` is what a call needs to know: name, parameter types, varargs and return type. The evaluation
of arguments and the overload resolution (`Members`, `Executables`) only use this interface. `JavaExecutable` wraps a
method or constructor of a class; `ScriptMethod` is a method declared in the script, which has no `Executable`.
`MethodReferences` and the public API (`CodeCompletionMethod`, `ExecutableArgumentInfo`, `CallerContext`) use the
interface, too. The wrapped `Executable` is only used to invoke it and to report the access.

```mermaid
flowchart LR
    call["call f(...)"] --> lookup{"declared in<br/>the script?"}
    lookup -- yes --> script["ScriptMethod"]
    lookup -- no --> java["JavaExecutable<br/>(this, static imports)"]
    script --> select["evaluate arguments,<br/>select overload"]
    java --> select
    select --> body["ScriptMethods.call:<br/>evaluate the body"]
    select --> invoke["Executables.call:<br/>listeners, reflection"]
```

- **Declaration**: each `RunState` has its `ScriptMethods`. `ScriptMethods.evaluateScript` handles the root of a script:
  it evaluates the imports, then declares all methods, then evaluates the statements. So a method can be called before
  its declaration, and its signature can use the imports.
- **Analysis**: when the analysis reaches a declaration, it analyses the body types-only, like a lambda body. So a body
  uses declared types also under mixed typing. An execution does nothing there.
- **Variables**: `createBodyContext` builds a root scope with the visible variables: those of the host, and the script
  variables declared before the method (`LocalVariable.declarationStart`). The variables themselves are shared, so the
  body sees and changes current values. A script variable that is not declared yet at the time of the call is a
  placeholder, whose use is reported.
- **Return**: the `JumpTargets` of the body contain the method, so that `return` checks and converts its value.

### Statements and jumps

The handlers of statements are in `JavaHandlers`; those of `switch` and `yield` are in `Switches`. `break`,
`continue`, `return` and `yield` throw signals (`Signals`) that the enclosing loop, switch, lambda or the
`Interpreter` catches in execution runs. Before that, the handler checks the `JumpTargets` of the context: loops,
switch statements, switch expressions, lambda bodies and methods derive them, so a jump that has no target is an error at the
statement. In analysis runs, `yield` adds its value to the results of the switch expression, which determine its type.
The analysis stores the type in the `ResolutionCache` for the execution, which only knows the value of the executed
case.

### Values

`Value` has a kind: an object (with declared type and maybe a setter for assignments), a type, a package or void.
Names are classified from left to right as variable, field, type or package (JLS 6.5.2), so `java.util.List.of(1)` is
the package `java`, the package `java.util`, the type `List` and a static method.

Types are `JavaType`s of the module `zenodot-java-types`. All logic about generics is in its classes `GenericTypes` and
`TypeInference`. `GenericTypes` handles types that follow from the receiver:

- `getMemberType` replaces the type variables in the type of a member: `E` in `List<E>.get` becomes `Channel` for a
  `List<Channel>`. For an inherited member, `asSuper` first determines the super type that declares it.
- `getFunctionParameterTypes` and `getFunctionReturnType` do the same for lambdas and method references, with the
  special rule for wildcards (JLS 9.9).
- `getRuntimeType` transfers the type arguments of the declared type to the runtime class. The runtime class may not be
  generic itself, but use type variables of its enclosing class or method, e.g. `TreeMap.EntrySet`.

The interpreter calls these methods where a member is accessed (`Members`, `Executables`, `Lambdas`,
`MethodReferences`) and caches the results per call site. Overloads are still selected by classes, as Java does after
erasure. `Context.checkIsInstanceOfDeclaredType` throws the `ClassCastException` for elements that do not match their
type argument. A handler that uses the object of a value directly must call it before.

`TypeInference` determines the type variables of generic methods and of the diamond operator (see Concept,
[Type variables of methods](../../zenodot-core/docs/Concept.md#type-variables-of-methods)):

1. `openCall` returns the parameter types and the result type of a call (`CallTypes`) with an `OpenType` for each type
   variable. An `OpenType` is a `JavaType` that collects conditions.
2. `addAssignment` ("this type is assigned to that one") and `addEqual` add conditions.
3. `getType` returns what is known at the moment, `close` determines the type variables for good.

In the interpreter, `CallInference` manages the types of one call. `Members.evaluateArguments` evaluates the ordinary
arguments and selects the overload, then `Arguments.completeLambdas` adds the conditions and evaluates the lambdas. The
result of a call stays open if its expected type is open, i.e. if the call is an argument of another generic call.

- An argument gets its expected type from `getExpectedType`, which contains no conditions of the other arguments.
  Otherwise, the second argument of `Arrays.asList(1, 2.5)` would be expected to be an `Integer`.
- Open types change, so they must not be cache keys and must not be used in the body of a lambda during the execution,
  which can run in several threads. `getType` replaces them before. Assertions in `ResolutionCache` and `Lambdas` check
  this in the tests.
- Only calls and lambdas add conditions. A construct with several results (conditional, switch expression) does not touch
  its expected type; it returns `TypeInference.join` of the types of its results, an open type that is at least each of
  them. `return` statements collect their types for the lambda.
- Under static typing, `CallInference` caches the inferred types per call together with the argument types. If an argument
  has another type in a later execution, e.g. because of the handler of an extension, the types are inferred again. With
  runtime types, they are inferred on each execution: results of lambdas can have other types each time.

A `var` declaration (recognized by `Types.isVar`) evaluates its initializer without an expectation and declares the
variable with the declared type of the resulting value.

An `Expectation` carries what the parent expects: expected types (for ratings, lambdas and switch expressions), the
`CallerContext` of an argument (for string literal completions) and the parameter types of a lambda. Its `Kind` says
whether the expected types are a target type in the sense of Java: `ASSIGNMENT_OR_INVOCATION` (`Expectation.of`),
`CAST` (`Expectation.castTo`, for lambdas but not for switch expressions) or `HINT` (`Expectation.hint`, only for
ratings, e.g. an array index or the operand of a unary operator).

### Code completion

1. The text is parsed with the caret position. If nothing has been typed at the caret yet, e.g. in `f(|)`, the parser
   returns an empty token of type `TokenType.CARET` there. The grammar handles it like any other unexpected token, so it
   creates an empty name or an `ErrorNode` at the caret. After names, literals and expressions, the caret is skipped,
   because no operand can follow.
2. The interpreter looks for the completion target: the innermost node at the caret that has a completion provider
   (`NameNode`, `LiteralNode`, `ThisNode`, `ErrorNode`, `IncompleteOperatorNode` and nodes of extensions).
3. A completion run evaluates the tree as an analysis. When a handler reaches the target, it calls
   `completeIfTarget(node, qualifier, expectation)`; the context asks the providers and ends the run with the
   completions.
4. If the run does not reach the target, the errors before the caret are reported; incomplete errors and errors after
   the caret are ignored.

The handler passes what only it knows: the qualifier (`text` in `text.len`) and the expectation (the parameter types
of the method whose argument is being typed).

### Constructs, tags and access listeners

In analysis runs, the `Context` records every use of a construct (packages, classes, fields, methods, constructors,
node classes of extensions) with its source range and tags; `getConstructs()` returns them in a `ConstructReport`,
together with the errors that may have hidden further uses. A lenient analysis also notes when it leaves something to
the runtime (`Context.unresolvableUntilRuntime`), which makes the report incomplete, too. Before each access in a
run with side effects (field read or write, call of a method or constructor, also through a method reference), it
calls the access listeners, tagged construct or not; a listener may block the access by throwing an exception.
`Executables.call` is the only place that calls methods and constructors for a script. The direct tags of a construct are
looked up once per run (`RunState.tagsByConstruct`), because the lookup for a method searches the methods it overrides.

`Context.evaluate` reports nodes of extensions itself: if the handler of a node is registered for a class that has no
Java handler (`ResolverConfiguration.isExtensionNodeClass`), the node class is recorded and passed to the listeners.
An extension that replaces a Java handler does not turn the Java node into a construct.

`Tags` and the listener types are in `zenodot-core`; `TagInheritance` contains the Java inheritance rule (overridden methods, supertypes,
`ClassMembers`). It also depends on the class of the target: a method can implement an interface that only a subclass of its class has, a call through
a super type executes an overriding method, and `ClassMembers` such as "all members of `List`" ask whether the target is a `List`. So the
inheritance function of `Tags` gets this class together with the construct. In analysis runs, the target is the declared type. Results carry the directly
assigned tags; `Tags.getEffectiveTags` and `Access.getTags(true)` add the tags they belong to. `Tags.getTagAssignments` applies the same rule again to tell
which of the constructs a tag has been assigned to.

**Targets:** `AccessTargets` contains the providers (`AccessTargetProvider`) that tell what an access causes depending on its values. Its method `visit` walks from an access to its targets and their targets. Both callers
use it: `AccessNotifier.beforeAccess` at runtime and `Context.recordConstruct` in an analysis, where `KnownValues` returns the values that are written in the text. So the report and the listener cannot follow different
rules. An error of a provider becomes an `UnknownTarget`, and so does a chain of more than 10 targets, because `Method.invoke` can call itself. The Java layer registers one provider itself: the target of a
constructor is its class (`ResolverConfiguration.getCreatedClass`). The providers of a construct are cached in `AccessTargets`, because they are searched with the same inheritance function as tags.

**Informing the listeners:** `AccessNotifier` creates the access with its tags, walks through the targets and calls the listeners. Both evaluators have one per run: `EvaluationRun` in the core and `RunState` in the Java
layer. They only tell which exception a denied access becomes. The notifier remembers the tags of each construct for the run, because searching the methods a method overrides is too expensive for every access in a loop.

An access has two nodes: the name of the member, to which errors refer, and the whole expression, which an application can show (`ConstructUse.getExpression`).

Class lookups (`ClassUtils.loadClass`) do not initialize classes, so naming a class in a script does not run its
static initializer, and runs without side effects do not read static fields (`Members.readField`). The class is
initialized on the first access to a static member or constructor in a run with side effects, after the listeners.
Primitive types are not recorded as constructs (`Context.recordConstruct`).
