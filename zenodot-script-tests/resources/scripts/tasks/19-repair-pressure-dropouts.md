# Repair dropouts in the oil pressure

The sensor for "Oil pressure" in the group "Engine" sometimes has dropouts. A value is a dropout if it is less than half of the mean of its two direct neighbors. The first and the last value are never dropouts. Always check against the original values. Add a channel "Oil pressure repaired" to the same group, with the same unit and sample rate, in which each dropout is replaced with the mean of its two original neighbors and all other values are unchanged. Return the times of the dropouts in seconds since the start of the group in ascending order, and the mean of the original and of the new channel in bar without rounding.

**Result:** Map<String, Object>: "times" (List<Double>), "meanBefore" (Double) and "meanAfter" (Double)
