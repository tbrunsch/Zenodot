package dd.kms.zenodot.v2.java.impl.interpreter;

import dd.kms.zenodot.v2.java.api.settings.EvaluationMode;

/**
 * What a run computes. See the concept, section "Typing":
 * <ul>
 *     <li>analysis runs check the text without side effects,</li>
 *     <li>execution runs compute the result.</li>
 * </ul>
 */
final class Policy
{
	static final Policy	TYPES_ONLY	= new Policy(false, false, false, false, false);

	/**
	 * Values without side effects (literals, variables, instance fields, array elements) are evaluated in all modes,
	 * like in Zenodot 1, e.g. for completions that depend on previous arguments. Static typing only ignores
	 * their runtime types. Static fields are not read: reading one may initialize its class, which runs code (see
	 * {@link Members#readField}).
	 */
	static Policy analysis(EvaluationMode mode) {
		switch (mode) {
			case STATIC_TYPING:		return new Policy(true, false, false, false, false);
			case MIXED:				return new Policy(true, false, true, false, false);
			case DYNAMIC_TYPING:	return new Policy(true, false, true, false, false);
			default:				throw new IllegalArgumentException("Unsupported evaluation mode " + mode);
		}
	}

	/**
	 * Analysis for compiling under dynamic typing: members that cannot be found in the declared type of
	 * an unknown value are resolved at runtime.
	 */
	static Policy lenientAnalysis() {
		return new Policy(true, false, true, true, false);
	}

	static Policy execution(EvaluationMode mode) {
		boolean useRuntimeTypes = mode != EvaluationMode.STATIC_TYPING;
		return new Policy(true, true, useRuntimeTypes, false, true);
	}

	/**
	 * Completion: like analysis, but under dynamic typing like execution
	 */
	static Policy completion(EvaluationMode mode) {
		return mode == EvaluationMode.DYNAMIC_TYPING ? execution(mode) : analysis(mode);
	}

	final boolean	evaluateValues;
	final boolean	executeSideEffects;
	final boolean	useRuntimeTypes;
	final boolean	lenient;
	final boolean	execution;

	private Policy(boolean evaluateValues, boolean executeSideEffects, boolean useRuntimeTypes, boolean lenient, boolean execution) {
		this.evaluateValues = evaluateValues;
		this.executeSideEffects = executeSideEffects;
		this.useRuntimeTypes = useRuntimeTypes;
		this.lenient = lenient;
		this.execution = execution;
	}

	Policy typesOnly() {
		return lenient ? new Policy(false, false, false, true, false) : TYPES_ONLY;
	}
}
