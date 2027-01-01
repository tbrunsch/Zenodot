package dd.kms.zenodot.tests.scripts.measurement;

/**
 * A physical unit. Units of the same quantity can be converted into each other.
 */
public enum Unit
{
	SECOND("s", "time", 1.0, 0.0),
	MILLISECOND("ms", "time", 0.001, 0.0),
	METER_PER_SECOND("m/s", "speed", 1.0, 0.0),
	KILOMETER_PER_HOUR("km/h", "speed", 1 / 3.6, 0.0),
	KELVIN("K", "temperature", 1.0, 0.0),
	CELSIUS("°C", "temperature", 1.0, 273.15),
	PASCAL("Pa", "pressure", 1.0, 0.0),
	BAR("bar", "pressure", 100000.0, 0.0),
	VOLT("V", "voltage", 1.0, 0.0),
	REVOLUTIONS_PER_MINUTE("rpm", "rotational speed", 1.0, 0.0);

	private final String	symbol;
	private final String	quantity;
	private final double	factor;
	private final double	offset;

	Unit(String symbol, String quantity, double factor, double offset) {
		this.symbol = symbol;
		this.quantity = quantity;
		this.factor = factor;
		this.offset = offset;
	}

	/** Returns the symbol, e.g. "km/h". */
	public String getSymbol() {
		return symbol;
	}

	/** Returns the quantity, e.g. "speed". */
	public String getQuantity() {
		return quantity;
	}

	/** Converts a value of this unit. Throws an IllegalArgumentException if the target unit has another quantity. */
	public double convert(double value, Unit targetUnit) {
		if (!quantity.equals(targetUnit.quantity)) {
			throw new IllegalArgumentException("Cannot convert " + symbol + " to " + targetUnit.symbol);
		}
		return this == targetUnit ? value : (value * factor + offset - targetUnit.offset) / targetUnit.factor;
	}
}
