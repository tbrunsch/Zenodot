# Evaluate arithmetic formulas

Calculate the value of each formula in formulas. They contain decimal numbers such as 12 or 5.5, the operators + - * /, parentheses and spaces. Multiplication and division come before addition and subtraction, and operators of the same rank are evaluated from left to right. A minus sign may also stand in front of a number or an opening parenthesis to negate it, including directly after another operator. Calculate with double precision and do not round. Return the value of each formula as a number. If the formula is malformed, return the text "syntax error" in its place, and if a well-formed formula divides by zero, return the text "division by zero".

**Result:** List<Object>: for each formula in order a Double, or the String "syntax error" or "division by zero"
