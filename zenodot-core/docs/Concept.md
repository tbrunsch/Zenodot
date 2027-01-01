# Zenodot v2: Concept

Target design for the rework of Zenodot. Decisions marked *(for now)* were accepted with the explicit possibility to
change them later. The design is implemented in the modules `zenodot-core`, `zenodot-java`, `custom-hierarchy-v2`,
`directory-completions-v2` and `tag-files-v2`.

Related documents: [Findings](Findings.md) (facts collected while designing), [Backlog](Backlog.md) (postponed items),
[Architecture](../../zenodot-documentation/docs/Architecture.md) (structure of the implementation), [Extension Guide](../../zenodot-documentation/docs/ExtensionGuide.md).

## Goals

In order of priority:

1. Execute Java code (statements), not only single expressions.
2. Extensibility from outside: new syntax (custom hierarchy, new operators such as `?.`), completions, and tags on
   constructs (see [Accesses and tags](#accesses-and-tags)).
3. A reusable parsing core, separate from Java, so that simple DSLs (variables, `+ - * /`, an own `if(c;e1;e2)`) can
   be built without starting from scratch.
4. Code completion even if the code before the cursor contains errors.
5. No built-in concept of operators, but an easy way to add them.

Main use case (decided on 2026-12-22): execution of scripts written by AI agents, with a focus on flexibility and
security. Interactive use by people (expressions, completion) comes second. The [Backlog](Backlog.md) is prioritized
accordingly.

Simplicity is a goal of its own: a powerful framework nobody can use is useless. The earlier trials
(`dd.kms.zenodotx`, including `newconcept`) do not constrain this design.

Everything Zenodot can do today must keep working: code completion, static/dynamic/mixed typing, string literal
completions, custom hierarchies, and compiled expressions.

## Overview

| Layer | Module | Responsibility |
|---|---|---|
| Parsing core | `zenodot-core` | Tokenizer, Pratt expressions, statements, partial trees, errors; a minimal evaluator for DSLs, access listeners and tags, execution limits. Nothing Java-specific. |
| Java | `zenodot-java` | Java grammar, name resolution, evaluation, type model, completion providers, Java rules for tags. |
| Extensions | one module each | Custom hierarchy, directory completions, tag definitions, ... |

Root package: `dd.kms.zenodot.v2`, so that the old and the new implementation can live side by side until the old
modules are removed.

Processing a text has two separate steps:

1. **Parse**: the grammar turns the text into a syntax tree. No semantics are used.
2. **Resolve and evaluate**: the resolver classifies names, picks fields, methods and constructors, and evaluates.
   Completion, errors and construct uses are produced here.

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
- **Restrictions** (decided on 2026-12-22): a parselet can parse an expression in which a construct is not allowed,
  although the grammar allows it elsewhere. Java needs this for the label of a `case` before `->`: in
  `case 1 + B -> 10;`, the name `B` followed by `->` would otherwise start the lambda `B -> 10`. javac uses its parser
  mode `NOLAMBDA` for this. A restriction holds for the expression and its operands, and is lifted in nested
  expressions (in parentheses, arguments, lambda bodies) and statements, so `case f(x -> x) ->` contains a lambda. A
  DSL can use it the same way, e.g. for a condition that ends with `:` in a language with named values `name: value`.
- **Declining and contextual keywords** (decided on 2026-12-23): a parselet can return `null` if the text is not meant for
  it. Then the parselet registered before it gets its turn. A contextual keyword is only a keyword where its parselet
  accepts the text. So an extension does not make valid Java invalid.
- Operators (unary and binary parselets, evaluation with Java's numeric promotion) are an optional package on top.

### Statements

Recursive descent: statement parselets are registered by their leading token (`if`, `while`, `{`, ...). An expression
statement is the fallback. Header statements (e.g. `import`) are only valid at the start of a text, before all other
statements; their parselet asks the parser whether it is still in the header and reports a misplaced statement.

### Errors and partial trees *(for now)*

- The parser does not stop at the first syntax error. It records the error, builds as much of the tree as possible
  and returns the tree together with the errors.
- Resolution also runs on a partial tree.
- Of all syntax and semantic errors, the one that starts furthest left is reported. At the same position a semantic
  error wins over a syntax error.
- Several expectations at the same token are merged into one syntax error ("Expected '.' or 'class', but found
  '='"), and a token skipped after such an error gets no error of its own (decided on 2026-12-22).
- After an error in brackets or in the header of a `for`, the text up to the closing bracket or the `;` is skipped with
  `Parser.skipTo`, but not beyond a stop symbol, an unmatched closing bracket or the caret. If several tokens in a row cannot
  start a statement, then only the first one is reported (decided on 2026-12-28).
- In a list, only the text up to the next separator is skipped, so `f(x y, z)` has the arguments `x` and `z`. This is a
  heuristic: a separator only counts if the closing bracket can be reached. Without it, the comma may belong to the next
  statement, as in `f(x` followed by `int a, b;` in the next line (decided on 2026-12-28).

Example `a.b.c!`, where `a.b` does not exist: syntax error at `!` (position 5), semantic error at `b` (position 2).
Reported: "`a.b` does not exist".

### Nodes

- One immutable class per node kind, each with its source range.
- Extensions bring their own node classes.
- Resolution results (which field, method, type) are not stored in the nodes but in a table per run. This allows
  resolving the same tree again for each execution (see [Typing](#typing)).

## Java

### Scope of the first version

- Java 8 syntax, independent of the Java version Zenodot runs on. Later versions add features of newer Java versions
  (see [Language level and scope of scripts](#language-level-and-scope-of-scripts)).
- Expressions: everything Zenodot supports today, plus method references (see
  [Method references](#method-references)).
- Statements: expression statements, local variable declarations, `if`/`else`, `while`, `do`, `for`, for-each,
  `break`/`continue` without labels, `return`, `throw`, `try`/`catch`/`finally` (also with resources), `synchronized`, blocks,
  lambdas with block bodies.

Patterns are possible after `instanceof` (`o instanceof String s`, Java 16). Their variables are visible where Java makes them visible,
e.g. after `if (!(o instanceof String s)) { return; }`.

Annotations of variables, parameters and methods are parsed and ignored, without checking that they exist.

Further statements are additional parselets (see Backlog).

### Language level and scope of scripts

Decided on 2026-12-22.

- Features of newer Java versions that are pure syntax (`var`, `switch` expressions, text blocks, `instanceof`
  patterns) are always on. There is no language level setting. Features that need class declarations or newer
  runtime classes (records, sealed types) are not planned.
- Compliance goal: every valid Java script runs with the same result as in Java. Not every invalid script is
  rejected: compile-time checks such as definite assignment and checked exceptions are skipped. Missing constructs
  are added if the effort is reasonable; the others are listed in the Backlog with the reason.
- Scripts are JShell-like: `import` and `import static` at the start, statements, and top-level method
  declarations (see [Methods](#methods)). Class declarations are postponed (see
  [Unsupported declarations](#unsupported-declarations)).

### Methods

Decided and implemented on 2026-12-23. The rules of JShell are in Findings, [Java syntax](Findings.md#java-syntax).

- **Place**: anywhere at the top level of a script, mixed with statements. A method can be called before its
  declaration, and methods can call each other. A method in a block or in another method is an error.
- **Signature**: overloads and varargs follow the rules for Java methods. A second method with the same parameter types
  is an error. Generic methods are an error that says to use concrete types or `Object` (see Backlog).
- **Variables**: a body sees the variables of the host and the script variables declared before the method in the
  text, with their current values, but no variables of the caller. Parameters and local variables may shadow them. If
  a call runs before a script variable is declared, then using the variable is an error.
- **Modifiers**: like JShell, Zenodot ignores `public`, `protected`, `private` and `static` on methods and top-level
  variables, `final` and `strictfp` on methods, and `volatile` and `transient` on top-level variables. So a `static`
  method can use any script variable and `this`. Reason: these modifiers remain when the class around a program is
  removed, and no valid script gets a different result. `final` keeps its meaning on variables. Other modifiers are an
  error.
- **`throws`** is accepted, because Java requires it, but it has no effect: checked exceptions are not checked. Only
  its class names are.
- **Lookup**: an unqualified call finds methods of the script, then methods of `this`, then static imports. As in Java
  (JLS 15.12.1), the name decides: a method of the script hides all methods of `this` with that name. This matches
  variables, which hide fields of `this`. With `this.` and `this::`, only methods of `this` are found, as only fields of
  `this` are. So there are no method references to script methods; the error suggests a lambda (`x -> f(x)`).
- **Return**: the value is checked against the return type during the analysis. A missing `return` is only reported
  when the end of the body is reached. Scripts cannot catch this error, so they cannot continue without the value.
- **`main`** is not called automatically. A script that declares `main` and otherwise contains only declarations is an
  error, because it would end successfully without doing anything.
- **Accesses**: a call of a script method is neither reported nor passed to access listeners, because the method can do
  nothing that its body does not do. The bodies are reported, even if the method is not called.
- **Recursion** is limited by the stack of the calling thread (see Findings,
  [Implementation](Findings.md#implementation-2026-12)). Scripts do not run in a thread of their own, because host code
  may depend on the calling thread.
- **Completion**: methods, parameters, local variables and the visible script variables are suggested. Completions and
  `ExecutableArgumentInfo` describe script methods like methods of classes (see
  [Generalized executables](#generalized-executables)).

### Generalized executables

Decided and implemented on 2026-12-23. `GeneralizedExecutable` describes everything a script can call: methods and
constructors of classes, and methods of the script. `CodeCompletionMethod`, `ExecutableArgumentInfo` and
`CallerContext` use it instead of `Method` and `Executable`.

- **Description only**: it has no `invoke`. A script method can only run as part of its script, and a call by the host
  would bypass access listeners and execution limits.
- **No `Member`**, unlike `GeneralizedField`: `getModifiers()` would have to be invented for script methods, and for
  extension methods (see Backlog) it would say `static` although they are called on an instance. `isInstanceMethod()`
  answers this question for all of them.
- **`getWrappedExecutable()`** is `null` for script methods. Its parameters and modifiers may differ from those of the
  call, so everything about the call is asked from `GeneralizedExecutable` itself.
- **`GeneralizedExecutable.of(Executable)`** lets extensions create a `CallerContext` and hosts look up a known method
  in an `ExecutableArgumentInfo`.
- **No parameter names**: Java classes only contain them if compiled with `-parameters`.
- Completion providers for string literals are still registered for an `Executable`, so there are none for arguments of
  script methods.

### Unsupported declarations

Decided and implemented on 2026-12-23. Each of them gives a single syntax error, wherever a statement can start, and
its body is skipped, so errors inside the body are not reported. Uses of a declared class give their own errors.

| Declaration | Error |
|---|---|
| `class` | Class declarations are not supported. Write the statements and methods directly, without a class. |
| `interface`, `enum`, `record`, `@interface` | Interface (Enum, Record, Annotation) declarations are not supported. |
| `new Type() {...}` | Anonymous classes are not supported. Use a lambda if the type is a functional interface. |
| `package` | Package declarations are not supported. Remove the line. |

`record` is a declaration only if a name and `(` or `<` follow; otherwise it is an ordinary name.

### Imports

Decided and implemented on 2026-12-22. The Java rules are in Findings, [Imports](Findings.md#imports).
Implementation notes are in Findings, [Implementation](Findings.md#implementation-2026-12).

- **Place**: `import` and `import static` are allowed only at the start of code (`execute`, `compile` of code). An
  import after a statement is a `SyntaxException` ("Imports must be at the start of the script"). In an expression,
  `import` stays a syntax error.
- **Settings imports count as if written at the start of the script**, and Java's rules apply to both together. Two
  single-type imports of different classes with the same simple name are an error, also if one comes from the
  settings; the agent can write the qualified name instead. A class found in two packages imported on demand (the
  settings' packages, the script's, `java.lang` and the package of `this`) is ambiguous on use, as in Java and
  JShell. This changes the earlier behaviour, where the first imported package won. Lookup order of a simple class
  name: primitive types, single-type imports (including the class of `this`), classes in the package of `this`,
  imports on demand. Two single-type imports of the settings with the same simple name are reported on use as
  ambiguous, because there is no import in the script to report.
- **Messages name the source** of each import, because an agent does not see the settings: "Reference to 'List' is
  ambiguous: java.util.List (imported by the settings) and java.awt.List (imported by the script at position 0)".
- **Static imports** follow Java: a simple name is a local variable, a field of `this`, a single static import, a
  static import on demand, then a class or package. An unqualified call searches the class of `this` if it has a
  method with that name, otherwise all statically imported methods with that name as overload candidates. A single
  static import of a member type works like a single-type import. Looking up a static import does not initialize the
  class (see [Accesses and tags](#accesses-and-tags)).
- **Settings**: `ParserSettingsBuilder.importStaticMembers(Iterable<Class<?>>)` imports the static members of whole
  classes on demand. Single members can only be imported by scripts.
- **Errors**: an unknown class, package or static member is a `SemanticException` at the range of the name, and the
  analysis continues with the next import. Importing the same class twice is allowed. A static import on demand of a
  class without static members is no error.
- **Construct uses**: an import reports its name like a qualified name in code: every package part and the class
  (`import java.util.List;` reports the packages `java` and `java.util` and the class `List`). A static import
  reports no member; a statically imported member is reported where it is used, as the resolved overload. Imports
  cause no access at runtime, so access listeners are not called.
- **Completion**: packages and classes after `import`, static members after `import static a.b.C.`, and `*` after
  a package or, in a static import, a class.
- **Lifetime**: the imports of a script belong to the run, like the `ClassDataProvider` of `RunState`.

### `var`

Decided and implemented on 2026-12-22. The Java rules are in Findings, [Java syntax](Findings.md#java-syntax).

- **Type**: a `var` variable gets the declared type of its initializer: `var i = 1` is an `int`, `var b = (byte) 1` a
  `byte`, and for a `List<String>`, `var s = list.get(0)` is a `String` (see [Generics](#generics)). The variable
  behaves like one declared with that type.
- **Places**: local declarations, the initialization of a classic `for`, the variable of a for-each loop (the
  component type of an array or the element type of an `Iterable`) and lambda parameters (`(var a, var b) -> …`, implicitly
  typed). `final var` is allowed.
- **Errors**: `var` without an initializer, with `null`, a lambda, a method reference or an array initializer as
  initializer, in a declaration of several variables, with array brackets (`var a[]`, `var[] a`), and lambda
  parameters that mix `var` with other forms.
- **Name**: only a type written as `var` alone in these places means "infer". Elsewhere `var` is an ordinary
  identifier: `int var = 1;` and `var var = 2;` work as in Java.
- **Failed initializer**: in analysis runs, the variable is not declared, because its type is unknown; later uses
  give follow-up errors (see Backlog, "Variables of an unknown type").
- **Completion**: `var` is not suggested, like other statement keywords.

### `switch`

Decided and implemented on 2026-12-22. The Java rules are in Findings, [Java syntax](Findings.md#java-syntax).

- **Forms**: the classic form with `:` and fall-through, the arrow form (`case 1, 2 -> …` with an expression, a
  block or `throw`), and switch expressions with `yield`. Several labels per case. Mixing `:` and `->` in one switch
  is an error. Patterns (Java 21: type patterns, `case null`, guards, record patterns) are not supported (see
  Backlog).
- **Selector**: `char`, `byte`, `short`, `int`, their wrappers, `String` and enums; in expressions under dynamic typing the
  runtime class counts. A `null` selector throws a `NullPointerException`.
- **Labels**: any expression whose type fits the selector, evaluated when the switch runs, in text order until one
  matches. In valid Java, labels are constants, so the result is the same; invalid scripts such as `case foo():` are
  accepted. Enum constants are written unqualified or, as in Java 21, qualified. Duplicate labels are reported when
  both values are known during the analysis (literals, enum constants).
- **Labels before `->`** are parsed without lambdas, like in javac (see [Restrictions](#expressions-pratt-parsing)):
  `case 1 + B -> 10;` and `case T ? 3 : B -> 20;` work as in Java.
- **Accesses**: an enum constant as label is a construct use (its field), but no access: Java compares enum constants
  without reading the fields, so access listeners are not called. Other labels are evaluated like expressions, so a
  static field as label (`case KeyEvent.VK_A:`) calls the access listeners when it is read.
- **Type of a switch expression**: as in Java (JLS 15.28.1), the context decides (decided on 2026-12-22):
  - In an assignment or invocation context (initializer, assignment, argument, lambda result, array element, `yield`
    of an enclosing switch expression), the type is the target type if every result can be assigned to it, and each
    result is converted to it: `byte b = switch (k) { case 1 -> 1; default -> 2; };` is valid, and
    `Object o = switch (1) { case 1 -> 1; default -> 2L; };` is the `Integer 1`.
  - Elsewhere, the result types are combined like the operands of `? :`. This holds for a cast, the operand of a
    unary operator and the operands of a numeric conditional: `(Object) switch (1) { case 1 -> 1; default -> 2L; }`
    is the `Long 1`, `Object o = -switch …` the `Long -1`, and `Object o = b ? switch … : 3;` the `Long 1`.
  - So an expectation states the kind of its context: a target type of an assignment or invocation, the target of a
    cast (which types lambdas, but not switch expressions), or only a hint that rates completions (e.g. `int` for an
    array index, or the expected type of a unary operation for its operand). See Findings.
  - The execution knows only the value of the executed case, so it needs the type determined from all results. The
    analysis stores it in the resolution cache, which an execution after the analysis and all executions of a compiled
    text share. The key contains everything the type depends on, including the declared types of the variables the
    cases read: in an expression under dynamic typing, `var x = s.m();` in a loop may be an `int` in one and a `long` in
    the next iteration.
- **Exhaustiveness**: a switch expression without `default` must cover all constants of its enum; otherwise the
  analysis reports a `SemanticException` that names the missing constants. At runtime, a switch expression where no
  case matches throws an `IncompatibleClassChangeError`, as in Java 14 to 20.
- **Jump statements**: the analysis reports, with the range of the statement, `yield` outside of a switch expression,
  `break`, `continue` or `return` that would leave a switch expression, `break` outside of a loop or switch, and
  `continue` outside of a loop. A lambda body starts afresh. This replaces the earlier runtime error at position 0.
- **`yield`** is a contextual keyword, following javac: a statement that starts with `yield` is a yield statement if
  the next token can start an expression, except for `yield++;` and `yield--;`. Elsewhere `yield` is an ordinary
  identifier.
- **Scope**: with `:`, the whole switch block is one scope, as in Java. A case may use a variable whose declaration in
  an earlier case has been skipped:

  ```java
  switch (k) {
      case 1: int x = 1; break;
      case 2: x = 2; print(x);
  }
  ```

  When the execution starts at a case, the variables declared in the skipped cases are declared with their default
  values, which are never read, because Java requires an assignment first. A skipped `var` gets the type of its
  initializer, which is analysed types-only and not executed.
- **Completion**: after `case `, the constants of the selector's enum. Cases that have not run are analysed when they
  contain the caret. `case`, `default` and `yield` are not suggested, like other statement keywords.

### Names and lambdas

- A dotted name (`X.Y.Z`) is an ambiguous name in the syntax tree. The resolver classifies it from left to right by
  the rules of JLS §6.5.2. These rules also define shadowing (variables before types before packages).
- Overload resolution first ignores implicitly typed lambda arguments, then resolves the lambda body against the
  functional interface of the chosen method (JLS §15.12.2).

### Method references

Decided on 2026-12-22.

- Forms: `Type::staticMethod`, `Type::instanceMethod` (unbound, the first parameter is the receiver),
  `expr::method` (bound, including `this::m`), `Type::new` and `Type[]::new` (including primitive arrays). Type
  arguments are possible in front of and after `::` (`ArrayList<String>::new`, `List::<String>of`). Not supported: `super::m` and
  `Type.super::m`.
- A method reference is allowed wherever a lambda is: as argument, in a declaration or assignment, after a cast, as
  result of a lambda body, and as the whole text of a `LambdaExpressionParser`. Without a functional interface as
  target type it is an error.
- Matching: the parameter types of the functional interface follow from the receiver, see [Generics](#generics). If they
  are unknown, `map(String::length)` sees `apply(Object)`. A method is first matched strictly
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
- Runtime: a proxy like for lambdas, which implements the functional method, `toString`, `hashCode` and
  `equals`. The default methods are those of the interface.
- Completion after `::` suggests all methods of the type or the receiver, plus `new` after a type. Methods that
  resolve against the expected functional interface are rated higher.
- Accesses: the referenced method or constructor is a construct use at the range of its name. The access listeners
  are called on each invocation through the reference.

### Typing

- Static, dynamic and mixed typing remain settings for expressions, because they are used to inspect objects.
- Code always has static typing (decided and implemented on 2026-12-23). Reasons:
  - Scripts are written as Java, which has static typing, and static typing with generics can handle typical scripts.
  - A script is always checked before it runs, completion never executes code, and `getConstructs` misses no members that
    are only known at runtime.
  - With a runtime type, another overload than in Java can be selected: `String.valueOf((Object) chars)`. Mixed typing also
    rejected valid code, e.g. an `x[5]` on a too short array inside a `try`.
- Mixed typing stays the default for expressions (decided on 2026-12-23): it completes with the runtime types of fields
  without executing calls, and needs little code. The current values must not matter for the text: completion after a field
  that is `null` uses the declared type. If an access fails for the current values, e.g. due to an invalid index, then its
  result is unknown to the analysis, and only the execution reports the exception (decided on 2026-12-29). Reporting it in
  advance would prevent earlier side effects, but would also reject valid texts such as `isOpen() && next.value`, because the
  analysis cannot know whether the access takes place.
- Dynamic typing also applies in the bodies of lambdas (decided on 2026-12-29): when a lambda is created, members that the
  declared types do not have are no error. A wrong member is therefore only reported when the lambda is called.
- What is lost: members of the runtime class need a cast, `((String) o).length()` for an `Object o`.
- "Code" is the text of a `CodeParser`. Statements inside an expression, i.e. in the blocks of lambdas and switch
  expressions, have the mode of the expression. Otherwise, the typing would change in the middle of a text.
- A `CodeParser` ignores the mode of the settings and does not reject dynamic typing, so that a host can use the same
  settings for expressions and code.
- Under dynamic and mixed typing, members and overloads are resolved again on each execution and cached per call site
  and runtime class. A missing member inside a loop is a runtime error of that iteration.
- A cast or an assignment that is possible for the declared type, but fails for the value, is a `ClassCastException`
  that a script can catch, in every mode. `null` for a primitive type is a `NullPointerException`, as in Java.
- Completion inside a body that has not run yet (loop or lambda body) uses declared types. In expressions, mixed typing
  works as today: side-effect-free prefixes are evaluated, except static fields (see
  [Accesses and tags](#accesses-and-tags)).
- Completion also works where nothing has been typed yet, e.g. in `f(|)`, `return |;` and `{ | }`, and if another line
  follows: `h.|` (decided on 2026-12-23). Therefore, the parser knows the caret position.
- A compiled expression or code block is the syntax tree plus its resolution caches. The analysis of an evaluated text
  shares its resolution cache with the execution that follows, like a compiled text (decided on 2026-12-22).
- `evaluate(thisValue, variables)` of a compiled text takes other variables than those of the parser, so several threads
  can evaluate it with values of their own (decided on 2026-12-23). Their names, types and `final` flags must be those used
  for compiling, because the text has been analysed with them. A compiled text only knows the variables that existed when it was
  compiled. Additional ones are ignored (decided on 2026-12-29), so a variable that is created later cannot hide a field the text uses.

### Type model

Zenodot has its own type interface `JavaType` instead of `java.lang.Class`. It describes a class with its type
arguments. Another implementation could represent types declared in a script.

### Generics

Decided and implemented on 2026-12-23 (stage 1). Example: `getChannels().get(0).getMean()` with
`List<Channel> getChannels()`. The declared type of `getChannels()` is `List<Channel>`. `List<E>.get` returns `E`, which
is `Channel` for this receiver, so `getMean()` is found without a cast.

- **What is known**: types follow from the receiver: results and parameters of methods, fields, elements in a for-each
  loop, `var`, and the parameters of lambdas and method references (`channels.sort((a, b) -> …)`). This applies to all
  evaluation modes. With runtime types, the type arguments still come from the declared type: an `ArrayList` declared
  as `List<Channel>` is an `ArrayList<Channel>`.
- **What is not known**: the type arguments of `this` and of variables that the host passes with a `Class`, and those of
  raw types like `new ArrayList()`.
- **Unknown types** are treated like their bound, usually `Object`. As before, such a value can be assigned to a more
  specific type; the type is checked at runtime: `Channel c = unknownList.get(0);`.
- **Wrong classes are errors, wrong type arguments are not**: `Integer i = names.get(0);` is an error for a
  `List<String>`. `List<Object> l = names;` is accepted, although Java rejects it, because type arguments are often
  unknown.
- **Arguments of a call** (decided on 2026-12-31) must have a class that fits the parameter, whose type can follow from type arguments:
  `l.add(1)` is an error for a `List<String>` and a `List<Double>`, like in Java. Type arguments of the argument itself are still not
  checked, and neither are methods whose type arguments are inferred from the arguments, e.g. `Arrays.asList(1, "a")`.
- **Wrong elements**: a `List<Integer>` can still contain a `String`, e.g. if it comes from the host or was declared without type arguments. As in Java, the
  script can read it as an `Object`, but using it as an `Integer` is a `ClassCastException` that the script can catch.
  In expressions under dynamic typing the class of the element counts.
- **Wildcards and bounds** follow Java. Elements of `List<? extends Channel>` are channels, those of
  `List<? super Channel>` objects, but a lambda for `Consumer<? super Channel>` receives channels. If a type parameter
  has several bounds (`T extends Number & Comparable<T>`), only the first one is considered.
- **Explicit type arguments** of a call (`Collections.<String>emptyList()`) replace the inferred ones. As in Java, a method without type
  parameters ignores them.
- **Host**: `JavaTypes.parameterized(List.class, Channel.class)` can be passed as the type of a variable or, for the
  methods `…ForType`, of `this`.
- **Error messages** name types with their type arguments; unknown ones are `?`.
- **Own code instead of Guava's `TypeToken`**: `TypeToken` only accepts the `Type` implementations it knows, so types
  declared in scripts would not be possible. It also treats the parameters of lambdas for `? super` types as `Object`. A
  test compares both for the results that should be the same.

#### Type variables of methods

Decided and implemented on 2026-12-23 (stage 2). Zenodot infers the type variables of generic methods and the type
arguments of the diamond operator. This replaces an earlier decision to use the sources below in a fixed order.

Example: `channels.stream().map(c -> c.getName())` calls `<R> Stream<R> map(Function<? super T, ? extends R>)`. The
lambda returns a `String`, so `R` is at least a `String`, and the result is a `Stream<String>`.

- **Conditions**: for each call, a type variable is open at first. Everything that is known about the call adds
  conditions: the variable is *exactly* a type, *at least* a type or *at most* a type. They are considered in this order.
- **Sources**: the expected type, the arguments, the declared types of lambda parameters, method references that name a
  single method (`Channel::getName` is about a `Channel`), and the results of lambdas and method references. Lambdas
  whose parameter types are known are evaluated first.
- **Nested calls** leave their type variables open until the outer call is resolved. In
  `groupingBy(Channel::getName, mapping(c -> c.getMean(), toList()))`, the element type of the list only follows from the
  lambda.
- **Different types** have their common superclass as type, otherwise the only interface they have in common:
  `Arrays.asList(1, 2.5)` is a `List<Number>`. If there are several common interfaces, the type is unknown. Type
  arguments that differ become `?`.
- **Unknown is no error**: without conditions, or if they contradict each other, the type variable is unknown. An
  unknown type is better than a wrong one, which would reject valid code.
- **All modes** infer from declared types, not from runtime types.
- **Overloads** are selected by classes, as before. If a generic call is an argument of an overloaded method, it uses an
  expected type only if exactly one overload fits. Overloads with another number of parameters do not matter.
- **A cast** says nothing about type variables, as in Java.
- **Result types in the API** are still classes, e.g. `CompiledExpression.getResultType()`.

Differences to Java: Java also keeps all common interfaces of different types and rejects contradictions. Explicit type
arguments and generic methods in scripts are not supported (see [Backlog](Backlog.md)).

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
- `ResolverBuilder`: node handlers, completion providers, tags and tag relations, access listeners.

An extension may add only some of these, e.g. a module that only defines tags.

Syntax from other languages (`?.`, `??`, string interpolation, ...) is offered only as optional modules, never as
part of the Java grammar (decided on 2026-12-22): agents write Java, and a dialect would mislead them.

Custom hierarchy: default syntax `[parent#child]` (Java gives `[` no meaning at the start of an expression or
statement). The characters stay configurable. With `{` configured, a `{` at the start of a statement is always a
block; a hierarchy reference there must be put in parentheses.

## Accesses and tags

Decided on 2026-12-22. There is one concept: **the script uses a
construct at a source range**. It is delivered on two channels: after analysis as a list of construct uses, and at
runtime to access listeners before each access. Tags are data on constructs, so that a listener can react to groups
of constructs (warn, ask for permission, block). Zenodot only delivers the information.

- **Constructs**: packages, classes, fields, methods, constructors, and node kinds of extensions.
- **Kinds** (decided on 2026-12-23): a use is a read, a write, a call or only a reference (a class name, an import).
- **Denied accesses end the run** (decided on 2026-12-23): neither the script nor the code it calls can catch them.
- **Arrays**: elements and `length` are not reported (decided on 2026-12-23). The array comes from a reported access.
- **Report after analysis**: `getConstructs()` lists every use, tagged or not, with its tags, including classes and
  packages, but not primitive types (`int` would only be noise). A host can check a script before it runs.
  The `ConstructReport` also contains the errors and says whether it is complete (decided on 2026-12-23): without that,
  a host would accept a script whose uses are missing because of an error or because an expression under dynamic typing
  resolves them later.
- **Tags name what is critical** (decided on 2027-01-01). They are one layer of security, not the only one. The opposite, denying everything without a tag such as "allowed",
  was recommended before and supported by own classes, which have been removed: in a large grown application with thousands of public methods, such a list is never complete
  and rejects most of the useful scripts. It only fits a small API, for which a few lines in a listener are enough.
- **The user decides** (decided on 2027-01-01): Zenodot never denies an access by itself. It delivers precise information, so that the host can ask the user or apply general rules
  such as "deny everything security-related".
- **General rules** (decided on 2027-01-01): `TagRules` maps tags to `ALLOW`, `ASK` or `DENY`. For one tag, the most specific rule counts, whether it is stricter or not; for several tags that do not belong to each
  other, the strictest decision counts. No matching rule means "allow". Asking and remembering the answers stays with the host.
- **Information about an access** (decided on 2027-01-01): the user wants to see the call as it is written, e.g. `file.delete()`, and the values of `file` and the arguments. Developers and log files need
  the reasons for the tags: what each tag has been assigned to, its description and the tags it belongs to (`TagAssignment`). The reasons are determined on request, so an access nobody asks for costs nothing.
- **Tags of a report** (decided on 2027-01-01): `ConstructReport.getTags()` returns the tags of everything a text accesses, with those they belong to. Classes that are only named do not
  count. An incomplete report does not throw an exception, because its tags are still useful for a question to the user.
- **Access listeners**: called before every access in a run with side effects, tagged or not: field reads and
  writes, calls of methods and constructors (also through method references), and nodes of extensions. Class and
  package references only appear in the report: naming a class has no effect at runtime. A listener that cares only
  about some tags ignores the other accesses. There is no setting and no second kind of listener. The listener is not called during analysis: the
  pre-check is the host's check of the report.
- **Nodes of extensions**: Zenodot records and reports the node class of every node whose handler is registered for
  a class without a Java handler, so an extension need not do it. An extension that replaces a Java handler does not
  turn the Java node into a construct. An extension may report details itself with `beforeAccess`. Its Java code is
  trusted, like a method without a tag.
- **`synchronized`** (decided on 2026-12-31): reported like a node of an extension, with the node class `SynchronizedNode` as construct
  and the lock as instance. A script could otherwise block threads of the host that need the same lock, and waiting for a lock cannot be
  interrupted. The security tag files contain no tag for it (decided on 2027-01-01), because a question for each `synchronized` block would be annoying. A host can
  tag it in its own file with the entry `@synchronized`.
- **Implicit calls** (decided on 2026-12-31) are reported like explicit ones, at the expression with the object: `iterator()` in an
  enhanced `for`, `toString()` in a string concatenation, `close()` in a `try` statement with resources. Otherwise, `for (String s : names)`
  would read what a listener denies for `names.iterator()`. Not reported: `hasNext()` and `next()`, because a listener that
  does not object to `iterator()` does not object to the iteration, and `toString()` of strings, primitive values, their wrappers and arrays.
- **Class initialization**: class lookups do not initialize classes, so naming a class does not run its static
  initializer before a listener has seen an access. Runs without side effects do not read static field values,
  because reading one initializes its class; they use the declared type. The class is initialized on the first
  access to a static member or constructor in a run with side effects, after the listeners. Cost: completion under
  mixed typing does not know the runtime type of a static field's value (`Holder.INSTANCE.` with
  `static Object INSTANCE` suggests only the methods of `Object`), and the analysis does not report a static field
  that is `null`. Decided on 2026-12-22.
- **Layer**: `Tags`, `ConstructUse`, `Access` and `AccessListener` are in `zenodot-core` (package `core.access`), so
  DSLs use the same listeners and tag files. The language plugs in its inheritance rule, which gets the construct and
  the class of the object it is accessed on (decided on 2026-12-31).

Tags:

- **Taggable constructs**: packages, classes, fields, methods, constructors, and node kinds of extensions.
- **Inheritance**: a tag on a method applies to all methods overriding or implementing it; a tag on a class applies to its subclasses.
  A tag on a class does not apply to its members. A call through a super type also has the tags of the method that is executed (decided on
  2026-12-31): `Object o = channel; o.toString()` has the tags of `Channel.toString()`. Only the listener knows the class of the object, so the
  report after the analysis does not contain these tags.
- **Accesses that depend on the arguments** (decided on 2027-01-01): a provider (`AccessTargetProvider`) is registered for a method or another construct and returns what a call really accesses, e.g. the class `ScriptRunner` for
  `app.create(ScriptRunner.class)`.
  - **The target is a second access** with its own tags, object and arguments. Rejected: adding the tags of the target to those of the method. Then nobody could see which of them belong to the target.
  - **A provider returns constructs, no tags.** So the tags of the targets can be in a tag file, and the same rules apply as for an access in the text.
  - **Unknown targets** are accesses, too, with the tag `unknown target` and the reason. Rejected: denying the call if the provider fails. The user decides, not Zenodot.
  - **In the report**, only class literals, `null` and constant expressions are known, also for expressions: a variable of the host can have another value when the text is executed.
- **Unknown packages** (decided on 2027-01-01): the host and the tag files declare the packages somebody has looked at. Accesses to all others have the tag `unknown package`. Without it, a library nobody has thought of looks as harmless as
  a method that has been reviewed. Zenodot does not deny anything by itself.
  - **Always active**, also without any declaration. Rejected: active as soon as one package is declared. A host with a rule for this tag and forgotten declarations would not notice that the rule has no effect, and one line in a
    file would change the behaviour of the whole application. `reportUnknownPackages(false)` switches the tag off. It is only a method of the settings, so that an extension cannot do this unnoticed.
  - **Not below `security`**: a host with a rule for `security` would be asked about each call of its own packages. This must be documented, because such a host does not notice unknown packages.
  - **Methods** are known if they or a method they override is declared in a known package. Rejected: the package of the reported method, because it depends on the typing, and the package of the executed method, because objects of known
    types often have internal classes, e.g. `sun.nio.fs.WindowsPath`.
  - **Creating an object**: only the class has the tag, because a provider may only report the class. With a tag on the constructor as well, there would be two questions.
  - **Subpackages** are only included with `.**`, as in the patterns of `java.io.ObjectInputFilter`. The JDK file lists its packages one by one, so a package of a later Java version is unknown.
  - **In the core**, `Tags.Builder.rule` assigns a tag by a rule. So a DSL can do the same, e.g. for functions that have not been declared.
- **Creating an object** (decided on 2027-01-01) is an access to the constructor, whose target is the class. So a tag on a class applies to its creation and that of its subclasses, no matter whether a script uses `new` or a method of the application.
  Rejected: letting constructors inherit the tags of their class. This would be an exception to the rule that members do not have the tags of their class.
- **Members of a class** (decided on 2026-12-31): `ClassMembers` stands for one member, all methods with a name or all members of a class. An access belongs
  to them if the object is an instance of the class and the class itself has the member, declared or inherited. The members are not listed when the tag is
  assigned. Rejected: "the declaring class is the class or a subclass of it". It would never find `toString()` of a class that does not override it, and
  `Iterable` would contain `Path.toFile()`, because a `Path` is an `Iterable`. Static members and constructors only belong to the class that declares them.
- **Declaring class** *(for now)*: a delivered member carries its own tags. Its declaring class
  (`JavaConstructs.getDeclaringClass`) and the class's tags are read through utility methods.
- **Relations**: any module can say that a tag belongs to another tag (e.g. "file modification" belongs to "file"),
  also for tags introduced by other modules. A tag can belong to several tags. Circular relations are an error (decided on
  2026-12-31, they were allowed before): a hierarchy is easier to understand than arbitrary relations, and a circle is most likely a mistake.
- **Tag files** (decided on 2026-12-31, syntax changed on 2027-01-01): a text file with one entry per line, e.g. `@method com.example.Channel#rename(*); write access`. An entry whose class or member does not exist is a
  warning, wrong syntax an error. Tags cannot be assigned to whole packages. A tag on a field applies to reading and writing.
  - **Generic syntax**: each entry has the form `@keyword parameter; parameter // comment`. So the reader in `zenodot-core` (`TagFile`) can read every line without knowing Java. It only understands `@tag`, which describes a tag:
    `@tag load; file // Loads a formula`. All other keywords belong to a language. The module `tag-files-v2` processes those for Java; a DSL can define e.g. `@function`. Before, the lines for tags and for constructs had
    different syntaxes, and the kind of a construct followed from characters such as `#`.
  - **Unknown keywords** are reported by the core. Otherwise, each language would have to do it, and if it forgot to, a typing mistake would make tags disappear without notice.
  - **One keyword per kind** of construct in Java, although `#` and `(` already show it: an entry is easier to read, and constructors and `synchronized` need no artificial names.
  - **Comments after entries**: the description for `@tag`, an error for all Java entries. If they were ignored, they could not get a meaning later, because files would contain notes there.
- **Version of tag files** (decided on 2027-01-01): the first line must be `tag file v1.0`. It has no keyword, because it identifies the file and is no entry. Another major version is an error, because a file that is misunderstood
  could lose tags without notice. If only the minor version is higher, entries with an unknown keyword are skipped with a warning, and everything else is checked as usual. So a minor version may only add keywords and must not extend
  existing entries, e.g. by a comment: an older reader would lose their tags.
- **Security tags** (decided on 2027-01-01): `tag-files-v2` contains a tag file for the JDK (Java 8 to 25) and one for Zenodot. A tag says what a call can cause,
  either directly or later without another tagged call (e.g. setting a file that the application then reads automatically), and only opening a file or connection is
  tagged. Purely dangerous classes such as `Files` have an additional entry for all members, so that new methods are covered: for a tag that warns or denies, too much is better than too little. The files support the decision of a user, but do not replace it. There is no
  tag for calls that take long, because a loop can do the same. The tag `security` is the common parent of the tags for calls that can do harm or reveal data. It does
  not contain `file reference`, because creating a `File` does nothing, but it contains `environment`, because environment variables can contain passwords.
- **Direct and effective tags**: results show the directly assigned tags. A parameter of the utility method returns the
  effective tag set instead: the tags plus all tags they belong to, directly or indirectly.
- **Limits** (documented for API users in the Extension Guide): Zenodot only sees constructs that appear in the
  script. Code inside called methods is not covered; calls through reflection only as far as a provider
  knows their target (see [Reflection](#reflection)). Tags together with execution limits are a layer of protection against faulty or
  manipulated agent scripts, but no sandbox: a method without a tag may do anything. Whoever assigns the tags is responsible for what they cover.

### Reflection

Decided on 2026-12-22, implemented on 2027-01-01 with the providers for [accesses that depend on the arguments](#accesses-and-tags). Zenodot always registers providers for `java.lang.reflect`: `Method.invoke`,
`Constructor.newInstance`, `Class.newInstance`, and reading and writing with `Field`. So `m.invoke(channel)` is also an access to the method `m` stands for, with its tags and the object.

- Before the execution, this method is almost never known, so the report contains an unknown target and is not complete.
- Other modules register providers for their own APIs, e.g. a method of the application that calls functions by name.
- Not covered: method handles and `java.beans`. They only have tags in the JDK tag file.

## Execution limits

Decided on 2026-12-22. An agent script must not be able to block the host, e.g. with `while(true);`.

- **Timeout**: `ParserSettingsBuilder.timeout(Duration)`, off by default. The host cancels a running script by interrupting
  its thread, e.g. with `Future.cancel(true)`; this is always active.
- **No step limit** (removed on 2026-12-29): a host cannot choose a sensible number, because a step can be an addition or a call
  that takes a minute. It does not limit memory either.
- **Watchdog** (decided on 2026-12-29): when the timeout is exceeded, a watchdog interrupts the thread of the run, so that a Java
  method that blocks does not block the host. Rejected: a separate thread for each run. It would free the host
  even if a method ignores interrupts, but the method would go on in the background, the script would have no access to
  `ThreadLocal`s and locks of the caller, and UI code would run in the wrong thread. A host that wants this can do it itself.
- **Step**: the evaluation of one node. The check sits in `Context.evaluate`, so nodes of extensions count as well.
- **Parser** (decided on 2026-12-31): the limits also apply to the parser, which checks them before it reads a token. Otherwise, a text with
  many errors could keep it busy for minutes. Like each run, it gets the full time.
- **Layer**: `RunGuard`, `ExecutionAbortedError` and `AbortReason` are in `zenodot-core`
  (package `core.eval`). The minimal `Evaluator` for DSLs uses them too: each `evaluate` call is an `EvaluationRun`
  with its own guard, and `EvaluationRun.evaluate` takes a step before each node.
- **Scope**: every run gets the full time: analysis, execution and completion runs, because the completion of
  expressions under dynamic typing executes them. `evaluate` runs an analysis before the execution (except for
  expressions under dynamic typing), so with the parser it can in theory take three times the timeout; in practice the analysis evaluates each
  node about once and takes little time. A common guard for both runs was implemented first and dropped: it needed a guard for the
  whole call, which the interpreter does not model. While the run is active, the calls of its lambdas count against it.
- **Access listeners** (decided on 2027-01-01): the timeout stands still while a listener is running, because it limits the script, not the user who answers a question. If a run has several threads, it
  stands still for all of them. A listener that never returns blocks the run, but it is code of the host.
- **After the run** (decided on 2026-12-29): the timeout does not apply to a lambda that is called after the run that created it. It
  limits the script, and what the script returns is called at the host's own risk. A script can also return a `Runnable` of the
  host that no timeout would cover, and a timeout could not be switched off for a task that is meant to run long. A host that wants a
  limit wraps the calls:

  ```java
  RunGuard.run(Optional.of(Duration.ofSeconds(1)), guard -> {
      list.sort(comparator);
      return null;
  });
  ```

  The access listeners still apply, since a script could otherwise return a lambda with the forbidden call. Each call from outside
  has its own guard without a timeout, which remembers a denied access until the call ends.
- **Report**: `ExecutionAbortedException` (subclass of `EvaluationException`) with the reason `TIMEOUT`
  or `INTERRUPTED` and the position of the node about to be evaluated. A lambda called after its run throws the
  unchecked `ExecutionAbortedError` instead, because its functional method cannot throw a checked exception. This also
  applies to method references. If such a call fails otherwise, e.g. because a listener blocks an access, it throws the
  unchecked `LambdaExecutionException` with the `ParseException` as cause. Exceptions of the script are not wrapped.
- **Not catchable**: the abort is an `Error`, so a script's `catch` and ordinary `catch (Exception e)` in Java code
  between the interpreter and the host do not catch it. Once the timeout is exceeded, every further step aborts again.
- **Not covered**: a Java method that ignores interrupts runs to its end. An interrupt also has side effects, which the Javadoc of
  `RunGuard` describes: it closes a `FileChannel` that is being read, and it ends the event processing of a modal
  dialog that a script in the AWT thread has opened.

## DSL reuse

Syntax and evaluation parts are separate packages of `zenodot-core`, so a DSL author picks only what is needed:

- Syntax: token rules, Pratt core, generic parselets (literal, name, binary, call).
- Evaluation: numeric operations with Java's promotion rules, variable scope, a minimal `Evaluator`, execution
  limits, access listeners and tags (see [Accesses and tags](#accesses-and-tags)). A DSL reports accesses explicitly
  with `EvaluationRun.beforeAccess`, e.g. for a function name; there is no automatic call per node kind and no report
  after analysis, because the core `Evaluator` has no analysis runs.

Sketch of a DSL grammar from the design phase; the implemented API is shown in the
[Extension Guide](../../zenodot-documentation/docs/ExtensionGuide.md#a-dsl-without-java):

```java
Grammar g = Grammar.builder()
    .tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
    .prefix(Parselets.literal()).prefix(Parselets.name())
    .infix("+", 10, Parselets.binary()).infix("*", 20, Parselets.binary())
    .prefix("if", MyLanguage::parseIf)   // if(c;e1;e2), a parselet of the language
    .build();
```

## Public API

Settings are created with a builder (typing mode, imports, tags, access listeners, extensions). An `ExpressionParser`
evaluates expressions, a `CodeParser` code blocks. Both have the same methods, inherited from `JavaParser`:
`evaluate`, `compile`, `getCompletions`, `getExecutableArgumentInfo` and `getConstructs`, each with or without a value
for `this`. Methods for a text whose `this` is only known by its class end with `ForType`, e.g. `compileForType`; as
overloads, they would be chosen by mistake if the value is a `Class` or `null` (decided on 2026-12-23). The API may be
changed wherever this makes it better; compatibility with the old API is not required.

A call of a void method is a valid expression, e.g. `device.setValue(3)` (decided on 2026-12-23). `evaluate` returns `null`,
and the result type of the compiled text is `void.class`. A part of an expression still needs a value.

A text that is nested too deeply is a `SyntaxException` if parsing (the core reports a syntax error) or analysis fails, and an `EvaluationException` if
only the execution does. A failed array creation, including an `OutOfMemoryError`, is an exception of the script.

Exceptions (decided on 2026-12-22): the API throws one of three checked exceptions with the common parent
`ParseException` (text, position, message, cause), so that callers and tests can tell the kinds apart:

| Exception | Meaning | Examples |
|---|---|---|
| `SyntaxException` | The text does not follow the grammar. | `a.b(`, `xy[` |
| `SemanticException` | The text is well-formed, but means nothing valid. | unknown method, type mismatch, ambiguous call, `break` outside of a loop |
| `EvaluationException` | Execution failed; side effects may have happened. The cause is the thrown exception. | exception thrown by the script or by called code, access blocked by an access listener |
| `ExecutionAbortedException` (subclass of `EvaluationException`) | Execution has been aborted, see [Execution limits](#execution-limits). | timeout, interrupted thread |

- The reported error is still the one that starts furthest left; the class tells its kind.
- All errors (decided on 2026-12-22): `ParseException.getErrors()` lists all errors of the run that threw, so that an
  agent can fix them in one round. The entries are the core's `Diagnostic` (kind `SYNTAX`, `SEMANTIC` or
  `EVALUATION`, range, message, cause), sorted in the reporting order, so the first entry is the reported error. Code
  completion lists only the errors before the caret. The message of the exception only describes the reported error; the
  host formats the list. If the text has several lines, the message also contains line and column.
  `ParseException.getTextPosition()` returns them, and `TextPosition.of(text, position)` for the other errors.
  There is no separate method to check a text: `compile` throws with the full list.
- Only an analysis finds several errors: it records the first error of each statement and continues with the next.
  An execution stops at its first error, so the list has one entry if the execution fails after a successful analysis
  or if no analysis runs (expressions without syntax errors under dynamic typing).
- Follow-up errors: if the initializer of a local variable fails, the analysis still declares the variable with its
  declared type, as javac does. `String s = unknown(); int n = s.length();` then gives one error instead of two. A
  variable whose type cannot be resolved stays undeclared (see Backlog).
- In expressions under dynamic typing, members are resolved at runtime. A member that is missing then is a
  `SemanticException`, although side effects may have happened before.
- Internally, node handlers raise errors as the unchecked `NodeException` (`EvaluationContext.error`); the
  interpreter turns them into the exceptions above.
- Exceptions in handlers of extensions (decided on 2026-12-23): a runtime exception in the handler of an added node class
  is an exception of the script during the execution, with the position of the node. The script can catch it, and
  uncaught it is an `EvaluationException`. Hence, a handler can cast a value without a check. In an analysis or
  completion that computes values, it is an error at the node, like a failing array access. Without values, a handler has
  no reason to fail, so its exception is a bug and reaches the caller of the API unchanged. The handler of an extension
  that replaces a handler of Zenodot is not covered.
- The analysis under static typing only computes types, no values (decided on 2026-12-23). It does not need
  them. With values, a handler could already fail in the analysis, where the script cannot catch the exception.

## Migration

- New modules next to the old ones.
- The test infrastructure and the tests of `zenodot-tests`, `custom-hierarchy-parser-tests` and
  `directory-completions-tests` are copied into new test modules and serve as acceptance tests. Only tests whose
  expected behaviour changes on purpose are adapted (error messages, hierarchy characters).
- The old modules, the trials in `zenodot-x` and `zenodot-x-tests` are removed once the new modules replace them.
