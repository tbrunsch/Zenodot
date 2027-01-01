# Inventory of the sensors

I need an inventory of the sensors used in the project. Every channel has the properties "sensor" (text), "input" (integer) and "calibrated" (true or false). For each sensor, list the channels that use it in the form "Group/Channel", sorted by their input number in ascending order, and tell me the smallest input number and whether all of these channels are calibrated. Sort the sensors by the number of their channels in descending order, and alphabetically by sensor name if the numbers are equal.

**Result:** List<Map<String, Object>>: one map for each sensor with the keys "sensor" (String), "channels" (List<String>), "firstInput" (Integer) and "allCalibrated" (Boolean)
