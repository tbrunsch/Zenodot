# Zenodot v2: Extension Guide

How to extend Zenodot: tags and access listeners, string literal completions, new syntax, and own DSLs. The structure behind it is
described in [Architecture](Architecture.md).

All examples are taken from tests, so they compile and work:

| Example | Test |
|---|---|
| Tags | `zenodot-java-tests/.../tests/v2/TagTest` |
| Access listeners | `zenodot-java-tests/.../tests/v2/AccessListenerTest` |
| Tag files | `tag-files-v2-tests/.../JavaTagFileTest`, `SecurityTagsTest`, `TagBypassTest` |
| String literal completions | `zenodot-java-tests/.../tests/v2/StringLiteralExtensionTest` |
| Operator `?.` | `zenodot-java-tests/.../tests/v2/SafeNavigationExtensionTest` |
| Syntax with raw characters | module `custom-hierarchy-v2` |
| DSL without Java | `zenodot-core/test/.../CalculatorDslTest` |

## Extensions in general

An extension implements one method:

```java
public interface ZenodotExtension
{
	void configure(GrammarBuilder grammar, ResolverBuilder resolver);
}
```

- `GrammarBuilder` takes the syntax: token rules and prefix, infix and statement parselets.
- `ResolverBuilder` takes the semantics: node handlers, completion providers, string literal completion providers,
  tags, tag relations and access listeners.

An extension may use only one of them. It is added to the settings; extensions are applied in this order, after the
Java grammar and the Java handlers:

```java
ParserSettings settings = ParserSettingsBuilder.create()
	.extension(new SafeNavigationExtension())
	.extension(CustomHierarchyExtension.create(root))
	.build();
ExpressionParser parser = Parsers.createExpressionParser(settings);
```

Zenodot builds the grammar and the handlers once per `ParserSettings` instance. Create the settings once and reuse
them.

## Tags and access listeners

An access listener is called before every access of a script: a field read or write, a call of a method or
constructor (also through a method reference), nodes of extensions, and `synchronized` (construct `SynchronizedNode.class`, in tag files `@synchronized`; instance: the lock). It may block the access by throwing an
exception. `access.getKind()` says whether the script reads, writes or calls the construct. Tags are data on constructs (classes, fields, methods, constructors, `PackageRef`s and node classes of
extensions), so that a listener can react to groups of constructs.

A listener that warns about, asks for or blocks certain tags ignores all other accesses:

```java
ParserSettings settings = ParserSettingsBuilder.create()
	.tag(deleteAllMethod, "write access")
	.tagRelation("write access", "dangerous")
	.accessListener(access -> {
		if (access.getTags(true).contains("dangerous")) {
			throw new SecurityException("Access to " + access.getConstruct() + " denied");
		}
	})
	.build();
```

Extensions register tags and listeners with the methods of the same names of `ResolverBuilder`.

An access contains what an application needs to explain it, no matter whether a listener gets it or the report contains it (`ConstructUse`):

| Method | Result for `list.clear();` | For whom |
|---|---|---|
| `getExpression()` | `list.clear()` | the user |
| `getInstance()`, `getArguments()` | the value of `list` and no arguments (only at runtime) | the user |
| `getTextPosition()` of the use | line 1, column 6 | the user |
| `getConstruct()` | the method `ArrayList.clear()` or `List.clear()` | developer, log file |
| `getTagAssignments()` | the tag "deletion" with its description and the tags it belongs to, and that it has been assigned to `Collection.clear()` | developer, log file |

`getTagAssignments()` looks for the reasons only when it is called. `tagDescription` sets the description of a tag.

Do not compare `access.getConstruct()` with a set of methods instead: in expressions under mixed and dynamic
typing, `list.clear()` calls the method of the runtime class, e.g. `ArrayList.clear()`, which is not equal to
`List.clear()`. Overriding methods inherit the tag.

For scripts that only need a small API, a listener can also deny every access without a certain tag, because it is called for all accesses (for `new Channel()`, the
constructor and the class need the tag):

```java
ParserSettings settings = ParserSettingsBuilder.create()
	.tag(List.class.getMethod("size"), "reading")
	.accessListener(access -> {
		if (!access.getTags(true).contains("reading")) {
			throw new SecurityException(access.getConstruct() + " is not allowed");
		}
	})
	.build();
```

This is not practical for a large application, see [How much protection is enough?](IntroductionSecurity.md#8-how-much-protection-is-enough).

- `parser.getConstructs(text, thisValue)` and `compiledExpression.getConstructs()` return a `ConstructReport`. Its uses
  are all constructs in the text, tagged or not, with source range and tags, e.g. to underline tagged ones while the
  user types. `report.getTags()` returns the tags of everything the text accesses, including those they belong to, e.g. to ask the user before a script
  runs. Nothing is executed. The report also contains
  classes and packages (`String` in `String.valueOf(n)`, but not primitive types) as `REFERENCE`; the listener does not get these, because naming a class has
  no effect at runtime.
- `report.isComplete()` is false if the text has errors (`getErrors()`) or if a member of an expression is only
  resolved at runtime (dynamic typing), or if it contains an [unknown target](#accesses-that-depend-on-the-arguments). Uses may be missing then, so a host must not take the text for harmless.
  For expressions under mixed and dynamic typing, the execution may also select another overload than the report shows.
  Code always has static typing, so its execution uses the overloads of the report. The listener sees every access as it
  happens; the report is an additional check, no replacement.
- A blocked access ends the run with an `EvaluationException` whose cause is the listener's exception. The script cannot
  prevent this, neither with `catch` or `finally` nor with Java code that catches the exception, e.g. a
  `CompletableFuture`.
- Results carry the directly assigned tags. `parser.getTags().getEffectiveTags(tags)` and `access.getTags(true)` add
  the tags they belong to through `tagRelation`. A tag can belong to several tags, but circular relations are an error: creating
  a parser throws an `IllegalArgumentException`.
- Tags are inherited: a tag on a method applies to the methods overriding or implementing it, a tag on a class or interface to its
  subtypes. A tag on a class does not apply to its members, but creating an object is an access to the class, too: `new Channel()` is a call of the constructor and then
  of the class `Channel`. `JavaConstructs.getDeclaringClass(construct)` gives the
  class whose tags a listener may check as well.
- To tag several members at once, use `ClassMembers`: `.tag(ClassMembers.all(Channel.class), "measurement")`, `ClassMembers.methods(Channel.class, "rename")` for all
  overloads, or `ClassMembers.member(Channel.class, toString)` for `toString()` of channels only. The object must be an instance of the class, and the class itself must
  have the member: all members of `List` include `size()` of an `ArrayList`, but not `trimToSize()`. Members that are added to the class or a super type
  later are included, too.
- For `Object o = channel; o.toString();`, the listener gets the tags of `Channel.toString()`, too, because this method is executed. The report only knows
  the declared type `Object`, so these tags are missing there.
- Naming a class does not initialize it: its static initializer runs on the first access to a static member or
  constructor during an execution, after the listeners have been called. Analysis and completion do not read static
  field values; they use the declared type.
- Reading and writing the elements of an array and reading its `length` is not reported. The array itself comes from an
  access the listener has seen. So a script can change the elements of each array it gets, even if the field is final.
- Calls that Java makes on the script's behalf are reported as well: `iterator()` in an enhanced `for`, `toString()` of an object in a string
  concatenation, and `close()` in a `try` statement with resources.
- Limits: Zenodot only sees what appears in the text. Code inside called methods is not reported. For reflection, see
  [Accesses that depend on the arguments](#accesses-that-depend-on-the-arguments).
  Listeners are one layer of protection, but no sandbox: a method without a tag may do anything.

### Accesses that depend on the arguments

How dangerous a call is can depend on its arguments. An application creates all its components with one method: `app.create(Label.class)` is harmless, and
`app.create(ScriptRunner.class)` is not. A tag on `create` cannot distinguish them. An `AccessTargetProvider` tells what such a call really accesses:

```java
ParserSettings settings = ParserSettingsBuilder.create()
	.tag(ScriptRunner.class, "code execution")
	.accessTargets(App.class.getMethod("create", Class.class),
		call -> Collections.singletonList(AccessTarget.call(call.getArgument(0))))
	.build();
```

What happens for `app.create(ScriptRunner.class)`:

1. The listeners are called for the method `create`, as before.
2. The provider returns the class `ScriptRunner`, and the listeners are called for it with the tag "code execution". `access.getCause()` returns the first access. Position and
   expression are the same, so the user sees `app.create(ScriptRunner.class)`.
3. If no listener has thrown an exception, `create` is called.

- A provider is registered like a tag: it also applies to overriding methods, and `ClassMembers` stands for several members. `ResolverBuilder` has the same method for extensions.
- The targets can be called, read or written (`call`, `callOn`, `read`, `write`), and there can be none or several. They can have targets themselves: the target can also be a constructor, and its target is
  the class.
- If the method accepts a name or an id, then the provider has to translate it like the application does.
- A provider must not change anything, because it is also called when a text is only checked.

**Unknown targets:** if `getArgument` is called for a value that is not known, or if the provider throws an exception, then the target is an `UnknownTarget` with the tag `unknown target`
(`UnknownTarget.TAG`) and the reason. Zenodot does not deny the access. The listener decides, e.g. with a rule for this tag. In the JDK tag file, it belongs to `security`.

At runtime, all values are known. The report only knows class literals, `null` and constant expressions:

| Script | Target in the report | Target for the listener |
|---|---|---|
| `app.create(Label.class);` | `Label` | `Label` |
| `Class<?> c = Label.class; app.create(c);` | unknown | `Label` |
| `final String s = "Label"; app.create(s);` | `Label` | `Label` |
| `app.create(type);` with a variable `type` of the host | unknown | the class in `type` |

A report with an unknown target is not complete. If a provider only passes a value on without looking at it, it should use `getInstanceOrUnknown()` and `getArgumentOrUnknown(index)`, so that the target
is not unknown only because its object is.

**Reflection:** Zenodot itself registers providers for `Method.invoke`, `Constructor.newInstance`, `Class.newInstance` and the methods of `Field` that read or write a value. So `method.invoke(channel)` is also an access to the method
that `method` stands for. In the report, its target is almost always unknown; only `Label.class.newInstance()` is an exception. Method handles, `java.beans.Expression` and libraries that call members by their names are not covered. The JDK tag
file has tags for those of the JDK.

**Limits:** the provider sees the creation. An existing object can be dangerous, too, so a method such as `ScriptRunner.setScript` needs its own tag. And if an argument is an array or another object that can change,
another thread can change it between the check and the call.

### Unknown packages

What has no tag may be harmless, or nobody may have looked at it. To tell one from the other, declare the packages somebody has looked at:

```java
ParserSettings settings = ParserSettingsBuilder.create()
	.extension(JavaTagFile.jdk())
	.knownPackage("com.example.channels")
	.knownPackage("com.example.analysis.**")
	.accessListener(access -> {
		if (access.getTags().contains(JavaConstructs.UNKNOWN_PACKAGE_TAG) && !askUser(access)) {
			throw new SecurityException("The user has refused the access");
		}
	})
	.build();
```

**Each access to a package that is not declared has the tag `unknown package`.** "Known" does not mean "allowed": it means that the critical members of the package have tags. Zenodot does not deny anything, the listener
decides.

- `com.example.analysis.**` also contains `com.example.analysis` itself. Other forms, e.g. `com.example.*`, are an error. Zenodot does not check whether a package exists: with a typing mistake, the package remains unknown.
- The declarations of the settings, of all extensions and of all [tag files](#tag-files) are combined. The JDK and the Zenodot file declare the packages they cover.
- **The tag is active even if nothing is declared.** Otherwise, a rule for it would have no effect without notice if the declarations are forgotten. Without `JavaTagFile.jdk()`, even `"a".length()` has the tag.
- **The tag does not belong to `security`.** A listener that only asks for `security` does not notice unknown packages. If it should, add `tagRelation("unknown package", "security")`, or the line
  `@tag unknown package; security` in a tag file. This is not the default, because such a listener would ask about each call of the application's own packages until they are declared.
- `reportUnknownPackages(false)` switches the tag off. Extensions cannot do this.

**Which package counts?** Example: `org.lib` is unknown, `java.util` is known, and `org.lib.Client` implements `List`.

| Script | Tag | Reason |
|---|---|---|
| `new org.lib.Client()` | yes | The package of the class counts. Only the access to the class has the tag, not the one to the constructor, so there is one question. |
| `client.send()` | yes | `send` is declared in `org.lib`. |
| `client.size()` | no | It implements `List.size()`, and `java.util` is known. |
| `Client.create()`, `client.name` | yes | For static methods and fields, the class that declares them counts. |

A method is known if it, **or a method it overrides**, is declared in a known package. If only the executed method counted, then `path.getFileName()` would be unknown, because a `Path` is an object of an internal class such as
`sun.nio.fs.WindowsPath`. And if only the method counted that is reported, then the result would depend on the typing: `list.size()` is reported as `List.size()` or, with the runtime class, as `Client.size()`.
The price: an unknown class behind a known interface is not noticed when it is called, e.g. `task.run()` for a `Runnable`. It is noticed when the script creates it or gets it from a method of an unknown package.

Classes without a package are never known. Syntax of extensions never has the tag, because the host has registered the extension itself. Classes that are only named have the tag in a report, but do not count for `getTags()`, as usual.

### Tag files

With many members, a text file is easier to maintain than calls of `tag`. The module `tag-files-v2` reads such files:

```
tag file v1.0

// Channel scripts of the analysis agent
@tag read // Reads measurement data
@tag write access; security // Changes channels

@method com.example.Channel#getName();                read
@method com.example.Channel#rename(java.lang.String); write access
@method java.lang.Iterable#iterator();                read
```

```java
JavaTagFile file = JavaTagFile.load(Paths.get("channel-tags.txt"));
file.getWarnings().forEach(System.err::println);
ParserSettings settings = ParserSettingsBuilder.create()
	.extension(file)
	.build();
```

- The first line contains the version of the format, see [below](#versions-of-the-format).
- All other lines have the form `@keyword parameter; parameter // comment`. A comment starts at the beginning of a line or after whitespace.
- `@tag` describes a tag: `@tag write access; security, undoable // Changes channels`. The tags after the semicolon are those it belongs to, like in `tagRelation`.
  They are optional, and so are the description and the whole line. The description is part of `getTagAssignments()`. A tag without such a line is no error, so check the spelling.
- All other keywords except `@knownPackage` assign tags, separated by commas. They cannot be followed by a comment; write it in a separate line.
- The file is in UTF-8.

| Entry | Meaning |
|---|---|
| `@method com.example.Channel#rename(java.lang.String); tag` | a method |
| `@method com.example.Channel#rename(*); tag` | all methods with this name |
| `@field com.example.Channel#unit; tag` | a field, for reading and writing |
| `@constructor com.example.Channel(java.lang.String); tag` | a constructor |
| `@constructor com.example.Channel(*); tag` | all constructors |
| `@membersOf com.example.Channel; tag` | all fields, methods and constructors |
| `@class com.example.Channel; tag` | the class itself, but not its members. The tag applies when a script creates an object of the class or of a subclass. |
| `@syntaxNode com.example.PowerNode; tag` | syntax of an extension, described by the class of its node |
| `@synchronized tag` | `synchronized` statements |
| `@knownPackage com.example` | a package somebody has looked at, see [Unknown packages](#unknown-packages) |
| `@knownPackage com.example.**` | the same with all subpackages |

- Class names are always qualified, also in parameter lists. Types are written without type arguments. A type variable is replaced by its bound, so the
  method `add(E)` of a list is `java.util.List#add(java.lang.Object)`.
- The entries follow the rules of `ClassMembers` (see above). `@method com.example.Channel#toString()` means `toString()` of channels only.
- `@membersOf` contains everything that could also be a single entry, including inherited methods such as `getClass()`, and methods that are added
  to `Channel` or its super types later.
- Static members need the class that declares them. Tags cannot be assigned to all classes of a package.
- Wrong syntax and circular relations lead to a `TagFileException` with all errors. An entry whose class or member does not exist is ignored and listed in
  `getWarnings()`, and so is one whose class needs a library that is missing. Check them: an access to such a member is not noticed.
- Loading a file does not initialize the classes. They are found with the class loader of Zenodot, like the classes in a script.

Several files can be used together: add one extension for each.

#### Versions of the format

- **Another major version**, e.g. `tag file v2.0`: the file is not read at all. Otherwise, lines could be misunderstood and tags could get lost without notice.
- **A higher minor version**, e.g. `tag file v1.1`: only entries with an unknown keyword are skipped and listed in `getWarnings()`. A minor version only adds keywords, so everything else has the same
  meaning as before, and mistakes are errors.
- **The same or a lower minor version**: everything that is not understood is an error, so that typing mistakes are found.
- **A missing version** is an error.

#### Security tags for Java and Zenodot

The module contains two finished files. `JavaTagFile.jdk()` has tags for the members of the `java.*` modules that need attention, `JavaTagFile.zenodot()`
for those of Zenodot. For example, a host can ask the user before a script changes files:

```java
ParserSettings settings = ParserSettingsBuilder.create()
	.extension(JavaTagFile.jdk())
	.accessListener(access -> {
		if (access.getTags(true).contains("file modification") && !askUser(access)) {
			throw new SecurityException("The user has refused the access");
		}
	})
	.build();
```

`askUser` stands for a method of the host. It can wait for the answer: the timeout of the script stands still while a listener is running.

**General rules:** if a host wants to ask, allow or deny depending on the tags, it does not have to compare them itself. `TagRules` returns the decision:

```java
TagRules rules = TagRules.builder()
	.rule("security", AccessDecision.ASK)
	.rule("file read", AccessDecision.ALLOW)
	.rule("external process", AccessDecision.DENY)
	.build();

AccessListener listener = access -> {
	TagRules.Result result = rules.apply(access);
	if (result.getDecision() == AccessDecision.DENY || result.getDecision() == AccessDecision.ASK && !askUser(access)) {
		throw new SecurityException("Not allowed: " + result);
	}
};
```

- A rule also applies to the tags that belong to its tag. The most specific rule counts, so `file read` is allowed here although it belongs to `security`.
- If an access has several tags that do not belong to each other, the strictest decision counts.
- An access without a matching rule is allowed. A rule for a misspelled tag never matches, and nobody reports it.
- `result.getTag()` and `getRuleTag()` tell which tag of the access and which rule caused the decision.
- `rules.apply(use)` does the same for the uses of a `ConstructReport`, before the script runs. Skip the uses of the kind `REFERENCE`, which only name something.

The rules do not ask the user and do not remember answers. Both depend on the host.

The tag `security` is the common parent of all tags for calls that can do harm or reveal data. With it, a host can log all these calls without listing the
single tags. Only `file reference` does not belong to it: `new File(…)` does nothing with the file, and the calls that do have their own tags. To ask the
user, the single tags are usually better, because `security` also contains calls such as `System.getProperty`.

| Tag | Belongs to | Examples |
|---|---|---|
| `file reference` | `file` | `new File(…)`, `Path.of` |
| `file access` | `file`, `security` | everything that touches the file system |
| `file read` | `file access` | `Files.readAllBytes`, `File.exists` |
| `file modification` | `file access` | `Files.write`, `new FileOutputStream(…)` |
| `network access` | `security` | `new Socket(…)`, `URL.openStream` |
| `database access` | `security` | `DriverManager.getConnection`, `Statement.execute` |
| `external process` | `security` | `Runtime.exec`, `ProcessBuilder.start` |
| `xxe` | `file read`, `network access` | `DocumentBuilder.parse`: the XML text can load files and URLs |
| `code execution` | `security` | native functions |
| `code injection` | `code execution` | `ScriptEngine.eval`, `CodeParser.evaluate`, XSLT |
| `reflection` | `code execution` | `Method.invoke`, `java.beans.Expression` |
| `class loading` | `code execution` | `Class.forName`, `System.load` |
| `deserialization` | `code execution` | `ObjectInputStream.readObject` |
| `thread` | `security` | `Thread.start`, executors, parallel streams |
| `global state` | `security` | `System.exit`, `System.setProperty` |
| `environment` | `security` | `System.getenv`, `System.getProperty` |
| `desktop` | `security` | `Robot`, clipboard, printers |
| `unknown target` | `security` | no entry, see [Accesses that depend on the arguments](#accesses-that-depend-on-the-arguments) |
| `unknown package` | | no entry, see [Unknown packages](#unknown-packages) |

- **The files are only one layer of protection.** They name what is known to be dangerous. Other libraries are missing, and so are members nobody has thought of.
  See [What tags do not see](IntroductionSecurity.md#4-what-tags-do-not-see).
- A tag says what a call can cause, either directly or later without another tagged call. Example: if an application reads a file automatically after a
  script has set it, the setter gets the tag `file read`, not only `file reference`.
- Only opening a file or a connection has a tag, not each later `read` or `write` of the stream.
- The JDK file covers Java 8 to 25. Members the running version does not have are listed in `getWarnings()`, so the list is usually not empty.

Scripts that are not trusted need more care. The [Introduction to Security](IntroductionSecurity.md) explains this with examples:

- **Threads**: `Thread`, `Timer`, executors, `CompletableFuture` and parallel streams have the tag `thread`. A thread that a script has started goes
  on after the script has ended, and the timeout does not apply to it.
- **Time**: a timeout cannot stop a Java method that ignores interrupts. Regular expressions and `BigInteger` look harmless, but a single call
  can take minutes. See the Javadoc of `RunGuard`.
- **Memory**: Zenodot does not limit it. A loop that fills an array needs no member at all, so tags do not help. The script
  gets an `OutOfMemoryError`, but other threads of the application can get one at the same time. Only a separate process protects against this.
- **Stack**: a script can let the stack overflow within a method, catch the error and continue. The method may have changed only
  a part of its object.

## String literal completions

Suggest values for a string argument of a certain method or constructor. Example: names of system properties for
`System.getProperty("...")`.

```java
class PropertyNameProvider implements StringLiteralCompletionProvider
{
	@Override
	public List<CodeCompletion> getCodeCompletions(CompletionInfo info, CompletionMode mode, CallerContext callerContext) {
		String typedText = mode.getTextToComplete(info.getTokenTextUntilCaret(), info.getTokenText());
		int insertionBegin = mode.getInsertionBegin(info.getTokenStartPosition(), info.getTokenTextStartPosition());
		int insertionEnd = mode.getInsertionEnd(info.getCaretPosition(), info.getTokenTextEndPosition(), info.getTokenEndPosition());
		List<CodeCompletion> completions = new ArrayList<>();
		for (String name : PROPERTY_NAMES) {
			if (CompletionRatings.rateStringMatch(typedText, name) == StringMatch.NONE) {
				continue;
			}
			MatchRating rating = CompletionRatings.rate(typedText, name, TypeMatch.NONE);
			completions.add(StringLiteralCompletionProvider.createCompletion(name, insertionBegin, insertionEnd, rating, name));
		}
		return completions;
	}
}

resolver.stringLiteralCompletionProvider(System.class.getMethod("getProperty", String.class), 0, new PropertyNameProvider());
```

- `CompletionInfo` describes the literal: the token is the literal with its quotes, the token text the content between
  them. An unterminated literal ends at the first `)`, space or `,` after the caret.
- `CompletionMode` (a setting) decides whether a completion replaces only the text before the caret or the whole
  word; the three `mode` calls above take care of it.
- `CallerContext` gives the arguments before the current one (`getParameter(0, String.class, "parent path")`) and the
  object the method is called on (`getCaller`). The directory completions use this for `new File(parent, "...")`.
  `getExecutables` returns the possible overloads as `GeneralizedExecutable`. An extension that evaluates calls itself
  creates them with `GeneralizedExecutable.of(executable)`. The values are only
  known if the evaluation mode evaluates them; without side effects, method calls are not evaluated.
- A provider registered for a method also applies to the methods that override it, e.g. to the implementation of
  `Path.resolve(String)` of a concrete file system.
- `CompletionRatings` rates like the built-in completions (prefix, case, wildcards such as `CM` for
  `ComponentManager`), so the completions of all providers sort well together.

## New syntax: the operator `?.`

`a?.b` is `null` if `a` is `null`, otherwise `a.b`. Adding it takes four parts: a token, a parselet, a node class and a
node handler.

### Token and parselet

```java
public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
	// "?." must not take the "?" of "c ?.5 : 1"
	TokenType safeNavigation = grammar.symbol("?.", Character::isDigit);
	grammar.infix(safeNavigation, JavaGrammar.MEMBER_ACCESS, SafeNavigationExtension::parse);
	resolver.handler(SafeNavigationNode.class, SafeNavigationExtension::evaluate);
}

private static Node parse(Parser parser, Node left, Token operator, int bindingPower) {
	Token nameToken = parser.expect(JavaTokens.IDENTIFIER, "an identifier");
	NameNode name = new NameNode(nameToken.getStart(), nameToken.getEnd(), nameToken.getText());
	ArgumentList arguments = parser.accept("(") ? Parselets.parseArgumentList(parser, ",", ")") : null;
	return new SafeNavigationNode(left.getStart(), parser.getPosition(), left, name, arguments);
}
```

- `grammar.symbol(text)` adds a fixed-text token. Fixed text wins over identifiers of the same length, and the
  longest token wins. If several rules added with `grammar.tokens(...)` match the same length, the last one wins. The optional
  predicate of a symbol forbids certain next characters, e.g. digits after `?.` or letters after a keyword.
- Binding powers decide precedence. `JavaGrammar` defines them, from `ASSIGNMENT` (10) to `MEMBER_ACCESS` (150). An
  infix parselet parses its right operand with `parser.parseExpression(bindingPower)` for left associativity and
  `bindingPower - 1` for right associativity; `OperatorParselets.binary()` and `binaryRightAssociative()` do that. The levels
  are 10 apart, so an extension can add a level in between, e.g. `JavaGrammar.ADDITIVE + 5`.
- If the execution never continues after a statement (like after `throw`), or if the statement contains other statements, its node should
  implement `StatementNode`. Otherwise, `() -> { fail; }` with an own statement `fail` is no lambda that can replace a method with a result.
  `ExtensionStatementTest` shows this.
- A prefix parselet (`grammar.prefix(...)`) starts an expression, a statement parselet (`grammar.statement(...)`) a
  statement. A token can have a prefix and an infix parselet at the same time (`-` in Java). A header statement
  (`grammar.headerStatement(...)`, e.g. Java's `import`) is only valid at the start of a text; its parselet checks
  `parser.isInHeader()` and reports a misplaced statement.
- A word registered with `grammar.symbol` is reserved in the whole text. With
  `grammar.statement(grammar.contextualKeyword("unit"), parselet)`, `unit` is only a keyword where the parselet accepts the
  text, so `int unit = 1;` remains valid. The same works for `prefix` and `infix`.
- A parselet returns `null` if the text is not what it is meant for, e.g. if `unit` is followed by `=`. The parser discards
  everything the parselet has consumed and reported, and tries the parselet that was registered for the token before. So an
  extension can add a case to existing syntax without copying it.
- On errors, a parselet reports and continues: `parser.expect` reports a missing token and returns an empty token,
  `parser.parseExpression()` returns an `ErrorNode` for a missing expression. Never throw. The parser picks the
  leftmost error later. `parser.expect` and `parser.reportUnexpected(token, description)` record what was expected;
  several expectations at the same token are merged into one error.
- After an error, a parselet should skip the wrong text, so that the text after it causes no further errors:

  | What follows | Example | Method |
  |---|---|---|
  | a certain symbol | `)`, or a keyword within a statement | `parser.expectOrSkipTo(symbol, stopSymbols...)` |
  | another element or the end of a list | `,` or `)` | `parser.continueList(separator, close, stopSymbols...)`, for expressions `Parselets.parseList`, for arguments of a call `Parselets.parseArgumentList` |
  | an optional part | `where` in a query | `parser.skipTo(symbol, stopSymbols...)`, then `parser.accept(symbol)` |
  | another statement or the end of a block | `}` | `parser.parseStatementsUntil(closingSymbols...)` |

  The search ends without skipping anything at a stop symbol, in Java usually `;`. For the `;` at the end of a statement, use
  `parser.expect`: in `a() b();`, `b()` would be skipped otherwise.

### Node

```java
final class SafeNavigationNode extends AbstractNode implements NodeWithArguments
{
	private final Node			target;
	private final NameNode		name;
	@Nullable
	private final ArgumentList	argumentList;	// null for a field access

	// constructor and getters

	@Override
	public List<Node> getChildren() {
		// target, name and arguments in the order of the text
	}
}
```

Nodes are immutable and contain no semantics. `getChildren()` must return all child nodes in the order of the text:
the completion target is found through it, so a name that is not a child cannot be completed.

`NodeWithArguments` is optional. It lets `getExecutableArgumentInfo` tell which parameter the caret is in, e.g. for an editor that
shows the signature. Its method `getArgumentList()` returns the `ArgumentList`, which also knows where the commas are. The handler
must pass the node and its arguments to `ctx.accessMember`, as below.

### Handler

```java
private static Value evaluate(SafeNavigationNode node, EvaluationContext ctx) {
	Value target = ctx.evaluateObject(node.getTarget());
	boolean targetIsNull = ctx.isEvaluateValues() && !target.isIndeterminate() && target.getObject() == null;
	// for a null target, the member is only resolved to get the result type
	Value member = targetIsNull
		? ctx.typesOnly().accessMember(node, Value.indeterminate(target.getDeclaredType()), node.getName(), node.getArguments())
		: ctx.accessMember(node, target, node.getName(), node.getArguments());
	if (member.getKind() != Value.Kind.OBJECT) {
		return member;
	}
	// the result may be null, so primitive results are boxed
	JavaType type = member.getDeclaredType();
	JavaType resultType = type.isPrimitive() ? JavaTypes.of(Primitives.wrap(type.toClass())) : type;
	return targetIsNull ? ctx.createValue(null, resultType) : member.withoutSetter().withDeclaredType(resultType);
}
```

The same handler runs in every run: analysis, execution and completion. The context tells it what to compute:

- Evaluate children with `ctx.evaluate(...)` or `ctx.evaluateObject(...)` (which rejects types, packages and void).
- `ctx.isEvaluateValues()`: whether values are computed. If not, or if a child value is not known (`isIndeterminate()`), return
  `Value.indeterminate(type)` or use `ctx.createValue(...)`, which does that for you. The declared type must always
  be right: completion and overload resolution depend on it.
- `value.getObject()` throws an `IllegalStateException` if the value is not known, so a forgotten check shows up at once. To
  pass a value on without looking at it, use `value.withDeclaredType(type)` or `value.getObjectOrIndeterminate()`.
- `ctx.isExecuteSideEffects()`: only then may the handler call methods, assign or change state.
- `ctx.typesOnly()` gives a context that computes no values, for parts that may not run (the member of a null target
  above, the branch of a condition that is not taken).
- `ctx.error(node, message)` creates the error to throw for a semantic error (a `NodeException`). API users receive it
  as `SemanticException`. Its position is the node's start.
- Other runtime exceptions need no handling: during the execution, they are exceptions of the script, which can catch
  them. E.g., `(Channel) value.getObject()` can fail with a `ClassCastException`. If a handler fails for the known values of an analysis or completion, then it is called
  again without values, because the execution may never reach the node. Without values, a handler must not fail; its exception
  then reaches the caller of the API.
- `ctx.accessMember(...)` does what `.` does in Java for an already evaluated target, including completion of the
  name. Other helpers: `lookupVariable`, `declareVariable`, `withNewScope`, `getThis`.

A handler belongs to a node class, not to a parselet: one parselet can create different nodes, and several parselets can
create the same node. Hence, both are registered separately.

- Each node class of an extension needs a handler. If it is missing, evaluating the node throws an `IllegalStateException` that
  names the node class.
- An extension can also replace the handler of a node class it does not own, e.g. that of `MethodCallNode`. It should get the
  existing one with `resolver.getHandler(nodeClass)` first and call it for all cases it does not change. If two extensions
  replace the same handler without doing so, the one that was added last wins.

### Completion

The completion target is the innermost node at the caret that has a completion provider. A handler that reaches a
node which may be the target calls

```java
ctx.completeIfTarget(nameNode, qualifier, ctx.getExpectation());
```

before it reports an error for that node. If `nameNode` is the target, the run ends there with the completions of the
providers registered for its class. The `?.` handler does not need this call, because `accessMember` makes it.

During completion, `parser.peek()` returns an empty token of type `TokenType.CARET` if nothing has been typed at the caret
yet:

- `parser.parseExpression()` creates an `ErrorNode` for it, which Zenodot completes like a Java name.
- A parselet that expects a name creates an empty `NameNode` at the start of the token, as for any other unexpected token.
  A parselet that declines must not decline a caret token there.
- After a name, a literal or an expression, and in `parser.expect(symbol)`, the parser skips the caret itself.
- If a symbol may follow a reserved keyword of the extension, call `parser.skipCaret()` before `parser.accept(symbol)` or
  `parser.isAt(symbol)`. Java does this after `int`, because of `int[]`.
- If a contextual keyword is used as a normal name, e.g. for a variable `unit`, completion may give an error or no
  suggestions if the caret is between the name and the next symbol.

For a node class of your own, register a provider:

```java
resolver.completionProvider(HierarchyNameNode.class, (node, request) -> ...);
```

The `CompletionRequest` gives the qualifier passed by the handler, the expectation, the text to complete and the
insertion range. The custom hierarchy passes the parent hierarchy node as qualifier and completes its children.

To complete a `NameNode` in a syntax of your own, create a name context, pass it to the variant of
`completeIfTarget` that takes one, and register a provider for `NameNode` that only answers for it. All providers
of a node class are asked; Java's provider adds nothing for a context it does not know. Name contexts are compared
by identity, so two extensions never share one by accident. `NameContextExtensionTest` shows this for a statement
`unit meter;`:

```java
static final CompletionRequest.NameContext UNIT = new CompletionRequest.NameContext("unit");

// in the handler of the statement
ctx.completeIfTarget(node.getName(), null, Expectation.NONE, UNIT);

// the provider registered for NameNode.class
if (request.getNameContext() != UNIT) {
	return Collections.emptyList();
}
```

## Syntax with raw characters: the custom hierarchy

The tokenizer skips whitespace and knows only the token rules of the grammar. Names in `[Excel Importer#Activity]`
contain spaces and any other character, so the parselet of the custom hierarchy reads the text itself
(`custom-hierarchy-v2/.../impl/CustomHierarchyParselet`):

```java
public Node parse(Parser parser, Token token) {
	String text = parser.getText();
	int position = token.getEnd();
	// read names up to the separator or the end character
	...
	parser.setPosition(position);
	return new HierarchyNode(token.getStart(), position, path, complete);
}
```

- Start at `token.getEnd()` (directly after `[`) or call `parser.skipTrivia()` first if leading whitespace should be
  skipped.
- When done, `parser.setPosition(...)` hands control back to the tokenizer.
- If the text ends before the end character, report the error as incomplete
  (`parser.reportError(start, end, message, true)`): the user may still be typing, and completion ignores it.

The begin character is registered as a prefix parselet. Java gives `[` no meaning at the start of an expression; with
`{` configured, a `{` at the start of a statement remains a block.

## Replacing a handler

`resolver.handler(nodeClass, handler)` replaces the handler registered before for that node class. To add behaviour
instead of replacing it, get the old handler first with `resolver.getHandler(nodeClass)` and delegate to it.

## A DSL without Java

This is a short overview. The [Introduction to the Core](IntroductionCore.md) explains step by step how to build such a language.

`zenodot-core` contains nothing Java-specific. A DSL builds its own grammar and evaluates the tree with its own
code; `CalculatorDslTest` does this for variables, `+ - * /`, `<`, assignments, calls of functions and `if(c;e1;e2)`:

```java
Grammar grammar = Grammar.builder()
	.trivia(TokenRules.whitespace())
	.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
	.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
	.prefix(StandardTokens.IDENTIFIER, Parselets.name())
	.prefix("(", Parselets.parentheses(")"))
	.prefix("-", OperatorParselets.prefix(30))
	.prefix("if", CalculatorDslTest::parseIf)
	.infix("(", 50, Parselets.call(",", ")"))
	.infix("=", 1, OperatorParselets.binaryRightAssociative())
	.infix("<", 5, OperatorParselets.binary())
	.infix("+", 10, OperatorParselets.binary())
	.infix("-", 10, OperatorParselets.binary())
	.infix("*", 20, OperatorParselets.binary())
	.infix("/", 20, OperatorParselets.binary())
	.defaultStatement(Parselets.expressionStatement(";"))
	.build();

ParseResult result = Parser.parseStatements(grammar, "x = 2; y = x * 3; if(x < y; y - x; x - y);");
```

`parseIf` is a parselet of the DSL, because its arguments are separated by `;`. The introduction
[explains it](IntroductionCore.md#3-own-parselets).

`Evaluator` maps node classes to evaluation functions, `Scope` holds variables, and `NumericOperations` implements
arithmetic and comparisons with Java's numeric promotion. If a node class has no function, evaluating it throws an
`IllegalStateException`. The parse result contains the syntax errors and the tree. Check `result.hasSyntaxErrors()` before the
evaluation; the `Evaluator` rejects a text with errors. The timeout of the `Evaluator` does not apply to the parser. If the texts are not
trusted, limit it as well: `RunGuard.run(timeout, guard -> Parser.parseStatements(grammar, text, -1, guard))`.
`Nodes.getPathAt(root, position)` gives the nodes at a position, e.g. for own completions.

Each `evaluator.evaluate(parseResult, scope)` is one `EvaluationRun`. Node evaluators evaluate child nodes with
`run.evaluate(node, scope)`, which checks the timeout, so a DSL is limited without further code.
They report accesses the host should decide on, e.g. calls of functions, with `run.beforeAccess(...)`:

```java
Evaluator<Scope<Object>> evaluator = evaluatorBuilder()
	.timeout(Duration.ofSeconds(1))
	.tags(Tags.builder().tag("sqrt", "math").build())
	.accessListener(access -> ...)
	.build();

// in the node evaluator of the call sqrt(x)
Object argument = run.evaluate(node.getArguments().get(0), scope);
run.beforeAccess(callee, node, name, AccessKind.CALL, null, new Object[]{ argument });
return Math.sqrt(((Number) argument).doubleValue());
```

The tags can also come from a file (`TagFile`). The core only understands `@tag`. All other keywords belong to the language, here `@function`:

```
tag file v1.0

// functions of the calculator
@tag math; fast // Only calculates

@function sqrt; math
```

```java
Tags.Builder tags = Tags.builder();
TagFile.read(Paths.get("calculator-tags.txt")).addTo(tags, "function");
```

`addTo` is enough if the constructs are names, like the functions of this DSL, and if one keyword suffices. Otherwise, pass a handler for each keyword to `TagFile.process`. It reports
unknown keywords and collects the errors of all entries, so a typing mistake such as `@functoin` cannot make a tag disappear unnoticed.

A DSL with its own evaluator instead of `Evaluator` can call the listeners with `AccessNotifier`.

An exceeded timeout throws an `ExecutionAbortedError`; a blocked access an `EvaluationException` whose cause is the
listener's exception. Both end the run, even if a node evaluator catches them.

## Script result and output

No extension is needed for this:

- Result: `codeParser.evaluate(code, thisValue)` returns the value of the `return` statement that ends the script, or
  `null`.
- Output: pass an object the script writes to, e.g. a `StringBuilder` or a `PrintWriter`, as a variable
  (`Variables.create().createVariable("out", writer, true)`, passed with
  `Parsers.createParserBuilder(settings).variables(...)`).
  The script calls its methods, so the host gets the output without the script using `System.out`.

## Checklist

- Parselets report errors and continue; they never throw.
- Nodes are immutable, contain no semantics, and list all children in text order.
- Handlers respect the context: no side effects unless `isExecuteSideEffects()`, a correct declared type in every
  run, `Value.indeterminate(type)` for unknown values.
- Handlers do not fail if values are not computed. Under static typing, this is the case in every analysis.
- Handlers call `completeIfTarget` for nodes that can be completed before they throw an error for them.
- Handlers evaluate child nodes with `ctx.evaluate(...)`. Every call checks the timeout (see
  [Concept](../../zenodot-core/docs/Concept.md#execution-limits)), so a handler that loops, e.g. over the elements of a collection, is
  limited as long as each iteration evaluates a node.
- Handlers that wait for something end when their thread is interrupted, because this is how a timeout or the host stops them.
- Zenodot reports the node class of every node an extension handles to the access listeners and in `getConstructs()`.
  What the handler does in Java code is not reported: an extension is trusted code. To let the host decide on details,
  e.g. which hierarchy node is referenced, call `ctx.beforeAccess(...)` with them. Member accesses through
  `ctx.accessMember(...)` are reported anyway.
- Test an extension in all three evaluation modes (`@EnumSource(EvaluationMode.class)`), for evaluation, errors and
  completion. Mixed typing only applies to expressions.
