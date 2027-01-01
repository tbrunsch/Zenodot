# Zenodot: Introduction

Zenodot parses, checks, completes and executes Java expressions and Java code at runtime. This document is for developers who
want to understand, extend or change Zenodot. It explains the main classes, what each of them is responsible for, and why it
was built this way. It needs no knowledge about parsers.

1. [Overview](#1-overview)
2. [The core](#2-the-core-zenodot-core): from text to a syntax tree
3. [The Java layer](#3-the-java-layer-zenodot-java): from the syntax tree to a result
4. [The way of a method call](#4-the-way-of-a-method-call) through all classes
5. [Extensions](#5-extensions)

The [Introduction to the Core](IntroductionCore.md) shows in more depth how to build a language with the core, the
[Introduction to the Java Layer](IntroductionJava.md) how Java code is checked, executed and completed. The
[Introduction to Security](IntroductionSecurity.md) shows how to protect an application against harmful scripts. The
[Architecture](Architecture.md) describes the details, and the [Extension Guide](ExtensionGuide.md) shows step by step
how to write an extension. The [Instructions for AI Agents](AgentInstructions.md) are a text for agents that write scripts,
and the [report](ScriptReport.md) shows how well this works.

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

The complete example is the test `ChannelScriptTest` in this module, which also checks what this document says about running such
scripts. The tests of other examples are named where the examples are explained.

### Three layers

**The core knows no Java, and the Java layer knows no extensions.**

```mermaid
flowchart BT
    core["<b>Core</b><br/>zenodot-core<br/><i>parser, syntax tree, errors, timeout, access listeners</i>"]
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
| `Evaluator` | evaluates the tree of a small language ([not used by the Java layer](#why-the-java-layer-has-its-own-interpreter)) |
| `Scope` | the variables of a script |
| `RunGuard` | ends a run after a timeout or if it is cancelled |
| `AccessListener`, `Tags` | let the application see what a script accesses, ask the user and deny it |

### A small language

This section builds a calculator for texts such as `1 + 2 * x` with the core alone. First, the grammar:

```java
Grammar grammar = Grammar.builder()
    .trivia(TokenRules.whitespace())
    .tokens(StandardTokens.decimalNumbers(), StandardTokens.identifiers())
    .prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
    .prefix(StandardTokens.IDENTIFIER, Parselets.name())
    .infix("+", 10, OperatorParselets.binary())
    .infix("*", 20, OperatorParselets.binary())
    .build();
```

The first two calls tell the `Tokenizer` how to split the text:

- `trivia` defines what is skipped between two tokens, here whitespace. Comments would be registered here, too.
- `tokens` defines the tokens without a fixed text: numbers and names (*identifiers*). Symbols such as `+` need no such rule,
  because `infix("+", …)` registers them.

The other calls tell the `Parser` what to do with a token. The functions they register are called *parselets*, i.e. small parsers:

- `prefix` registers a parselet for a token that starts an expression. `Parselets.literal` creates a `LiteralNode` and converts
  the text of the token to its value, here with `Double.parseDouble`. `Parselets.name` creates a `NameNode`.
- `infix` registers a parselet for a token that continues an expression. `OperatorParselets.binary` parses the operand on the
  right and creates a `BinaryOperationNode` with both operands. The number is the *binding power*: `*` (20) binds stronger than
  `+` (10), so in `1 + 2 * x`, it gets the `2`.

`Parser.parseExpression(grammar, "1 + 2 * x")` creates this tree:

```
BinaryOperationNode '1 + 2 * x'
  LiteralNode '1'
  BinaryOperationNode '2 * x'
    LiteralNode '2'
    NameNode 'x'
```

The tree has no meaning yet. The `Evaluator` adds it, with one function per node class:

```java
Evaluator<Scope<Object>> evaluator = Evaluator.<Scope<Object>>builder()
    .on(LiteralNode.class, (node, scope, run) -> node.getValue())
    .on(NameNode.class, (node, scope, run) -> {
        if (!scope.isDeclared(node.getName())) {
            throw new EvaluationException(node, "Unknown variable '" + node.getName() + "'");
        }
        return scope.lookup(node.getName());
    })
    .on(BinaryOperationNode.class, (node, scope, run) -> NumericOperations.arithmetic(node.getOperator(),
        run.evaluate(node.getLeft(), scope), run.evaluate(node.getRight(), scope)))
    .build();

Scope<Object> variables = new Scope<>();
variables.declare("x", 3.0);
Object result = evaluator.evaluate(Parser.parseExpression(grammar, "1 + 2 * x"), variables);    // 7.0
```

Each function gets three arguments:

- `node`: the node to evaluate.
- `scope`: the variables. A `Scope` maps names to values and can have a parent scope, e.g. for the variables outside of a block.
  The `Evaluator` only passes this object on, so a language can use a class of its own instead.
- `run`: the current evaluation. A function evaluates child nodes with `run.evaluate`, which also checks the
  [timeout](#timeout-and-access-listeners).

If something is wrong, a function throws an `EvaluationException` with the node, so that the application knows the position. For
`1 + y`, it is "Unknown variable 'y'" at position 4. Errors in the syntax are found before: `ParseResult.hasSyntaxErrors()` tells
whether there are any, and the `Evaluator` refuses to evaluate such a text.

`NumericOperations.arithmetic` calculates with numbers of different types as Java does.

The complete example is `CalculatorTest`.

### Syntax is registered per token

**A `Grammar` is a table: for each token, it contains the parselet that parses what the token starts or continues.** There are
three kinds:

| Interface | Called for a token that … | Examples in Java |
|---|---|---|
| `PrefixParselet` | starts an expression | a name, `(`, `new` |
| `InfixParselet` | continues an expression, whose tree it gets | `.`, `+`, `? :` |
| `StatementParselet` | starts a statement | `for`, `if`, `return` |

A parselet gets the `Parser`. With it, it reads further tokens (`next()`, `accept(")")`, `expect(";")`) and parses parts of the
text (`parseExpression()`, `parseStatement()`), and it returns a `Node`. For `1 + 2`, the parser calls the prefix parselet of
the number, which returns a `LiteralNode`. Then it calls the infix parselet of `+` with that node. This parselet parses the `2`
and returns a `BinaryOperationNode`.

The binding powers of Java's operators are constants in `JavaGrammar`. They are 10 apart, so there is room for new operators in
between.

The alternative would be a tool such as ANTLR, which generates the parser from a grammar file. But the syntax of a generated
parser is fixed when Zenodot is built, whereas extensions are only known when the application runs. For each combination of
extensions, somebody would have to merge the grammar files and generate a parser. With a table, an extension just adds its
parselets.

### Languages that do not look like Java

**The core only contains parselets that many languages need: literals, names, parentheses, calls, operators, and expressions as
statements.** It has none for loops, blocks or declarations. Those of Java are in the Java layer, and each other language brings
its own. This is no disadvantage compared to built-in ones, because a parselet is just a function that uses the public methods of
`Parser`.

As an example, we extend the calculator from [above](#a-small-language) by a query:

```
select name from channels where rate > 100
```

The condition `rate > 100` is an expression. The calculator already has parselets for names and numbers, and `>` is one more
operator. `name` and `channels` are different: a column or a table is always a name, so `select name > 200 from channels` must be
an error. Hence, only the condition is parsed with `parseExpression()`, and the two names with a method of the language itself.
`select` needs a parselet of its own. It is a `StatementParselet`, written as a method, too:

```java
private static Node parseSelect(Parser parser) {
    Token select = parser.next();                         // "select"
    Node result = parseName(parser, "a column name");     // "name"
    parser.expectOrSkipTo("from");
    Node source = parseName(parser, "a table name");      // "channels"
    Node condition = parser.accept("where")
        ? parser.parseExpression()                        // "rate > 100"
        : null;
    return new SelectNode(select.getStart(), parser.getPosition(), result, source, condition);
}

private static Node parseName(Parser parser, String description) {
    Token name = parser.expect(StandardTokens.IDENTIFIER, description);
    return new NameNode(name.getStart(), name.getEnd(), name.getText());
}
```

`expect` reads a token of the given type, here any name, or reports an error if something else comes next. The description is for
the error message. `expectOrSkipTo` reads `from`. If something else comes first, it reports an error and skips the text before
`from`, so that the rest of the query is parsed as usual: for `select name > 200 from channels`, the only error is "Expected
'from', but found '>'". `accept` reads `where` if it is there, and returns whether it was.
The method reads `select` itself, because the parser leaves the first token of a statement to the parselet. Prefix and infix
parselets get their token as a parameter instead. `SelectNode` is a class of the new language. It only stores its position and its
three parts, and returns the parts in `getChildren()`.

The parselet is registered in the grammar like all others. `Grammar.builder()` returns a `GrammarBuilder`; the calculator
called its methods in a chain:

```java
GrammarBuilder builder = Grammar.builder()
    // as in the calculator
    .trivia(TokenRules.whitespace())
    .tokens(StandardTokens.decimalNumbers(), StandardTokens.identifiers())
    .prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
    .prefix(StandardTokens.IDENTIFIER, Parselets.name())
    // new
    .infix(">", 5, OperatorParselets.binary())
    .statement("select", QueryTest::parseSelect);
builder.symbol("from");
builder.symbol("where");
Grammar grammar = builder.build();
```

`statement("select", …)` makes `select` a keyword. `from` and `where` have no parselets, because they neither start nor continue
anything on their own. `symbol` makes them keywords, so that the tokenizer does not take them for names. It is not part of the
chain because it returns the `TokenType` of the keyword instead of the builder. Here, the type is not needed.

`Parser.parseStatements(grammar, "select name from channels where rate > 100")` now creates this tree. The root is a
`SequenceNode` with all statements of the text, here only one:

```
SequenceNode 'select name from channels where rate > 100'
  SelectNode 'select name from channels where rate > 100'
    NameNode 'name'
    NameNode 'channels'
    BinaryOperationNode 'rate > 100'
      NameNode 'rate'
      LiteralNode '100'
```

To execute the query, the `Evaluator` would need a function for `SelectNode`, registered with `on(SelectNode.class, …)`.

The complete example is `QueryTest`.

A statement is simply a part of the text that is not an operand. A language without statements does not register any and is parsed
with `Parser.parseExpression`.

### Whitespace

**Whitespace is skipped before each token, but it is not lost: each token knows its position in the text.** If new syntax
depends on whitespace, there are several ways:

- **To separate words**: nothing to do. In `unit meter`, the tokenizer finds two names, in `unitmeter` one. Keywords behave the
  same way: `iffy` is a name, not an `if`.
- **Whitespace must or must not be there**: the parselet compares positions. An extension that accepts `5km`, but not `5 km`,
  checks `left.getEnd() == unit.getStart()` and otherwise declines (see
  [below](#several-parselets-for-one-token)).
- **Whitespace is part of the content**: the parselet reads the characters itself, with `getText()` and `setPosition()` of the
  parser. The extension `custom-hierarchy-v2` does this for names with spaces, as in `[Excel Importer#Activity]`.
- **Whitespace has a meaning in the whole language**, e.g. a line break ends a statement: the grammar of this language only
  declares spaces and tabs as trivia. Then `"\n"` is a symbol like `";"`. An extension of Java cannot do this, because it can add
  trivia, but not remove any.

There is no ready-made support for blocks that are defined by their indentation, as in Python. Parselets would have to compare
the positions of the lines themselves.

The test `WhitespaceTest` contains the examples with `5km` and with line breaks.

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

A wrong token should not cause errors in the text after it. In `f(x y, z); g();`, the parser therefore only skips the `y`
(`Parser.continueList`) and continues with the argument `z`. If the `)` is missing, as in `f(x; g();`, it skips nothing, because the
`;` comes first.

For completion, the parser also gets the position of the caret. If nothing has been typed there yet, as in `f(|)`, it creates an
empty node at the caret, so that there is something to complete.

### Timeout and access listeners

Both are part of the core, because every language that runs foreign scripts needs them.

- **`RunGuard`**: when the timeout of a run is exceeded, a watchdog thread marks the run as stopped and interrupts its
  thread. The run ends with an `ExecutionAbortedError` before it evaluates the next node. The interrupt is needed for functions that
  block, e.g. because they wait for a device. Running each script in a thread of its own would also free the application if a
  function ignores interrupts. But the function would go on in the background, and scripts could not call code that must run in a
  certain thread, e.g. that of the user interface.
- **`AccessListener`**: before a script accesses something, e.g. calls a function, the run calls the listeners of the
  application. A listener denies the access by throwing an exception, which ends the run. The core does not know what can be
  accessed; in the Java layer, it is methods, constructors and fields.

An application rarely wants to decide about single methods. Therefore, it can assign **`Tags`** such as "measurement" or "file
access" to them, and the listener only looks at the tags. A fixed list of forbidden classes would have been simpler, but each
application has other things to protect.

### Why the Java layer has its own interpreter

**The `Evaluator` can only execute a tree. Java also needs a check before the execution, and completion.** The `Evaluator` is meant
for small languages like the calculator: there is only one kind of run, and the result of a node is any object. If the text
contains an unknown name, this shows up when the evaluation gets there.

The `Interpreter` of the Java layer needs more for each node: the type of the result even if its value is unknown, the type
that is expected at this place, whether methods may be called, and whether the node is the one to complete. A small language
would have to deal with all of this without needing it. Conversely, the `Evaluator` would save the Java layer little: it is
essentially a map from node classes to functions.

The parts that are worth sharing are separate classes, and both use them: `RunGuard`, `AccessListener`, `Tags` and `Scope`.

## 3. The Java layer (`zenodot-java`)

| Class | Responsibility |
|---|---|
| `Parsers`, `CodeParser`, `ExpressionParser` | the API: evaluate, compile and complete a text |
| `ParserSettings` | what the application has configured: imports, timeout, listeners, extensions |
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
`ResolverConfiguration`. So there is a single place that every node passes. There, the `RunGuard` is checked,
and therefore a timeout applies to loops, recursive methods, lambdas and extensions, without any of them doing something for it.
The script `while (true) { }` ends with an `ExecutionAbortedException`, which it cannot catch. A Java method that blocks is
interrupted.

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
constructor, or reads or writes a field, the context calls the access listeners. In the example, they see `iterator()` of the list, which the loop
calls, and then `Channel.getName()` and `String.startsWith(String)` for each channel.

Listeners only see what the script itself accesses, not what the called Java methods do. Hence, they are one layer of protection, but no sandbox. The
[Introduction to Security](IntroductionSecurity.md) explains this.

## 4. The way of a method call

This is what happens with `channel.getName()` in the example:

1. **Tokens**: the `Tokenizer` returns `channel`, `.`, `getName`, `(` and `)`.
2. **Tree**: the `Parser` calls the prefix parselet for names, which creates a `NameNode`. The infix parselet of `.`
   (`JavaGrammar.parseDot`) gets it, reads the rest and creates a `MethodCallNode`:

   ```
   MethodCallNode 'channel.getName()'
     target:     NameNode 'channel'
     name:       NameNode 'getName'
     arguments:  (none)
   ```
3. **Analysis**: the `Interpreter` starts a run. `Context.evaluate` checks the guard and calls the handler for
   `MethodCallNode`, which lets the context evaluate the target. The handler for names finds the variable `channel` and returns an
   unknown `Value` of type `Channel`.
4. **Resolution**: `Members` looks for the methods `getName` of `Channel` and selects the one that matches the arguments. If
   there is none, this is a semantic error. The result is an unknown `Value` of type `String`.
5. **Execution**: a second run goes the same way, but now the value of `channel` is a real object. The context calls the
   `AccessListener`s with the method and the object. If none of them objects, the method is called by reflection, and the
   result is a `Value` with the string "A1".

## 5. Extensions

**An extension uses the same builders as Java itself.** It implements `ZenodotExtension` with a single method, which gets the
`GrammarBuilder` for the syntax and the `ResolverBuilder` for the meaning. `JavaGrammar` registers the parselet
of the dot like this, where `builder` is the `GrammarBuilder` for the grammar of Java:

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
