# Zenodot: Introduction

Zenodot parses, checks, completes and executes Java expressions and Java code at runtime. This document is for developers who
want to understand, extend or change Zenodot. It explains the main classes, what each of them is responsible for, and why it
was built this way. It needs no knowledge about parsers.

1. [Overview](#1-overview)
2. [The core](#2-the-core-zenodot-core): from text to a syntax tree
3. [The Java layer](#3-the-java-layer-zenodot-java): from the syntax tree to a result
4. [The way of a method call](#4-the-way-of-a-method-call) through all classes
5. [Extensions](#5-extensions)

The [Architecture](Architecture.md) describes the details, and the [Extension Guide](ExtensionGuide.md) shows step by step
how to write an extension.

## 1. Overview

### The example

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

The test `IntroductionTest` in this module contains the examples and checks what this document says about them.

### Three layers

**The core knows no Java, and the Java layer knows no extensions.**

```mermaid
flowchart BT
    core["<b>Core</b><br/>zenodot-core<br/><i>parser, syntax tree, errors, limits, access listeners</i>"]
    java["<b>Java</b><br/>zenodot-java, zenodot-java-types<br/><i>Java syntax, types, execution, completion, API</i>"]
    extensions["<b>Extensions</b><br/>e.g. custom-hierarchy-v2<br/><i>additional syntax and completions</i>"]
    java --> core
    extensions --> java
```

Applications use the Java layer. The core alone is enough for a small language of its own, such as a calculator. A parser only
for Java would have been less code, but every new syntax would have to be built into it.

### Two steps

**First, the text is parsed into a syntax tree. Then, a *run* goes over the tree and computes the result.**

```mermaid
flowchart LR
    subgraph core ["Core"]
        text["text"] --> tokenizer["Tokenizer"] --> parser["Parser"] --> tree["tree of Nodes"]
        grammar["Grammar"] -.-> tokenizer
        grammar -.-> parser
    end
    subgraph java ["Java layer"]
        tree --> interpreter["Interpreter<br/>starts a run"] --> context["Context<br/>evaluates a node"]
        context <--> handler["NodeHandler<br/>one per kind of node"]
        config["ResolverConfiguration"] -.-> context
    end
    handler --> result["value, completions<br/>or errors"]
```

The solid arrows show the way of a text, the dotted ones where the rules come from: the `Grammar` contains the syntax, the
`ResolverConfiguration` the meaning.

The parser only looks at the form of the text. For `channel.getName()`, it creates a method call with the target `channel` and
the name `getName`. Whether `channel` is a variable, a class or a package, and whether the method exists, is decided in the
run. The parser could not know it: a script may call a method that it declares further down, and the body of a loop is parsed
once, but executed many times or never.

## 2. The core (`zenodot-core`)

| Class | Responsibility |
|---|---|
| `Tokenizer`, `TokenRule` | split the text into words, numbers and symbols (*tokens*) and skip whitespace and comments |
| `Grammar`, `GrammarBuilder` | contain the token rules and, for each token, how to parse what follows |
| `Parser` | creates the syntax tree, reports errors |
| `Node` | a node of the syntax tree, with one class per kind, e.g. `BinaryOperationNode` |
| `Diagnostic` | an error with its position |
| `Evaluator` | evaluates the tree of a small language. The Java layer has its own `Interpreter` instead. |
| `ExecutionLimits`, `ExecutionBudget` | the limits for a run, and what is left of them |
| `AccessListener`, `Tags` | let the application see and deny what a script accesses |

### A language in 15 lines

A grammar for `+` and `*`, and an evaluator for it:

```java
Grammar grammar = Grammar.builder()
    .trivia(StandardTokens.whitespace())
    .tokens(StandardTokens.decimalNumbers())
    .prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
    .infix("+", 10, OperatorParselets.binary())
    .infix("*", 20, OperatorParselets.binary())
    .build();

Evaluator<Scope<Object>> evaluator = Evaluator.<Scope<Object>>builder()
    .on(LiteralNode.class, (node, scope, run) -> node.getValue())
    .on(BinaryOperationNode.class, (node, scope, run) -> NumericOperations.arithmetic(node.getOperator(),
        run.evaluate(node.getLeft(), scope), run.evaluate(node.getRight(), scope)))
    .build();

Object result = evaluator.evaluate(Parser.parseExpression(grammar, "1 + 2 * 3"), new Scope<>());    // 7.0
```

The parser creates this tree:

```
BinaryOperationNode '1 + 2 * 3'
  LiteralNode '1'
  BinaryOperationNode '2 * 3'
    LiteralNode '2'
    LiteralNode '3'
```

### Syntax is registered per token

**A `Grammar` is a table: for each token, it contains a function that parses what the token starts or continues.** These
functions are called *parselets* (small parsers). The name is not an official term, but common for this technique; it is used
e.g. in the article [Pratt Parsers: Expression Parsing Made
Easy](https://www.journal.stuffwithstuff.com/2011/03/19/pratt-parsers-expression-parsing-made-easy). There are three kinds:

| Interface | Called for a token that … | Examples in Java |
|---|---|---|
| `PrefixParselet` | starts an expression | a name, `(`, `new` |
| `InfixParselet` | continues an expression, whose tree it gets | `.`, `+`, `? :` |
| `StatementParselet` | starts a statement | `for`, `if`, `return` |

A parselet gets the `Parser`. With it, it reads further tokens (`next()`, `accept(")")`, `expect(";")`) and parses parts of the
text (`parseExpression()`, `parseStatement()`), and it returns a `Node`. For `1 + 2`, the parser calls the prefix parselet of
the number, which returns a `LiteralNode`. Then it calls the infix parselet of `+` with that node. This parselet parses the `2`
and returns a `BinaryOperationNode`.

Each infix parselet is registered with a number, its *binding power*. In `1 + 2 * 3`, the `*` (20) binds stronger than the `+`
(10), so it gets the `2`. The levels of Java are constants in `JavaGrammar`. They are 10 apart, so there is room for new
operators in between.

The alternative is a tool such as ANTLR, which generates the parser from a grammar file. An extension cannot add syntax to a
generated parser at runtime, but it can add a parselet to a table.

### Several parselets for one token

**A parselet can decline a text by returning `null`. Then the parser goes back and tries the next one.** The parselet that was
registered last comes first.

Example: an extension adds the statement `unit meter;`, which sets the unit of all following values. If `unit` became a keyword
like `for`, each script with a variable of that name would break, e.g. `int unit = 1; unit = 2;`. So the extension registers it
as a *contextual keyword* (`GrammarBuilder.contextualKeyword("unit")`). If a statement starts with `unit`, its parselet looks at
the next token:

- `unit meter;`: a name follows, so the parselet creates its node.
- `unit = 2;`: a `=` follows, so it returns `null`. The parser continues with the parselet for Java's statements, which
  creates an assignment.

In `int unit = 1;`, the statement starts with `int`, so the parselet is not even asked.

### The parser does not stop at errors

**If something is missing, the parser records a `Diagnostic`, puts an empty `ErrorNode` into the tree and continues.** Its
result is a `ParseResult` with the tree and all errors. There are two reasons:

- While a user is typing, the text is almost always incomplete. Completion after `channel.get` needs the declaration of
  `channel`, although the rest of the script has errors.
- An exception lists all errors that were found. If the script contains the typo `getNam` and ends with `return count +;`, it
  reports both, so nobody has to fix one error to see the next.

For completion, the parser also gets the position of the caret. If nothing has been typed there yet, as in `f(|)`, it creates an
empty node at the caret, so that there is something to complete.

### Limits and access listeners

Both are part of the core, because every language that runs foreign scripts needs them.

- **`ExecutionBudget`**: before a node is evaluated, the run takes a step from its budget. If the steps or the time are used up,
  it ends with an `ExecutionAbortedError`.
- **`AccessListener`**: before a script accesses something, e.g. calls a function, the run calls the listeners of the
  application. A listener denies the access by throwing an exception, which ends the run. The core does not know what can be
  accessed; in the Java layer, it is methods, constructors and fields.

An application rarely wants to decide about single methods. Therefore, it can assign **`Tags`** such as "measurement" or "file
access" to them, and the listener only asks for the tags. A fixed list of forbidden classes would have been simpler, but each
application has other things to protect.

## 3. The Java layer (`zenodot-java`)

| Class | Responsibility |
|---|---|
| `Parsers`, `CodeParser`, `ExpressionParser` | the API: evaluate, compile and complete a text |
| `ParserSettings` | what the application has configured: imports, limits, listeners, extensions |
| `JavaGrammar` | the grammar of Java: registers the parselets for all operators and statements |
| `Interpreter` | parses a text and starts the runs that a request needs |
| `NodeHandler` | the meaning of one kind of node, e.g. of a method call |
| `JavaHandlers` | registers the handlers for all Java nodes and contains many of them |
| `ResolverConfiguration` | the registered handlers and completion providers, those of Java and of the extensions |
| `Context` | what a handler gets: evaluates child nodes, knows the variables and what the run has to compute. Extensions see its interface `EvaluationContext`. |
| `Policy` | what a run computes: only types, or values as well, with or without side effects |
| `Value` | the result of a handler: an object with its type, or only the type |
| `JavaType` | a type with its type arguments, e.g. `List<Channel>` (`zenodot-java-types`) |
| `Members`, `Operators`, `Types` | Java's rules for fields and methods, for operators and for the names of types |
| `CompletionProvider` | suggestions for one kind of node |

### One handler per kind of node

**A `NodeHandler` gets a node and a context, and returns a `Value`.** This is the handler for `instanceof`, without the error
handling:

```java
private static Value instanceOf(InstanceOfNode node, Context ctx) {
    Value operand = ctx.evaluateObject(node.getOperand());
    Class<?> targetClass = Types.resolve(ctx, node.getType()).toClass();
    JavaType booleanType = JavaTypes.of(boolean.class);
    if (operand.isIndeterminate()) {
        return Value.indeterminate(booleanType);
    }
    return Value.of(targetClass.isInstance(operand.getObject()), booleanType);
}
```

The handler never calls the handler of its operand. It asks the context, and `Context.evaluate` finds the handler in the
`ResolverConfiguration`. So there is a single place that every node passes. There, a step is taken from the `ExecutionBudget`,
and therefore the limits apply to loops, recursive methods, lambdas and extensions, without any of them doing something for it.
The script `while (true) { }` ends with an `ExecutionAbortedException`, which it cannot catch. A Java method that blocks is not
interrupted, because the budget is only checked between the steps.

Handlers belong to node classes, not to parselets, because one parselet can create different nodes: after `(`, it is a cast, a
lambda or an expression in parentheses. Conversely, all binary operators create a `BinaryOperationNode`. There is only one
handler per node class. For `a.b`, it has to decide whether `a` is a package, a class or an object, and Java's rules for that
belong in one place.

### The same handlers check, execute and complete

**The `Interpreter` starts several kinds of runs, and the `Policy` of a run tells the handlers what to compute.**

| Run | Purpose | Calls methods | Result of a handler |
|---|---|---|---|
| Analysis | find errors before anything happens | no | a `Value` with a type, usually without an object |
| Execution | run the script | yes | a `Value` with a type and an object |
| Completion | find out what fits at the caret | no | the run ends at the caret with the suggestions |

(The table applies to code. In expressions, it also depends on the evaluation mode, see [below](#expressions).)

In an analysis, `channel.getName()` is a `String`, but nobody knows which one. Such a `Value` is *indeterminate*. The handler
above passes this on: the operand is unknown, so the result is an unknown `boolean`.

The alternative would be two methods per handler, one that determines types and one that executes. An execution could then never
see an unknown value, and handlers would need no case distinctions. But both need the same rules: which overload is called, which
conversion applies, what the type of the result is. These rules would exist twice and would sooner or later disagree. The price
of a single method is that a handler can forget to check for an unknown value. The compiler does not notice that, but
`Value.getObject()` throws an exception in this case, so it shows up in the first analysis.

### Code is checked completely before it runs

**`CodeParser.evaluate` starts an analysis first, and only a script without errors is executed.** With the typo `getNam`, the
script is rejected with "Unknown method 'getNam'" before its first statement runs. Otherwise, it could stop halfway and leave
its work half done.

For this, Zenodot infers types as Java does (`JavaType`, `TypeInference`): `channels` is a `List<Channel>`, so `channel` is a
`Channel` although it is declared with `var`. In contrast to Java, an unknown type argument is no error. If the variable is only
declared as `List`, its elements can be assigned to a `Channel` without a cast, and the type is checked at runtime.

What the analysis has found out, e.g. which overload a call refers to, is kept in a `ResolutionCache`. The execution uses it
again, also for each iteration of a loop. A `CompiledExpression` consists of the tree and this cache.

### Expressions

Single expressions, e.g. in a debugger, have an additional setting, the `EvaluationMode`:

- **Static typing**: as for code.
- **Dynamic typing**: uses the types of the current values and has no check in advance.
- **Mixed typing** (default): checks in advance, but with the types of all values that are known without calling a method. So it
  also finds members that only the class of the current object has.

### Completion

The completion run is an analysis that ends at the caret. The `Interpreter` determines the node at the caret, e.g. the name in
`channel.get|`. When a handler reaches this node, the context asks the `CompletionProvider`s registered for its class. Only the
handler knows what they need: that the name follows a `Channel`, and which type is expected there.

### Control over scripts

A script can come from somebody the application does not trust, or from an AI agent. Before a handler calls a method or a
constructor, or reads or writes a field, the context calls the access listeners. In the example, they see `Channel.getName()` and
`String.startsWith(String)` for each channel.

Listeners only see what the script itself accesses, not what the called Java methods do. Hence, an application should allow what
is harmless instead of forbidding what is dangerous.

## 4. The way of a method call

This is what happens with `channel.getName()` in the example:

1. **Tokens**: the `Tokenizer` returns `channel`, `.`, `getName`, `(` and `)`.
2. **Tree**: the `Parser` calls the prefix parselet for names, which creates a `NameNode`. The infix parselet of `.`
   (`JavaGrammar.parseDot`) gets it, reads the rest and creates a `MethodCallNode`:

   ```
   MethodCallNode 'channel.getName()'
     NameNode 'channel'
     NameNode 'getName'
   ```
3. **Analysis**: the `Interpreter` starts a run. `Context.evaluate` takes a step from the budget and calls the handler for
   `MethodCallNode`, which lets the context evaluate the target. The handler for names finds the variable `channel` and returns an
   unknown `Value` of type `Channel`.
4. **Resolution**: `Members` looks for the methods `getName` of `Channel` and selects the one that matches the arguments. If
   there is none, this is a semantic error. The result is an unknown `Value` of type `String`.
5. **Execution**: a second run goes the same way, but now the value of `channel` is a real object. The context calls the
   `AccessListener`s with the method and the object. If none of them objects, the method is called by reflection, and the
   result is a `Value` with the string "A1".

## 5. Extensions

**An extension uses the same builders as Java itself.** It implements `ZenodotExtension` with a single method, which gets the
`GrammarBuilder` for the syntax and the `ResolverBuilder` for the meaning. The Java layer registers the parselet of the dot like
this:

```java
builder.infix(".", MEMBER_ACCESS, JavaGrammar::parseDot);
```

An extension that adds `?.` for a target that may be `null` does the same, and adds a handler for its node:

```java
public void configure(GrammarBuilder grammar, ResolverBuilder resolver) {
    TokenType safeNavigation = grammar.symbol("?.", Character::isDigit);    // but not in "c ?.5 : 1"
    grammar.infix(safeNavigation, JavaGrammar.MEMBER_ACCESS, SafeNavigationExtension::parse);
    resolver.handler(SafeNavigationNode.class, SafeNavigationExtension::evaluate);
}
```

So an extension is not limited to a few places that somebody has foreseen. It can also change existing syntax: a parselet for an
existing token comes before the old one, and a handler can replace that of a Java node and call it for the cases it does not
change. On the other hand, it must follow the rules for handlers: no side effects in an analysis, and care with unknown values.

The complete example is `SafeNavigationExtensionTest`, and the [Extension Guide](ExtensionGuide.md) explains it step by step.
