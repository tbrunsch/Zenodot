# Shortest route between towns

roads describes roads between towns with their length in km, and every road can be used in both directions. For each entry of queries, in the form from>to, find the shortest route. Return it as the towns joined with -> followed by a space and the length in parentheses, for example A->B->C (12). If start and destination are the same known town, the route is just that town with length 0, for example A (0). If there is no route or a town does not occur in roads, return "no route". If several routes have the same shortest length, take the one with the fewest towns, and if there is still a tie, the one whose list of towns comes first when compared town by town in alphabetical order.

**Result:** List<String>: one text per query, in the order of the queries
