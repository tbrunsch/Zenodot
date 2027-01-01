# Match speed and engine speed by clock time

The groups "Vehicle" and "Engine" did not start at the same time. I want to see which value of "Speed" (Vehicle) and which value of "Engine speed" (Engine) were recorded at exactly the same date and time, based on the start times of the groups and the times of the values. For each such moment where the speed is greater than 0, calculate the ratio of the engine speed in revolutions per minute to the speed in km/h. Return the moments in chronological order with the time in seconds since the start of "Vehicle", and the ratio without rounding. Return an empty list if there are no common moments.

**Result:** List<Map<String, Double>>: one map for each moment with the keys "time" and "ratio"
