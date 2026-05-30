package dd.kms.zenodotx.newconcept;

import com.google.common.collect.Multimap;
import com.google.common.collect.MultimapBuilder;
import dd.kms.zenodotx.newconcept.characters.TokenRule;
import dd.kms.zenodotx.newconcept.characters.TokenRules;

import java.util.Collection;

import static dd.kms.zenodotx.newconcept.NodeAttachmentMode.AS_CHILD;
import static dd.kms.zenodotx.newconcept.NodeAttachmentMode.AS_PARENT;

public class RuleRegistry
{
	private static final ParserState		ROOT_STATE		= ParserState.create("initial state");

	// TODO: Check whether we can find a cleaner approach than using this field
	private static final NodeAttachmentMode	DOES_NOT_MATTER	= AS_PARENT;

	// TODO: Check whether we can find a cleaner approach than using this field
	private static final SemanticId			NOT_REQUIRED	= null;

	private final Multimap<ParserState, RuleData> rules = MultimapBuilder.hashKeys().arrayListValues().build();


	/**
	 * Registers a root rule. The rule creates a node of id {@code semanticId}. The {@code stateAfterParsing} describes
	 * the state in which the parser will be after parsing this rule.
	 */
	public void registerRootRule(Rule rule, SemanticId semanticId, ParserState stateAfterParsing, double precedence) {
		registerTailRule(ROOT_STATE, rule, semanticId, stateAfterParsing, DOES_NOT_MATTER, precedence);
	}

	/**
	 * Registers a tail rule that is applicable when the parser is in state {@code stateWhenApplicable}. Additionally,
	 * one has to specify a {@code nodeAttachmentMode} that describes how to attach the node the rule potentially creates
	 * to the current root of the syntax tree. The other parameters have the same meaning as in {@link #registerRootRule(Rule, SemanticId, ParserState, double)}.
	 */
	public void registerTailRule(ParserState stateWhenApplicable, Rule rule, SemanticId semanticId, ParserState stateAfterParsing, NodeAttachmentMode nodeAttachmentMode, double precedence) {
		RuleData ruleData = new RuleData(rule, semanticId, stateAfterParsing, nodeAttachmentMode, precedence);
		rules.put(stateWhenApplicable, ruleData);
	}

	// Java-specific stuff
	private static final ParserState STATE_PACKAGE = ParserState.create("package");
	private static final ParserState STATE_CLASS = ParserState.create("class");
	private static final ParserState STATE_BEGIN_PARAMETER_LIST = ParserState.create("begin of parameter list");
	private static final ParserState STATE_PARAMETER = ParserState.create("parameter");

	/*
	 * By "expression X" we define the following:
	 * (a) X = 16: an expression without any operators (e.g. a variable name) or only with operators of precedence 16
	 * (b) X < 16: an expression with >= 1 operators and whose minimum precedence level is exactly X
	 */

	private static final ParserState STATE_EXPRESSION_16 = ParserState.create("expression 16");
	private static final ParserState STATE_EXPRESSION_12 = ParserState.create("expression 12");
	private static final ParserState STATE_EXPRESSION_11 = ParserState.create("expression 11");
	private static final ParserState STATE_EXPRESSION_0	 = ParserState.create("expression 0");

	private static final ParserState STATE_OPERATOR_12 = ParserState.create("operator 12");
	private static final ParserState STATE_OPERATOR_11 = ParserState.create("operator 11");

	private static final SemanticId ID_ROOT_PACKAGE = SemanticId.create("root package");
	private static final SemanticId ID_SUB_PACKAGE = SemanticId.create("sub package");
	private static final SemanticId ID_QUALIFIED_TOP_LEVEL_CLASS = SemanticId.create("qualified top level class");
	private static final SemanticId ID_SUB_CLASS = SemanticId.create("sub class");
	private static final SemanticId ID_STATIC_FIELD = SemanticId.create("static field");
	private static final SemanticId ID_INSTANCE_FIELD = SemanticId.create("instance field");
	private static final SemanticId ID_STATIC_METHOD = SemanticId.create("static method");
	private static final SemanticId ID_INSTANCE_METHOD = SemanticId.create("instance method");
	private static final SemanticId ID_CONSTRUCTOR_CLASS_NAME = SemanticId.create("class name for constructor call");
	private static final SemanticId ID_OPERATOR_12 = SemanticId.create("operator of priority 12");
	private static final SemanticId ID_OPERATOR_11 = SemanticId.create("operator of priority 11");

	private static final double PRECEDENCE_PACKAGE = 5;
	private static final double PRECEDENCE_CLASS = 6;
	private static final double PRECEDENCE_FIELD = 7;
	private static final double PRECEDENCE_METHOD = PRECEDENCE_FIELD;

	private static final NodeCreatingRule IDENTIFIER = createIdentifierRule();

	/**
	 * <b>Java Operator Precedence</b><br>
	 * Source: {@code https://introcs.cs.princeton.edu/java/11precedence/}
	 * <br>
	 * <table>
	 *     <tr> <th>Level</th> <th>Operator</th>      <th>Description</th>                          <th>Associativity</th> </tr>
	 *     <tr> <td>16</td>    <td>()</td>            <td>parentheses</td>                          <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>[]</td>            <td>array access</td>                         <td></td> </tr>
	 *     <tr> <td></td>      <td>new</td>           <td>object creation</td>                      <td></td> </tr>
	 *     <tr> <td></td>      <td>.</td>             <td>member access</td>                        <td></td> </tr>
	 *     <tr> <td></td>      <td>::</td>            <td>method reference</td>                     <td></td> </tr>
	 *     <tr> <td>15</td>    <td>++</td>            <td>unary post-increment</td>                 <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>--</td>            <td>unary post-decrement</td>                 <td></td> </tr>
	 *     <tr> <td>14</td>    <td>+</td>             <td>unary plus</td>                           <td>right-to-left</td> </tr>
	 *     <tr> <td></td>      <td>-</td>             <td>unary minus</td>                          <td></td> </tr>
	 *     <tr> <td></td>      <td>!</td>             <td>unary logical NOT</td>                    <td></td> </tr>
	 *     <tr> <td></td>      <td>~</td>             <td>unary bitwise NOT</td>                    <td></td> </tr>
	 *     <tr> <td></td>      <td>++</td>            <td>unary pre-increment</td>                  <td></td> </tr>
	 *     <tr> <td></td>      <td>--</td>            <td>unary pre-decrement</td>                  <td></td> </tr>
	 *     <tr> <td>13</td>    <td>()</td>            <td>cast</td>                                 <td>right-to-left</td> </tr>
	 *     <tr> <td>12</td>    <td>*</td>             <td>multiplication</td>                       <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>/</td>             <td>division</td>                             <td></td> </tr>
	 *     <tr> <td></td>      <td>%</td>             <td>modulo</td>                               <td></td> </tr>
	 *     <tr> <td>11</td>    <td>+</td>             <td>addition</td>                             <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>-</td>             <td>subtraction</td>                          <td></td> </tr>
	 *     <tr> <td></td>      <td>+</td>             <td>string concatenation</td>                 <td></td> </tr>
	 *     <tr> <td>10</td>    <td>&lt;&lt;</td>      <td>signed shift left</td>                    <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>&gt;&gt;</td>      <td>signed shift right</td>                   <td></td> </tr>
	 *     <tr> <td></td>      <td>&gt;&gt;&gt;</td>  <td>unsigned shift right</td>                 <td></td> </tr>
	 *     <tr> <td>9</td>     <td>&lt;</td>          <td>less than</td>                            <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>&lt;=</td>         <td>less than or equal to</td>                <td></td> </tr>
	 *     <tr> <td></td>      <td>&gt;</td>          <td>greater than</td>                         <td></td> </tr>
	 *     <tr> <td></td>      <td>&gt;=</td>         <td>greater than or equal to</td>             <td></td> </tr>
	 *     <tr> <td></td>      <td>instanceof</td>    <td>instance check</td>                       <td></td> </tr>
	 *     <tr> <td>8</td>     <td>==</td>            <td>equal</td>                                <td>left-to-right</td> </tr>
	 *     <tr> <td></td>      <td>!=</td>            <td>not equal</td>                            <td></td> </tr>
	 *     <tr> <td>7</td>     <td>&</td>             <td>bitwise AND</td>                          <td>left-to-right</td> </tr>
	 *     <tr> <td>6</td>     <td>^</td>             <td>bitwise XOR</td>                          <td>left-to-right</td> </tr>
	 *     <tr> <td>5</td>     <td>|</td>             <td>bitwise OR</td>                           <td>left-to-right</td> </tr>
	 *     <tr> <td>4</td>     <td>&&</td>            <td>logical AND</td>                          <td>left-to-right</td> </tr>
	 *     <tr> <td>3</td>     <td>||</td>            <td>logical OR</td>                           <td>left-to-right</td> </tr>
	 *     <tr> <td>2</td>     <td>?:</td>            <td>conditional operator</td>                 <td>right-to-left</td> </tr>
	 *     <tr> <td>1</td>     <td>=</td>             <td>assignment</td>                           <td>right-to-left</td> </tr>
	 *     <tr> <td></td>      <td>+=</td>            <td>addition with assignment</td>             <td></td> </tr>
	 *     <tr> <td></td>      <td>-=</td>            <td>subtraction with assignment</td>          <td></td> </tr>
	 *     <tr> <td></td>      <td>*=</td>            <td>multiplication with assignment</td>       <td></td> </tr>
	 *     <tr> <td></td>      <td>/=</td>            <td>division with assignment</td>             <td></td> </tr>
	 *     <tr> <td></td>      <td>%=</td>            <td>modulo with assignment</td>               <td></td> </tr>
	 *     <tr> <td></td>      <td>&=</td>            <td>bitwise AND with assignment</td>          <td></td> </tr>
	 *     <tr> <td></td>      <td>^=</td>            <td>bitwise XOR with assignment</td>          <td></td> </tr>
	 *     <tr> <td></td>      <td>|=</td>            <td>bitwise OR with assignment</td>           <td></td> </tr>
	 *     <tr> <td></td>      <td>&lt;&lt;=</td>     <td>signed shift left with assignment</td>    <td></td> </tr>
	 *     <tr> <td></td>      <td>&gt;&gt;=</td>     <td>signed shift right with assignment</td>   <td></td> </tr>
	 *     <tr> <td></td>      <td>&gt;&gt;&gt;=</td> <td>unsigned shift right with assignment</td> <td></td> </tr>
	 *     <tr> <td>0</td>     <td>-&gt;</td>         <td>lambda expression</td>                    <td>right-to-left</td> </tr>
	 *     <tr> <td></td>      <td>-&gt;</td>         <td>switch expression</td>                    <td></td> </tr>
	 * </table>
	 */
	public static void main(String[] args) {
		// Demo usage for Java syntax
		RuleRegistry ruleRegistry = new RuleRegistry();

		ruleRegistry.registerRootRule(IDENTIFIER, ID_ROOT_PACKAGE, STATE_PACKAGE, PRECEDENCE_PACKAGE);

		ruleRegistry.registerTailRule(STATE_PACKAGE, expect(".").then(IDENTIFIER), ID_SUB_PACKAGE, STATE_PACKAGE, AS_PARENT, PRECEDENCE_PACKAGE);
		ruleRegistry.registerTailRule(STATE_PACKAGE, expect(".").then(IDENTIFIER), ID_QUALIFIED_TOP_LEVEL_CLASS, STATE_CLASS, AS_PARENT, PRECEDENCE_CLASS);
		ruleRegistry.registerTailRule(STATE_CLASS, expect(".").then(IDENTIFIER), ID_SUB_CLASS, STATE_CLASS, AS_PARENT, PRECEDENCE_CLASS);
		ruleRegistry.registerTailRule(STATE_CLASS, expect(".").then(IDENTIFIER), ID_STATIC_FIELD, STATE_EXPRESSION_16, AS_PARENT, PRECEDENCE_FIELD);
		ruleRegistry.registerTailRule(STATE_CLASS, expect(".").then(IDENTIFIER).then(expect("(")), ID_STATIC_METHOD, STATE_BEGIN_PARAMETER_LIST, AS_PARENT, PRECEDENCE_METHOD);

		ruleRegistry.registerTailRule(STATE_BEGIN_PARAMETER_LIST, expect(")"), NOT_REQUIRED, STATE_EXPRESSION_16, DOES_NOT_MATTER, 0.0);
		// TODO: Recursive parsing - align with documentation here
		// TODO: Specifying the semantic id is not necessary for recursive parsing. In the documentation we have only elaborated on why specifying the state after parsing still must be specified.
		ruleRegistry.registerTailRule(STATE_BEGIN_PARAMETER_LIST, ruleRegistry.parse(STATE_EXPRESSION_0), NOT_REQUIRED, STATE_PARAMETER, AS_CHILD, 0.0);
		ruleRegistry.registerTailRule(STATE_PARAMETER, expect(")"), NOT_REQUIRED, STATE_EXPRESSION_16, DOES_NOT_MATTER, 0.0);
		ruleRegistry.registerTailRule(STATE_PARAMETER, expect(",").then(ruleRegistry.parse(STATE_EXPRESSION_0)), NOT_REQUIRED, STATE_PARAMETER, AS_CHILD, 0.0);

		// operators of precedence 16
		ruleRegistry.registerTailRule(STATE_EXPRESSION_16, expect(".").then(IDENTIFIER), ID_INSTANCE_FIELD, STATE_EXPRESSION_16, AS_PARENT, PRECEDENCE_FIELD);
		ruleRegistry.registerTailRule(STATE_EXPRESSION_16, expect(".").then(IDENTIFIER).then(expect("(")), ID_INSTANCE_METHOD, STATE_BEGIN_PARAMETER_LIST, AS_PARENT, PRECEDENCE_METHOD);

		// This should be done generically via ruleRegistry.registered operators

		// operators of precedence 12
		TokenRule operators12 = TokenRules.anyStringOf("*", "/", "%");
		ruleRegistry.registerTailRule(STATE_EXPRESSION_16, operators12, ID_OPERATOR_12, STATE_OPERATOR_12, AS_PARENT, 0);
		ruleRegistry.registerTailRule(STATE_OPERATOR_12, ruleRegistry.parse(STATE_EXPRESSION_16), NOT_REQUIRED, STATE_EXPRESSION_12, AS_CHILD, 0);

		// operators of precedence 11
		TokenRule operators11 = TokenRules.anyStringOf("+", "-");
		ruleRegistry.registerTailRule(STATE_EXPRESSION_16, operators11, ID_OPERATOR_11, STATE_OPERATOR_11, AS_PARENT, 0);
		/* TODO: Recursive parsing - align with documentation here. Issues:
		 *       - Unlike recursive parsing for parameter, here we actually want to restrict the path rules. With the current concept, the parsing process proceeds
		 *         independent of the parameter and only checks the parameter at the end. Here we actually want don't want to parse, e.g., an expression 5 and then
		 *         reject it, but stop before any operator with precedence <= 11.
		 *         -> The recursive parse rule should optionally accept a rule filter via which we can reject operators of low precedence
		 *       - Parsing an expression 16 and an expression 12 starts the same way. It is extremely inefficient to parse them in parallel -> We need a concept
		 *         for parameterization.
		 */
		ruleRegistry.registerTailRule(STATE_OPERATOR_11, ruleRegistry.parse(STATE_EXPRESSION_16), NOT_REQUIRED, STATE_EXPRESSION_11, AS_CHILD, 0);
		// ...
		ruleRegistry.registerTailRule(STATE_OPERATOR_11, ruleRegistry.parse(STATE_EXPRESSION_12), NOT_REQUIRED, STATE_EXPRESSION_11, AS_CHILD, 0);

		Object ignored = ruleRegistry.parse("p.C.f.m() + 3*4", CATEGORY_EXPRESSION);
	}

	private static FillingRule expect(String s) {
		return new ExpectationRule(s);
	}

	Collection<RuleData> getRootRules(ParserState parserState) {
		return rootRules.get(parserState);
	}

	Collection<RuleData> getTailRules(ParserState parserState) {
		return tailRules.get(parserState);
	}

	/*
	 * Parse logic for or:
	 * - The rule that parsest longest wins
	 * - Ambiguities are resolved via the semantic resolver
	 * - If multiple ambiguities can be resolved semantically successfully, then the rule with highest precedence wins
	 * - If this is still ambiguous, then this is considered an error
	 */
	public Object parse(String s, ParserState category) {
		NodeCreatingRule rule = parse(category);
		ParserStateMachine stateMachine = rule.toStateMachine();
		for (int pos = 0; pos < s.length(); pos++) {
			char c = s.charAt(pos);
			ParserStateMachineResult result = stateMachine.consume(c);
			if (result != ParserStateMachineResult.CONSUMED) {
				// TODO: Fail gracefully
				throw new IllegalStateException("Unexpected character 'c' at position " + pos);
			}
		}
		ParserStateMachineResult result = stateMachine.consume(TokenRules.EOI);
		if (result != ParserStateMachineResult.REACHED_END) {
			// TODO: What to do here?
			throw new IllegalStateException("Unexpected parse result at end of input: " + result);
		}
		Node node = stateMachine.getASTNode();
		if (node == null) {
			// TODO: What to do here?
			throw new IllegalStateException("Missing node");
		}
		resolve(node);
		// TODO
		return null;
	}

	private NodeCreatingRule parse(ParserState parserState) {
		return new RecursiveParseRule(this, parserState);
	}

	// Java-specific
	private static NodeCreatingRule createIdentifierRule() {
		return TokenRules.anyCharacterMatching(Character::isJavaIdentifierStart)
			.then(TokenRules.repeat(
				TokenRules.anyCharacterMatching(Character::isJavaIdentifierPart))
			);
	}
}
