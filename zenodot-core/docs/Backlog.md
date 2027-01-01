# Zenodot v2: Backlog

Items postponed on purpose and points not decided yet. See [Concept](Concept.md).

Prioritized on 2026-12-22 for the goal "script execution by AI agents, flexible and secure". Themes: Security,
Script, Java 8, Java > 8, Extras, Tags, Agents, Docs.

## P1: run typical agent scripts safely

One item is open, the most important one of the backlog. It needs a design first.

### Tags that depend on the arguments

Theme: Security, Tags. Contains the former item "Reflection providers" (see Concept, [Reflection](Concept.md#reflection)).

**Problem:** tags are assigned to a method, but how dangerous a call is can depend on its arguments. Example: an application creates all its
components with one method. `app.create(Label.class)` is normal. `app.create(FileImporter.class)` needs attention. `app.create(ScriptRunner.class)` is
critical: a component that executes scripts of another language gets around all checks of Zenodot. One tag for `create` is either too
strict or misses the critical calls. `Method.invoke` has the same problem.

**Today:** a listener can check `Access.getArguments()`, but each listener has to do this itself.

**Idea:** a provider is registered for a method. Before the call, it gets the object and the arguments and returns what is really accessed, e.g. the class
`ScriptRunner` for `app.create(ScriptRunner.class)`. The tags of this class can be in the tag file, so the file still shows all rules.

**To decide:**
- **Result of a provider:** constructs, tags or both? For `URL.openStream()`, which reads a file or uses the network, there is no construct to return.
- **Effect on an allow list:** adding the tags of the target to those of the method is not enough. If `create` is allowed, it would stay allowed for a class without a
  tag. Proposal: the target is a second access, and both must be allowed.
- **Check before the execution:** `getConstructs()` does not know all arguments. Can they use those that are fixed in the text, e.g. `ScriptRunner.class`? For the
  others, the report should say that the target is unknown, and an allow list should reject the text or leave the decision to the host.
- **Errors:** if a provider fails or cannot determine the target, the access should be denied.
- **Arguments in several forms:** a method can also accept a name or an id instead of the class. The provider has to translate them like the application does.
- **Arguments that change:** e.g. a list can be changed by another thread between the check and the call.

**Limit:** the provider only sees the creation. An object that already exists can be dangerous, too, so methods such as `ScriptRunner.setScript` need their own tags.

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
| Packages in tag files | Tags | There is no entry for all classes of a package. A placeholder like `ClassMembers` would be easy to add, but it allows too much: `java.lang` contains `Runtime` and `ProcessBuilder`. |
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
