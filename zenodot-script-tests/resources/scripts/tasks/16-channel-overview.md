# Overview of all channels

Give me an overview of the whole project as a list of text lines. For each group in the order of creation, first add a line with the group name, a space and the number of channels in parentheses, e.g. "Vehicle (3)". Then add one line for each of its channels in the order of creation, consisting of "- ", the channel name, ": ", the number of values, " values, ", the duration and " s", e.g. "- Speed: 20 values, 10.0 s". The duration is the number of values divided by the sample rate, with exactly one decimal and a decimal point. If a group has no channels, add the line "- no channels" instead.

**Result:** List<String>: the lines of the overview in the described order
