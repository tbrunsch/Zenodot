package dd.kms.zenodot.v2.core.access;

/**
 * What a rule says about an access, from the least to the most strict decision, see {@link TagRules}
 */
public enum AccessDecision
{
	ALLOW,
	/**
	 * The host asks the user
	 */
	ASK,
	DENY
}
