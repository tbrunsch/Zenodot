# Game of Life generations

Simulate Conway's Game of Life on the grid in start, where # is a living cell and . is a dead one. A living cell survives with 2 or 3 living neighbours, a dead cell comes to life with exactly 3, and all other cells are dead in the next generation. Each cell has up to 8 neighbours, including diagonals; everything outside the grid is always dead. Run it for the number of steps in generations. Return the final grid and the number of living cells in every generation, including the start.

**Result:** Map<String, Object> with "grid" -> List<String> (rows in the same format as the input) and "alive" -> List<Integer> (generations + 1 counts, beginning with the start grid)
