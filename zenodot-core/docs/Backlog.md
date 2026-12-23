# Zenodot v2: Backlog

Items postponed on purpose and points not decided yet. See [Concept](Concept.md).

Prioritized on 2026-12-22 for the goal "script execution by AI agents, flexible and secure". Themes: Security,
Script, Java 8, Java > 8, Extras, Tags, Agents, Docs.

## P1: run typical agent scripts safely

All items are implemented.

## Next: documentation of the core

The [Introduction](../../zenodot-documentation/docs/Introduction.md) is written. It explains the main classes of
both layers. The next parts are `IntroductionCore.md`, `IntroductionJava.md` and `IntroductionSecurity.md`, each after a review of
its area. They only cover what needs more depth than the introduction. The review for the core includes the error handling of the
minimal `Evaluator`, which also executes texts with syntax errors.

## P2: documentation and samples

| Item | Theme | Note |
|---|---|---|
| Architecture documentation | Docs | The first part, the [Introduction](../../zenodot-documentation/docs/Introduction.md), is done. Detailed document about the architecture, core ideas and concepts. Starts with the split between the core and the Java layer and the core helpers for writing new helpers, the extension mechanism of both layers, and a simplified view of the core and of the Java framework. Then introduces further concepts, with the reasons why the architecture looks as it does. Visualizations wherever they help. Builds on [Architecture](../../zenodot-documentation/docs/Architecture.md). |
| User documentation | Docs | One detailed document on how to build upon the core, one on how to use the Java layer. Builds on the [Extension Guide](../../zenodot-documentation/docs/ExtensionGuide.md). |
| Samples | Docs | In the module `zenodot-documentation`. Cover all parts of the concept and show every aspect of the user documentation. Ideally each sample is an executable unit test. Samples that would become too large on their own build upon other samples. |

## P3: fuller scripts and tag management

| Item | Theme | Note |
|---|---|---|
| Tag file module | Tags | Separate module that loads tag files and registers their tags. Line format with tag descriptions, relations and wildcards (e.g. `java.nio.file.Files#write(*)  file.write`). Reports entries that match nothing; whether this is an error or a warning is a setting. Can also hold an allow list (tag `allowed`); the module then offers an access listener for it and a check of a `getConstructs()` list, so that a host rejects a script before it runs without writing the rule twice. Tags do not spread from packages to classes or from classes to members; the allow list needs a way to allow a whole class or package. |
| Reflection providers | Tags | See Concept, [Reflection](Concept.md#reflection). Zenodot ships a provider for `java.lang.reflect`; external modules register providers for their own reflective APIs. Replaces the former item "Tags for reflective calls". |
| API description for agents | Agents | A compact list of the allowed classes and methods with their tags, generated from the allow list and tag files, for the prompt of an agent. |
| try-with-resources | Script | Extension of the `try` parselet. |
| Text blocks | Java > 8 | Java 15 syntax. |
| `instanceof` patterns | Java > 8 | `x instanceof Foo f`, Java 16 syntax. |
| Patterns in `switch` | Java > 8 | Java 21: type patterns (`case String s ->`), `case null`, guards (`when`) and record patterns. Needs `instanceof` patterns and exhaustiveness over types. |
| `?.` module | Extras | An example exists in `SafeNavigationExtensionTest`. Ranked above the other extras because it is often useful. |
| Configurable class loader | Security | Class lookups use the class loader of Zenodot (`ClassUtils.loadClass`). A host could restrict which classes a script can name. Static initialization on lookup is solved. |

## P4: later

| Item | Theme | Note |
|---|---|---|
| Memory limit | Security | Nothing limits the memory a script allocates, e.g. by a growing list. An `OutOfMemoryError` of an array creation is an exception of the script, but other threads of the host may run out of memory at the same time. |
| Cache the method lookup | Extras | About half of the time of a method call is spent in `Members.getMethods` (sampled on 2026-12-23, see Findings). |
| Typed results | Extras | `evaluate` returns `Object`. A variant with an expected type, e.g. `evaluate(text, thisValue, Double.class)`, could convert the result and report a wrong type as error. |
| Lambda parser with type arguments | Extras | `createLambdaParser` takes the parameter types as classes. With a `JavaType` such as `Function<Channel, Double>`, the parameters and the result would have type arguments. |
| Sorted completions | Extras | `getCompletions` returns the completions unsorted; the host sorts them with `Parsers.COMPLETION_COMPARATOR`. |
| Loops in extension statements | Extras | `EvaluationContext` offers no targets for `break` and `continue`, no resolution of type nodes and no conversion for assignments, so an extension cannot add a statement like `repeat (3) { … }` with the behaviour of Java's loops. |
| Helper classes in public packages | Docs | Some public packages contain classes that only the implementation uses. Move them. |
| Two classes `EvaluationException` | Docs | `zenodot-core` has an unchecked one for DSLs, `zenodot-java` a checked one. Both layers also have their own code for calling the access listeners. Decide with the introduction to the core. |
| Watchdog for blocking calls | Security | The execution limits are only checked between steps, so the timeout does not stop a Java method that blocks or runs long. A watchdog thread could interrupt the thread at the deadline. Only if a host needs it; until then the host interrupts the thread itself. |
| `synchronized` | Java 8 | Small: run the body in a Java `synchronized` block. |
| `assert` | Java 8 | Small, plus a setting (Java's default is off). |
| Explicit type arguments of calls | Java 8 | `Collections.<String>emptyList()`; parse them and add them as conditions ("exactly") to the type variables. |
| `-2147483648` and `-9223372036854775808L` | Java 8 | Probably rejected as out of range because the literal is parsed before the minus is applied (inferred from code; write a test first). |
| Hex floating-point literals | Java 8 | `0x1.8p1`; the token rule has no `p` exponent. |
| Several bounds | Java 8 | For `T extends Number & Comparable<T>` only the first bound is considered, so an unknown `T` has no `compareTo`. |
| Annotations | Java 8 | Parse and ignore (locals, parameters). |
| Lambda changes a captured local | Java 8 | Lambdas capture the live scope, so a lambda can change an outer local, which Java rejects. Reject assignments to outer locals inside a lambda body. |
| Method references with type arguments | Java 8 | `ArrayList<String>::new` and `List::<String>of` need lookahead to tell `<` apart from the comparison. |
| Labels for `break`/`continue` | Script | Additional statement parselet. |
| Local and anonymous classes | Script | Needs types declared in the script (type model) and, for classes that are not interfaces, bytecode generation. |
| Full compilation units (class declarations) | Script | Same as above. |
| Generic methods in scripts | Java 8 | `<T> T first(List<T> list)` is an error that says to use concrete types or `Object`. Type parameters could be erased to their bounds, but `TypeInference` needs a `java.lang.reflect.Executable`, so the result would be an `Object`. |
| Constant variables and conditionals | Java 8 | `final int x = 5; byte b = x;` and `byte b = true ? 1 : 2;` are rejected; Java accepts it because `x` is a constant variable (JLS 4.12.4). Narrowing currently considers only literals and operators on them. |
| Overload resolution with type arguments | Java 8 | Overloads are selected by classes (`OverloadResolver`, `MatchRatings`), while type arguments are inferred with `JavaType`. Cases such as `submit(() -> 5)` need additional rules (`Members.preferBy…`). One resolution based on `JavaType` would replace them. |
| Default methods of lambdas | Java 8 | A lambda implements only the functional method (plus `toString`, `hashCode`, `equals`). |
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
