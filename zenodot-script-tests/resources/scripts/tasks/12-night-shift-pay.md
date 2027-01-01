# Wages with night bonus

Calculate the wages from shifts, where each entry has the form name;start;end. Every minute worked is paid at hourlyRate per hour. For minutes between 22:00 and 06:00 there is a bonus of nightBonusPercent percent on top. No breaks are deducted. Ignore shifts whose end is not after their start. For each person with at least one valid shift I want the total minutes, the night minutes among them and the wage. Calculate the wage from the person's total minutes and round it only once at the end, half up to 2 decimals.

**Result:** Map<String, Map<String, Object>>: for each person "minutes" -> Integer, "nightMinutes" -> Integer, "wage" -> String with exactly 2 decimals
