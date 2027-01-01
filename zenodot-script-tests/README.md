# Zenodot Script Tests

Most tests of Zenodot check single constructs. This module checks whether longer scripts work: does Zenodot execute them like Java, and do harmless scripts run without a question to the user?

An AI agent wrote the scripts, and they are stored exactly as the agent wrote them. The [report](../zenodot-documentation/docs/ScriptReport.md) describes where they come from and what they show.

## How the test works

`ScriptCollectionTest` executes each script twice and compares the results:

1. Zenodot executes the script, with the security tags for Java, Zenodot and the measurement API. An access with the tag "security" would cause a question to the user, so the test fails.
2. `JavaSource` turns the script into a Java class, `JavaCompilation` compiles it with `javac`, and Java executes it. Therefore, the test needs a JDK. A JRE is not enough.

So Java decides which result is right, not the author of the test.

## Scripts

The folders are in `resources/scripts`:

| Folder | Content |
|---|---|
| `tasks` | The texts of 30 tasks |
| `inputs` | The variables of each task, as Java declarations. The tasks 16 to 30 also use the variable `project`, see [below](#measurement-api). |
| `zenodot` | The scripts for the tasks. The test also compares their results with those of the solutions. |
| `solutions` | The solutions for the tasks, written in Java independently of the scripts |
| `groovy` | The Groovy scripts for the same tasks. No test executes them, because Groovy is not part of the project. |
| `examples` | 20 more scripts from a preliminary test. There are no solutions for them. |
| `unsupported` | Scripts that declare classes or enums. The test checks that Zenodot rejects them with the right message. Each of them is in `examples` as well, rewritten by the agent after it had read this message. |

## Measurement API

The package `measurement` contains a small API for measurement data: a `Project` has groups, a `Group` has channels, and a `Channel` has values with a `Unit`. It stands for the classes of an application that uses Zenodot, and is not part of Zenodot. `SampleProject` creates the data.

`MeasurementTags` assigns security tags to the methods that delete or export data. `Project.export(…)` writes nothing on purpose: the tests only check whether the user would be asked.

## Adding a script

Put it into `examples` as a text file whose name starts with a new number, e.g. `21-my-script.txt`. The test finds it automatically. The script defines its own data and returns a result that is the same in each run.

If a script fails, do not change it, but fix Zenodot. The exception are scripts that declare a class, an interface or an enum: move them to `unsupported`.
