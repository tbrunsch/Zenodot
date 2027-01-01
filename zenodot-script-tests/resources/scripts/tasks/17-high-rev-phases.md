# Phases with high engine speed

Find all phases in which "Engine speed" in the group "Engine" is above threshold (in revolutions per minute). A phase is a longest possible run of consecutive values that are strictly greater than threshold; a single value is also a phase. For each phase I need the time of its first value, the time of its last value (both in seconds since the start of the group) and the largest value in the phase. Sort the phases by time. If there is no phase, return an empty list.

**Result:** List<Map<String, Double>>: one map for each phase with the keys "start", "end" and "max"
