package dd.kms.zenodot.v2.core.grammar;

/**
 * An infix parselet together with its binding power
 */
public final class InfixEntry
{
	private final int				bindingPower;
	private final InfixParselet		parselet;

	public InfixEntry(int bindingPower, InfixParselet parselet) {
		if (bindingPower <= 0) {
			throw new IllegalArgumentException("Binding powers must be positive");
		}
		this.bindingPower = bindingPower;
		this.parselet = parselet;
	}

	public int getBindingPower() {
		return bindingPower;
	}

	public InfixParselet getParselet() {
		return parselet;
	}
}
