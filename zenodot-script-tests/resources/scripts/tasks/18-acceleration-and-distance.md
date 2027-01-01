# Acceleration and distance

Evaluate the channel "Speed" in the group "Vehicle". For each pair of neighboring values, the acceleration is the change of the speed in m/s divided by the time between the two values in seconds. Tell me the largest acceleration and the strongest deceleration (the smallest acceleration, so normally a negative number) in m/s². Also calculate the distance in meters with the trapezoidal rule, i.e. the mean of two neighboring speeds multiplied by the time between them, added up for all pairs. Don't round. If the channel has fewer than two values, all three results are 0.

**Result:** Map<String, Double>: the keys "maxAcceleration", "minAcceleration" (both in m/s²) and "distance" (in m)
