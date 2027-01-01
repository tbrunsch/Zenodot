# Warm-up times of oil and coolant

How long does it take to warm up the engine? For "Oil temperature" and "Coolant temperature" in the group "Engine", determine when each of the temperatures (in °C) is reached for the first time. Take care that both channels are evaluated in °C. If the first value is already at least the temperature, the time is 0. Otherwise find the first value that is at least the temperature and interpolate linearly between the previous value and this value. The times are in seconds since the start of the group, not rounded. Use -1 if a temperature is never reached.

**Result:** Map<String, List<Double>>: for each of the two channel names the times in the order of temperatures
