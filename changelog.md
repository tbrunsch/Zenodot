# Changelog

## v1.0.0

Zenodot 1.0 is a rework of the parser. It consists of new modules with the root package `dd.kms.zenodot.v2`. The modules of version 0.5 are still part of the project and unchanged.

  - New module `zenodot-core`: a parsing core (tokenizer, Pratt parser for expressions, statements, error reporting) without Java-specific parts. It can also be used for simple DSLs.
  - New module `zenodot-java-types`: Java types with type arguments, used by `zenodot-java`.
  - New module `zenodot-java`: Java expressions and code on top of `zenodot-core`. It replaces the module `zenodot`.
  - New modules `custom-hierarchy-v2` and `directory-completions-v2`: the extensions of version 0.5 for `zenodot-java`.
  - New module `tag-files-v2`: `JavaTagFile` assigns tags to classes, fields, methods and constructors with a text file. Entries that do not match anything are reported as warnings. With the tags, an application can e.g. ask the user before a script does something critical. `JavaTagFile.jdk()` and `JavaTagFile.zenodot()` contain security tags such as "file modification", "network access" and "code injection" for Java 8 to 25 and for Zenodot. Their common parent is "security".
  - Code blocks: the new `CodeParser` evaluates, compiles and completes code with local variables, `if`, `while`, `do`, `for` (including enhanced `for`), `break`, `continue`, `return`, `throw` and `try`/`catch`/`finally`.
  - Code can start with `import` and `import static` declarations. Java's rules for conflicting and ambiguous imports apply to them together with the imports of the settings, which count as if they were written at the start of the code.
  - Code can declare methods at the top level. They can be called before their declaration, be overloaded and use the variables declared before them. As in JShell, access modifiers and `static` have no effect. Generic methods are not supported.
  - Class, interface, enum, record and package declarations and anonymous classes are not supported. Each of them is reported as a single error that says what to do instead, where possible.
  - Local variables, `for` variables and lambda parameters can be declared with `var`. The variable gets the declared type of the initializer.
  - Generics: types that follow from the receiver are known, e.g. `channels.get(0).getMean()` and `channels.sort((a, b) -> …)` for a `List<Channel>`. Type variables of methods and of the diamond operator are inferred, e.g. for `map(c -> c.getName())`, `Arrays.asList(1, 2)` and `new ArrayList<>(channels)`. If a type is not clear, the value is treated as `Object`.
  - `switch` statements in the classic and the arrow form, and switch expressions with `yield`. Labels can be numbers, characters, strings and enum constants (unqualified or qualified); patterns are not supported. Jump statements without a target (`break` outside of a loop or switch, `yield` outside of a switch expression, `return` inside a switch expression) are reported at the statement.
  - Added support for method references (`::`), the postfix operators `++` and `--`, the conditional operator `? :`, lambdas with code blocks, comments, and hexadecimal, octal and binary number literals with underscores.
  - Added support for text blocks, hexadecimal floating-point literals, `synchronized` statements, `try` statements with resources, patterns of `instanceof` (`x instanceof String s`, but no record patterns), and explicit type arguments of method calls and method references, e.g. `Collections.<String>emptyList()`.
  - Annotations of local variables, parameters and methods are ignored.
  - Invisible characters in names and keywords, e.g. a zero-width blank from copied text, are ignored as in Java.
  - Access listeners are called before every access of a script and can deny it, e.g. after asking the user. Classes, fields, methods and constructors can be tagged, and Zenodot reports every construct a text uses with its tags (`getConstructs`). `ConstructReport.getTags()` returns all tags a text touches, without executing it. An access contains the source text of the whole call and, for developers, the reasons for its tags (`getTagAssignments()`). Providers (`accessTargets`) tell what a call accesses depending on its arguments, e.g. the class `Label` for `app.create(Label.class)`; such a target has its own tags. Zenodot contains providers for reflection, so `method.invoke(channel)` is also an access to the method that is called. Creating an object is also an access to its class. `TagRules` evaluates general rules such as "ask for everything in 'security', but allow reading files". A denied access ends the run; scripts cannot catch it.
  - `ClassMembers` tags all members of a class, all methods with a certain name, or a single inherited member, e.g. `toString()` of a certain class only. A call through a super type also has the tags of the method that is executed.
  - Accesses to packages that nobody has declared as known have the tag "unknown package". Packages are declared with `ParserSettingsBuilder.knownPackage()` or with `@knownPackage` in a tag file. The files for Java and Zenodot declare the packages they cover. The tag does not belong to "security". `reportUnknownPackages(false)` switches it off.
  - Tags can belong to other tags. `TagFile` (module `zenodot-core`) reads tags, their relations and descriptions from a text file, also for languages without Java. All entries have the same form, and each language defines its own keywords. The first line contains the version of the format.
  - Calls that Java makes for a script are reported to access listeners as well: `iterator()` in an enhanced `for`, `toString()` in a string concatenation and `close()` in a `try` statement with resources. `synchronized` is reported, too, and can be tagged with the entry `@synchronized` in a tag file.
  - Extensions can add syntax, node handlers, code completions and tags via `ZenodotExtension`. See `zenodot-documentation/docs/ExtensionGuide.md`.
  - `zenodot-documentation/docs/AgentInstructions.md` contains a text that tells AI agents how to write scripts for Zenodot. `ScriptReport.md` in the same folder describes how well this works, `RobustnessReport.md` what happens to scripts with errors.
  - Code always has static typing. The evaluation mode of the settings (`ParserSettingsBuilder.evaluationMode()`) only applies to expressions.
  - Expressions that have no effect are no statements, as in Java: `x == 5;` is a syntax error.
  - A timeout (`ParserSettingsBuilder.timeout()`) applies to every run and to the parser, and an interrupted thread aborts the run. When the timeout is exceeded, the thread of the run is interrupted, so methods that block end as well. An abort is reported as `ExecutionAbortedException`; scripts cannot catch it. The timeout does not apply to lambdas that are called after the script, and it stands still while an access listener is running, e.g. because it asks the user.
  - Naming a class does not initialize it anymore. A class is initialized at the first access to a static member or constructor during execution, after the access listeners.
  - Errors: the reported error is the one that starts furthest left. At the same position a semantic error is preferred over a syntax error. `ParseException.getErrors()` lists all errors found by the analysis. Several expectations at the same token are merged into one syntax error.
  - The custom hierarchy uses the characters `[`, `#` and `]` by default instead of `{`, `#` and `}`.
  - Assignments of a reference value to a more specific type are accepted if a cast would be valid. The type is checked at runtime. Reason: type arguments are not always known.
  - Values declared with an interface also have the public methods of `Object`.
  - Assigning, casting or passing `null` to a primitive type throws a `NullPointerException`, as in Java.
  - Texts that are nested too deeply are reported as a `ParseException` instead of a `StackOverflowError`.
  - Completions show a variadic parameter as in Java, e.g. `format(String, Object...)` instead of `format(String, Object[]...)`.
  - Completion suggests names where nothing has been typed yet, e.g. in `f(|)`, `return |;` and `{ | }`, and members after `x.|` if another line follows.
  - Completion suggests `instanceof` also within a text, e.g. in `(x inst|)`.
  - Completion after a field that is `null` suggests the members of its declared type instead of failing.
  - Compiling an expression with dynamic typing does not execute it anymore.
  - Method references also match a functional interface if a parameter can be cast, and the cast is checked at runtime. So `map(String::length)` works for a stream with unknown elements.
  - Default methods can be called on lambdas and method references, e.g. `comparator.reversed()`.
  - An argument whose class does not fit a known type argument is an error, e.g. `list.add(1)` for a `List<String>`.
  - Number literals follow Java, so `010` is 8.
  - Unchanged, although Java rejects it: casts that unbox and narrow, e.g. `(int) doubleObject`, `instanceof` with inconvertible reference types, and an `IllegalStateException` for a caret position outside the text.
  - `CompiledExpression.evaluate()` throws an `IllegalArgumentException` if the object does not have the type the text has been compiled for.
  - A call of a void method is a valid expression and returns `null`.
  - The message of a `ParseException` contains line and column if the text has several lines.
  - The settings builder checks its arguments, e.g. `importPackages("java.util.*")` throws an `IllegalArgumentException`.

API changes:

  - The API is in the package `dd.kms.zenodot.v2.java.api` and its subpackages.
  - `ParserSettingsBuilder.setParserExtension(String, ParserExtension)` has been replaced by `ParserSettingsBuilder.extension(ZenodotExtension)`.
  - `ParserSettingsBuilder.logger()`, `unaryOperatorRegistry()` and `binaryOperatorRegistry()` have been removed.
  - `ParseException` is abstract. The API throws `SyntaxException`, `SemanticException` or `EvaluationException` (with the subclass `ExecutionAbortedException`).
  - `ParseException.getExpression()` has been renamed to `getText()`.
  - New: `CodeParser` with the same methods as `ExpressionParser`, created via `Parsers.createCodeParser()` or `ParserBuilder.createCodeParser()`.
  - New: `getConstructs()` with the result class `ConstructReport`, `getTags()`, `ParseException.getErrors()`, `ParserSettingsBuilder.timeout()`, `importStaticMembers()`, `accessListener()`, `tag()` and `tagRelation()`.
  - The methods of the parsers can be called without a value for `this`. `importClasses()`, `importPackages()` and `importStaticMembers()` also accept varargs.
  - The methods that take the class of `this` instead of its value have been renamed: `compileForType()`, `getCompletionsForType()` and `getExecutableArgumentInfoForType()`. **Attention**: existing calls like `compile(text, MyClass.class)` still compile, but `this` is the `Class` object now.
  - The methods `…ForType()` and `Variables.createVariable()` also accept a `JavaType`, e.g. `JavaTypes.parameterized(List.class, Channel.class)`. New: `Variables.getJavaType()`.
  - `Variables.createVariable()` and `setValue()` convert numbers to the declared type of the variable, e.g. `7` to `7.0` for a `double`. They throw an `IllegalArgumentException` if the value does not match the type, also for `null` and a primitive type.
  - New: `CompiledExpression.evaluate(Object, Variables)` evaluates a compiled text with other variables, e.g. in several threads.
  - New: `ParseException.getTextPosition()` returns line and column.
  - New: `LambdaExecutionException`, thrown by lambdas and method references that fail after the run that created them, e.g. because a listener blocks an access.
  - New: `GeneralizedExecutable`, which describes a method or constructor of a class or a method declared in the code.
  - `CodeCompletionMethod.getMethod()` returns a `GeneralizedExecutable` instead of a `Method`, `ExecutableArgumentInfo.getApplicableExecutableOverloads()` a `Map<GeneralizedExecutable, Boolean>`, and `CallerContext.getExecutables()` a `Set<GeneralizedExecutable>`. `GeneralizedExecutable.getWrappedExecutable()` returns the `Method` or `Constructor`.
  - The constructor of `Imports` has a third parameter for the classes whose static members are imported.

Dependency changes:

  - `zenodot-core` has no dependencies.
  - The tests use JUnit 5 instead of JUnit 4.

## v0.5.0

  - Fixed a bug when evaluating an operator in mixed typing mode when one of the operands could not be evaluated without side effect.
  - Corrected method overload resolution mechanism
  - Consequently implemented supported unary and binary operators for all types/type combinations
  - Added support for operators `+=`, `-=`, `*=`, `/=`, `%=`, `<<=`, `>>=`, `>>>=`, `&=`, `^=`, and `|=`

## v0.4.0

  - The string representation of class code completions now always contains the package and possibly the enclosing class, even if the class has been imported.
  - Inner class names are now also suggested when typing unqualified names.
  - Zenodot can now be extended to provide user-defined code completions for string literals.
  - The minimum access modifiers for fields and methods can now be specified individually.
  - The custom hierarchy parser has been removed from the Zenodot basic parser. It is now part of a separate module and has to be registered explicitly via `ParserSettingsBuilder.additionalParserSettings()`. This method also allows registering other parsers for extending the Java syntax supported by the basic Zenodot parser.
  - Fixed parsing compound expressions with an `instanceof` expression as operand.
  - Fixed exception when requesting code completions for a variadic method parameter.
  - Added dependency to library ClassGraph to solve class path scanning problems for Java 11 and Java 17.
  - Implemented workaround for certain method inaccessibility issues in Java 17.

API changes:

  - `CodeCompletion`: Replaced method `getInsertionRange()` by the methods `getInsertionBegin()` and `getInsertionEnd()`.
  - `CodeCompletionClass.getClassInfo()` now returns a `ClassInfo` instead of a `Class` to avoid loading classes unnecessarily.
  - The method `ParserSettingsBuilder.customHierarchyRoot() has been removed`.
  - The method `ParserSettingsBuilder.minimumAccessModifier()` has been replaced by the methods `ParserSettingsBuilder.minimumFieldAccessModifier()` and `ParserSettingsBuilder.minimumMethodAccessModifier()`. The method `ParserSettings.getMinimumAccessModifier()` has been replaced by the methods `ParserSettings.getMinimumFieldAccessModifier()` and `ParserSettings.getMinimumMethodAccessModifier()`.
  - `GeneralizedField.setAccessible()` now throws a checked `AccessDeniedException` instead of an unchecked `SecurityException`.
  - `ObjectInfoProvider.getFieldValueInfo()` now throws a checked `AccessDeniedException` instead of an unchecked `IllegalStateException`.
  - `ObjectInfoProvider.getExecutableReturnInfo()` now throws a general `ReflectiveOperationException`.
  - `ExecutableInfo.invoke()` now throws a general `ReflectiveOperationException`.
  - `FieldInfo.get()` and `FieldInfo.set()` now throw an `AccessDeniedException` instead of an `IllegalAccessException`.

Dependency changes:

  - Added dependency to [ClassGraph](https://github.com/classgraph/classgraph)

## v0.3.0

  - A new evaluation mode has been added that has some advantages of dynamic typing but prevents side effects during code completion and when the expression evaluation cannot be evaluated correctly.
  
  - Support for lambdas has been added with the following restrictions: Types of generic parameters cannot be inferred, so generic parameters have to be cast, and method references are currently not supported.
  
  - Added possibility to specify a functional interface and the parameter types of its method for parsing lambdas. This can be done via `Parsers.createExpressionParserBuilder()` and `ExpressionParserBuilder.createLambdaParser()`. 
  
  - Added method `Parsers.preloadClasses()` that allows loading classes before they are needed.
  
  - Since variables are not part of the `ParserSettings` anymore, but optionally specified when an `ExpressionParser` is created, Zenodot can now overwrite variables (when they are not declared `final`).
  
API changes:

  - Dynamic typing is now not enabled/disabled via `ParserSettingsBuilder.enableDynamicTyping()`. Instead, you now specify the evaluation mode via `ParserSettingsBuilder.evaluationMode()`. The new evaluation mode is now the default.
  
  - The limited support for generic type inference via Guava's `TypeToken` has been removed completely because the benefit turned out to be negligible and the feature made the code more complex. Particularly, the class `TypeInfo`, that essentially was a wrapper around `TypeToken`, has been removed and replaces by `Class<?>`.
  
  - Since we removed generic support, the class `ObjectInfo` does not carry that much information anymore. Therefore we decided to remove this interface from the API and work with `Object` instead. This makes the API much easier to read and use. As a consequence, the result of an expression evaluation is always an rvalue. You cannot use it as context of a later expression evaluation and assign it a value there. We consider this a mild restriction because this is no important use case.
  
  - Together with `ObjectInfo` we have also abandoned all other wrapper classes from the API. This lead to a major simplification of the API.
  
  - The method `CodeCompletionVariable.getVariable()` has been replaced by the method `CodeCompletionVariable.getVariableName()` which returns a `String` instead of a `Variable`.
  
  - We have replaced the custom interface `IntRange` by Guava's class `Range`.
  
  - Variables are no part of the `ParserSettings` anymore. Instead, you can specify them when creating an `ExpressionParser` via `Parsers.createExpressionParser()`. This allows Zenodot to modify existing and potentially introduce new variables.
  
  - The class `Field` has been replaced by the interface `GeneralizedField` that can also represent the field `length` of arrays.

## v0.2.2

  - Fixed several problems when dynamic typing and expression compilation are combined
  - ObjectInfoProvider now provides a method getRuntimeType() to determine the runtime type of an object given its declared type

## v0.2.1

  - `FieldScanner` and `MethodScanner` now also support searching only non-static fields and methods
  - `ConstructorScanner`, `FieldScanner`, and `MethodScanner` are now immutable and are created via builders

API changes:

  - `ConstructorScanner`, `FieldScanner`, and `MethodScanner` now have to be instantiated via builder classes `ConstructorScannerBuilder`, `FieldScannerBuilder`, and `MethodScannerBuilder`

## v0.2.0

  - refactored and simplified internal workflow to minimize boilerplate code
  - merged expression compiler and expression parser into one class
  - expression compilation is now also available with dynamic typing enabled
  - increased priority of wildcard matches for code completions
  - `MatchRating` now provides a method to obtain an integer representation
  - support calling generic methods like `Arrays.asList()`
  - support `instanceof` operator
  - extended documentation
  - added code samples
  - added technical documentation `TechDoc.md` describing key concepts
  - added changelog
  
API changes:

  - changed package structure: all API classes are now in the package `dd.kms.zenodot.api`
  - `ParserSettingsBuilder`s are now created via the method `ParserSettingsBuilder.create()` 
  - renamed `CompletionSuggestion` to `CodeCompletion` (same for corresponding package)
  - `CodeCompletion`s now provide a method `getRating()` that returns their rating
  - replaced method `MatchRating.getAccessMatch()` by method `MatchRating.isAccessDiscouraged()`
  - merged `ExpressionCompiler` into `ExpressionParser`
  - `ExpressionParser.compile()` now expects an `ObjectInfo` instead of a `TypeInfo` (see JavaDoc for details)
  - renamed methods `suggestCodeCompletion()` to `getCompletions()`
  - method `getCompletions()` now returns a list of completions rather than a map from completions to ratings
  - replaced enum `EvaluationMode` by simple `boolean` flag "evaluate"  

## v0.1.1

  - optionally suggest qualified class names when typing unqualified class names
  - several performance improvements

## v0.1.0

First Zenodot release
