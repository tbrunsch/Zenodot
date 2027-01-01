package dd.kms.zenodot.tests.scripts.measurement;

/**
 * Selects channels, e.g. with a lambda.
 */
@FunctionalInterface
public interface ChannelFilter
{
	/** Returns whether the channel is selected. */
	boolean accepts(Channel channel);

	/** Selects the channels that both filters accept. */
	default ChannelFilter and(ChannelFilter that) {
		return channel -> accepts(channel) && that.accepts(channel);
	}

	/** Selects all channels that this filter does not accept. */
	default ChannelFilter negate() {
		return channel -> !accepts(channel);
	}

	/** Selects the channels whose unit has this quantity, e.g. "speed". */
	static ChannelFilter byQuantity(String quantity) {
		return channel -> channel.getUnit().getQuantity().equals(quantity);
	}
}
