package dd.kms.zenodot.tests.tagfiles;

import java.util.ArrayList;
import java.util.List;

/**
 * The API that the scripts of the tests use
 */
public class Channel extends ChannelBase implements Comparable<Channel>
{
	public static final int	MAX_LENGTH	= 10;
	public static int		numChannels;

	public String			unit	= "";
	public final int		index	= 0;
	private String			name;

	public Channel() {
		this("");
	}

	public Channel(String name) {
		this.name = name;
	}

	public static Channel create(String name) {
		return new Channel(name);
	}

	public String getName() {
		return name;
	}

	public void rename(String name) {
		this.name = name;
	}

	public void rename(String prefix, int number) {
		this.name = prefix + number;
	}

	public void delete() {
		name = null;
	}

	public String format(String pattern, Object... arguments) {
		return String.format(pattern, arguments);
	}

	public double getValue(int[] indices, double[][] matrix) {
		return 0;
	}

	public <T extends Number> List<T> getValues(Class<? extends T> type, List<? super Integer> indices) {
		return new ArrayList<>();
	}

	public State getState() {
		return State.ON;
	}

	@Override
	public int compareTo(Channel that) {
		return name.compareTo(that.name);
	}

	public enum State { ON, OFF }

	/**
	 * Its static initializer reveals when a class is initialized
	 */
	public static class Initialized
	{
		static {
			numChannels = -1;
		}

		public static void touch() {}
	}

	/**
	 * Inherits generic methods
	 */
	public static class ChannelList extends ArrayList<Channel> {}
}
