package dd.kms.zenodotx.newconcept;

public enum ParserStateMachineResult
{
	/**
	 * The state machine has successfully consumed the character. It is ready to consume more.
	 */
	CONSUMED,

	/**
	 * The state machine has determined that it has reached the end before this character. The character
	 * must be consumed by a successor state machine.
	 */
	REACHED_END,

	/**
	 * The state machine has observed that the character does not match its expectations.
	 */
	UNEXPECTED
}
