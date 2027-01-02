<!-- START doctoc generated TOC please keep comment here to allow auto update -->
<!-- DON'T EDIT THIS SECTION, INSTEAD RE-RUN doctoc TO UPDATE -->
# Table of Contents

- [Zenodot Script Tests](#zenodot-script-tests)
  - [How the test works](#how-the-test-works)
  - [Changed scripts](#changed-scripts)
  - [Scripts](#scripts)
  - [Measurement API](#measurement-api)
  - [Adding a script](#adding-a-script)

<!-- END doctoc generated TOC please keep comment here to allow auto update -->

# Zenodot Script Tests

Most tests of Zenodot check single constructs. This module checks whether longer scripts work: does Zenodot execute them like Java, and do harmless scripts run without a question to the user?

An AI agent wrote the scripts, and they are stored exactly as the agent wrote them. The [report](../zenodot-documentation/docs/ScriptReport.md) describes where they come from and what they show.

## How the test works

`ScriptCollectionTest` executes each script twice and compares the results:

1. Zenodot executes the script, with the security tags for Java, Zenodot and the measurement API. An access with the tag "security" would cause a question to the user, so the test fails.
2. `JavaSource` turns the script into a Java class, `JavaCompilation` compiles it with `javac`, and Java executes it. Therefore, the test needs a JDK. A JRE is not enough.

So Java decides which result is right, not the author of the test.

## Changed scripts

`RobustnessTest` executes the scripts with random changes, as they can be caused by an agent that makes mistakes or an answer that is cut off: tokens or single characters are deleted, inserted, replaced or swapped, or the rest of the script is missing. `ScriptChange` contains all kinds of changes.

Each changed script must end in one of three ways: with an error whose position is inside the text, with a normal result, or with an abort by the timeout. Everything else is a bug in Zenodot, e.g. an internal exception or a run that does not end. Code completion and the other functions for editors are called as well, at the position of the change.

In each build, the test uses the same 2,200 changes. A failure names the script, the number of the change and the seed. System properties lead to other changes:

| Property | Meaning | Default |
|---|---|---|
| `robustness.changes` | Number of changes for each of the 50 scripts | 44 |
| `robustness.seed` | Another seed leads to other changes | 1 |
| `robustness.javac` | How many of the changes are also checked by `javac` for each script. If `javac` accepts one of them, Zenodot must accept it, too. | 0 |
| `robustness.tolerance` | How many milliseconds after its timeout a run may end | 10000 |
| `robustness.threads` | Number of threads | 4 |
| `robustness.report` | A file for the numbers and for the scripts that are worth a look | none |

For example, `mvn test -pl zenodot-script-tests -am -Dtest=RobustnessTest -Dsurefire.failIfNoSpecifiedTests=false -Drobustness.changes=220 -Drobustness.seed=2` checks 11,000 changes.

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
