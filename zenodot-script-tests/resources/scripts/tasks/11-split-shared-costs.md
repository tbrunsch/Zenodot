# Split a bill by shares

Each entry in bills has an amount and, after the |, the people who share it with their whole-number shares. Split each bill in proportion to the shares so that the parts are whole cents and add up exactly to the amount. To do that, first round every part down to whole cents. Then hand out the cents left over, one each, to the people with the largest cut-off fractions of a cent; if the fractions are equal, the person listed first in that bill goes first. Somebody with share 0 pays nothing. Finally add up what each person has to pay over all bills and return it as text with exactly 2 decimals. You can assume that every bill has at least one share greater than 0.

**Result:** Map<String, String>: person to total amount, e.g. "Ann" -> "12.34"
