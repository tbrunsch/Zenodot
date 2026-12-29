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
	static final Policy	TYPES_ONLY	= new Policy(false, false, false, false, false, true);

	/**
	 * For constant expressions, whose values matter even if only types are determined (see {@link Constants})
	 */
	static final Policy	CONSTANTS	= new Policy(true, false, false, false, false, false);

	/**
	 * Static typing only needs types. The other modes use runtime types, so they evaluate values without side effects
	 * (literals, variables, instance fields, array elements). Static fields are not read: reading one may initialize
	 * its class, which runs code (see {@link Members#readField}).
	 */
	static Policy analysis(EvaluationMode mode) {
		switch (mode) {
			case STATIC_TYPING:		return TYPES_ONLY;
			case MIXED:				return new Policy(true, false, true, false, false, true);
			case DYNAMIC_TYPING:	return new Policy(true, false, true, false, false, true);
			default:				throw new IllegalArgumentException("Unsupported evaluation mode " + mode);
		}
	}

	/**
	 * Analysis for compiling under dynamic typing: members that cannot be found in the declared type of
	 * an unknown value are resolved at runtime.
	 */
	static Policy lenientAnalysis() {
		return new Policy(true, false, true, true, false, true);
	}

	static Policy execution(EvaluationMode mode) {
		boolean useRuntimeTypes = mode != EvaluationMode.STATIC_TYPING;
		return new Policy(true, true, useRuntimeTypes, false, true, true);
	}

	/**
	 * Completion: like analysis, but under dynamic typing like execution. Values without side effects are evaluated
	 * under static typing as well, because completions can depend on previous arguments.
	 */
	static Policy completion(EvaluationMode mode) {
		switch (mode) {
			case STATIC_TYPING:		return new Policy(true, false, false, false, false, true);
			case DYNAMIC_TYPING:	return execution(mode);
			default:				return analysis(mode);
		}
	}

	final boolean	evaluateValues;
	final boolean	executeSideEffects;
	final boolean	useRuntimeTypes;
	final boolean	lenient;
	final boolean	execution;

	/**
	 * Whether assignments change local variables. A part of the text that is not executed must not change them: neither
	 * the operand of a conditional that is not selected nor the body of a lambda that is only created.
	 */
	final boolean	setVariables;

	private Policy(boolean evaluateValues, boolean executeSideEffects, boolean useRuntimeTypes, boolean lenient, boolean execution, boolean setVariables) {
		this.evaluateValues = evaluateValues;
		this.executeSideEffects = executeSideEffects;
		this.useRuntimeTypes = useRuntimeTypes;
		this.lenient = lenient;
		this.execution = execution;
		this.setVariables = setVariables;
	}

	/**
	 * For a part of the text of which only the types matter. During an analysis, it may be executed later, so variables
	 * it assigns get an unknown value.
	 */
	Policy typesOnly() {
		return new Policy(false, false, false, lenient, false, setVariables && !execution);
	}

	/**
	 * Like {@link #typesOnly()}, but members that cannot be found in declared types are resolved at runtime
	 */
	Policy lenientTypesOnly() {
		return new Policy(false, false, false, true, false, setVariables && !execution);
	}

	/**
	 * Like {@link #typesOnly()}, but for a part that is known not to be executed
	 */
	Policy skipped() {
		return new Policy(false, false, false, lenient, false, false);
	}
}
