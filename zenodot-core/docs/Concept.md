# Zenodot v2: Concept

Target design for the rework of Zenodot. Decisions marked *(for now)* were accepted with the explicit possibility to
change them later. The design is implemented in the modules `zenodot-core`, `zenodot-java`, `custom-hierarchy-v2` and
`directory-completions-v2`.

Related documents: [Findings](Findings.md) (facts collected while designing), [Backlog](Backlog.md) (postponed items),
[Architecture](Architecture.md) (structure of the implementation), [Extension Guide](ExtensionGuide.md).

## Goals

In order of priority:

1. Execute Java code (statements), not only single expressions.
2. Extensibility from outside: new syntax (custom hierarchy, new operators such as `?.`), completions, and tags on
   constructs (see [Tags](#tags)).
3. A reusable parsing core, separate from Java, so that simple DSLs (variables, `+ - * /`, an own `if(c;e1;e2)`) can
   be built without starting from scratch.
4. Code completion even if the code before the cursor contains errors.
5. No built-in concept of operators, but an easy way to add them.

Simplicity is a goal of its own: a powerful framework nobody can use is useless. The earlier trials
(`dd.kms.zenodotx`, including `newconcept`) do not constrain this design.

Everything Zenodot can do today must keep working: code completion, static/dynamic/mixed typing, string literal
completions, custom hierarchies, and compiled expressions.

## Overview

| Layer | Module | Responsibility |
|---|---|---|
| Parsing core | `zenodot-core` | Tokenizer, Pratt expressions, statements, partial trees, errors. Nothing Java-specific. |
| Java | `zenodot-java` | Java grammar, name resolution, evaluation, type model, completion providers, tags. |
| Extensions | one module each | Custom hierarchy, directory completions, tag definitions, ... |

Root package: `dd.kms.zenodot.v2`, so that the old and the new implementation can live side by side until the old
modules are removed.

Processing a text has two separate steps:

1. **Parse**: the grammar turns the text into a syntax tree. No semantics are used.
2. **Resolve and evaluate**: the resolver classifies names, picks fields, methods and constructors, and evaluates.
   Completion, errors and tags are produced here.

## Parsing core

No external parser framework is used: none found is maintained, runs on Java 8 and accepts new syntax at runtime
(see Findings, "Parser frameworks").

### Tokenizer

- The parser asks for the next token at the current position and in the current context. There is no token list
  created in advance.
- Token rules are part of the grammar and configurable (e.g. string literals in `'…'` instead of `"…"`).
- If several token rules match, the longest match wins. A token rule may have a lookahead condition (e.g. `?.` is no
  token if a digit follows, see Findings).
- The tokenizer skips trivia (whitespace and comments). A parselet may read raw characters itself (e.g. hierarchy
  node names, which may contain any character).

### Expressions (Pratt parsing)

- **Prefix parselets** are chosen by the token at the start of an expression: literals, names, `(`, unary operators,
  `[` for custom hierarchies, `if` in a DSL, ...
- **Infix parselets** are chosen by the token after an already parsed expression and have a binding power: binary
  operators, `.`, `?.`, `(` for calls, `[` for array access, postfix `++`, `? :`.
- Binding power is the only expression concept in the core. Associativity follows from the binding power a parselet
  passes when parsing its right-hand side.
- Operators (unary and binary parselets, evaluation with Java's numeric promotion) are an optional package on top.

### Statements

Recursive descent: statement parselets are registered by their leading token (`if`, `while`, `{`, ...). An expression
statement is the fallback.

### Errors and partial trees *(for now)*

- The parser does not stop at the first syntax error. It records the error, builds as much of the tree as possible
  and returns the tree together with the errors.
- Resolution also runs on a partial tree.
- Of all syntax and semantic errors, the one that starts furthest left is reported. At the same position a semantic
  error wins over a syntax error.

Example `a.b.c!`, where `a.b` does not exist: syntax error at `!` (position 5), semantic error at `b` (position 2).
Reported: "`a.b` does not exist".

### Nodes

- One immutable class per node kind, each with its source range.
- Extensions bring their own node classes.
- Resolution results (which field, method, type) are not stored in the nodes but in a table per run. This allows
  resolving the same tree again for each execution (see [Typing](#typing)).

## Java

### Scope of the first version

- Java 8 syntax, independent of the Java version Zenodot runs on.
- Expressions: everything Zenodot supports today, plus method references (see
  [Method references](#method-references)).
- Statements: expression statements, local variable declarations, `if`/`else`, `while`, `do`, `for`, for-each,
  `break`/`continue` without labels, `return`, `throw`, `try`/`catch`/`finally`, blocks, lambdas with block bodies.

Further statements are additional parselets (see Backlog).

### Names and lambdas

- A dotted name (`X.Y.Z`) is an ambiguous name in the syntax tree. The resolver classifies it from left to right by
  the rules of JLS §6.5.2. These rules also define shadowing (variables before types before packages).
- Overload resolution first ignores implicitly typed lambda arguments, then resolves the lambda body against the
  functional interface of the chosen method (JLS §15.12.2).

### Method references

Decided on 2026-12-22.

- Forms: `Type::staticMethod`, `Type::instanceMethod` (unbound, the first parameter is the receiver),
  `expr::method` (bound, including `this::m`), `Type::new` and `Type[]::new` (including primitive arrays). Not
  supported: `super::m`, `Type.super::m` and type arguments in front of `::` (see Backlog).
- A method reference is allowed wherever a lambda is: as argument, in a declaration or assignment, after a cast, as
  result of a lambda body, and as the whole text of a `LambdaExpressionParser`. Without a functional interface as
  target type it is an error.
- Matching: generics are erased, so `map(String::length)` sees `apply(Object)`. A method is first matched strictly
  (the parameters of the functional method are convertible to the receiver and the parameters of the referenced
  method). If no method matches, a parameter that can be cast is accepted as well; the cast is checked at runtime.
  Boxing and varargs follow the rules of method calls.
- Selection time: static typing selects the method once. Mixed typing does the same, but the class of a bound
  receiver is its runtime class. Dynamic typing selects the method on each invocation by the runtime classes of the
  arguments, cached per runtime classes.
- A bound receiver is evaluated once when the reference is created. A `null` receiver fails at that point, as in Java.
- Overload resolution of the enclosing call: a method reference argument is held back like a lambda. Candidates are
  kept if one of their parameter types at that position is a functional interface the reference resolves against.
  If several remain and the referenced method returns a value, candidates whose functional method returns a value
  are preferred (`submit(this::task)` picks `Callable` over `Runnable`, as Java does).
- Runtime: a proxy like for lambdas, with the same limits (only the functional method plus `toString`, `hashCode`
  and `equals`).
- Completion after `::` suggests all methods of the type or the receiver, plus `new` after a type. Methods that
  resolve against the expected functional interface are rated higher.
- Tags: the referenced method or constructor is a tagged construct at the range of its name. The runtime callback is
  called on each invocation through the reference.

### Typing

- Static, dynamic and mixed typing remain settings.
- Under dynamic and mixed typing, members and overloads are resolved again on each execution and cached per call site
  and runtime class. A missing member inside a loop is a runtime error of that iteration.
- Completion inside a body that has not run yet (loop or lambda body) uses declared types. Elsewhere mixed typing works
  as today: side-effect-free prefixes are evaluated.
- A compiled expression or code block is the syntax tree plus its resolution caches.

### Type model

Zenodot gets its own type interface instead of `java.lang.Class`. The first implementation wraps `Class`. Later ones
can represent types declared in a script, and generics.

### Completion

The parser only reports which node and position the cursor is at. Completion providers registered per node kind in the
resolution layer produce the suggestions, for example:

- Name node: variables, fields, methods, classes and packages in scope.
- String literal as argument of an executable: the string literal completion providers of extensions.
- Hierarchy node: the child nodes.

The parser contains no completion logic.

## Extensions

An extension implements one interface with one method:

```java
void configure(GrammarBuilder grammar, ResolverBuilder resolver);
```

- `GrammarBuilder`: token rules, prefix, infix and statement parselets.
- `ResolverBuilder`: node handlers, completion providers, tags and tag relations, runtime callbacks.

An extension may add only some of these, e.g. a module that only defines tags.

Custom hierarchy: default syntax `[parent#child]` (Java gives `[` no meaning at the start of an expression or
statement). The characters stay configurable. With `{` configured, a `{` at the start of a statement is always a
block; a hierarchy reference there must be put in parentheses.

## Tags

API users mark constructs with tags so that they or their users can react to them outside of Zenodot (warn, ask for
permission, block). Zenodot only delivers the information.

- **Taggable constructs**: packages, classes, fields, methods, constructors, and node kinds of extensions.
- **Inheritance**: a tag on a method applies to all methods overriding it; a tag on a class applies to its subclasses.
  A tag on a class does not apply to its members.
- **Declaring class** *(for now)*: a delivered member carries its own tags and a reference to its declaring class. The
  tags of the class are read through the same utility method.
- **Relations**: any module can say that a tag belongs to another tag (e.g. "file modification" belongs to "file"),
  also for tags introduced by other modules. Cycles are allowed and are no error.
- **Direct and effective tags**: results show the directly assigned tags. A parameter of the utility method returns the
  effective tag set instead: the tags plus all tags they belong to, directly or indirectly.
- **Delivery**:
  1. After resolution: a list of constructs with source range and tags, e.g. for warnings while typing.
  2. At runtime: a callback before each access to or call of a tagged construct. It gets the arguments and may block
     execution by throwing an exception.
- **Limits** (to be documented for API users): Zenodot only sees constructs that appear in the script. Code inside
  called methods and calls through reflection are not covered. Tags are no security sandbox; whoever tags is
  responsible for security. Because the runtime callback gets the arguments, reflective calls such as
  `Method.invoke(m, ...)` can later be mapped to the tags of `m`.

## DSL reuse

Syntax and evaluation parts are separate packages of `zenodot-core`, so a DSL author picks only what is needed:

- Syntax: token rules, Pratt core, generic parselets (literal, name, binary, call).
- Evaluation: numeric operations with Java's promotion rules, variable scope.

Sketch of a DSL grammar from the design phase; the implemented API is shown in the
[Extension Guide](ExtensionGuide.md#a-dsl-without-java):

```java
Grammar g = Grammar.builder()
    .tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
    .prefix(Parselets.literal()).prefix(Parselets.name())
    .infix("+", 10, Parselets.binary()).infix("*", 20, Parselets.binary())
    .prefix("if", Parselets.call("(", ";", ")"))   // if(c;e1;e2)
    .build();
```

## Public API

Settings are created with a builder (typing mode, imports, variables, `this`, extensions). The resulting parser object
offers `evaluate(text)`, `complete(text, caret)`, `compile(text)` and, for code blocks, `execute(text)`. The API may be
changed wherever this makes it better; compatibility with the old API is not required.

Exceptions (decided on 2026-12-22): the API throws one of three checked exceptions with the common parent
`ParseException` (text, position, message, cause), so that callers and tests can tell the kinds apart:

| Exception | Meaning | Examples |
|---|---|---|
| `SyntaxException` | The text does not follow the grammar. | `a.b(`, `xy[` |
| `SemanticException` | The text is well-formed, but means nothing valid. | unknown method, type mismatch, ambiguous call, `break` outside of a loop |
| `EvaluationException` | Execution failed; side effects may have happened. The cause is the thrown exception. | exception thrown by the script or by called code, access blocked by a tag listener |

- The reported error is still the one that starts furthest left; the class tells its kind.
- Under dynamic typing, members are resolved at runtime. A member that is missing then is a `SemanticException`,
  although side effects may have happened before.
- Internally, node handlers raise errors as the unchecked `NodeException` (`EvaluationContext.error`); the
  interpreter turns them into the exceptions above.

## Migration

- New modules next to the old ones.
- The test infrastructure and the tests of `zenodot-tests`, `custom-hierarchy-parser-tests` and
  `directory-completions-tests` are copied into new test modules and serve as acceptance tests. Only tests whose
  expected behaviour changes on purpose are adapted (error messages, hierarchy characters).
- The old modules, the trials in `zenodot-x` and `zenodot-x-tests` are removed once the new modules replace them.
