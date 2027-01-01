# Difference between coolant and oil temperature

How much warmer is the coolant than the oil? Add a channel "Temperature difference" with the unit kelvin to the group "Engine", whose values are "Coolant temperature" minus "Oil temperature" as a temperature difference in kelvin. Both channels have the same sample rate but different units, so make sure that they are converted to the same one before you subtract. Use the values up to the end of the shorter channel. Return the largest difference, the time at which it occurs in seconds since the start of the group (the earliest one if there are several), the mean difference, and whether the difference is less than 5 kelvin at the last value. Don't round.

**Result:** Map<String, Object>: "max" (Double), "time" (Double), "mean" (Double) and "closeAtEnd" (Boolean)
