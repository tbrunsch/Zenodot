# Zenodot: Scripts with Errors

What does Zenodot do with a script that contains mistakes? An AI agent can forget a bracket, mix up two variables or stop in the middle of its answer. This report describes a measurement with 100,000 randomly changed scripts on 2027-01-02. The criteria were fixed before it.

## Result

| Criterion | Limit | Result |
|---|---|---|
| Internal exceptions of Zenodot | 0 | **0** of 100,000 |
| Errors with a position outside of the text | 0 | **0** of 100,000 |
| Runs that do not end within one second after their timeout | 0 | **0** of 100,000 |
| Scripts that `javac` accepts, but Zenodot rejects | 0 | **0** of 10,000, but see below |

These numbers are from the code after all [bug fixes](#bugs-found). Before them, 38 of 10,000 scripts were rejected only because of invisible characters, and one of 100,000 scripts reported a wrong kind of error.

The measurement was repeated whenever further bugs had been fixed, each time with other changes. In each of two earlier rounds, Zenodot rejected one of 10,000 scripts that `javac` accepts:

- **An additional `;` between two imports.** `javac` 8 and 17 accept this, `javac` 25 rejects it like Zenodot. Hence, we do not regard it as a bug.
- **A label:** the change turned `remaining--;` into `remaining:;`. Zenodot does not support labels, see the [Backlog](../../zenodot-core/docs/Backlog.md).

So the limit is met in the last round, but valid scripts that Zenodot rejects do exist. They are rare.

## What happened to the scripts

- **92 % were rejected before anything was executed.** In 97 % of these cases, the first error is reported in the changed line or the next one. Scripts that were cut off are not counted here, because their error is always at the end.
- **8 % were still accepted** (7,617 scripts). Many of them are valid, e.g. if a blank is missing or a number has changed. Of these, 6,748 returned a result, 520 failed during the execution, and 349 were aborted by the timeout of one second, because the change had led to an endless loop or a long calculation.

An accepted script need not do what was intended. No check can find a wrong number.

**Scripts that were cut off** deserve attention: 632 of 18,100 (3 %) were accepted. If the cut is between two statements, the rest can be valid, and Zenodot executes it and returns `null`. The [Instructions for AI Agents](AgentInstructions.md) describe what an application can do about it.

## Comparison with Groovy

Groovy 2.4.12 got the same kinds of changes, applied to its own scripts for 23 of the tasks:

| | Zenodot | Groovy | Groovy with `@CompileStatic` |
|---|---|---|---|
| Changed scripts that are accepted before the execution | 654 of 10,120 (6 %) | 2,749 of 10,120 (27 %) | 750 of 10,120 (7 %) |
| First error in the changed or the next line | 98 % | 95 % | 95 % |

- **By default, Groovy starts about four times as many changed scripts.** This is no bug, but how a dynamic language works: a wrong name is only noticed when it is used. By then, the script may already have changed something.
- **With `@CompileStatic`, Groovy is about as strict as Zenodot.** But then it also rejects 7 of the 30 original scripts, which the agent had written for Groovy without this option. Therefore, the comparison only contains the other 23 tasks.

## Bugs found

The search found eight bugs in Zenodot. All of them are fixed, each with its own test:

1. **Invisible characters in names**, e.g. a zero-width blank from copied text. Java ignores them, Zenodot treated two names that look the same as different.
2. **`List<>` as the type of a variable** was accepted. Java only allows `<>` when an object is created.
3. **A wrong result of a lambda** was reported as an error of the text during the execution. Now it is a `ClassCastException`, which the script can catch.
4. **`toString()` without an object for `this`** passed the check, but was an unknown method during the execution. Now it fails like `this.toString()`.
5. **A missing security tag.** If a class implements a generic interface, e.g. `Sink<String>`, the compiler adds an invisible method `put(Object)` that calls `put(String)`. A script could call the invisible method, and then the tag of `put(String)` was missing. So the application would not have asked the user. Now the tags of both methods count.
6. **Calls of such invisible methods** passed the check. `"a".compareTo(5)` only failed during the execution. Now it is an error before the execution, as in Java.
7. **`1_`** was accepted as a number. Java only allows underscores between digits.
8. **`HashMap.Entry`** was an unknown class, because `HashMap` inherits it from the interface `Map`.

None of them crashed Zenodot. The fifth one matters most, because a script could get around a security tag. The criteria above did not reveal the last four: they were found by looking at the scripts that only `javac` rejects, and by trying similar code.

## Where Zenodot is less strict than Java

Of the 10,000 scripts that were also checked by `javac`, Zenodot accepted 83 that `javac` rejected:

| Number | Reason |
|---|---|
| 49 | The script ends without returning a result. Zenodot returns `null`. |
| 16 | The unusual character U+2028, which Zenodot treats as a blank |
| 14 | Types that do not match, above all type arguments. Zenodot checks these during the execution. |
| 2 | Code that can never be reached |
| 2 | A variable that may not have a value yet. In Zenodot, it starts with `0`, `false` or `null`. |

## What the result does not show

- **The changes are random.** An agent makes other mistakes, e.g. it calls methods that do not exist. Each script has one change only.
- **No attacks.** The [Introduction to Security](IntroductionSecurity.md) describes how to protect an application.
- **No limit for memory.** A script can still use up the memory of the application.
- **One version of Java.** The measurement ran with Java 17.

## How it was measured

**Scripts:** the 50 scripts of the [collection](../../zenodot-script-tests/README.md), which an AI agent wrote. Each one was changed 2,000 times.

**Changes:** there are 11 kinds, equally often. A token is deleted, duplicated, swapped with the next one, replaced by another one or by a similar one, or another token is inserted. A character is deleted, replaced or inserted. Or the script is cut off, before a token or before a character.

**Execution:** each script was checked, its constructs were listed, and code completion and the information about arguments were requested at the changed position. If the check accepted the script, it was executed with a timeout of one second. Accesses with the tag "security" were denied.

**Start:** all original scripts ran once before. In a new process, the first script with an import needs about 1.5 s more, because Zenodot scans the class path. An application can do this at its start with `Parsers.preloadClasses()`.

**Repetition:** the measurement before the bug fixes used the seed 20270102. After them, it used the seeds 20270107 and 20270108 with 50,000 changes each. The rounds in between used 20270103, and 20270105 with 20270106. `RobustnessTest` contains the measurement, and a small part of it runs in each build. The [readme](../../zenodot-script-tests/README.md#changed-scripts) describes how to repeat it. The comparison with Groovy is not in the repository, because Groovy is not part of the project.
