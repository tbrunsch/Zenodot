# Overlaps between recordings

Which recordings in the project ran at the same time? A group is recorded from its start time until the end of its longest channel, where the duration of a channel is the number of values divided by the sample rate. A group without channels has the duration 0. Return the duration of each group in seconds, and for each pair of different groups that overlap by more than 0 seconds, the length of the overlap in seconds. Name a pair "<first> + <second>", with the group that was created earlier first.

**Result:** Map<String, Map<String, Double>>: "durations" (seconds for each group name) and "overlaps" (seconds for each overlapping pair)
