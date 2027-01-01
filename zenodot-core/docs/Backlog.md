# Zenodot v2: Backlog

Items postponed on purpose and points not decided yet. See [Concept](Concept.md).

Prioritized on 2026-12-22 for the goal "script execution by AI agents, flexible and secure". Themes: Security,
Script, Java 8, Java > 8, Extras, Tags, Agents, Docs.

## P1: run typical agent scripts safely

Two items are open. The first one comes first, because its results show which of the other items matter.

### Evidence of maturity

Theme: Security, Script, Agents.

**Goal:** Zenodot shall be an alternative (not a replacement) to Groovy where security matters, above all when an AI agent executes scripts. A team that decides about this, and that delivers it with its product, needs evidence that Zenodot is mature.

**Problem:** the existing tests check single constructs. Their number says little: 20,088 of the 23,376 tests in `zenodot-java-tests` are permutations of binary operators. Hardly any test shows that the constructs work together in a longer script, and most expected values
were written by the same people as the code.

**Idea:** integration tests with larger scripts for common tasks are the right start, but not enough on their own. Each question of a sceptical reader needs its own evidence:

| Question | Evidence |
|---|---|
| Does it compute the right results? | **Script collection**: scripts of 20 to 100 lines for common tasks without security-critical calls, e.g. filtering and grouping, statistics, text processing, date calculations, simulations. Each one is also compiled with `javac` and executed, and both results must be equal. So Java decides what is right, not the author of the test. |
| Does it understand what an agent writes? | **Success rate**: an agent gets tasks and an API and writes the scripts. Count how many run at the first attempt, and how many after the agent has read the error message. The same tasks with Groovy serve as comparison. Each failure is a bug, a missing feature or an unclear message. |
| Does it stop what it should, and only that? | **Security**: the attacks of `TagBypassTest`, extended by people or agents who did not develop Zenodot. In the other direction, the script collection must not cause a single question to the user. |
| Does it survive nonsense? | **Robustness**: scripts of the collection with deleted, swapped and inserted tokens. The result is an error with a position, but never an internal exception or an endless loop. |
| Does it work in a real application? | **Operation**: the collection in several threads and for hours without growing memory, run times compared with Groovy, and the test suite with Java 8, 11, 17 and the latest version. So far, it only runs with one version. |
| What can it not do? | **List of limits**, honest and complete, with what to do instead. It creates more trust than a claim of completeness. |

**Order:**
1. The script collection with the comparison with Java, and the check that it causes no questions. It is the basis of most other points.
2. The success rate of an agent. This is the most convincing number for this purpose.
3. Robustness, operation and the list of limits. Then, run the tests automatically for each commit.
4. A pilot within one application, with harmless tasks and a log of all errors and questions, before it is delivered.

**Rules for credible results:**
- The scripts must not be written with the features of Zenodot in mind. Take them from existing scripts, tutorials or an agent that only knows "Java 8 with top-level statements".
- Scripts that fail stay in the collection and are counted. Failures are published together with the successes.
- Fix the tasks and the criteria before measuring, e.g. which success rate is good enough.

**To decide:** which tasks and how many, the criteria, and whether the comparison with Groovy is part of the repository or a separate report.

**What exists:** the expected values of many tests have been checked with `javac` by hand, and there is a script outside of the repository that compares short scripts with Java 17. When the evidence exists, the comparison with Groovy in the `README.md` has to be
revised: it calls Groovy "probably also much more reliable".

### Remembered decisions

Theme: Security, Agents.

**Problem:** a listener is called before every access. If the application asks the user each time, a script with a loop asks the same question again and again, and users start to confirm without reading.

**Idea:** Zenodot provides a store for decisions (allow or deny) and finds the decision that fits an access. The application shows the dialog and manages the lifetime of the store, like that of `Variables`.

**Features:**
- **Scope:** once, this script, this session; in a later stage always, also after a restart.
- **Breadth:** this call, this method with any arguments, or everything with this tag. In a loop over 1,000 files, a decision for "this call" never fits again.
- **One question per expression:** `new X()` must not ask for the constructor and then for the class.
- **Questions before the start:** one list for the whole script from the `ConstructReport`. At runtime, only what was unknown needs a question.
- **Denials** are remembered as well. The message tells an agent that the user has refused, so that it does not try again.
- **Control:** show and revoke decisions, and log what was allowed and why.
- **Nobody there to ask:** a default, e.g. for a script that runs at night.
- **Several threads:** the same question must not be open twice.

**What exists:** an access contains the construct, its tags, the object, the arguments and the source text. A listener can already keep decisions for a session itself.

**What is missing:**
- An access does not tell which script it belongs to. The application could pass the store when it creates the parser.
- `AccessTargets.visit` informs the listener about an access before it determines the targets. One question for both needs all of them first. This is possible, because providers have no side effects.
- Constructs can be read from a text (`ConstructParser`), but not written. Decisions that outlive the application need this. The syntax of tag files would fit.

**To decide:** when are two calls the same? After `runner.setScript(…)`, `runner.run()` has the same object and arguments, but does something else. Comparing the values is only reliable for strings, numbers, classes, files and the like.

## Next: documentation of the architecture

The [Introduction](../../zenodot-documentation/docs/Introduction.md) is written. It explains the main classes of
both layers. The [Introduction to the Core](../../zenodot-documentation/docs/IntroductionCore.md) shows how to build a language with
the core, the [Introduction to the Java Layer](../../zenodot-documentation/docs/IntroductionJava.md) how Java code is checked,
executed and completed, the [Introduction to Security](../../zenodot-documentation/docs/IntroductionSecurity.md) how to protect an
application against scripts.

## P2: documentation and samples

| Item | Theme | Note |
|---|---|---|
| Architecture documentation | Docs | The first part, the [Introduction](../../zenodot-documentation/docs/Introduction.md), is done. Detailed document about the architecture, core ideas and concepts. Starts with the split between the core and the Java layer and the core helpers for writing new helpers, the extension mechanism of both layers, and a simplified view of the core and of the Java framework. Then introduces further concepts, with the reasons why the architecture looks as it does. Visualizations wherever they help. Builds on [Architecture](../../zenodot-documentation/docs/Architecture.md). |
| User documentation | Docs | One detailed document on how to build upon the core, one on how to use the Java layer. Builds on the [Extension Guide](../../zenodot-documentation/docs/ExtensionGuide.md). |
| Samples | Docs | In the module `zenodot-documentation`. Cover all parts of the concept and show every aspect of the user documentation. Ideally each sample is an executable unit test. Samples that would become too large on their own build upon other samples. |

## P3: fuller scripts and tag management

| Item | Theme | Note |
|---|---|---|
| Packages in tag files | Tags | Tags cannot be assigned to all classes of a package (`@knownPackage` only says that somebody has looked at it). A placeholder like `ClassMembers` would be easy to add, but it allows too much: `java.lang` contains `Runtime` and `ProcessBuilder`. |
| Arguments in tag files | Security, Tags | A tag file could name the argument that matters for a call, e.g. the file for `@constructor java.io.FileOutputStream(*)`. Then messages and rules know what is critical, and this knowledge is in one place. The same syntax could declare simple targets such as "argument 0 is the class that is created", for which a host needs an `AccessTargetProvider` today. |
| Rules with a function | Security, Tags | `TagRules` only looks at tags. A rule such as `access -> isInDirectory(access, directory) ? ALLOW : ASK` could look at the values, too. It can only decide at runtime, because most values are not known in a check. Fits well to the arguments in tag files. |
| Fields that can only be read | Tags | A tag on a field applies to reading and writing. An entry form such as `Channel#unit (read)` would need tags that depend on the `AccessKind`. For now, a host needs its own listener for this. |
| Patterns in `switch` | Java > 8 | Java 21: type patterns (`case String s ->`), `case null`, guards (`when`) and record patterns. Needs exhaustiveness over types. The variables of `instanceof` patterns (`PatternVariables`) can be reused. |
| `?.` module | Extras | An example exists in `SafeNavigationExtensionTest`. Ranked above the other extras because it is often useful. |
| Configurable class loader | Security | Class lookups use the class loader of Zenodot (`ClassUtils.loadClass`). A host could restrict which classes a script can name. Static initialization on lookup is solved. |

## P4: later

| Item | Theme | Note |
|---|---|---|
| API description for agents | Agents | An agent writes better scripts if it knows the API. A generator could list the public members of selected classes as Java signatures, with their tags as comments. A first version that listed the members on an allow list was removed on 2027-01-01. To clarify first: what does an agent need, apart from what documentation or tools already offer? |
| Memory limit | Security | Nothing limits the memory a script allocates, e.g. by a growing list. An `OutOfMemoryError` of an array creation is an exception of the script, but other threads of the host may run out of memory at the same time. |
| Typed results | Extras | `evaluate` returns `Object`. A variant with an expected type, e.g. `evaluate(text, thisValue, Double.class)`, could convert the result and report a wrong type as error. |
| Lambda parser with type arguments | Extras | `createLambdaParser` takes the parameter types as classes. With a `JavaType` such as `Function<Channel, Double>`, the parameters and the result would have type arguments. |
| Statement keywords in completions | Extras | In code, `retu` does not suggest `return`; the same holds for `for`, `while` etc. Only the keywords of expressions, e.g. `true` and `this`, are suggested. |
| Sorted completions | Extras | `getCompletions` returns the completions unsorted; the host sorts them with `Parsers.COMPLETION_COMPARATOR`. |
| Loops in extension statements | Extras | `EvaluationContext` offers no targets for `break` and `continue`, no resolution of type nodes and no conversion for assignments, so an extension cannot add a statement like `repeat (3) { … }` with the behaviour of Java's loops. |
| Helper classes in public packages | Docs | Some public packages contain classes that only the implementation uses. Move them. |
| `assert` | Java 8 | Small, plus a setting (Java's default is off). |
| Several bounds | Java 8 | For `T extends Number & Comparable<T>` only the first bound is considered, so an unknown `T` has no `compareTo`. Rare: in the public classes of the `java.*` packages of `java.base`, only 2 of 10,803 public methods (`Collections.min`, `Collections.max`) and no class have several bounds. Inferred types are not affected. |
| Lambda changes a captured local | Java 8 | Lambdas capture the live scope, so a lambda can change an outer local, which Java rejects. Reject assignments to outer locals inside a lambda body. |
| Labels for `break`/`continue` | Script | Additional statement parselet. |
| Local and anonymous classes | Script | Needs types declared in the script (type model) and, for classes that are not interfaces, bytecode generation. |
| Full compilation units (class declarations) | Script | Same as above. |
| Generic methods in scripts | Java 8 | `<T> T first(List<T> list)` is an error that says to use concrete types or `Object`. Type parameters could be erased to their bounds, but `TypeInference` needs a `java.lang.reflect.Executable`, so the result would be an `Object`. |
| Overload resolution with type arguments | Java 8 | Overloads are selected by classes (`OverloadResolver`, `MatchRatings`), while type arguments are inferred with `JavaType`. Cases such as `submit(() -> 5)` need additional rules (`Members.preferBy…`). One resolution based on `JavaType` would replace them. |
| Extension methods | Extras | The host registers static methods, e.g. `ChannelUtils.mean(Channel)`, so that `channel.mean()` works. Lets a host offer a small, curated API. Fits `GeneralizedExecutable`; what is left to do is in Findings, [Implementation](Findings.md#implementation-2026-12), "Generalized executables". To decide: lookup rules (does a method of the class hide it?) and which parameter index string literal completions use. |
| `??`, string interpolation, named arguments | Extras | Optional modules. |
| Variables of an unknown type | Agents | `Foo s = …;` with an unknown `Foo` declares no variable, so every later use of `s` adds a follow-up error to `ParseException.getErrors()`. Avoiding them needs an "unknown" type that suppresses errors in all expressions using it. A failed initializer of a known type is already handled; one of a `var` declaration declares no variable. |
| `var` in compiled expressions under dynamic typing | Java > 8 | Only for statements inside an expression: `ExpressionParser.compile("switch (1) { default -> { var x = source.m(); yield x; } }", …)` fails if `m` exists only in the runtime class of `source`; `Object x = source.m();` works, and so does `evaluate`, which skips the analysis (verified on 2026-12-23). The lenient analysis of `compile` cannot type the initializer and declares no variable. It could declare `x` with a type that is resolved at runtime. |
| Suggestions in errors | Agents | Expected tokens and "did you mean …"; could reuse the completion providers. Also the declared type and a missing cast: `o.length()` for an `Object o` only gives "Unknown method 'length'". |
| `instanceof` completion after a name in code | Java 8 | In code, `names inst` is parsed as the declaration `names inst;`, so `instanceof` is not suggested. In expressions it is. |

## Skipped

Not planned for now; listed so that the reason is not rediscovered.

| Item | Reason |
|---|---|
| `super.m()`, `super::m`, `Type.super::m` | Reflection always dispatches virtually. A non-virtual call needs `MethodHandles.Lookup.findSpecial` with private access to the class of `this` (from memory, not verified). |
| `Outer.this`, `outer.new Inner()` | Only useful when `this` is an inner class; rare in scripts. |
| Intersection casts `(A & B) x` | Rare in scripts. |
| Unicode escapes outside literals | Translating them shifts the positions used by completion and errors. Inside literals they are supported. |
| Definite assignment and checked exceptions | Compile-time checks that only reject invalid scripts (see Concept, compliance goal). |
| Records and sealed types | Need class declarations and runtime classes of Java 16 or later. |
| Completion without side effects under dynamic typing | Dynamic typing executes the text up to the caret by definition. Mixed typing, the default, completes with the runtime types of fields and executes no calls. |
| Language level setting | Features of newer Java versions are always on (see Concept). |

## Not decided yet

| Point | Note |
|---|---|
| None at the moment | Decided on 2026-12-21: postfix `++`/`--` and `? :` are included; the tokenizer skips trivia; the API names of the concept are used. |
