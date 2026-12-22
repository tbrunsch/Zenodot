package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.Expectation;

/**
 * Where {@code break}, {@code continue}, {@code yield} and {@code return} may jump to from the statement being
 * evaluated. A lambda body starts afresh: statements in it cannot jump out of it.
 */
final class JumpTargets
{
	static final JumpTargets	SCRIPT	= lambdaBody(Expectation.NONE);

	static JumpTargets lambdaBody(Expectation returnExpectation) {
		return new JumpTargets(false, false, null, false, returnExpectation);
	}

	final boolean			breakAllowed;
	final boolean			continueAllowed;

	/**
	 * The results of the innermost switch expression, which {@code yield} adds to; {@code null} outside of switch
	 * expressions
	 */
	@Nullable
	final Switches.Results	yieldTarget;

	/**
	 * Whether a switch expression encloses the statement. Then the statement must not leave it by {@code break},
	 * {@code continue} or {@code return}.
	 */
	final boolean			inSwitchExpression;

	/**
	 * What a {@code return} statement is expected to yield: the return type of the functional method inside the
	 * block body of a lambda, otherwise {@link Expectation#NONE}
	 */
	final Expectation		returnExpectation;

	private JumpTargets(boolean breakAllowed, boolean continueAllowed, @Nullable Switches.Results yieldTarget, boolean inSwitchExpression, Expectation returnExpectation) {
		this.breakAllowed = breakAllowed;
		this.continueAllowed = continueAllowed;
		this.yieldTarget = yieldTarget;
		this.inSwitchExpression = inSwitchExpression;
		this.returnExpectation = returnExpectation;
	}

	JumpTargets loopBody() {
		return new JumpTargets(true, true, yieldTarget, inSwitchExpression, returnExpectation);
	}

	JumpTargets switchStatementBody() {
		return new JumpTargets(true, continueAllowed, yieldTarget, inSwitchExpression, returnExpectation);
	}

	JumpTargets switchExpressionBody(Switches.Results results) {
		return new JumpTargets(false, false, results, true, returnExpectation);
	}
}
