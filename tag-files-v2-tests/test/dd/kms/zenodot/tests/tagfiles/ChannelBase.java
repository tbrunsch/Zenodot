package dd.kms.zenodot.tests.tagfiles;

public class ChannelBase
{
	public int			id;
	private final int[]	data	= new int[1];

	public int getId() {
		return id;
	}

	public int[] getData() {
		return data;
	}

	public static ChannelBase createBase() {
		return new ChannelBase();
	}
}
