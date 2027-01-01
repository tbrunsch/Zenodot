# Script collection

Scripts of an AI agent, exactly as the agent wrote them. `ScriptCollectionTest` executes them with Zenodot and with Java. The [report](../../../zenodot-documentation/docs/ScriptReport.md) describes where
they come from and what they show.

| Folder | Content |
|---|---|
| `tasks` | The texts of the 30 tasks |
| `inputs` | The variables of each task, as Java declarations. The tasks 16 to 30 also have the variable `project` of `SampleProject`. |
| `zenodot` | The scripts for the tasks. The test checks that Zenodot and Java return the same result, that it is the result of the solution, and that no access would cause a question to the user. |
| `solutions` | The solutions for the tasks, written in Java independently of the scripts |
| `groovy` | The Groovy scripts for the same tasks. No test executes them. |
| `examples` | 20 more scripts from a preliminary test. The test checks the same, except that there is no solution to compare with. |
| `unsupported` | Scripts that declare classes or enums, which Zenodot rejects. Each of them is in `examples` as well, rewritten by the agent after it had read the error message. |

To add a script without a task, put it into `examples`. Do not change scripts that fail: if Zenodot is wrong, fix Zenodot.
