# Zenodot: Introduction to the Core

This document shows how to build a language with the module `zenodot-core`, without the Java layer. It continues the
[Introduction](Introduction.md), which explains the main classes (`Grammar`, `Parser`, parselets, `Evaluator`) with a small
calculator. The core works the same way for Java, so the document also helps to understand the Java layer and extensions.

1. [The language](#1-the-language)
2. [Who gets the operand?](#2-who-gets-the-operand)
3. [Own parselets](#3-own-parselets)
4. [Tokens](#4-tokens)
5. [Errors in the text](#5-errors-in-the-text)
6. [Evaluation](#6-evaluation)
7. [Timeout and access listeners](#7-timeout-and-access-listeners)
8. [Completion](#8-completion)
9. [Extending a finished language](#9-extending-a-finished-language)
10. [Mistakes of a language author](#10-mistakes-of-a-language-author)
11. [If this is not enough](#11-if-this-is-not-enough)

## 1. The language

The example is a language for formulas with variables, conditions and functions of the application:

```
x = 2; y = x * 3; if(x < y; sqrt(y - x); x - y);
```

The result of a script is the value of its last statement, here `sqrt(6 - 2) = 2`. The grammar:

```java
GrammarBuilder builder = Grammar.builder()
    .trivia(TokenRules.whitespace())
    .tokens(StandardTokens.decimalNumbers(), StandardTokens.identifiers())
    .prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
    .prefix(StandardTokens.IDENTIFIER, Parselets.name())
    .prefix("(", Parselets.parentheses(")"))
    .prefix("-", OperatorParselets.prefix(SIGN))
    .prefix("if", FormulaTest::parseIf)
    .infix("(", CALL, Parselets.call(",", ")"))
    .infix("=", ASSIGNMENT, FormulaTest::parseAssignment)
    .infix("<", COMPARISON, OperatorParselets.binary())
    .infix("+", ADDITION, OperatorParselets.binary())
    .infix("-", ADDITION, OperatorParselets.binary())
    .infix("*", MULTIPLICATION, OperatorParselets.binary())
    .defaultStatement(Parselets.expressionStatement(";"));
Grammar grammar = builder.build();
```

The first four calls and `binary()` are known from the calculator of the introduction. New are:

- `Parselets.parentheses(")")` parses an expression and the closing parenthesis.
- `OperatorParselets.prefix(SIGN)` parses the operand of a sign, as in `-x`.
- `Parselets.call(",", ")")` parses the arguments of a function, as in `sqrt(x)`, and creates a `CallNode`.
- `parseIf` and `parseAssignment` are methods of the language, see [chapter 3](#3-own-parselets).
- `defaultStatement` defines what a statement looks like, see [below](#statements).

`-` and `(` are registered twice. This is no conflict: the prefix parselet is used where an expression starts, the infix parselet
after an expression. In `2 * (x + 1)`, an expression starts at the `(`, so the prefix parselet parses the parentheses. In
`sqrt(y - x)`, the `(` follows the expression `sqrt`, so the infix parselet parses the arguments of a call.

### Statements

**The prefix and infix parselets only describe expressions. A script is a sequence of statements, and `defaultStatement` tells the
parser how to read one.** The calculator of the introduction did not need this, because its text is a single expression.

At the beginning of each statement, `Parser.parseStatements` looks at the next token:

1. If a statement parselet is registered for this token, it parses the statement. The query language of the introduction does
   this with `statement("select", …)`.
2. Otherwise, the parser uses the default statement. Without one, it reports the error "Expected a statement, but found …".

The second case is needed because many statements have no keyword that tells what they are. `y = x * 3;` starts with a name, `(x);` with a
parenthesis and `3;` with a number. One could register a statement parselet for each token an expression can start with, but it would always be the
same one.

In the formula language, all statements are of this kind. `Parselets.expressionStatement(";")` returns a parselet that parses an
expression, expects a `;` after it, and creates an `ExpressionStatementNode`. Even `if` is no exception: it is registered with
`prefix`, so it is an expression and can be used within others, as in `z = if(x < y; x; y) + 1;`.

Java has both cases: `if`, `while` and `return` have statement parselets, and the default statement is a declaration (`int i = 0;`) or an
expression (`i++;`).

`Parser.parseStatements(grammar, "y = x * 3;")` creates this tree:

```
SequenceNode 'y = x * 3;'
  ExpressionStatementNode 'y = x * 3;'
    AssignmentNode 'y = x * 3'
      NameNode 'y'
      BinaryOperationNode 'x * 3'
        NameNode 'x'
        LiteralNode '3'
```

`Nodes.describe(root, text)` returns such a description. It is the first thing to look at when a language does not behave as
expected.

The complete example is the test `FormulaTest` in this module. It contains all examples of this document.

## 2. Who gets the operand?

**In `1 - 2 * 3`, both operators could take the `2`. The one with the higher binding power gets it.** The binding powers of the
language are constants:

```java
ASSIGNMENT = 10;  COMPARISON = 20;  ADDITION = 30;  MULTIPLICATION = 40;  SIGN = 50;  CALL = 60;
```

Only their order matters. The gaps leave room for operators that are added later.

An infix parselet gets its left operand and parses the right one with `parser.parseExpression(bindingPower)`. This method reads
an operand and then continues as long as the next operator binds *more strongly* than the given binding power. For
`1 - 2 * 3 - 4`, this means:

1. The first `-` (30) calls `parseExpression(30)` for its right operand. It reads the `2`.
2. The next operator is `*` (40). 40 is greater than 30, so it takes the `2` as its left operand and parses the `3`.
3. The next operator is `-` (30). 30 is not greater than 30, so the right operand of the first `-` ends here. It is `2 * 3`.
4. The second `-` gets everything so far, `1 - 2 * 3`, as its left operand. The result is `(1 - 2 * 3) - 4`, i.e. -9.

**Operators with the same binding power** are therefore grouped from the left. That is right for `-`, but not for assignments:
`a = b = 5` must mean `a = (b = 5)`. A parselet that wants this parses its right operand with `bindingPower - 1`. Then a second
`=` (10) is greater than 9 and belongs to the right operand.

**Signs** have only one operand, and the number says where it ends. In `-2 + 3`, it must end before the `+`. So `SIGN` is higher
than all binary operators. With `OperatorParselets.prefix(0)`, the text would mean `-(2 + 3)`.

## 3. Own parselets

### `if`

**For syntax that `Parselets` does not offer, the language writes a parselet itself.** `if(x < y; sqrt(y - x); x - y)` looks like a call, but
its arguments are separated by `;`, and `if` is a keyword:

```java
private static Node parseIf(Parser parser, Token token) {
    parser.expect("(");
    List<Node> arguments = Parselets.parseList(parser, ";", ")");
    NameNode callee = new NameNode(token.getStart(), token.getEnd(), token.getText());
    return new CallNode(token.getStart(), parser.getPosition(), callee, arguments);
}
```

- A prefix parselet gets the `parser` and the `token` it is registered for, here `if`. The parser has already read this token.
- `expect("(")` reads the opening parenthesis, or reports an error if something else follows.
- `Parselets.parseList` parses expressions separated by `;`, up to and including the closing parenthesis.
- The result is a `CallNode`, as for `sqrt(x)`. Its callee is the name `if`. `parser.getPosition()` is the end of what has been read so
  far, i.e. the position after the `)`.

### Assignment

**`OperatorParselets` creates parselets for ordinary operators. If the operands have to be checked, the language writes the
parselet itself.** An assignment looks like an operator, but only a variable can get a value: `5 = 3` is an error.

```java
private static Node parseAssignment(Parser parser, Node left, Token token, int bindingPower) {
    if (!(left instanceof NameNode || left instanceof ErrorNode)) {
        parser.reportError(left.getStart(), left.getEnd(), "Only a variable can get a value");
    }
    Node value = parser.parseExpression(bindingPower - 1);
    return new AssignmentNode(left, value);
}
```

- `left` is the expression before the `=`, `token` is the `=` itself, which the parser has already read, and `bindingPower` is the
  value from the registration.
- `reportError` records an error for a part of the text. The method does not throw an exception, so the parselet continues and
  returns a node as usual.
- The parser inserts an `ErrorNode` where an expression is missing, and has already reported it. Without the check for it, `= 3;`
  would give two errors at the same place.

`AssignmentNode` is a class of the language:

```java
private static final class AssignmentNode extends AbstractNode
{
    private final Node variable;
    private final Node value;

    AssignmentNode(Node variable, Node value) {
        super(variable.getStart(), value.getEnd());
        this.variable = variable;
        this.value = value;
    }

    @Override
    public List<Node> getChildren() {
        return Arrays.asList(variable, value);
    }
}
```

`AbstractNode` stores the position in the text. `getChildren()` returns all child nodes in the order of the text. `Nodes` uses it to
walk through the tree, e.g. for [completion](#8-completion).

An alternative would be to use `binaryRightAssociative()` and to check the left operand during the evaluation. But then the user
would only see the error in `5 = 3` after the statements before it have been executed.

## 4. Tokens

The tokenizer only knows the token rules of the grammar. `tokens(…)` adds the rules for tokens without a fixed text, here numbers and
names. Symbols and keywords are tokens as well: `prefix("(", …)` creates a `TokenType` for `(` and a rule that matches exactly this
text, and then registers the parselet for this type. `infix` and `statement` do the same.

**The tokenizer always takes the longest token that matches.** This decides most cases:

- `1.5E-3` is one number, not the number `1.5` and something else.
- `iffy` is a name, although `if` is a keyword.
- If the language also had the operator `<=`, then `x<=3` would contain this operator and not `<` followed by `=`.

If several rules match the same length:

1. A symbol or keyword wins. So `if` is the keyword, although it could also be a name. Hence, `if` cannot be a variable.
2. Otherwise, the rule that was registered last wins.

The second rule allows an extension to read some names differently. Example: `ch5` is to be the fifth channel of a measurement
instead of a variable.

```java
TokenType channel = new TokenType("channel");
builder.tokens(TokenRules.pattern(channel, "ch[0-9]+"));
builder.prefix(channel, (parser, token) -> new ChannelNode(token));
```

`TokenRules.pattern` defines a token by a regular expression. `ch5` matches both this rule and the one for names, and the later one
wins. `ch5a` is still a name, because that is the longer match, and so is `chart`.

A token does not know its context: the tokenizer does not check whether a name or a number is possible at this place. This is the
task of the parselets.

## 5. Errors in the text

**A parselet does not need to handle errors to continue after them. It only says what it expects.** `Parser.expect(";")` reports an
error if something else follows, and does not consume it. The parselets in `Parselets` also skip wrong text within brackets:

| Text | Errors | What happens |
|---|---|---|
| `x = (1 + 2 3) * 4; y = ;` | "Expected ')', but found '3'"<br>"Expected an expression, but found ';'" | The `3` is skipped. The rest of the text is parsed as usual, so the second error is found, too. |
| `x = (1 + 2; y = 5;` | "Expected ')', but found ';'" | There is no `)`, so nothing is skipped. |
| `x = 2 y = 3;` | "Expected ';', but found 'y'" | A new statement starts at `y`. |

An own parselet gets the same behaviour with `expectOrSkipTo` for a single symbol and with `continueList` or
`Parselets.parseList` for lists. The [Extension Guide](ExtensionGuide.md#token-and-parselet) has a table of these methods.

**Several expectations at the same token become one error.** After the `1` in `if(x < y; 1`, both `;` and `)` are possible. The
parselet looks for one after the other, and the user sees "Expected ';' or ')'".

`ParseResult.getSyntaxErrors()` returns a list of `Diagnostic`s with a message and a position, i.e. an index in the text.
`TextPosition` converts it for the user:

```java
String text = "x = 2;\ny = x * ;";
Diagnostic error = Parser.parseStatements(grammar, text).getSyntaxErrors().get(0);
TextPosition.of(text, error.getStart());    // line 2, column 9
```

## 6. Evaluation

**The `Evaluator` knows for each node class a function that computes its value. The functions decide what the language means.** The
parser only knows that `x < y` is a `BinaryOperationNode`. An excerpt:

```java
Evaluator<Scope<Object>> evaluator = Evaluator.<Scope<Object>>builder()
    .on(NameNode.class, FormulaTest::evaluateName)
    .on(BinaryOperationNode.class, FormulaTest::evaluateBinaryOperation)
    .on(AssignmentNode.class, FormulaTest::evaluateAssignment)
    .on(CallNode.class, (node, scope, run) -> evaluateCall(node, scope, run, functions))
    // … and the other node classes
    .build();
```

`functions` is a `Map<String, DoubleUnaryOperator>`, with which the application provides functions such as `sqrt`. For `if`,
`evaluateCall` first evaluates the condition and then only one of the two values. That is possible because a function gets the
*nodes* of the arguments, not their values.

### Variables

A `Scope` contains variables and can have a parent. The application can use this to pass variables to a script without letting the
script change them:

```java
Scope<Object> applicationVariables = new Scope<>();
applicationVariables.declare("x", 1.0);
evaluator.evaluate(parseResult, applicationVariables.createChild());
```

`lookup` also searches the parent, so the script `y = x + 1; x = 3;` can read `x`. Whether the assignment changes the `x` of the
application is up to the language. The formula language only looks at its own scope:

```java
if (scope.isDeclaredLocally(name)) {
    scope.update(name, value);
} else {
    scope.declare(name, value);
}
```

So the script gets its own `x`, and that of the application is still 1. With `isDeclared` instead of `isDeclaredLocally`,
the script would change it, because `update` changes the variable where it has been declared.

`lookup` returns `null` for an unknown variable. If variables can also have the value `null`, `isDeclared` tells the difference.

### Errors

**The user should see where an error is. So the language throws an `EvaluationException` with the node that caused it.** The formula
language has numbers and truth values, but `1 + (2 < 3)` makes no sense. All operators and functions therefore get their operands
from this method:

```java
private static double evaluateNumber(Node node, Scope<Object> scope, EvaluationRun<Scope<Object>> run) throws EvaluationException {
    Object value = run.evaluate(node, scope);
    if (!(value instanceof Number)) {
        throw new EvaluationException(node, "Expected a number, but got " + value);
    }
    return ((Number) value).doubleValue();
}
```

A function of the application can fail as well. The core does not convert its exceptions, because it cannot tell an error of the
function from a bug in the language. The language can, since it calls the function:

```java
try {
    return function.applyAsDouble(argument);
} catch (RuntimeException e) {
    throw new EvaluationException(node, "'" + name + "' failed: " + e.getMessage(), e);
}
```

The `try` block contains nothing but this call. The argument has been evaluated before, so the errors in it keep their own position.

## 7. Timeout and access listeners

**The language only has to do something for access listeners. The timeout works without its help.** The application configures
both in the builder of the `Evaluator`:

```java
Evaluator<Scope<Object>> evaluator = createEvaluatorBuilder(functions)
    .timeout(Duration.ofSeconds(1))
    .tags(Tags.builder().tag("setVoltage", "device").build())
    .accessListener(access -> {
        if (access.getTags().contains("device") && (Double) access.getArguments().get(0) > 10) {
            throw new SecurityException("At most 10 V are allowed");
        }
    })
    .build();
```

`createEvaluatorBuilder` is the method of the example that registers the functions of the [previous chapter](#6-evaluation).

- **Timeout**: `run.evaluate` checks it before each node. If a function of the application blocks, e.g. because it waits for a
  device, its thread is interrupted. The run ends with an `ExecutionAbortedError`. The Javadoc of `RunGuard` lists what a timeout
  cannot stop.
- **Access listener**: the core does not know what an access is in a language. In the formula language, it is the call of a
  function. So `evaluateCall` announces each call before it happens:

  ```java
  run.beforeAccess(callee, name, AccessKind.CALL, null, new Object[]{ argument });
  ```

  The parameters are the node (for the position), what is accessed, the kind of the access, the object it is accessed on (none
  here), and the arguments. The listener above allows `setVoltage(5)`. For `setVoltage(12)`, it throws an exception, and the run
  ends with an `EvaluationException` before the function is called.

The tag connects both sides: the listener asks for "device" and does not need to know the names of all functions that belong to it.

## 8. Completion

**Completion parses the incomplete text and looks at the node at the caret.** The core provides the tree. What can be suggested
depends on the language:

```java
private static List<String> complete(String text, int caretPosition, Set<String> functionNames) {
    Node root = Parser.parseStatements(GRAMMAR, text, caretPosition).getRoot();
    List<Node> path = Nodes.getPathAt(root, caretPosition);
    Node node = path.get(path.size() - 1);
    if (!(node instanceof NameNode || node instanceof ErrorNode)) {
        return Collections.emptyList();
    }
    String typedText = text.substring(node.getStart(), caretPosition);
    Set<String> names = new TreeSet<>(functionNames);
    Nodes.visit(root, assignment -> {
        if (assignment instanceof AssignmentNode && assignment.getEnd() < caretPosition) {
            names.add(Nodes.getText(((AssignmentNode) assignment).variable, text));
        }
    });
    return names.stream().filter(name -> name.startsWith(typedText)).collect(Collectors.toList());
}
```

1. **Parse** with the position of the caret. The errors do not matter here, because the tree also contains what comes after
   an error.
2. **Find the node**: `Nodes.getPathAt` returns the nodes at the caret, from the root to the innermost one.
   - A `NameNode`: the user is typing a name. The text up to the caret is its beginning.
   - An `ErrorNode`: an expression is missing, and nothing has been typed yet. The parser creates this node at the caret because it
     knows its position.
   - Any other node: no name can be entered here.
3. **Collect the names**: the functions and all variables that are assigned before the caret. `Nodes.visit` calls the given function
   for each node of the tree. The comparison `<` excludes the assignment the user is typing: in `radius = r|`, `radius` is not known
   yet.

| Text (the caret is `¦`) | Node | Suggestions |
|---|---|---|
| `radius = 2; x = rad¦` | `NameNode` | `radius` |
| `radius = 2; x = ¦` | `ErrorNode` | `radius`, `sqrt` |
| `radius = 2; x = r¦ * 3; y = 4;` | `NameNode` | `radius` |
| `radius = 2; radius ¦` | another node | none, because only an operator can follow |

## 9. Extending a finished language

**A `Grammar` cannot be changed, but `toBuilder()` returns a builder with all of its content.** An extension adds its syntax there and
builds a new grammar. Extensions of the Java layer work the same way.

Example: an application needs a statement `print x * 3;`. There may already be scripts with a variable called `print`, and they must
still work. So `print` becomes a *contextual keyword*:

```java
GrammarBuilder builder = grammar.toBuilder();
builder.statement(builder.contextualKeyword("print"), FormulaTest::parsePrint);
Grammar extendedGrammar = builder.build();
```

```java
private static Node parsePrint(Parser parser) {
    Token print = parser.next();
    if (!parser.isAt(StandardTokens.IDENTIFIER) && !parser.isAt(StandardTokens.DECIMAL_NUMBER)) {
        return null;
    }
    Node expression = parser.parseExpression();
    parser.expect(";");
    return new PrintNode(print.getStart(), parser.getPosition(), expression);
}
```

- `next` reads the word `print`. A statement parselet has to do this itself.
- `isAt` looks at the next token without reading it. After a variable, there can never be a name or a number. So if there is one,
  `print` is the new statement.
- Otherwise, the parselet *declines* by returning `null`. The parser goes back to `print` and parses the statement as if there were
  no extension: `print = 5;` and `print - 1;` still work.

The condition is deliberately strict. `print -1;` could mean both, and existing scripts are more important here. Whoever wants to print
a negative number has to write `print 0 - 1;`.

Besides the syntax, the extension needs a function for the new node, registered with `on(PrintNode.class, …)`.

**If a token already has a parselet, a new one is asked first, and the old one if the new one declines.** So an extension can also
add a case to an existing expression. Example: `pi` becomes a constant, and all other names remain variables:

```java
builder.prefix(StandardTokens.IDENTIFIER, (parser, token) -> token.getText().equals("pi")
    ? new LiteralNode(token.getStart(), token.getEnd(), token.getText(), Math.PI)
    : null);
```

In `pi * x`, the new parselet creates a `LiteralNode` for `pi`, which the evaluator already knows. It declines `x`, so the old
parselet, `Parselets.name()`, creates a `NameNode`. In contrast to `print`, `pi` can no longer be a variable: `pi = 3;` is now the
error "Only a variable can get a value".

For infix parselets, the old one is only asked if both have the same binding power. Otherwise, the new parselet replaces the old one.

## 10. Mistakes of a language author

**A bug in a language is not reported as an error in the text, but as an `IllegalStateException`**, because the user who wrote the text
cannot fix it.

| Mistake | Detected |
|---|---|
| A parselet is registered for names, but `tokens(…)` is not called for them. | in `GrammarBuilder.build()` |
| A parselet looks for a symbol such as `->` that is not registered. | when the parselet is called |
| A parselet is registered for the text of a contextual keyword instead of its token type. | when it is registered |
| There is no function for a node class. | when such a node is evaluated |

The parselets from `Parselets` register their symbols themselves. An own parselet needs `builder.symbol("->")` for symbols that it
only uses inside. `parseIf` does not need this, because `(`, `)` and `;` are registered by other parselets.

Some mistakes are not detected:

- **A forgotten keyword**: a statement `copy x to y;` also works if `to` is not registered, because `expect("to")` compares the text,
  and `to` can be read as a name. But then `to` is not reserved: `copy to to y;` is valid, too. The core cannot report this, because
  Java uses it on purpose, e.g. for `record`, which can also be a name.
- **A missing child**: if `getChildren()` of a node does not return a child, the text is still evaluated correctly. But completion
  does not find the node at the caret.
- **A wrong binding power**: `Nodes.describe` shows how a text has been grouped. One test per pair of neighbouring levels is enough
  to find such mistakes, e.g. for `1 + 2 * 3` and `2 * 3 + 1`.

It is also worth testing a language with wrong texts: does each text give exactly the errors a user would expect? This is how the
check for `ErrorNode` got into the [assignment](#assignment).

## 11. If this is not enough

The core has more tools for special cases. Most languages do not need them:

| Problem | Solution | Details |
|---|---|---|
| Only after reading more text, it is clear what it means. | `Parser.mark` and `reset` go back to an earlier position. | [Architecture](Architecture.md#looking-ahead-and-reading-differently) |
| The same characters must be split differently at one place. | A `TokenContext` with other token rules. | [Architecture](Architecture.md#looking-ahead-and-reading-differently) |
| A construct is not allowed in a part of an expression. | A `ParseRestriction`. | [Architecture](Architecture.md#pratt-parsing) |
| A part of the text does not consist of tokens. | The parselet reads the characters itself. | [Extension Guide](ExtensionGuide.md#syntax-with-raw-characters-the-custom-hierarchy) |
