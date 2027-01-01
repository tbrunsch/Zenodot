# Read CSV with quotes

Read the CSV data in csv. Fields are separated by commas and records by a line feed. A field can be enclosed in double quotes; it may then contain commas and line feeds, and two double quotes in a row inside it mean one double quote. Keep spaces as they are. The first record is the header. Turn every other record into a map from header name to field value. If a record has too few fields, use an empty string for the missing ones; if it has too many, ignore the surplus ones. Skip completely empty lines between records, and do not create a record after the final line feed. You can assume that the quotes are always correctly paired.

**Result:** List<Map<String, String>>: one map per data record, in input order
