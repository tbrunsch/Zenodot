# Apply a calibration curve

Correct "Oil pressure" in the group "Engine" with my calibration. Each row contains a measured pressure and the corresponding true pressure, both in bar; the rows are not sorted. Interpolate linearly between the two neighboring measured pressures. Outside of the table, continue the line through the two nearest points of the table. Add the corrected values as a channel "Oil pressure corrected" to the same group, with the same unit and sample rate. Return the mean of the corrected channel, the largest absolute difference between a corrected and its original value, and the number of values that were outside of the table (less than the smallest or greater than the largest measured pressure). Don't round.

**Result:** Map<String, Number>: the keys "mean", "maxDifference" (both in bar) and "outside"
