# Zenodot v2: Extension Guide

How to extend Zenodot: tags, string literal completions, new syntax, and own DSLs. The structure behind it is
described in [Architecture](Architecture.md).

All examples are taken from tests, so they compile and work:

| Example | Test |
|---|---|
| Tags | `zenodot-java-tests/.../tests/v2/TagTest` |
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
  tags, tag relations and tag listeners.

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

## Tags

Mark constructs so that the application can warn, ask or block. Constructs are classes, fields, methods,
constructors, `PackageRef`s and node classes of extensions.

```java
.extension((grammar, resolver) -> resolver
	.tag(deleteAllMethod, "write access")
	.tagRelation("write access", "dangerous")
	.tagListener(access -> {
		if (access.getTags(true).contains("dangerous")) {
			throw new SecurityException("Access to " + access.getConstruct() + " denied");
		}
	}))
```

- `parser.getTaggedConstructs(text, code, thisValue)` lists the tagged constructs of a text with their source range,
  e.g. to underline them while the user types. Nothing is executed.
- A tag listener is called before each access during execution. An exception blocks the access; the evaluation fails
  with an `EvaluationException` whose cause is that exception. The script cannot catch it.
- Results carry the directly assigned tags. `parser.getTags().getEffectiveTags(tags)` and `access.getTags(true)` add
  the tags they belong to through `tagRelation`.
- Tags are inherited: a tag on a method applies to the methods overriding it, a tag on a class or interface to its
  subtypes.
- Limits: Zenodot only sees what appears in the text. Code inside called methods and calls via reflection are not
  covered. Tags are no security sandbox.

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
  Their values are only known if the evaluation mode evaluates them; without side effects, method calls are not
  evaluated.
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
	List<Node> arguments = parser.accept("(") ? Parselets.parseList(parser, ",", ")") : null;
	return new SafeNavigationNode(left.getStart(), parser.getPosition(), left, name, arguments);
}
```

- `grammar.symbol(text)` adds a fixed-text token. Fixed text wins over identifiers of the same length, and the
  longest token wins. The optional predicate forbids certain next characters, e.g. digits after `?.` or letters after
  a keyword.
- Binding powers decide precedence. `JavaGrammar` defines them, from `ASSIGNMENT` (10) to `MEMBER_ACCESS` (150). An
  infix parselet parses its right operand with `parser.parseExpression(bindingPower)` for left associativity and
  `bindingPower - 1` for right associativity; `OperatorParselets.binary()` and `binaryRightAssociative()` do that.
- A prefix parselet (`grammar.prefix(...)`) starts an expression, a statement parselet (`grammar.statement(...)`) a
  statement. A token can have a prefix and an infix parselet at the same time (`-` in Java).
- On errors, a parselet reports and continues: `parser.expect` reports a missing token and returns an empty token,
  `parser.parseExpression()` returns an `ErrorNode` for a missing expression. Never throw. The parser picks the
  leftmost error later.

### Node

```java
final class SafeNavigationNode extends AbstractNode
{
	private final Node			target;
	private final NameNode		name;
	private final List<Node>	arguments;	// null for a field access

	// constructor and getters

	@Override
	public List<Node> getChildren() {
		// target, name and arguments in the order of the text
	}
}
```

Nodes are immutable and contain no semantics. `getChildren()` must return all child nodes in the order of the text:
the completion target is found through it, so a name that is not a child cannot be completed.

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
	Class<?> resultClass = Primitives.wrap(member.getDeclaredClass());
	return ctx.createValue(targetIsNull ? null : member.getObject(), JavaTypes.of(resultClass));
}
```

The same handler runs in every run: analysis, execution and completion. The context tells it what to compute:

- Evaluate children with `ctx.evaluate(...)` or `ctx.evaluateObject(...)` (which rejects types, packages and void).
- `ctx.isEvaluateValues()`: whether values are computed. If not, or if a child value is `Value.INDETERMINATE`, return
  `Value.indeterminate(type)` or use `ctx.createValue(...)`, which does that for you. The declared type must always
  be right: completion and overload resolution depend on it.
- `ctx.isExecuteSideEffects()`: only then may the handler call methods, assign or change state.
- `ctx.typesOnly()` gives a context that computes no values, for parts that may not run (the member of a null target
  above, the branch of a condition that is not taken).
- `ctx.error(node, message)` creates the error to throw for a semantic error (a `NodeException`). API users receive it
  as `SemanticException`. Its position is the node's start.
- `ctx.accessMember(...)` does what `.` does in Java for an already evaluated target, including completion of the
  name. Other helpers: `lookupVariable`, `declareVariable`, `withNewScope`, `getThis`.

### Completion

The completion target is the innermost node at the caret that has a completion provider. A handler that reaches a
node which may be the target calls

```java
ctx.completeIfTarget(nameNode, qualifier, ctx.getExpectation());
```

before it reports an error for that node. If `nameNode` is the target, the run ends there with the completions of the
providers registered for its class. The `?.` handler does not need this call, because `accessMember` makes it.

For a node class of your own, register a provider:

```java
resolver.completionProvider(HierarchyNameNode.class, (node, request) -> ...);
```

The `CompletionRequest` gives the qualifier passed by the handler, the expectation, the text to complete and the
insertion range. The custom hierarchy passes the parent hierarchy node as qualifier and completes its children.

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

`zenodot-core` contains nothing Java-specific. A DSL builds its own grammar and evaluates the tree with its own
code; `CalculatorDslTest` does this for variables, `+ - * /`, `<`, assignments and `if(c;e1;e2)`:

```java
Grammar grammar = Grammar.builder()
	.trivia(StandardTokens.whitespace())
	.tokens(StandardTokens.identifiers(), StandardTokens.decimalNumbers())
	.prefix(StandardTokens.DECIMAL_NUMBER, Parselets.literal(Double::parseDouble))
	.prefix(StandardTokens.IDENTIFIER, Parselets.name())
	.prefix("(", Parselets.parentheses(")"))
	.prefix("-", OperatorParselets.prefix(30))
	.prefix("if", Parselets.call("(", ";", ")"))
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

`Evaluator` maps node classes to evaluation functions, `Scope` holds variables, and `NumericOperations` implements
arithmetic and comparisons with Java's numeric promotion. The parse result contains the syntax errors and the tree;
`Nodes.getPathAt(root, position)` gives the nodes at a position, e.g. for own completions.

## Script result and output

No extension is needed for this:

- Result: `parser.execute(code, thisValue)` returns the value of the `return` statement that ends the script, or
  `null`.
- Output: pass an object the script writes to, e.g. a `StringBuilder` or a `PrintWriter`, as a variable
  (`Variables.create().createVariable("out", writer, true)`, passed with
  `Parsers.createExpressionParserBuilder(settings).variables(...)`).
  The script calls its methods, so the host gets the output without the script using `System.out`.

## Checklist

- Parselets report errors and continue; they never throw.
- Nodes are immutable, contain no semantics, and list all children in text order.
- Handlers respect the context: no side effects unless `isExecuteSideEffects()`, a correct declared type in every
  run, `Value.INDETERMINATE` for unknown values.
- Handlers call `completeIfTarget` for nodes that can be completed before they throw an error for them.
- Handlers evaluate child nodes with `ctx.evaluate(...)`. Every call counts as a step for the execution limits (see
  [Concept](Concept.md#execution-limits)), so a handler that loops, e.g. over the elements of a collection, is
  limited as long as each iteration evaluates a node.
- Test an extension in all three evaluation modes (`@EnumSource(EvaluationMode.class)`), for evaluation, errors and
  completion.
