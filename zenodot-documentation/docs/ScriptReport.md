# Zenodot: Scripts of an AI Agent

Can an AI agent write scripts for Zenodot, and does Zenodot execute them correctly? This report describes a measurement with 30 tasks on 2027-01-02. The criteria and the tasks were fixed before it.

## Result

| Criterion | Limit | Result |
|---|---|---|
| The script returns the expected result at the first attempt | at least 27 of 30 | **30 of 30** |
| The same after at most two corrections | at least 29 of 30 | **30 of 30**, no correction was necessary |
| Zenodot and Java return different results for the same script | never | **never** |
| A harmless script causes a question to the user | never | **never** |

For comparison, the agent also solved the tasks in Groovy 2.4.12, an older version that is still in use: 30 of 30 at the first attempt. So for these tasks, an agent gets along with Zenodot as well as with Groovy. The tasks are too easy to show a difference between the two.

## What the result does not show

- **The real success rate is not 100 %.** With 30 of 30 successes, it is probably above 90 %. More cannot be said with 30 tasks.
- **Streams do not occur.** The agent solved all tasks with loops; 10 of the 30 scripts contain lambdas, 4 method references and 10 methods of their own. The [preliminary test](#preliminary-test) covers streams.
- **One model only.** The same model wrote the tasks, the solutions and the scripts. Another model, above all a weaker one, may have more problems.
- **The scripts are short.** They have 13 to 108 lines, half of them at most 31.
- **Nothing about attacks.** All tasks are harmless. The [Introduction to Security](IntroductionSecurity.md) describes how to protect an application.
- **Nothing about invalid scripts.** The report about [scripts with errors](RobustnessReport.md) covers them.
- **Nothing about run times**, memory or several threads. The [Backlog](../../zenodot-core/docs/Backlog.md#further-evidence-of-maturity) contains items for this.

## How it was measured

**Tasks:** the agent wrote 50 tasks, and a separate call selected 30. Of these, 15 need only the JDK, e.g. a loan schedule, a formula evaluator or a route search. The other 15 use an invented API for measurement data, e.g. to find dropouts of a sensor.
Each task defines its input data and the exact form of the result.

**Expected results:** a separate call wrote a Java program for each task. Their results were checked with a second program in Python, and the simple ones by reading. All 30 were correct.

**Scripts:** the agent got the [Instructions for AI Agents](AgentInstructions.md), the imported packages, the signatures of the invented API with one line of description each, and the tasks. For Groovy, the instructions only said how to return the result and where to write imports.
One call wrote 5 scripts, without executing them or seeing any error. So scripts of the same call may resemble each other.

**No knowledge of Zenodot:** each call started with an empty context, without tools. It only contained the texts above. The same holds for the calls that wrote the tasks and the solutions.

**Execution:** with Java 8, 11 and 17. Numbers were compared with a relative tolerance of 1e-9 and independently of their type, maps independently of their order. An access with the tag "security" counted as a question to the user.
To compare Zenodot with Java, each script was also put into a class and compiled with `javac`.

**Model:** Claude Opus 5.6 with the effort level "medium". The calls used 189,519 tokens in total, including the tasks and the solutions.

**Check of the measurement:** scripts with deliberate errors, e.g. a value that is wrong by a millionth, a list in the wrong order or an export of data, were all detected.

## Preliminary test

Before the measurement, an agent wrote 20 other scripts with 37 to 81 lines. They do not count, because this agent was not completely without context: it knew some notes about the project, but no description of what Zenodot can do. It was told to write "Java 8 with top-level statements", but not that classes cannot be declared.

- 13 of 20 scripts ran at the first attempt, with the same result as in Java.
- The other 7 declared a class or an enum, which Zenodot rejects.
- After the agent had read the error message once, all 7 ran and returned the same result as the original in Java.
- The price: according to the agent, 3 of these 7 scripts are noticeably harder to read, because maps and arrays replace the classes.

13 of the 20 scripts that run use streams. This limit is the reason for the hint in the instructions. With the hint, none of the 30 scripts of the measurement declared a class.

## Tasks and scripts

Everything is in `zenodot-script-tests/resources/scripts`; the [readme](../../zenodot-script-tests/README.md) of the module describes the folders. `ScriptCollectionTest` executes the scripts for Zenodot in each build and compares them with Java.
The Groovy scripts are not executed there, because Groovy is not part of the project.
