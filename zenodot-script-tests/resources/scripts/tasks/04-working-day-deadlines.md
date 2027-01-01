# Deadlines in working days

Each entry in jobs has the form id;start date;number of working days. Work out the due date of each job. Working days are Monday to Friday except the dates in holidays. The start date itself is not counted: with 1 working day the due date is the first working day after the start date. With 0 working days the due date is the start date if that is a working day, otherwise the next working day after it. Return the due date of each job as an ISO date (yyyy-MM-dd).

**Result:** Map<String, String>: job id to due date, e.g. "A-1" -> "2024-04-03"
