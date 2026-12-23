# Zenodot v2: Introduction

Zenodot parses, checks, completes and executes Java expressions and Java code at runtime. This document explains the ideas
behind it, and why it was built this way. It needs no knowledge about parsers or about Zenodot 1.

The [Architecture](Architecture.md) describes the implementation in detail, and the [Extension Guide](ExtensionGuide.md)
shows how to extend it.

## The example

An application has a list of channels and lets a script count those whose name starts with "A":

```java
int count = 0;
for (var channel : channels) {
    if (channel.getName().startsWith("A")) { count++; }
}
return count;
```

The application passes the list as a variable with the type `List<Channel>` and evaluates the script:

```java
Variables variables = Variables.create()
    .createVariable("channels", JavaTypes.parameterized(List.class, Channel.class), channels, true);
CodeParser parser = Parsers.createParserBuilder(ParserSettingsBuilder.create().build())
    .variables(variables)
    .createCodeParser();
Object count = parser.evaluate(script);
```

`IntroductionTest` contains this example and checks what this document says about it.

## Three layers

**The core knows no Java, the Java layer knows no extensions.**

```mermaid
flowchart BT
    core["<b>Core</b><br/>zenodot-core<br/><i>parser, syntax tree, errors, limits, access listeners</i>"]
    java["<b>Java</b><br/>zenodot-java, zenodot-java-types<br/><i>Java syntax, types, execution, completion, API</i>"]
    extensions["<b>Extensions</b><br/>e.g. custom-hierarchy-v2<br/><i>additional syntax and completions</i>"]
    java --> core
    extensions --> java
```

Applications use the Java layer. The core alone is enough for a small language of its own, such as a calculator. A parser
only for Java would have been less code, but every new syntax would have to be built into it.

## From text to result

### The parser knows no types and no values

The parser turns the text into a syntax tree. It only looks at the form of the text. For `channel.getName()`, it creates
a method call with the target `channel` and the name `getName`. Whether `channel` is a variable, a class or a package, and
whether the method exists, is decided in a second step, the *run* over the tree.

```mermaid
flowchart LR
    text["text"] --> parser["parser"] --> tree["syntax tree"] --> run["run"] --> result["value, completions<br/>or errors"]
```

Zenodot 1 did both at once: it looked up methods and their types while parsing. That does not work for code. For instance, a
script can call a method that it declares further down, so the parser cannot know it yet.

### Syntax is registered per token

A grammar is a table: for each token, it contains a function that parses what the token starts or continues. These functions
are called *parselets*, and there are three kinds:

| Kind | Called for a token that … | Examples |
|---|---|---|
| prefix | starts an expression | a name, `(`, `new` |
| infix | continues an expression | `.`, `+`, `? :` |
| statement | starts a statement | `for`, `if`, `return` |

Each infix parselet has a number, its *binding power*. In `1 + 2 * 3`, the `*` has a higher one than the `+`, so it gets the
`2`. This technique is called Pratt parsing. The alternative is a tool such as ANTLR, which generates the parser from a
grammar file. An extension cannot add syntax to a generated parser at runtime, but it can add a parselet to a table.

If several parselets are registered for a token, the last one comes first. It can decline, and then the next one gets its
turn. So an extension can use a word like `unit` as a keyword, and `int unit = 1;` remains valid.

### The parser does not stop at errors

If something is missing, the parser records an error, puts an empty node into the tree and continues. There are two reasons:

- While a user is typing, the text is almost always incomplete. Completion after `channel.get` needs the declaration of
  `channel`, although the rest of the script has errors.
- An exception lists all errors that were found. If the script contains the typo `getNam` and ends with `return count +;`,
  it reports both, so nobody has to fix one error to see the next.

## Running a script

### The same code checks, executes and completes

For each kind of node, there is one *handler*, e.g. one for method calls. A run calls the handlers of the tree, and a
*policy* tells them what to compute:

| Run | Purpose | Calls methods | Result |
|---|---|---|---|
| Analysis | find errors before anything happens | no | types |
| Execution | run the script | yes | values |
| Completion | find out what fits at the caret | no | suggestions |

(In expressions, the policy also depends on the evaluation mode, see below.) With a separate type checker, the rules of Java
would exist twice, and the two versions would sooner or later disagree. The price is that a handler must be able to work
with a value of which only the type is known.

### Code is checked completely before it runs

With the typo `getNam`, the script is rejected with "Unknown method 'getNam'" before its first statement is executed.
Otherwise, a script could stop halfway and leave its work half done.

For this, Zenodot infers types as Java does: `channels` is a `List<Channel>`, so `channel` is a `Channel` although it is
declared with `var`. In contrast to Java, an unknown type argument is no error. If the variable is only declared as `List`,
its elements can be assigned to a `Channel` without a cast, and the type is checked at runtime.

Expressions, e.g. in a debugger, can also be evaluated with *dynamic typing*, which uses the types of the current values and
has no check in advance, or with *mixed typing*, the default for expressions, which checks in advance, but with the types of
the values that are known without calling a method.

## Extensions

**Extensions use the same builders as Java itself.** The Java layer registers the parselet of the dot like this:

```java
builder.infix(".", MEMBER_ACCESS, JavaGrammar::parseDot);
```

An extension that adds `?.` for a target that may be `null` does the same, and adds a handler for its node:

```java
grammar.infix(safeNavigation, JavaGrammar.MEMBER_ACCESS, SafeNavigationExtension::parse);
resolver.handler(SafeNavigationNode.class, SafeNavigationExtension::evaluate);
```

So an extension is not limited to a few places that somebody has foreseen. On the other hand, it must follow the rules for
handlers: respect the policy and cope with unknown values. The complete example is `SafeNavigationExtensionTest`.

## Control over scripts

A script can come from somebody the application does not trust, or from an AI agent.

### Every node is evaluated through one method

A handler never calls another handler directly. It asks the context to evaluate a node, and the context counts a step and
checks the time first. So a step limit and a timeout apply to loops, recursive methods, lambdas and extensions, without any
of them doing something for it. The script `while (true) { }` ends with an `ExecutionAbortedException`, which it cannot catch.
A Java method that blocks is not interrupted, because Zenodot only checks between the steps.

### Listeners see each access before it happens

Before a script calls a method or a constructor, or reads or writes a field, Zenodot calls the *access listeners* of the
application. In the example, they see `Channel.getName()` and `String.startsWith(String)` for each channel. A listener can
deny the access by throwing an exception, which ends the script.

An application rarely wants to decide about single methods. Therefore, it can give packages, classes and methods *tags*, e.g.
"measurement" or "file access". The listener then only asks for the tags. A list of forbidden classes in the parser would
have been simpler, but each application has other things to protect.

Listeners only see what the script itself accesses, not what the called Java methods do. Hence, an application should allow
what is harmless instead of forbidding what is dangerous.

## Where to go from here

- [Architecture](Architecture.md): how it is implemented
- [Extension Guide](ExtensionGuide.md): how to add syntax, completions and tags
- [Concept](../../zenodot-core/docs/Concept.md): which decisions were made, and why
