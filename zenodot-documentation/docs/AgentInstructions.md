# Zenodot: Instructions for AI Agents

An AI agent that writes scripts for Zenodot needs to know what a script looks like. Copy this text into its instructions or into the description of
the tool that executes the scripts:

```text
Write the script in Java 8, as statements without a surrounding class and without a main method.
- Return the result with "return".
- Write imports at the start of the script, if you need any.
- Declare methods at the top level, next to the statements. They can use the variables declared before them.
- Do not declare classes, interfaces, enums or anonymous classes. Use maps, lists or arrays instead, and lambdas for functional interfaces.
- Do not declare generic methods. Use concrete types or Object instead.
- Do not use labels for "break" and "continue".
```

Add what only your application knows:

- the packages and classes that are already imported (`importPackages` and `importClasses` of the `ParserSettingsBuilder`),
- the variables and their types, and the methods the script can call without an object,
- the classes of your application with their methods, if possible with a short description,
- that the user may refuse an access, if your application asks before critical accesses (see [Introduction to Security](IntroductionSecurity.md)).

If a script fails, send the message of the exception back to the agent. It contains the position, and for the declarations mentioned above, where possible,
what to do instead.

**Check whether there is a result.** If the answer of the agent is cut off, e.g. because it has become too long, the part that has arrived can be a valid script. Zenodot executes it
and returns `null`, because the `return` at the end is missing. So treat `null` as a failure if your application expects a result, and check whether the service that
provides the agent reports that an answer is incomplete. This is best done before the execution, because the first part of a script can already change something.

`AgentInstructionsTest` checks the statements of the text. Scripts can also use some features of newer Java versions, e.g. `var`, switch expressions and text blocks. The text does
not mention them, because an agent can do without them.
