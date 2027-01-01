# Most frequent words

Find the most frequent words in text. A word is a longest possible run of the letters a-z (upper or lower case) and apostrophes, so "isn't" is one word. Compare words in lower case and leave out the words in stopWords. Return the limit most frequent words, highest count first, and words with the same count in alphabetical order. Each entry should look like word=count. If there are fewer different words than limit, return all of them.

**Result:** List<String>: entries such as "river=3", sorted by count descending, then by word ascending
