# Order totals per customer

I have a list of order lines in orders, each in the form name;amount. Please add up the amounts for each customer. Trim spaces around the name and the amount, and treat names that differ only in upper/lower case as the same customer; use the name in all lower case as the key. Skip a line if it does not have exactly two fields separated by a semicolon, if the name is empty after trimming, if the amount is not a plain decimal number (digits, optionally a minus sign in front and optionally a dot followed by digits), or if the amount is negative. An amount of 0 is valid, so such a customer appears in the result. I also need to know how many lines were skipped. Do not round anything.

**Result:** Map<String, Object> with two keys: "totals" -> Map<String, Double> (lower-case customer name to total), "skipped" -> Integer (number of skipped lines)
