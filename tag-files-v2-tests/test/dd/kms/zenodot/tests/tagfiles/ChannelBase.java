package dd.kms.zenodot.tests.tagfiles;

public class ChannelBase
{
	public int	id;

	public int getId() {
		return id;
	}

	public static ChannelBase createBase() {
		return new ChannelBase();
	}
}
