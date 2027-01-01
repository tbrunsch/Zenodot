# Find overdue calibrations

Were our sensors calibrated in time when the data was recorded? The list calibrations contains entries of the form sensor;date of calibration. If a sensor occurs several times, its latest date counts. A calibration is valid up to and including the day that is validMonths calendar months after it; if that month is too short, its last day counts. For each channel in the project, compare this day with the date on which its group started. The sensor is in the property "sensor". Return only the channels with a problem, in the order of the groups and channels: "<channel>: <n> days overdue" with the number of days from the last valid day to the start date (also "1 days overdue"), or "<channel>: never calibrated" if the sensor is not in the list. Ignore the property "calibrated".

**Result:** List<String>: one text for each channel with a problem
