# Zenodot v2: Findings

Facts collected while designing Zenodot v2, so they need not be rediscovered. Each finding says how it was checked:

- **verified**: checked in code, by a compiler run, or in the cited source.
- **from memory**: not checked; check before relying on it.

See [Concept](Concept.md), [Backlog](Backlog.md), [Architecture](Architecture.md) and [Extension Guide](ExtensionGuide.md).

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
- Narrowing of an `int` constant to `byte`, `short` or `char` is applied only to constant expressions made of literals
  and operators. Constant variables are not considered (verified: `final int x = 5; byte b = x;` is rejected; see
  Backlog).
- Kept from Zenodot 1 although Java rejects it: `(int) doubleObject`, `instanceof` with inconvertible reference
  types, `IllegalStateException` for a caret outside the text.
- Number literals follow Java. Verified with Zenodot 1 (`zenodot/target/classes`): `010`, `0x1F` and `1_000` are
  parse errors there; in v2 they are 8, 31 and 1000.
- Under dynamic typing, `compile` runs an analysis without side effects; `evaluate` and `execute` without syntax
  errors execute directly, as in Zenodot 1.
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
  static and dynamic typing report it only at execution (NPE), like method calls.
- Exceptions (2026-12-22): a `NodeException` raised in a lambda or method reference called by Java code was wrapped
  as an exception of the script, so a script could catch an access blocked by an access listener with
  `try { names.forEach(this::delete); } catch (Exception e) {}`. `Members.invoke` now passes it through.
- The 49 error expectations of the tests were narrowed to `SyntaxException`, `SemanticException` or
  `EvaluationException`; all of them already matched. Judgement calls: an index out of bounds or a `null` receiver
  that mixed typing detects during the analysis is a `SemanticException` (nothing has been executed).
- Execution limits (2026-12-22), see Concept, [Execution limits](Concept.md#execution-limits):
  - The interrupt flag is checked at every step, independent of the settings: an interrupted thread is always a
    request to stop. Only timeout and step limit are off by default.
  - The clock is read every 1,024 steps, the interrupt flag and the step counter at every step.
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
  - `ExpressionParser.getConstructs` cannot throw a checked exception, so it throws `ExecutionAbortedError`.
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
  - Exceptions created with the four-argument constructors (`break` outside of a loop, a name that is no class name,
    `LambdaExpressionParser`, `ExecutionAbortedException`) list one error with an empty range at the position.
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
- Test counts of the last full run: `zenodot-core` 20, `zenodot-java` 4, `zenodot-java-tests` 22,881 (4 skipped as in
  the old suite), `custom-hierarchy-v2-tests` 67, `directory-completions-v2-tests` 196.
