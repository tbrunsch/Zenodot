# Smooth the engine speed

Smooth "Engine speed" in the group "Engine" with a centered moving average over windowSize values (always an odd number). At the beginning and the end of the channel, use only those values of the window that exist and divide by their number. Add the result to the same group as a channel named "Engine speed smoothed" with the same unit and sample rate. Then return the largest smoothed value, its time in seconds since the start of the group (the earliest one if it occurs several times), and by how much the standard deviation has decreased through the smoothing in percent of the original standard deviation. Don't round.

**Result:** Map<String, Double>: the keys "max", "time" and "reduction" (in percent)
