# Football league table

Make a league table from matches, where each entry has the form home team, goals, away team. Team names have no spaces. A result of -:- means that the match has not been played: it does not count, but both teams still appear in the table. A win gives 3 points, a draw 1 and a defeat 0. Sort by points, then goal difference, then goals scored, each from high to low, and finally by team name alphabetically. Write each row as rank. team played points goals scored:goals conceded, for example 1. Rovers 3 7 6:4. The ranks are simply 1, 2, 3 and so on, even if teams are level.

**Result:** List<String>: table rows from first to last
