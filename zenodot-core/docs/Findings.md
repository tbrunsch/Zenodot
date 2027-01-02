# Zenodot v2: Findings

Facts collected while designing Zenodot v2, so they need not be rediscovered. Each finding says how it was checked:

- **verified**: checked in code, by a compiler run, or in the cited source.
- **from memory**: not checked; check before relying on it.

See [Concept](Concept.md), [Backlog](Backlog.md), [Architecture](../../zenodot-documentation/docs/Architecture.md) and [Extension Guide](../../zenodot-documentation/docs/ExtensionGuide.md).

## Parser frameworks (as of 2026-12-21)

Research of a subagent, based on Maven Central metadata, POMs and GitHub. Spot-checked: ANTLR runtime
`<release>8</release>`, JavaParser 3.29.0 released 2026-12-15, jparsec last release 3.1 (2019-01-10).

| Library | Latest release | Maintained | Min. Java | Syntax extensible at runtime | Error recovery / completion |
|---|---|---|---|---|---|
| ANTLR 4 | 4.13.2 (2024-08) | Slow; commits mostly for other runtimes | Runtime 8, tool 11 | No (generated parsers) | Error strategy; completion only via antlr4-c3 |
| antlr4-c3 (Java port) | 1.2.0 (2025-10) | Weak (13 commits, README "TO DO") | Not stated | n/a | Completion candidates |
| JavaParser | 3.29.0 (2026-12) | Yes | 8 | No (fixed Java grammar) | Basic; no completion |
| parboiled-java | 1.4.1 (2022-03) | No | Master: 11; 1.4.1 not checked | Yes | Recovering runner; no completion |
| jparsec | 3.1 (2019-01) | No | 8 | Yes (incl. `OperatorTable`) | Messages only |
| Google Mug dot-parse | 11.4 (2026-12) | Yes | 21 | Yes | Not checked |
| java-petitparser | 2.4.0 on Central (2024-01) | Maintenance only | Main: 21 | Yes | No completion |
| funcj-parser | 0.6.18 (2022-09) | No | Not checked | Yes | Not checked |
| jtreesitter | 0.27.0 (2026-11) | Yes | 23 plus native libraries | No | Strong recovery; no semantics |

Conclusion: no library is maintained, runs on Java 8 and accepts syntax at runtime. JShell was not researched in
detail; it needs Java 9 and works with declared types only (from memory).

Main sources: <https://repo1.maven.org/maven2/org/antlr/antlr4-runtime/maven-metadata.xml>,
<https://github.com/antlr/antlr4/releases>, <https://github.com/javaparser/javaparser/releases>,
<https://javaparser.org/parse-error-recovery>, <https://github.com/jparsec/jparsec>,
<https://github.com/google/mug>, <https://github.com/petitparser/java-petitparser>,
<https://github.com/tree-sitter/java-tree-sitter>.

## Java syntax

- **Casts vs. subtraction** (verified, javac 17): `(a)-x` is a subtraction. `(Integer)-x` is also parsed as a
  subtraction (`cannot find symbol: variable Integer`), because a cast to a reference type cannot be followed by unary
  `+` or `-`. So casts can be recognised without semantics.
- **`?.` conflicts with the conditional operator** (verified, javac 17): `b?.5:1` is valid Java and means
  `b ? .5 : 1`. A token rule for C#'s `?.` must not match when a digit follows. C# uses the same rule (from memory).
- **Ambiguous names** (from memory): JLS §6.5.2 classifies dotted names from left to right; §6.4.2 defines obscuring
  (variables before types before packages).
- **Lambdas in overload resolution** (from memory): JLS §15.12.2 ignores implicitly typed lambdas when checking
  applicability ("pertinent to applicability") and resolves the lambda body against the chosen method.
- **Method references** (verified, javac 17): with the overloads `run(Runnable)` and `run(Callable<String>)`,
  `run(A::task)` for a method returning `String` picks `Callable`. `BiFunction<String,Object,String> f =
  String::format` compiles (a varargs method can be referenced). `Function<Integer,String> f = Integer::toString` is
  rejected as ambiguous (`toString(int)` and `toString()` both match).
- **`var`** (verified, javac 17): `var` is rejected without an initializer and with `null`, `(null)`, a lambda, a
  method reference or an array initializer as initializer ("cannot infer type for local variable"), in a compound
  declaration, and as `var a[]` or `var[] a` ("not allowed as an element type of an array"). Lambda parameters that
  mix `var` with typed or untyped parameters are "invalid lambda parameter declaration". `int var = 1;`,
  `var var = 3;`, `final var`, `var` in classic and enhanced `for`, and `(final var a, final var b) ->` compile.
- **`switch` and `yield`** (verified, javac 17):
  - A statement that starts with `yield` is a yield statement if the next token can start an expression:
    `yield (1);`, `yield -1;`, `yield ++x;` and `yield(1);` (an error "yield outside of switch expression", not a
    call). `yield = 2;`, `yield++;`, `yield--;`, `yield += 2;`, `yield[0] = 2;`, `yield.length();`, `yield * 2;` and
    `yield instanceof String;` are expressions.
  - Jumps: "break outside switch or loop", "continue outside of loop" (also inside a switch statement without loop),
    "attempt to break/continue/return out of a switch expression". `yield` is allowed in a loop and in a switch
    statement inside a switch expression, but not in a lambda inside it.
  - A switch expression must be exhaustive ("does not cover all possible input values") and have a result ("does not
    have any result expressions"). With `:` it may fall through, but not off its end ("completes without providing a
    value"). `byte b = switch (k) { case 1 -> 1; default -> 2; };` compiles (poly expression). `Object o = switch (1)
    { case 1 -> 1; default -> 2L; }` is an `Integer`; with `var` it is a `Long`.
  - Type by context, with `sw` = `switch (1) { case 1 -> 1; default -> 2L; }`: `Integer` for `Object o = (sw);`, an
    `Object` argument, a lambda returning `Object`, an element of `new Object[] { sw }`, a nested switch expression
    and `true ? sw : ""`; `Long` for `(Object) sw`, `(Object) (sw)`, `-sw` (`Long -1`) and `true ? sw : 3` (numeric
    conditional). `!switch (1) { case 1 -> true; default -> false; }` is valid in an assignment to `Object`.
  - Labels ending with a name before `->` are valid: `case 1 + B -> 10;` and `case T ? 3 : B -> 20;` (constants `B`
    and `T`). javac parses labels with its parser mode `NOLAMBDA` (`JavacParser.parseCaseLabel`, line 3082 in the
    sources of JDK 17.0.21), which its sub-expressions inherit.
  - `case C.R:` for an enum is rejected by Java 17 ("must be the unqualified name of an enumeration constant"); Java
    21 accepts it (from memory, no Java 21 here). A `long` selector is rejected. `case A:` needs a constant variable
    `A`. Duplicate labels and mixed `:` and `->` are errors.
  - `case 1: int x = 1; break; case 2: x = 2; print(x);` compiles; `case 1: int x = 1; case 2: x += 2;` does not
    ("might not have been initialized").
- **Top-level methods in JShell** (verified, JShell 17): a method may use a method that is declared later, and it sees
  later changes of variables. `public`, `protected`, `private`, `static`, `final` and `strictfp` on methods and
  `public`, `protected`, `private`, `static`, `final`, `volatile` and `transient` on variables are accepted without a
  message and without effect: `static int m() { return n; }` reads a non-static `n`, and `final int v = 1; v = 2`
  works. `synchronized`, `native` and `default` are "not permitted". A method in a method is a syntax error.
- **`>>` in generics** (from memory): in `List<List<String>>` the `>>` must be read as two `>`; this needs the
  tokenizer to know the context.

## Imports

Checked on 2026-12-22 with javac 17 and JShell 17 in the scratchpad, and in JLS 17 §7.3 and §7.5.

- **Precedence** (verified, javac 17): a local variable shadows a single static import; a field of the class
  shadows a single static import of the same name, and a single static import shadows a static import on demand
  (JLS §6.4.1). A single-type import shadows type imports on demand (JLS §7.5.2). `java.lang` is an implicit
  `import java.lang.*;` (JLS §7.3).
- **Unqualified method names** (verified, javac 17): if the class has a method with the name, static imports are not
  searched; `m(1)` with an own `m()` and `import static p.A.m;` is an error ("cannot be applied to given types"),
  JLS §15.12.1. Methods with the same name from two static imports on demand are all overload candidates
  (`m(1)` calls `A.m(int)`, `m("s")` calls `B.m(String)`).
- **Ambiguity** (verified, javac 17): two type imports on demand that both have a class `List` are an error only on
  use ("reference to List is ambiguous"); the same holds for a field from two static imports on demand. Two
  single-type imports of different classes with the same simple name are an error at the import; importing the same
  class twice is allowed (JLS §7.5.1).
- **Missing targets** (verified, javac 17): an import on demand of a package or class that does not exist is an error
  ("package … does not exist", "cannot find symbol"); so is a single static import of a member that does not exist
  (JLS §7.5.3). A static import on demand of a class without static members is no error.
- **JShell** (verified, JShell 17): its default imports (among them `java.util.*`) behave like imports in the
  script: after `import java.awt.*;`, `List l = null;` is "reference to List is ambiguous". A later single-type
  import of the same simple name replaces an earlier one, because JShell replaces snippets.

## Old Zenodot (verified in code)

- Java level: `maven.compiler.source/target` 1.8 in the root `pom.xml`.
- Type model: `ObjectInfo` (`zenodot/.../framework/wrappers/ObjectInfo.java`) holds object, declared type as
  `Class<?>` and an optional `ValueSetter` (l-values). `Class` cannot represent types declared in a script or generics.
- Extension API: `ParserExtension` offers `getParsers()` (additional parsers) and
  `getStringLiteralCompletionProviders(Executable, int parameterIndex)`.
- Custom hierarchy: `CustomHierarchyParser` is registered as a root object parser. It reads `{`, then node names as raw
  text up to `#` or `}`, so names may contain any character. Unknown node names are a syntax error. Completion is
  built into the parser (`suggestHierarchyNode`). The three characters are configurable via
  `CustomHierarchyParserExtension.hierarchyCharacters(...)`.
- Test files (`*Test*.java`): `zenodot-tests` 93, `custom-hierarchy-parser-tests` 5, `directory-completions-tests` 10,
  `zenodot-x-tests` 34.

## Lessons from the trials (`zenodot-x`)

From `zenodot-x/.../DesignDecisions.md` and `newconcept/Concept.md`:

- Rules that hold syntax and semantics together led to complex or-rule scoring (syntax position, semantic position,
  kind of error) to pick the right alternative and the right error message.
- Shadowing could not be expressed; it showed up as ambiguity.
- Evaluating each rule semantically right after parsing it did not work for lambdas.
- Extending from outside required making all rules accessible.
- A stack of parser states was error-prone; explicit get/set of states was clearer.
- Debugging rule-based parsers is hard; the trials added a list of parsed rules only to see where the parser is.
- In v2, typed node classes take over the role of the type-safe input/output of rules, and the "error that starts
  furthest left" rule replaces the scoring heuristics.

## Implementation (2026-12)

Decisions and deviations made while implementing. Behaviour checked by the test suites unless marked otherwise.

- Static typing evaluates side-effect-free values during analysis (policy evaluate values, no side effects, declared
  types), as Zenodot 1 did. Without it, string literal completions do not know earlier arguments
  (`new File(parent, "...")`), and 67 directory completion tests failed.
- Narrowing of an `int` constant to `byte`, `short` or `char` is applied only to constant expressions, see `Constants`.
- Kept from Zenodot 1 although Java rejects it: `(int) doubleObject`, `instanceof` with inconvertible reference
  types, `IllegalStateException` for a caret outside the text.
- Number literals follow Java. Verified with Zenodot 1 (`zenodot/target/classes`): `010`, `0x1F` and `1_000` are
  parse errors there; in v2 they are 8, 31 and 1000.
- For expressions under dynamic typing, `compile` runs an analysis without side effects; `evaluate` and `execute` without
  syntax errors execute directly, as in Zenodot 1.
- Code is executed in a child scope of the user variables: a local may shadow a user variable, a duplicate local is a
  semantic error.
- The core does not use Guava; `zenodot-java` and the extensions do.
- New public API for extensions beyond the concept: `EvaluationContext.accessMember` (member access on an evaluated
  target, used by `?.`), `CompletionRatings`, `SimpleCodeCompletion`, `StringLiteralCompletionProvider.createCompletion`,
  `Access.getTags(boolean)`.
- Logger options of the old settings have no effect.
- Method references (2026-12-22): the body of an expression lambda was executed without the expected return type,
  so a lambda or method reference returned by a lambda had no target type at runtime (the analysis had it). Fixed in
  `Lambdas.invokeBody`. A `return` statement in the block body of a lambda had no target type at all; the context now
  carries the return type of the functional method for `return` statements (outside lambdas there is none).
- Method references in mixed typing report a known `null` receiver during the analysis, like field accesses do;
  static and dynamic typing report it only at execution (NPE), like method calls. (Changed on 2026-12-29, see "Review of the
  Java layer".)
- Exceptions (2026-12-22): a `NodeException` raised in a lambda or method reference called by Java code was wrapped
  as an exception of the script, so a script could catch an access blocked by an access listener with
  `try { names.forEach(this::delete); } catch (Exception e) {}`. `Members.invoke` now passes it through.
- The 49 error expectations of the tests were narrowed to `SyntaxException`, `SemanticException` or
  `EvaluationException`; all of them already matched. Judgement calls: an index out of bounds or a `null` receiver
  that mixed typing detects during the analysis is a `SemanticException` (nothing has been executed).
- Execution limits (2026-12-22; the step limit was removed and the clock replaced by a watchdog on 2026-12-29, see "Review of
  the core"), see Concept, [Execution limits](Concept.md#execution-limits):
  - The interrupt flag is checked at every step, independent of the settings: an interrupted thread is always a
    request to stop. Only timeout and step limit are off by default.
  - The clock is read every 1,024 steps (since the review below every 16 steps), the interrupt flag and the step counter at every step.
  - An `InterruptedException` thrown by called code clears the interrupt flag. `Signals.ScriptException` sets it
    again, so `try { Thread.sleep(10000); } catch (Throwable t) {}` in a loop cannot ignore a cancellation. A run
    that ends with such an exception reports `INTERRUPTED`.
  - `Members.invoke` passes an `ExecutionAbortedError` from a lambda called by Java code through, like a
    `NodeException`. Without it, the script's `catch` caught the wrapped error; the sticky abort then fired at the
    next node, which reported a wrong position.
  - A lambda called after its run takes a new budget from a thread-local variable. Lambdas it calls on the same
    thread share that budget, so nested lambdas cannot multiply the limits.
  - Read from the code, not tested: a lambda from a finished run that a new script calls gets its own budget per
    call, not the budget of the new run. Method references evaluate no nodes, so they take no steps.
  - `JavaParser.getConstructs` cannot throw a checked exception, so it throws `ExecutionAbortedError`.
- Accesses and tags (2026-12-22), see Concept, [Accesses and tags](Concept.md#accesses-and-tags):
  - Analysis runs read field values (policy evaluate values) but call no access listener, so reading a static field
    there initialized its class without a check. Found when the first version of `ClassInitializationTest` failed for
    the analysis of `ClassInitializationTarget.value`. Now runs without side effects do not read static fields. With
    this change all v2 tests passed before any test was adapted, also the directory completion tests that need
    earlier argument values (those are variables and instance fields). The test fails without the change.
  - The report listed primitive types as class uses (`int` in `int n = ...`); they are filtered out now
    (`AccessListenerTest`).
  - Whether a node belongs to an extension is decided by the class its handler is registered for: a class without a
    Java handler. `ResolverConfiguration` keeps the classes registered by `JavaHandlers` and caches the answer per node
    class.
  - The direct tags of a construct are cached per run, because the lookup for a method calls `getDeclaredMethods` on
    every supertype. Without tags, no lookup takes place.
  - `ParserSettingsBuilder.importClassesByName` and `ClassInfo.asClass` load classes without initializing them as
    well, so all class lookups behave alike.
  - Read from the code, not tested: a class whose static initializer fails was reported when it was looked up; now the
    `ExceptionInInitializerError` comes from the first access to a static member or constructor.
  - The tests of the static initialization (`ClassInitializationTest`) and of the reported extension node
    (`CustomHierarchyAccessTest`) fail when the fix is reverted (`Class.forName(name)`, no call in `Context.evaluate`);
    the step limit test of `CalculatorDslTest` fails without the step in `EvaluationRun.evaluate`.
- All errors (2026-12-22), see Concept, [Public API](Concept.md#public-api):
  - Evaluation failures found by an analysis were semantic diagnostics plus a map to their causes in `RunState`.
    `Diagnostic` now has the kind `EVALUATION` and a cause; the map is gone.
  - Access listeners are called only during the execution, so a denied access never appears in a list together with
    analysis errors (`AccessListenerTest.testDeniedAccessIsListed`).
  - The follow-up error was confirmed before the fix: `String s = unknown(); int n = s.length();` listed "Unknown
    method 'unknown'" at 11 and "Cannot resolve symbol 's'" at 30. The variables after the failed one in the same
    statement are declared as well. Both tests in `ErrorReportingTest` fail without the fix.
  - One wrong token produced several syntax errors (71 cases in the test suites, logged temporarily): several
    expectations (`int = 2;`: "Expected '.', but found '='" and "Expected 'class', but found '='"), and an
    expectation followed by "Unexpected ')'" when the statement loop skipped the token. `Parser.getErrors()` now merges
    the expectations per token into one error ("Expected '.' or 'class', but found '='") and drops the error for the
    skipped token. The merge happens when the errors are read, because backtracking discards errors by count. The
    merged message includes the expectations of enclosing constructs: `int[] a = new int[` gives "Expected an
    expression, ']' or ';'". All tests passed without changes; the two new tests in `ErrorReportingTest` fail without
    the merge.
  - A name that the parser found missing (an empty `NameNode`, always created after `reportUnexpected`) gave a
    semantic error "Expected a type" or "Expected a name" in `Types.resolveNamePart`, besides the syntax error at the
    same position. It now throws `SyntaxErrorReached`, like the other handlers of empty names. Since the semantic error
    won at the same position, `1 instanceof 2` is now a `SyntaxException`; `InstanceOfTest` was adapted.
    `ErrorReportingTest.testNoSemanticErrorForMissingType` fails without the change. Read from the code, not tested:
    when such a name is at the end of the text, code completion now returns no suggestions instead of throwing the
    semantic error.
  - Exceptions created with the four-argument constructors (a name that is no class name, `LambdaExpressionParser`,
    `ExecutionAbortedException`) list one error with an empty range at the position. `break` outside of a loop was one
    of them until `switch` added the analysis of jump statements.
- Imports (2026-12-22), see Concept, [Imports](Concept.md#imports):
  - The core got header statements (`GrammarBuilder.headerStatement`, `Grammar.isHeaderStatement`,
    `Parser.isInHeader`), because a statement parselet could not tell whether earlier statements exist and
    `ParseResult` cannot be created outside the core. A DSL can use them for its own declarations at the start.
  - Construct uses: the decision said that `import a.b.C;` reports only the class, assuming that qualified names in
    code report no packages. They do (`Types.tryPackage` records every package part), and the import reuses that
    code, so it reports the packages as well.
  - Classes in the package of `this` used to be one more package imported on demand. They now shadow the imports on
    demand, as in Java (verified, javac 17: a class `r.List` used in package `r` with `import java.util.*;` is
    `r.List`). `java.lang` is ambiguous with other imports on demand (verified, javac 17: `import s.*;` with a class
    `s.String` makes `String` ambiguous).
  - Implemented beyond the listed decisions because Java has it (verified, javac 17): `import a.b.C.*;` imports the
    member types of `C`, and `import static a.b.C.*;` its static member types.
  - New public API: `ParserSettingsBuilder.importStaticMembers`, `Imports.getStaticMemberClasses` (the constructor of
    `Imports` has a third parameter), `CompletionRequest.NameContext.IMPORT` and `STATIC_IMPORT`.
  - `CompletionRequest.NameContext` was an enum, so an extension could not add a context, and the public
    `EvaluationContext` could not pass one (only `completeIfTarget` for expressions and `completeTypeIfTarget`). It is
    now a class compared by identity, like `TokenType`, with a public constructor;
    `EvaluationContext.completeIfTarget(node, qualifier, expectation, nameContext)` is public, and Java's provider of
    names returns nothing for a context it does not know. `NameContextExtensionTest` fails without that last check
    (Java's completions are mixed in). `CodeCompletionType` keeps its registry by name, because
    completions are sorted by the registration order of their types; a name context is only passed to the providers
    and never sorted, so it needs no order.
  - `ImportTest` covers execution in all evaluation modes, conflicts, ambiguities, errors, construct uses, accesses
    and completion; `ClassInitializationTest` checks that imports do not initialize a class.
- `var` (2026-12-22), see Concept, [`var`](Concept.md#var):
  - Purely additive: `Types.isVar` recognizes the type name, and the handlers of local declarations and for-each
    loops and the lambda parameter types (`Lambdas.getParameterTypes`) branch on it. The parser is unchanged, because
    it already read `var x = …` as a declaration with a type named `var`; only the semantic checks are new.
  - Deviation from the decision "only `var` without brackets means infer": `var[] a` and `var<T> a` give a
    `var`-specific error instead of "Unknown class 'var'", as javac does for `var[]`.
  - The type of a for-each variable over an array is the component type of the declared type of the array, not of
    its runtime type, so that it does not depend on the data.
  - Under mixed typing, `var o = getObject(); o.length()` is rejected like `Object o = getObject();`, because the
    analysis does not call methods and therefore knows only the declared type. Only dynamic typing finds the method.
  - `VarTest` covers all places, the errors, `var` as a name and completion; the check of `null` is proven by a
    test that fails without it.
- `switch` (2026-12-22), see Concept, [`switch`](Concept.md#switch):
  - Deviation from the decision "access listeners are not called for labels": this holds only for enum constants. A
    static field as label is read like in an expression, and reading it may initialize its class, which must not run
    code that no listener has seen (see `Members.readField`). Java would inline the constant instead.
    `SwitchTest.testLabelsAreConstructUses` checks both.
  - `Context` has `JumpTargets` instead of the return expectation: whether `break`, `continue` and `return` are
    allowed, the results of the enclosing switch expression for `yield`, and the return expectation. Loops, switches
    and lambda bodies derive them. The check of jump statements runs in analysis and execution, so it also works under
    dynamic typing, which skips the analysis. The signals for `break` and `continue` can no longer reach the
    `Interpreter`, so its runtime check is gone.
  - Case labels before `->`: without further means, `case 1 + B ->` is parsed as `1 + (B -> …)`, because a name
    before `->` starts a lambda. A first version handled a label that is a name or in parentheses and reported the
    others with a hint to add parentheses. The parser of the core now has restrictions (`ParseRestriction`): a
    parselet parses an expression with `Parser.parseExpression(restriction)`, and the parselets of the restricted
    construct ask `Parser.isRestricted`. The restriction holds for operands, which parselets parse with
    `parseExpression(bindingPower)`, and is lifted by `parseExpression()`, which parselets use for nested expressions,
    and by statements. So the core can apply the scope rule without help from the parselets. `JavaGrammar` defines
    `NO_LAMBDA`, which `parseIdentifier` and `parseParenthesis` respect. `ParseRestrictionTest` (core, with a small
    DSL) fails without the restriction and without its lifting; `SwitchTest.testConstantLabels` checks the Java
    labels.
  - The analysis analyses all case bodies types-only, like loop bodies, so completion in a case uses declared types
    also under mixed typing.
  - The execution knows only the value of the executed case. To get the type of a switch expression, it determines
    it types-only from all results (`Switches.getResultTypeForExecution`). If that fails, e.g. under dynamic typing
    for a method that only the runtime class has, the switch expression has the type of its value. The type is cached
    in the `ResolutionCache`, where the analysis also stores the type it has determined. A first version cached it per
    run in a map of its own, so the executions of a compiled text determined it each time, and a switch expression in
    a loop kept the type of the first iteration, also when the declared types of its variables changed under dynamic
    typing. The cache key now contains the expectation, the declared type of `this` and the declared types of all
    names in the cases that are variables when the switch expression starts. Verified with a temporary counter: the
    type is determined 0 times under static and mixed typing (the analysis has stored it) and once under dynamic
    typing, for `execute` with a loop of 3 iterations and for a compiled text executed twice.
    `SwitchTest.testResultTypeDependsOnVariableTypes` fails without the variable types in the key.
  - `evaluate` now shares the resolution cache of its analysis with the execution, like `compile` did already. The
    keys of the other entries contain all inputs (classes, argument types, functional interface), so an entry stored
    by the analysis is valid for the execution. All fast tests pass with it.
  - The target type of a switch expression: a first version took it from every expectation with one type. But
    expectations were also set where Java has no target type, so valid Java was rejected under static and mixed
    typing (`Object o = -switch (1) { case 1 -> 1; default -> 2L; };`: "Operator '-' cannot be applied to
    'java.lang.Object'"), and the result differed under dynamic typing (`Integer -1`) and for a cast (`Integer 1`).
    `Expectation` now has a `Kind`, after the contexts of JLS chapter 5: `ASSIGNMENT_OR_INVOCATION` (`Expectation.of`
    and the public constructor, unchanged for existing callers), `CAST` (`Expectation.castTo`) and `HINT`
    (`Expectation.hint`, `asHint()`). Hints are the array index and dimension (`int`), conditions and the operands of
    `&&` and `||` (`boolean`), `throw` (`Throwable`), case labels, completions of enum constants, and the operand of a
    unary operator, which passes on the expectation of the operation as hint. Lambdas and method references use the
    types of `ASSIGNMENT_OR_INVOCATION` and `CAST`, switch expressions only those of `ASSIGNMENT_OR_INVOCATION`.
    Completion ratings use all kinds. Parentheses, the operands of a conditional and the results of a switch
    expression pass on the expectation unchanged. Exception: a numeric conditional (JLS 15.25) gives its operands no
    target type. Whether it is numeric depends on the types of its operands, so they are first determined types-only,
    but only if one of them is a switch expression. `SwitchTest.testResultTypeByContext` checks all contexts above
    with the values of javac and fails without the check of the kind in `Switches` and without the hint in the unary
    operators.
  - Under dynamic typing, duplicate labels and missing cases of a switch expression are not found before the
    execution, because the analysis is skipped; a switch expression without matching case throws at runtime.
  - The core's `Parser.parseStatementsUntil` takes several closing symbols (varargs), so the statements of a case end
    at `case`, `default` or `}`.
  - `SwitchTest` covers all forms, selector types, labels, result types, exhaustiveness, jump statements, `yield` as
    a name, syntax errors, skipped declarations, completion and construct uses. The expected values were checked
    with javac 17 where they are not obvious. The test of skipped declarations fails without the fix ("Cannot resolve
    symbol 'x'").
- Unsupported declarations and methods (2026-12-23), see Concept, [Methods](Concept.md#methods) and
  [Unsupported declarations](Concept.md#unsupported-declarations):
  - Before, `class Main {...}` with one method gave 16 errors, starting with "Cannot resolve symbol 'class'", because
    the parser read the body as statements.
  - Skipping a body counts braces in tokens, so braces in literals and comments do not matter.
  - The core got `Parser.isAtTopLevel`, because methods are only valid there.
  - A name followed by a call in the next line (`a` and `foo(b);`, a forgotten semicolon) looks like the start of a
    method. A method is only assumed after a modifier or a primitive type, if the first parameter has a type and a name,
    or if `{` or `throws` follows `()`.
  - Method references to script methods, planned in the backlog, were dropped: Java has no unqualified form, and
    `this::f` would contradict `this.x`, which does not find script variables either.
  - The variables a body may use depend only on the text. Otherwise, in `int f() { return x; } int x = 1; return f();`
    the analysis would find a field `x` of `this` and the execution the variable. `ScriptMethodTest.testDeclarationOrder`
    fails without the check of the position and without the placeholder for variables not declared yet.
  - Scripts recurse without reflection, so `ScriptMethods.call` turns a `StackOverflowError` into an exception of the
    script; `ScriptMethodTest.testEndlessRecursion` fails without it. Measured depth on the main thread with the default
    stack size (Java 17, Windows): 458 to 497 under static typing and 683 to 898 under mixed and dynamic typing,
    depending on the body. A recursive lambda reaches 200 to 240.
  - `ScriptMethod` holds no state of a run, because the `ResolutionCache` keeps selected overloads for later runs.
  - During code completion, `return ;` in a method with a return type is no error, because the value may still be
    typed.
  - Found on the way: `getExecutableArgumentInfo` threw a `ClassCastException` for every text, even for `Math.abs(1)`
    (verified with the previous commit), because `Interpreter` cast each node on the path to a call before checking its
    type. Fixed; `ScriptMethodTest.testNoArgumentInfo` covers expressions and code.
  - `UnsupportedDeclarationTest` and `ScriptMethodTest` cover all rules in all evaluation modes. Eight parts of the
    implementation were removed one at a time in a copy; each removal made `ScriptMethodTest` fail.
- Generalized executables (2026-12-23), see Concept, [Generalized executables](Concept.md#generalized-executables):
  - Completions of variadic Java methods were displayed as `format(String, Object[]...)`; now it is `Object...`.
    `CodeCompletionTest.testVarArgsMethod` fails with the previous commit.
  - `ScriptMethod` objects differ between runs. Therefore, completions of script methods are compared by signature.
  - Whether the abstraction fits extension methods (see Backlog) was checked with a temporary implementation in a
    copy. A static method `rep(String, int)`, called as `"ab".rep(2)`, worked in all evaluation modes as call, with
    overloads and varargs, as `String::rep` and `"ab"::rep`, in completions and in `ExecutableArgumentInfo`. Access
    listeners and `getConstructs()` saw the static method, listeners with the receiver as first argument. The interface
    and overload resolution needed no change. What an implementation has to add:
    - `Members.callMethod` takes a `List<Method>`; it needs a `List<GeneralizedExecutable>`.
    - `Members.callMethod`, `MethodReferences.prepare` and `Completions` must look up the extension methods. The
      completion after `::` was not part of the check.
    - The invocation in `Members.invoke` and `MethodReferences.invoke` must move the receiver to the first argument,
      before the access listeners are called.
    - The parameter index of string literal completions is shifted: a provider registered for parameter 0 of the static
      method (the receiver) was called for the first argument of the call.
- API review (2026-12-23), see Concept, [Public API](Concept.md#public-api) and [Typing](Concept.md#typing). Found with
  small programs against the API; the errors are fixed except for the one marked as open:
  - An allow list that compares constructs with `List.size()` worked under static typing, but denied `names.size()` under
    mixed and dynamic typing, because the construct was `ArrayList.size()`.
  - `getConstructs` left out uses silently if the text had errors or a member was only known at runtime.
  - A failed cast could only be caught by the script under static typing. `int i = none();` with a `null` result gave
    `null` in all modes.
  - 2,000 nested parentheses or a sum of 2,000 terms threw a `StackOverflowError` at the host, `new int[2000000000]` an
    `OutOfMemoryError`, also from an analysis.
  - The lookahead for lambda parameters read up to the matching parenthesis, so nested parentheses took quadratic
    time: a test with 100,000 did not finish within ten minutes. It now stops at the next opening parenthesis, which
    lambda parameters cannot contain, and the same text is rejected within milliseconds.
  - Positions in error messages were formatted for the locale (`1,290`).
  - 16 valid Java scripts in the style of agents: static typing ran 7 correctly and rejected 9, all because generics are
    not supported. Mixed typing ran 5 and rejected 10, dynamic typing ran 12 and rejected 3. Both gave one wrong result
    (`String.valueOf((Object) chars)`).
  - Speed (Java 17, one machine): evaluating `1` takes 1.3 µs, a short script 133 µs, compiled 26 µs. A loop iteration
    takes 0.4 µs, with a call of `Math.abs` 5.5 µs. About half of the samples were in `Members.getMethods` (cached since 2026-12-31).
  - Still open: Java throws an `ArrayStoreException` for `Object[] a = new String[1]; a[0] = 1;`. Static typing throws an
    `IllegalArgumentException`, which a script can catch. Dynamic typing reports a `SemanticException`, which it cannot
    catch (verified).
  - Each fix was reverted in a copy; the tests `AccessListenerTest`, `CodeExecutionTest`, `ConstructReportTest`,
    `ErrorReportingTest` and `VariablesTest` failed each time. The test of a listener
    that only accepts a certain tag guards no fix, because tags worked before.
- Generics, stage 1 (2026-12-23), see Concept, [Generics](Concept.md#generics):
  - The 16 scripts of the API review: static typing runs all of them (before: 7). Dynamic typing runs 15; the
    remaining one is the overload that dynamic typing selects by the runtime class.
  - 28 further scripts with collections, streams and maps: all run under static typing except for one that calls
    `Comparator.reversed()` on a lambda of the script (default methods of lambdas, supported since 2026-12-31).
  - 9 candidates for stage 2: static typing runs one (`Comparator.comparing(Channel::getName)`) and rejects 8:
    `map(c -> c.getName())` followed by `findFirst().get().length()` or `filter(n -> n.startsWith("a"))`,
    `Arrays.asList("a").get(0).length()`, `Collections.max(…).intValue()`, `Comparator.comparing(c -> …)`,
    `new ArrayList<>(channels).get(0).getMean()`, `toArray(new Channel[0])[0].getMean()` and `var` with `groupingBy`. Dynamic
    typing runs 6 of these 8.
  - Guava's `TypeToken` (tried with version 33.7): fails with an `AssertionError` for own implementations of `Type`, and
    has no rule for lambdas with `? super` types. The comparison test lists the cases in which Zenodot differs.
  - An element with an interface type lost the methods of `Object`: `runnables.get(0).equals(…)` worked as long as the
    element was an `Object`. Interfaces now have these methods, also in completions.
  - `Field.getGenericType()` parses the signature on each call, because Java returns a new `Field` object each time.
    Without a cache, a loop with `list.get(i)` was up to four times slower.
  - Speed compared to the version before (minimum of four JVMs, Java 17): loops, method calls and list access differ by
    less than 10%. A call of a lambda body takes 0.07 to 0.17 µs more, because its result is converted to the return type.
  - Each check for wrong elements and the other central places were removed in a copy; `GenericsTest` failed each time.
- Exceptions in extensions (2026-12-23), see Concept, [Public API](Concept.md#public-api): before, a `ClassCastException` in
  a handler reached the host in all modes, and the script could not catch it.
- Generics, stage 2 (2026-12-23), see Concept, [Type variables of methods](Concept.md#type-variables-of-methods):
  - A prototype was compared with `javac` 17 for 69 scripts before the design was fixed: 63 had the same types in all
    calls, as had 456 of the 467 calls. Most differences are types with several common interfaces (`Arrays.asList(1, 2.5)`).
    The implemented class gives the same results.
  - The variant with closed nested calls gave 61 of 69, the variant without results of lambdas 38 of 69.
  - 143 scripts were executed with Zenodot and with Java. Static typing gives the same results for 139. The
    others: explicit type arguments and a default method of a lambda (both supported since 2026-12-31), differing type arguments that
    become `?`, and an exception of the script itself, which Zenodot wraps.
  - The 25 scripts of the API review and of stage 1, including the 9 candidates for stage 2: static typing runs all of
    them, dynamic typing all but the one with another overload.
  - An error found this way: the type of the first argument was passed on as expected type of the second one, so
    `new ArrayList<>(Arrays.asList(2.5))` became an `ArrayList<Integer>` and reading an element failed.
  - The class of a JDK lambda implements `Comparator` without type arguments, so dynamic typing lost those of the
    declared type. `getRuntimeType` now keeps them.
  - At first, `?:`, `switch` and `return` added the types of their results to the expected type themselves. With the two
    expected types of a variadic parameter this did not work: static typing rejected
    `Arrays.asList(b ? Arrays.asList(1) : Arrays.asList(2)).get(0).get(0).intValue()`. They now return an open type
    (`TypeInference.join`). The assertion against open types in cache keys found one in `Switches` at once.
  - Speed (Java 17, three pairs of runs). Static typing: a stream with `map` takes 41 to 44 instead of 32 to 37 µs. The
    other calls take up to 12% longer in a pair, about as much as runs of the same version differ. Dynamic typing takes 9%
    to 50% longer for generic calls, e.g. 61 to 63 instead of 45 to 49 µs for the stream, because it infers the types on
    each execution.
  - 21 mutations of central places were tried in copies; `GenericMethodsTest` or `ExtensionExceptionTest` failed each time.
- Static typing for code (2026-12-23), see Concept, [Typing](Concept.md#typing). Findings above about mixed and dynamic
  typing of code are from the time before:
  - `MethodReferences.create` read the mode from the settings, so an ambiguous method reference in code was accepted if the
    settings selected dynamic typing. Now the settings of a run have the mode that applies. Checking
    `Context.isUseRuntimeTypes` in addition would have been wrong: the body of a lambda is analysed types-only, where it is
    always false, so an ambiguous method reference in the lambda of an expression under dynamic typing was rejected.
  - For code, the `Interpreter` uses a copy of the settings with static typing. The `ResolverConfiguration` is cached per
    settings object, so it must be looked up with the original settings. Otherwise each `CodeParser` would configure all
    extensions again.
  - Expressions can contain statements, in the blocks of lambdas and switch expressions. So the lenient analysis and the
    cache keys in `Switches` still need the cases for dynamic typing, and `var` in compiled expressions still has the
    limitation in the Backlog.
  - Tests that only use code run once instead of once per mode. Tests for dynamic typing use expressions.
  - Three mutations were tried in copies (mode from the settings, additional check of `isUseRuntimeTypes`, dynamic typing for
    code); `MethodReferenceTest` or `CodeExecutionTest` failed each time. `EvaluationModeExtensionTest` fails if the
    settings are not copied or if the configuration is looked up with the copy.
- Review of the whole implementation, step 1: results as in Java (2026-12-23). 490 valid scripts were executed with
  Zenodot and with Java 17. Before, 395 gave the same result, now 476. Checked by `JavaSemanticsTest`, which fails without
  the changes:
  - Code that was only analysed changed variables: `true ? i++ : j++` set `j` to "unknown", which could be the result of
    a script. A part that is not executed has a policy without `setVariables` now.
  - The conversions of types and values were spread over five methods with different rules. They are in `Conversions` now.
    A number in an `Object` is not narrowed anymore: `Object o = 5000000000L; int i = o;` throws a `ClassCastException`.
  - Since code has static typing, the analysis did not know the values of constants, so `byte b = -1;` was rejected.
    `Constants` evaluates them independently of the policy. They also matter for the type of `b ? 'x' : 0` (`char`),
    for case labels and for the identity of strings.
  - Whether a single variadic argument is the array depends on its type, not its value: `Arrays.asList(o)` has one
    element for an `Object o` that holds a `String[]`.
  - The left side of `=` is not read anymore, so access listeners see one access for `r.f = 5` instead of two.
  - The body of a lambda decides between overloads such as `submit(Runnable)` and `submit(Callable)`
    (`LambdaBodies`). Whether the end of the body can be reached is a property of the statements (`StatementNode`), so statements of
    extensions can take part.
  - User variables are read and written directly in executions. Before, a script did not see changes by the Java code it
    called.
  - Differences that remain: the identity of boxed numbers (`Integer a = x, b = x; a == b` is true), static fields as
    constants (`byte b = Thread.MIN_PRIORITY;`), `ClassCastException` instead of a compile error for a cast that cannot
    succeed, and the constructs in the Backlog.
- Review of the whole implementation, step 2: protection and stability (2026-12-23). Checked by `ProtectionTest`, of which 23
  of 25 cases fail without the changes:
  - `try { delete(); } finally { return 1; }` hid a denied access, as did a `CompletableFuture`, an iterator and `toString()`.
  - A timeout of 200 ms ended a loop with calls of 20 ms after 6.4 s, because the clock was read every 1,024 steps.
  - The execution of a text compiled for a class used the class of the given object, so it could call another overload than
    the one in the report. Now `this` keeps the type of the compilation in all modes, and `evaluate` rejects an object
    that does not have it.
  - A tag on `Consumer.accept(Object)` did not apply to `accept(String)` of a `Consumer<String>`.
  - The type inference took exponential time in the depth of nested generic calls: 40 nested `groupingBy` or
    `collectingAndThen` did not finish within 20 s, now they take about 0.13 s. Solutions are reused, at most 1,000 variables
    are solved per question, and the type arguments of a type with more than 500 parts are unknown.
  - Completion read static fields under mixed and dynamic typing, which ran static initializers, and the analysis called
    `toString()` of host objects.
  - The configurations were kept in a static `WeakHashMap` whose values referred to their keys, so they were never freed.
  - `Objects.isNull(null)` with four imported packages took 42 µs, now 10 µs; with a class import 9 µs before and after.
- Review of the whole implementation, step 3: mixed typing (2026-12-23). In 66 expressions, mixed typing never gave a better
  result than static typing for the evaluation, but it completes members of the runtime class. It needs two branches in
  `Policy`. Two errors were fixed: no completions after a field that is `null`, and `numbers[5]` for a shorter array
  was a `SemanticException` (`KnownValuesTest`).
- Review of the whole implementation, step 4: parselets (2026-12-23). A keyword of an extension was reserved everywhere: with
  the statement `unit meter;`, `int unit = 1;` was a syntax error. Contextual keywords keep their token type; only the search
  for a parselet treats them as keywords. A parselet declines by returning `null`. Since parselets did not return `null`
  before, a second parselet for a token could be put in front of the first one instead of replacing it
  (`DecliningParseletTest`). An operator consisting of letters at the end of a text, e.g. a postfix `percent`, was always
  reported as incomplete.
- Review of the whole implementation, step 5: API (2026-12-23). A method reference called after its run had no budget of its
  own, so each lambda it called got the full limits again. A blocked access in such a call reached the host as the internal
  `NodeException`. The settings builder accepted `java.util.*` as package, primitive types as imports, class names as
  constructs, and a negative timeout until `build()` (`ApiTest`).
- Review of the whole implementation, step 6: completion (2026-12-23). Of 54 cases in `CompletionPositionTest`, 32 failed before,
  e.g. `child(|)`, `return |;`, `{ | }` and `next.|` with another line below. The parser did not know the caret, so there was
  no node to complete, or the next line was taken as the name. `1 + (value)` at the end of a text was parsed as a cast,
  because completion after `(String) |` needs that. Now only the caret makes it a cast. In `(value)|`, completion still
  reports the unknown class `value`. At first, the Java grammar had to skip the caret at 7 places, e.g. for `next |(1)`. Now
  the parser does so after names and literals, and only primitive types need a call, because `int` is a keyword.
- Unknown values (2026-12-23): `Value.getObject()` returned the placeholder `Value.INDETERMINATE` as an ordinary object. Now it
  throws an exception. This showed that the `?.` example of the Extension Guide lacked the check. A missing handler was
  reported as an error in the text, although it is a bug of the extension. The core
  `Evaluator` did the same and now throws an `IllegalStateException`, too.
- Statements without a default parselet (2026-12-24): if a grammar had no default statement parselet, a text with an unknown
  statement led to an `IllegalStateException`. Now it is a syntax error, and the parser continues with the next statement.
- Text after an error (2026-12-28): a wrong token in brackets ended the statement, and the rest of it was parsed as new statements.
  `switch (x y) { case 1: a(); } b();` gave 6 errors and no cases. With `Parser.skipTo`, `expectOrSkipTo` and
  `continueList`, it gives one. In 29 wrong Java texts, the number of errors fell from 59 to 35; texts with a missing bracket give the same result as before.
  javac 17 always ends the arguments at the first wrong token: `f(x y, z);` gives 5 syntax errors there and one here.
  The search is limited to 1,000 tokens. The slowest text found, 2,000 times `f(a b ` without closing brackets, takes about 1.3 s
  to parse, 0.06 s without the search; 8,000 times `f(a b;` takes 0.1 s.
  Skipping up to a missing `;` was not added: in `a() b();`, it would skip `b()`, which the parser can parse.
- Review of the core (2026-12-29), before the documentation of the core. Each fix has a test that fails without it.
  - The `Evaluator` executed texts with syntax errors: `(1 + 2` gave 3.0, and `x = 2; y = ;` assigned `x`. Now it throws an
    `IllegalArgumentException`.
  - `Scope.lookup` skipped a variable with the value `null` and returned the outer one of the same name. `isDeclared` tells an unknown
    variable from one that is `null`.
  - A symbol that a parselet asks for but nobody has registered never matched, and the text got the error. Requiring that all symbols are
    registered was too strict: Java asks for words such as `record`, which are read as names. So only symbols that cannot be read
    as one token are reported, and a forgotten word is not detected.
  - At equal length, the token rule registered first won, so an extension could not replace a rule. Now the last one wins, as
    for parselets. All tests passed with both orders.
  - Smaller errors: `(x inst|)` did not suggest `instanceof`, because operators made of letters were only completed at the end of the
    text; `Grammar.getSymbols()` could be modified; a string literal with a `\` at the end of a line went on in the next line.
  - 2,000 nested parentheses threw a `StackOverflowError` in the core; only the Java layer handled it. Now the parser reports a
    syntax error.
  - Accepted limits: an extension of Java cannot remove trivia, and there is no ready-made support for indentation.
- Watchdog (2026-12-29), see Concept, [Execution limits](Concept.md#execution-limits):
  - `Thread.sleep()` with a timeout of 50 ms ended after 63 ms. Sorting a large list ignores the interrupt and ran to its end
    (638 ms). Starting and finishing a budget with a timeout costs about 0.3 µs, a separate thread for each run about 9.5 µs.
  - The first version read `timeoutExceeded` before the interrupt flag. 1 of 1,282 aborted runs reported `INTERRUPTED` instead of
    `TIMEOUT`, because the alarm came between both reads.
  - An interrupt during a read access closed a `FileChannel` that the host shared with the script.
  - In the AWT thread, an endless loop and a sleep were aborted, and the thread went on. The event processing of a modal dialog
    ended, and AWT replaced its thread. The latter also happened if the interrupt flag was not cleared after the run.
  - The runs of `ClassParser` and `PackageParser` did not finish their budget. That had no effect before, but with the watchdog it
    interrupted the host later (`ExecutionAbortTest.testNoInterruptAfterRun`). Since then, `RunGuard.run` is the only way to
    get a budget, and it finishes the budget itself. The class was called `ExecutionBudget` until 2026-12-29.
  - The first run that needs the class index scans the class path. An interrupt ended the scan with a `ClassGraphException` at the host,
    and the next run started again from the beginning, so with a timeout of 300 ms three runs in a row failed. Now the run waits
    for the index and ends at its next step (after 1.7 s in the experiment). `Parsers.preloadClasses()` avoids this.
- Lambdas after their run (2026-12-29): with the budget of the script instead of one per call, a denied access was remembered forever,
  so every later call of the lambda failed. If a host limits calls with `RunGuard.run`, the lambda reports `INTERRUPTED`, and an
  `InterruptedException` in a lambda whose method does not declare it reaches the host as `UndeclaredThrowableException`.
- `GrammarBuilder.symbol()` (2026-12-29) changed earlier registrations silently, in two cases:
  - `statement("print", …)` after `contextualKeyword("print")` reserved the word, so `print = 5;` was a syntax error. Now this is an
    `IllegalStateException`. `contextualKeyword()` for a word that is already reserved is still allowed: the word stays reserved, so no
    valid script breaks.
  - A second condition for the next character replaced the first one, so one extension could break the `?.` of another. Now the token
    does not match if one of the conditions forbids it. An exception was not possible, because conditions cannot be compared, and
    two extensions may register the same one. The disadvantage: a condition cannot be removed again.
- Review of the Java layer (2026-12-29), before its documentation. Each fix has a test that fails without it.
  - Mixed typing reported only 4 of 18 kinds of exceptions the current values cause in advance: a field of `null`, an invalid index,
    `b` in `a && b` being `null`, and a method reference to `null`. Because of that, it rejected valid texts such as
    `no() && next.value`, and `next.next.` had no completions. Reporting all of them would have rejected more valid texts, so
    none is reported now. If the handler of an extension fails for known values, then it is evaluated again for the types only.
  - `c ? list : path` had the null type, because super-interfaces of interfaces were ignored.
  - Under dynamic typing, `compileForType` rejected `n++`, `flag && true`, `for (x : list)` and `throw e` for operands declared as
    `Object`. Lambda bodies only knew declared types. The leniency is limited to lambda bodies: for all parts that are not executed, it
    broke `missing?.unknownMethod()` of the `?.` example.
  - A variable created after compiling hid a field of the same name in the compiled text, while the construct report still named the
    field.
  - The argument information counted a comma in a comment, and did not work for the call nodes of extensions.
  - Smaller errors: keywords were rated with swapped arguments (also in Zenodot 1); inherited member classes were not suggested;
    `for (…; i < 2; i + 1)` was accepted; `CodeCompletionType.register()` lost entries if several threads called it.
  - Class index: an evaluation such as `text.length()` or the completion of a member does not wait for the scan of
    the class path (1.1 to 2 s), the completion of a name, a qualified class name and an import do. A daemon thread makes no
    difference. `Parsers.preloadClasses()` stays synchronous, because a host can call it in a thread of its own, but could not
    wait for a hidden one. In Zenodot 1, every completion waits, because the scan is in a static initializer.
- Java constructs from the backlog (2026-12-31). The expected values of the tests have been checked with javac 17.
  - `-2147483648` and `-9223372036854775808L` were rejected as out of range, because the literal was converted before the minus was
    applied. Like in javac, a minus and the absolute value of the smallest number are now one literal; `-(2147483648)` stays an error.
  - Hexadecimal floating-point literals such as `0x1.8p1` only needed another alternative in the token rule, because
    `Double.parseDouble` knows them.
  - Text blocks are a token type of their own (`JavaTokens.TEXT_BLOCK`) with a hand-written token rule. The rule needs no special
    treatment of `""` at its start, because the longest match wins. Skipping unsupported declarations had to find text blocks itself
    before; this code is gone. Providers for string literals are not asked inside a text block. Known difference: a Unicode escape for
    whitespace, e.g. `\u0020` at the start of a line, is not removed as indentation, because Zenodot replaces such escapes last.
  - `synchronized` runs its body in a `synchronized` block of Java. The parselet declines if no `(` follows, so the modifier of a method is
    still reported as such. The access listeners see it with the lock as instance (see Concept). A script that
    waits for a lock cannot be stopped by the timeout, because Java ignores interrupts there; this already held for called methods that wait for a lock.
  - Annotations of local variables, parameters (of methods, lambdas and `catch`) and methods are skipped by the parser, so the syntax
    tree does not contain them, `getConstructs()` does not report them, and unknown annotations are no error, in contrast to javac.
    Annotations inside types (`List<@NonNull String>`) are not supported.
  - try-with-resources: a resource is a declaration, whose variable is final, or the name of a variable or field (Java 9). Whether such a
    variable is effectively final is not checked. `close()` is reported to the access listeners and in the construct report. After an
    abort or a denied access, resources are not closed, like `finally` blocks are not executed: nothing runs after the guard has stopped
    the run. If the run ends while completing under dynamic typing, which executes the text before the caret, they are closed.
  - Explicit type arguments of calls: a wrong number is an error. Overloads whose parameters do not fit the arguments
    because of type arguments are ignored, like in Java (`Members.getBestMatchingExecutables`).
  - `ArrayList<String>::new`: `<` after a name is first read as start of type arguments, and as comparison if no `::` follows them.
  - Constant variables and conditionals: their values are known in every analysis, so `case x:` with a constant `x` is checked for
    duplicates, too. Static fields are no constants, because reading one can initialize its class (see `Members.readField`).
  - Default methods of lambdas: Java has no direct way to call one on a proxy. `DefaultMethods` uses method handles, which need
    another way in Java 8 than later. Its code has been tried with Java 8, 11, 13, 17 and 25; the test suite runs with one version.
  - The methods found for a call are cached per call and class of the target (Java 17, two pairs of runs, minimum of about 0.8 s
    each). Static typing: `Math.abs(i)` takes 2.0 to 2.3 instead of 4.5 to 7.7 µs, `s.length()` 0.5 instead of 3.7 to 4.3 µs,
    `Arrays.asList(i)` 1.9 instead of 8 µs, the call of a method of `this` 0.95 instead of 1.8 µs. Dynamic typing gains as much.
    Fields are still searched for each access, which takes 0.7 to 0.8 µs altogether.
  - An extension that called two methods for the same node with `EvaluationContext.accessMember` got the first method twice, because
    the overloads were cached without the name (`MethodLookupTest`). An error since the cache exists, found by reviewing the cache of
    the method lookup.
  - `instanceof` patterns needed no change of the scopes: which patterns match if a condition is true or false follows from the syntax
    (`PatternVariables`). `instanceof` creates the variable, and the statement or operator with the condition declares it in the scope of
    the branch. Statements of extensions do not do this, so the variables are not visible in their bodies. In contrast to Java 17, but like
    Java 21, the type of the operand may be a subtype of that of the pattern. Loops did not become slower (measured).
  - Attempts to read type arguments can be nested (`a < b < c < d`). Without a memory of failed attempts, a chain of 800 took seconds, and
    `a<b, a<b, …` did so even before type arguments of method references existed.
  - Second security analysis (2026-12-31, for `IntroductionSecurity.md`): a script can let the stack overflow within an allowed method of the
    host, catch the error and continue with a half-changed object. Not solved: the free stack is unknown, and the first overflow would do the
    damage even if the script could not catch it. Without findings: `+=` and `++` report reading and writing, members that are not
    public, final variables.
- Tag files (2026-12-31), see Concept, [Accesses and tags](Concept.md#accesses-and-tags):
  - Before `TagInheritance`, a tag on an overriding method did not apply if the method was called through a super type. So a listener that denies
    `StringConsumer.accept(String)` allowed `consumer.accept("a")` for a variable of type `Consumer` (`ClassMembersTest.testTagOfExecutedMethod`
    fails without the change).
  - The class of the target matters in both directions: seen from an enum `State`, `Comparable.compareTo` has the parameter type `State`, but `Enum` declares
    `compareTo(Enum)`. Found by a probe that compared the tags for the declared and the runtime class: 2,402 pairs of a public method and a super type of 20
    objects from the JDK. After the fix, the runtime class has all tags of the declared class in all pairs, so the listener sees at least the tags of the
    check in advance.
  - The compiler generates additional methods, e.g. `compareTo(Object)` for `compareTo(Channel)`, and versions of the methods that `StringBuilder` inherits from a class
    that is not public. Entries never refer to generated methods, but to the ones they stand for.
  - Cost of the lookup: 63 instead of 41 µs for a script with two reported calls and two tags. Without tags, 33 to 35 µs before and after (Java 17,
    two runs, minimum of 12 rounds each). The result is only cached per run; a longer cache would be premature.
  - `TagBypassTest` tries to call a tagged method without a question to the user: with lambdas, method references, reflection, `java.beans`, method handles and a second parser.
    All 16 scripts are noticed by the report and by the listener, most of the indirect ones only because the files for the JDK and Zenodot contain the methods they use.
  - What tags cannot protect against (same test): a method without a tag that calls others, e.g. `Runnable.run()` of the application or a library that calls methods by their names.
    An entry such as `@membersOf com.example.Channel` includes inherited members, a tag on a field applies to reading and writing, and the elements of a returned array can be changed unnoticed. Neither do tags limit time, memory or stack.
- Security tags (2027-01-01), `jdk-tags.txt` and `zenodot-tags.txt`:
  - The members were selected by hand. To find forgotten ones, two lists of Java 17 were compared with the file: members with a parameter such as `File`, `Path`, `URL` or
    `InputSource`, and members that reach a check of the `SecurityManager` within three calls. The rest was reviewed and is untagged on purpose, e.g.
    `new InputStreamReader(…)`, which reads a property. For Java 18 to 25, only the list of new members was reviewed. The file is not complete.
  - Each entry exists in at least one of the versions 8, 11, 17 and 25, so there are no typing errors. Ignored entries: 92 in Java 8, 50 in Java 11, 40 in Java 17 and 35 in
    Java 25.
  - With default settings, XML from a script loads an external entity in Java 8 and 17 (tested with a local server): `DocumentBuilder`, `SAXParser`, `XMLReader`,
    `XMLInputFactory`, `Transformer`, `TransformerFactory`, `SchemaFactory`, `Validator`, `XPath` and `LSParser`. `Properties.loadFromXML`, `Preferences.importPreferences`,
    `XMLDecoder` and (Java 8) `JAXB.unmarshal` did not request it.
  - An XSLT stylesheet can call Java methods with default settings (tested with `System.getProperty` in Java 8 and 17), so it has the tag "code injection".
  - `java.util.spi.ToolProvider` runs `javac` and `jar` within the process. No list contained it; it was found by chance.
  - Loading the JDK file takes about 130 ms the first time and 25 ms afterwards. A script with three calls and a listener takes 132 instead of 66 µs with it (Java 17,
    minimum of 12 rounds).
- Unknown packages (2027-01-01):
  - For a `List` that is an object of an unknown class, static typing reports `List.size()`, dynamic typing the method of the class. A `Path` is an object of `sun.nio.fs.WindowsPath`. So neither the reported nor the executed method alone
    decides whether a package is known (`UnknownPackageTest`).
  - The JDK file declares 187 packages: the 183 that the `java.*` modules export in Java 17 or 25, and 4 that have been removed, but have entries. 56 packages of Java 8 and 11 have been removed without an entry, e.g.
    `org.omg.PortableServer` and `javax.activation`. They are unknown, because there is no record that somebody has looked at them.
  - Cost with a listener (Java 17, one run, minimum of 12 rounds): with the JDK tag file, a script with four calls takes 146 µs without and 148 µs with the tag. Without any tag, it takes 158 instead of 95 µs, because otherwise
    no tags have to be looked up. 1,000 calls of the same method in a loop take 1.3 ms in all cases, because the result is cached per run.
  - A script that creates the node of an extension as an object does not get the tag, because the class of the node stands for the syntax.
- Accesses that depend on the arguments (2027-01-01):
  - In code, an analysis knows only class literals and other literals that are written in the call. Variables, `"a" + "b"` and `true ? A.class : B.class` were unknown, also in loops and lambdas. With `Constants`, constant
    expressions are known, too. Under mixed and dynamic typing, an expression also knew variables of the host, with their value at the time of the check. This value is not used.
  - A listener that waited for 1.5 s with a timeout of 1 s was interrupted, and the access was denied with "sleep interrupted". Now, the timeout stands still.
  - A provider that passes the object of the call on to its target ended for every variable, although the target was known. So `AccessCall` has `getInstanceOrUnknown()`.
  - 23 of the 24 cases of `ReflectionTargetsTest` fail without the providers for reflection; the other one checks that errors stay the same.
  - Cost with a listener and the JDK tag file (Java 25, one run each, minimum of 12 rounds): 1.8 instead of 1.6 µs for `new StringBuilder()`, 2.4 instead of 2.0 µs for `new ArrayList<String>()`, because the class is a second access. The
    call of a method takes 1.1 µs before and after. The reports do not take longer.
- Scripts with random changes (2027-01-02), `RobustnessTest`. Eight bugs were found and fixed:
  - Java ignores invisible characters in names (`Character.isIdentifierIgnorable`, verified with javac 8 and 17, also in keywords). Zenodot treated them as part of the name, so two names that look the same were different.
  - `List<>` was accepted as the type of a variable. The diamond operator is only allowed when an object is created.
  - If a lambda returned a value that does not fit the type inferred from the target, the execution threw a `SemanticException` instead of a `ClassCastException` that the script can catch. The analysis does not notice this error, in contrast to javac.
  - If `this` is `null`, `toString()` passed the check and was then an unknown method. Now it fails with a `NullPointerException`, like `this.toString()`.
  - **Tags of bridge methods**: `class FileSink implements Sink<String>` also contains `put(Object)`, which the compiler generates and which calls `put(String)`. For an argument of type `Object` and with reflection, a script called `put(Object)`. It had no tag, so neither the report nor the listener
    noticed the call of a tagged method. Now `TagInheritance` adds the tags of the methods a bridge method may forward to (`ClassMembersTest`). Found because `"a".compareTo(set)` passed the check. In Java, this is an error, because source code cannot see bridge methods.
    Since then, Zenodot hides them as well, except for those with the same parameters as the method they call: `StringBuilder.length()` makes a method of a class accessible that is not public.
  - `HashMap.Entry` was an unknown class, because `Class.getClasses()` does not contain the member classes of interfaces. Now it is found, also by the code completion (`ImportTest`).
  - An underscore in a number is only accepted between digits, as in Java. `1_` was accepted before.
  - Still different from Java: names with characters that need two `char` values, e.g. 𝒳, are rejected, because the token rules look at single `char` values. U+2028 is accepted as a blank, although Java rejects it.
- Test counts of the last full run: `zenodot-core` 153, `zenodot-java-types` 26, `zenodot-java` 4, `zenodot-java-tests`
  23,386 (4 skipped as in the old suite), `zenodot-documentation` 67, `custom-hierarchy-v2-tests` 68, `directory-completions-v2-tests` 196,
  `tag-files-v2-tests` 146, `zenodot-script-tests` 73.
