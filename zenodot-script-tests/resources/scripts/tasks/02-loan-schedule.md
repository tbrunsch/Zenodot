# Loan repayment schedule

Create a repayment schedule for a loan. The amount borrowed is principal, the yearly interest rate in percent is yearlyRatePercent and I pay monthlyPayment at the end of each month. The interest of a month is the remaining balance * yearlyRatePercent / 1200, rounded half up to 2 decimals once at the end of that calculation. The payment covers the interest first and the rest reduces the balance. In the last month I only pay what is still owed, that is balance plus interest, if this is less than or equal to monthlyPayment. Give me one line per month in the form month|payment|interest|balance, where month starts at 1, balance is the balance after the payment, and all amounts have exactly 2 decimals with a dot and no thousands separators. If the payment of the first month is not greater than its interest and does not pay off the loan, return an empty list.

**Result:** List<String>: one line per month in order, e.g. "1|900.00|25.00|4125.00"
