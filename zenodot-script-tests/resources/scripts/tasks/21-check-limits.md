# Check channels against limits

Please check my limits. Each entry has the form name;minimum;maximum, where the limits are in the unit of the channel. Look for the channel in all groups; the names I use occur at most once in the project. A value violates the limits if it is less than the minimum or greater than the maximum. Return one line for each entry in the same order: "<name>: ok" if there are no violations, "<name>: <n> violations" with the number of violating values otherwise (also "1 violations"), "<name>: not found" if there is no such channel, and "<name>: invalid" if the entry does not have exactly three parts or a limit is not a number. An invalid entry is reported as invalid even if the channel does not exist. The name is the text before the first semicolon.

**Result:** List<String>: one line for each entry of limits in the same order
