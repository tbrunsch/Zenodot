package dd.kms.zenodot.tests.scripts.measurement;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.TreeMap;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;

/**
 * A measured signal: values with a unit, recorded with a constant sample rate.
 */
public class Channel
{
	private final Group					group;
	private final Unit					unit;
	private final double				sampleRate;
	private final double[]				values;
	private final Map<String, Object>	properties	= new TreeMap<>();
	private String						name;

	Channel(Group group, String name, Unit unit, double sampleRate, double[] values) {
		this.group = group;
		this.name = name;
		this.unit = unit;
		this.sampleRate = sampleRate;
		this.values = values.clone();
	}

	/** Returns the name, which is unique within the group. */
	public String getName() {
		return name;
	}

	/** Changes the name. Throws an IllegalArgumentException if the group already has a channel with this name. */
	public void setName(String name) {
		group.checkNewName(name);
		this.name = name;
	}

	/** Returns the group that contains the channel. */
	public Group getGroup() {
		return group;
	}

	/** Returns the unit of the values. */
	public Unit getUnit() {
		return unit;
	}

	/** Returns the number of values per second. */
	public double getSampleRate() {
		return sampleRate;
	}

	/** Returns the number of values. */
	public int size() {
		return values.length;
	}

	/** Returns the value with this index, starting at 0. */
	public double getValue(int index) {
		return values[index];
	}

	/** Returns a copy of all values. */
	public double[] getValues() {
		return values.clone();
	}

	/** Returns a copy of all values, converted to another unit of the same quantity. */
	public double[] getValues(Unit targetUnit) {
		double[] result = getValues();
		for (int i = 0; i < result.length; i++) {
			result[i] = unit.convert(result[i], targetUnit);
		}
		return result;
	}

	/** Returns the time of a value in seconds since the start of the group. */
	public double getTime(int index) {
		return index / sampleRate;
	}

	/** Returns the statistical values of the channel. */
	public Statistics getStatistics() {
		return new Statistics(values);
	}

	/** Returns the properties, sorted by name. The map can be changed. The values are strings, numbers or booleans. */
	public Map<String, Object> getProperties() {
		return properties;
	}

	/** Returns a property with its type, e.g. getProperty("sensor", String.class). Throws a NoSuchElementException if it does not exist. */
	public <T> T getProperty(String name, Class<T> type) {
		Object value = properties.get(name);
		if (value == null) {
			throw new NoSuchElementException("Channel '" + this.name + "' has no property '" + name + "'");
		}
		return type.cast(value);
	}

	/** Adds a channel to the same group whose values are calculated from the values of this channel. The unit remains the same. */
	public Channel calculate(String newName, DoubleUnaryOperator function) {
		double[] result = new double[values.length];
		for (int i = 0; i < result.length; i++) {
			result[i] = function.applyAsDouble(values[i]);
		}
		return group.createChannel(newName, unit, sampleRate, result);
	}

	/** Adds a channel to the same group whose values are calculated from both channels, up to the end of the shorter one. */
	public Channel calculate(String newName, Unit newUnit, Channel other, DoubleBinaryOperator function) {
		double[] result = new double[Math.min(values.length, other.values.length)];
		for (int i = 0; i < result.length; i++) {
			result[i] = function.applyAsDouble(values[i], other.values[i]);
		}
		return group.createChannel(newName, newUnit, sampleRate, result);
	}

	/** Deletes the channel from its group. This cannot be undone. */
	public void delete() {
		group.remove(this);
	}

	/** Returns the name and the unit, e.g. "Speed [km/h]". */
	@Override
	public String toString() {
		return name + " [" + unit.getSymbol() + "]";
	}
}
