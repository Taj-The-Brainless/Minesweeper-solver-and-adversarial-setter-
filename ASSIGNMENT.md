# Minesweeper

Your task is to implement a pair of bots for playing Minesweeper, a Setter and a Solver.
- The Setter is tasked with maintaining the board state.
- The Solver is tasked with identifying all bombs.

There is a catch: the Setter does not have to commit to a board at the start of a game.
Instead, the Setter can dynamically pick where the bombs are based on the moves of the Solver.

Tasks overview:
- Rename `cub.sdt.cads.student` into `cub.sdt.cads.yourname` and define a subclass of `Solution`.
  - Don't rename the `student` directory in the repository root.
- 15 points: Implement a `Solver` that can reliably solve a 10x10 grid.
- 15 points: Implement a `Setter` that can reliably challenge bad "insufficient information" moves.
- 20 points: Implement a `Setter` that punishes any suboptimal play.
- 20 points: Optimize your solutions.

We will additionally have a competition between everyone's setters and solvers,
and you can receive bonus points for your code's performance in the competition.

## Repository structure

The repository is split into three modules:
- `app` contains the `main` function, that can be used to test your solver and setter.
- `common` contains the interfaces that you need to implement to solve the assignment.
- `student` should contain your solution to the assignment.

Only the contents of `student` will be used for grading.
You can modify `app` for your personal testing.
Don't modify `common`, since your code will need to compile with the original definitions.

## Game state

The game proceeds on a board of cells.
Every cell is either unknown, safe, or has a bomb.
If a cell is safe, it contains the number of bombs that will be adjacent to it when
all cells are revealed.

The state of unknown cells is not predetermined, but is constrained by
the contents of the solved cells.
That is, the Setter may decide on the placement of the bombs based on the Solver's moves,
as long as it does not contradict its earlier responses.

## Game progression

Initially, both Setter and Solver know the size of the board and the number of bombs
that will need to be placed.
The game proceeds in turns, each of which starts with the Solver picking a move.
There are four legal moves:
1. Claim a particular cell has a bomb.
2. Claim a particular cell is safe.
3. Claim there is no legal way to arrange the bombs.
4. Claim there is insufficient information to make a move.

When all cells are revealed, the Solver wins.

**Rule against contradictions:** If at any point a player makes a move that is inconsistent with the available information
(such as the Solver making a claim about an already-revealed cell, or the Setter contradicting
its earlier responses), that player immediately loses the game.

### Claim there is a bomb

When the Solver claims a cell at a certain position has a bomb,
the Setter must either confirm or deny this.
If the Setter confirms it, play proceeds as usual.
If the Setter denies it, the Setter must provide a valid list of bombs
and the Solver loses the game.

### Claim cell is safe

When the Solver claims a cell at a certain position is safe,
the Setter must either confirm this and provide the number of adjacent
bombs or deny this and provide a valid list of bombs (that includes one at the claimed location).
If the Setter confirms it, play proceeds as usual, otherwise the Solver loses the game.

### Claim there is no legal way to arrange the bombs

When the Solver claims there is no legal way to arrange the bombs,
the Setter must disprove this by providing a valid list of bombs.
If the Setter can do this, it wins; if it cannot, the Solver wins.

### Claim there is insufficient information to mark a cell

When the Solver claims that there is insufficient information
to mark any cell as definitely safe or definitely a bomb,
the Setter may either agree with this and reveal the value of
any position, or contest this and ask the Solver to provide
evidence that a certain (not yet revealed) cell's status is indeterminate.
In response, the Solver must provide two valid lists of bombs, one that includes
a bomb on the contested cell, and one that does not.
If the Solver successfully does this, the Setter must reveal the value of the contested cell.
If the Solver cannot do this, the Setter wins.

## Tasks and grading

Note: different setters and solvers may be good for different purposes.
Feel free to implement multiple and use the game configuration to decide
which one is most appropriate.

While your code must, of course, be correct for a passing grade,
you will be graded on your tests and your reports.
In particular, we will consider the following:
- Do the tests show that the system works as a whole?
- Do the tests cover edge cases?
- Do the things being tested make sense?
- Are parts of the solution split out and tested separately?
- Does the report cover what is interesting about the code?
- Does the report include analysis of the performance?
- Does the report discuss the tradeoffs made?
- Is the report to the point?

Your report does not need to be a separate file; comments can be sufficient.
We expect you to need 2-4 paragraphs per task, but the precise length will vary
on the complexity of your approach.

### Rename your package and directory

Rename `cub.sdt.cads.student` in `student` to instead be `cub.sdt.cads.yourname`.
You may use your real name or GitHub username, as long as we can connect it back to you.

Implement `cub.sdt.cads.common.Solution` to return your setter and solver implementation.
We will use this class to allow you to participate in the competition.

### Implement a Solver

Implement a Solver that successfully solves a fixed 10x10 grid given 100ms per move.
The solver should expect any "insufficient information" moves to be challenged.

### Implement a Setter

Implement a setter (or two separate setters) that can reliably catch bad moves made by the solver:
- "Insufficient information" moves when there is a cell that can be deduced.
- Moves that claim a cell is safe or has a bomb, when this is not guaranteed.

Similarly to the solver question, this should work on 10x10 grids given 100ms per move.

### Optimize your solution

Your setter and solver will participate in a competition, which will identify which solutions work best
when time is limited.
Optimize your solution (or develop new ones) to work even when the timeoutMillis value is very low.
While most points for this part will come from the competition, make sure to also document your optimizations;
this is what the points will be given for.