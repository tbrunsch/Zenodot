package dd.kms.zenodot.tests.scripts.measurement;

import java.util.Arrays;

/**
 * Statistical values of a channel. All of them are NaN if the channel is empty.
 */
public class Statistics
{
	private final double[]	sortedValues;
	private final double	mean;

	Statistics(double[] values) {
		mean = Arrays.stream(values).average().orElse(Double.NaN);
		sortedValues = values.clone();
		Arrays.sort(sortedValues);
	}

	/** Returns the smallest value. */
	public double getMin() {
		return getQuantile(0);
	}

	/** Returns the largest value. */
	public double getMax() {
		return getQuantile(1);
	}

	/** Returns the arithmetic mean. */
	public double getMean() {
		return mean;
	}

	/** Returns the standard deviation of the population (divided by n, not by n - 1). */
	public double getStandardDeviation() {
		return Math.sqrt(Arrays.stream(sortedValues).map(value -> (value - mean) * (value - mean)).average().orElse(Double.NaN));
	}

	/** Returns a quantile with linear interpolation between neighboring values, e.g. the median for 0.5. */
	public double getQuantile(double fraction) {
		if (!(fraction >= 0 && fraction <= 1)) {
			throw new IllegalArgumentException("The fraction must be between 0 and 1: " + fraction);
		}
		if (sortedValues.length == 0) {
			return Double.NaN;
		}
		double position = fraction * (sortedValues.length - 1);
		int index = (int) position;
		double value = sortedValues[index];
		return index == position ? value : value + (position - index) * (sortedValues[index + 1] - value);
	}
}
