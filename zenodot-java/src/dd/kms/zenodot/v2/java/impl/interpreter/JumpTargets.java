package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.core.common.Nullable;
import dd.kms.zenodot.v2.java.api.eval.Expectation;
import dd.kms.zenodot.v2.java.types.JavaType;

import java.util.List;

/**
 * Where {@code break}, {@code continue}, {@code yield} and {@code return} may jump to from the statement being
 * evaluated. The body of a lambda or a method starts afresh: statements in it cannot
 * jump out of it.
 */
final class JumpTargets
{
	static final JumpTargets	SCRIPT	= lambdaBody(Expectation.NONE, null);

	/**
	 * @param returnTypes	see {@link #returnTypes}
	 */
	static JumpTargets lambdaBody(Expectation returnExpectation, @Nullable List<JavaType> returnTypes) {
		return new JumpTargets(false, false, null, false, returnExpectation, returnTypes, null);
	}

	static JumpTargets methodBody(ScriptMethod method) {
		return new JumpTargets(false, false, null, false, method.getReturnType() == void.class ? Expectation.NONE : Expectation.of(method.getGenericReturnType()), null, method);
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
	 * block body of a lambda, the return type of a method of the script, otherwise {@link Expectation#NONE}
	 */
	final Expectation		returnExpectation;

	/**
	 * Collects the types of the returned values when the body of a lambda is analysed, otherwise {@code null}
	 */
	@Nullable
	final List<JavaType>	returnTypes;

	/**
	 * The method of the script that {@code return} leaves, or {@code null} outside of methods and in a lambda
	 */
	@Nullable
	final ScriptMethod		method;

	private JumpTargets(boolean breakAllowed, boolean continueAllowed, @Nullable Switches.Results yieldTarget, boolean inSwitchExpression, Expectation returnExpectation, @Nullable List<JavaType> returnTypes, @Nullable ScriptMethod method) {
		this.breakAllowed = breakAllowed;
		this.continueAllowed = continueAllowed;
		this.yieldTarget = yieldTarget;
		this.inSwitchExpression = inSwitchExpression;
		this.returnExpectation = returnExpectation;
		this.returnTypes = returnTypes;
		this.method = method;
	}

	JumpTargets loopBody() {
		return new JumpTargets(true, true, yieldTarget, inSwitchExpression, returnExpectation, returnTypes, method);
	}

	JumpTargets switchStatementBody() {
		return new JumpTargets(true, continueAllowed, yieldTarget, inSwitchExpression, returnExpectation, returnTypes, method);
	}

	JumpTargets switchExpressionBody(Switches.Results results) {
		return new JumpTargets(false, false, results, true, returnExpectation, returnTypes, method);
	}
}
