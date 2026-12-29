# Zenodot: Introduction to the Java Layer

This document shows how the module `zenodot-java` checks, executes and completes Java code. It continues the
[Introduction](Introduction.md), which presents the main classes (`Interpreter`, `NodeHandler`, `Context`, `Policy`, `Value`) and
the way of a method call. Parsing is explained in the [Introduction to the Core](IntroductionCore.md): the Java layer only
registers the parselets of Java. So this document starts where the syntax tree is finished.

1. [The values of a script](#1-the-values-of-a-script)
2. [Analysis and execution](#2-analysis-and-execution)
3. [Names](#3-names)
4. [Types](#4-types)
5. [Calls and lambdas](#5-calls-and-lambdas)
6. [Statements](#6-statements)
7. [Errors and exceptions](#7-errors-and-exceptions)
8. [Expressions](#8-expressions)
9. [Completion](#9-completion)
10. [Compiled texts](#10-compiled-texts)
11. [Limits](#11-limits)

The example is the script of the introduction. The application passes `channels` as a `List<Channel>` with the channels A1, B1 and
A2, and the result is 2:

```java
int count = 0;
for (var channel : channels) {
    if (channel.getName().startsWith("A")) { count++; }
}
return count;
```

All examples of this document are in the test `JavaIntroductionTest` in this module.

## 1. The values of a script

**Each node of the syntax tree is evaluated by the handler of its class, and the result is a `Value`.** To see these values,
the test registers an extension that wraps a handler and logs what it returns:

```java
private static <N extends Node> void trace(ResolverBuilder resolver, Class<N> nodeClass, List<String> log) {
    NodeHandler<? super N> handler = resolver.getHandler(nodeClass);
    resolver.handler(nodeClass, (node, ctx) -> {
        Value value = handler.evaluate(node, ctx);
        String run = ctx.isExecution() ? "execution" : "analysis";
        log.add(run + ": " + ctx.getText().substring(node.getStart(), node.getEnd()) + " -> " + value);
        return value;
    });
}
```

- `resolver` is the `ResolverBuilder` that an extension gets. It contains the handlers of Java, and `getHandler` returns the one
  for `nodeClass`.
- `resolver.handler` replaces it. The new handler calls the old one, so nothing changes except for the log.
- `ctx` is the context of the evaluation. `ctx.isExecution()` tells the two runs of a script apart, see the next chapter.

For names and method calls, the values are (without package names):

| Node | Analysis | Execution, first channel |
|---|---|---|
| `channels` | unknown `List<Channel>` | the list, as `List<Channel>` |
| `channel` | unknown `Channel` | channel A1, as `Channel` |
| `channel.getName()` | unknown `String` | "A1", as `String` |
| `channel.getName().startsWith("A")` | unknown `boolean` | `true`, as `boolean` |
| `count` in `count++` | unknown `int` | 0, as `int` |

A `Value` always has the *declared type*, i.e. the type Java would give the expression. The object is only known if the run
computes it. Besides objects, there are values for a type (`String` in `String.valueOf(1)`), for a package, and for "no value"
(statements and `void` methods).

**An object that can be assigned to comes with a setter.** In `count++`, the handler of `++` evaluates its operand like any other
expression. The value of `count` contains a `Value.Setter`, which the handler calls with the new object. Fields and array elements
have one as well, final variables have none. So the operators `=`, `+=` and `++` need to know nothing about variables, fields and
arrays. Without setters, each of them would have to distinguish these cases.

## 2. Analysis and execution

**`CodeParser.evaluate` evaluates the tree twice with the same handlers: first without calling anything, then for real.** In the
first run, the handler of the loop (`JavaHandlers.forEachStatement`) does not iterate. It evaluates the body once, with an unknown
channel:

```java
if (!ctx.isExecution()) {
    Context loopCtx = ctx.withNewScope().typesOnly();
    loopCtx.declareVariable(node.getName(), name, Value.indeterminate(variableType), node.isFinal());
    inLoop(loopCtx).evaluate(node.getBody());
    return Value.VOID;
}
```

- `withNewScope` returns a context in which the variables of the loop are declared.
- `typesOnly` returns a context that only determines types. Whatever is evaluated with it calls no method and does not see the values of
  variables and fields.
- `Value.indeterminate` is the unknown `Channel` from the table above.
- `inLoop` allows `break` and `continue`, see [chapter 6](#6-statements).

The execution evaluates the body three times, once for each channel.

**What a run computes is part of the context (`Policy`), not a global state.** Hence, a handler can use a stricter context for a part
of the text, as above. Contexts are immutable: `typesOnly` returns a new one, and the rest of the script is not affected. The
[Architecture](Architecture.md#runs-and-policies) lists what each run computes.

The analysis checks everything, even parts that are never executed: `if (false) { channels.foo(); }` is an error, as in Java.
It also continues after an error, with the next statement:

| Script | Errors |
|---|---|
| `int n = channels.siz(); int m = n + 1; return m.foo();` | "Unknown method 'siz'"<br>"Unknown method 'foo'" |
| `var n = channels.siz(); return n + 1;` | "Unknown method 'siz'"<br>"Cannot resolve symbol 'n'" |

In the first script, the type of `n` is known although its initial value is wrong. So `n` is declared, and `n + 1` is no error.
In the second one, nobody knows the type of `n`, which leads to a second error. Avoiding it would require an "unknown type" that all
handlers have to consider.

## 3. Names

**The parser does not know what a name means. The handlers find out from left to right.** For `java.util.Collections.emptyList()`,
they return:

| Node | Value |
|---|---|
| `java` | package `java` |
| `java.util` | package `java.util` |
| `java.util.Collections` | type `Collections` |
| `java.util.Collections.emptyList()` | an empty list, as `List<?>` |

The handler for `a.b` first evaluates `a`. Whether `b` is a class, a static field or a field of an object depends on the kind of the
result. For the first name, there is no such information. Then the handler (`JavaHandlers.simpleName`) looks in this order, and the first
match wins:

1. a variable of the script or the application
2. a field of `this`, i.e. of the object the application has passed to `evaluate`
3. a statically imported field
4. a class
5. a package

This is Java's order. The parser could not decide this, because it knows neither the variables nor the classes.

## 4. Types

**`var channel` is a `Channel`, because the type of the list is `List<Channel>` and not only `List`.** Java objects do not know
their type arguments: at runtime, the list is only an `ArrayList`. So the type arguments can only come from declarations. That is why the
declared type is part of each `Value`, and why it is a `JavaType` and not a `Class`.

The application provides the first type, with `JavaTypes.parameterized(List.class, Channel.class)` for the variable `channels`. From there,
types follow from declarations in Java classes. `GenericTypes` replaces the type variables:

- `List<E>` is an `Iterable<E>`, so the elements of a `List<Channel>` are channels.
- `Collection<E>` has the method `Stream<E> stream()`, so `channels.stream()` is a `Stream<Channel>`.

**If a type argument is unknown, the script need not cast, but the check moves to the execution.** The application may also have
passed the list just as `List`, here as `rawChannels`:

| Script | Result |
|---|---|
| `return rawChannels.get(0).getName();` | error in the analysis: an `Object` has no method `getName` |
| `Channel channel = rawChannels.get(0); return channel.getName();` | "A1" |
| `String s = rawChannels.get(0);` | `ClassCastException` in the execution |

Java would reject the second script and require a cast. For scripts this would be tedious, because applications often have to
pass values whose type arguments they do not know themselves.

## 5. Calls and lambdas

**Which method is called can depend on the arguments, and the type of a lambda depends on the method.** So a call is evaluated in
a fixed order. In this expression, it can be seen at `filter`:

```java
channels.stream().filter(c -> c.getName().startsWith("A")).count()
```

1. **Target**: `channels.stream()` is a `Stream<Channel>`. `Members` collects its methods with the name `filter`.
2. **Ordinary arguments** are evaluated from left to right. After each of them, methods that do not accept it are dropped. Here,
   there are none.
3. **Selection**: `OverloadResolver` chooses the best of the remaining methods. A lambda only counts with the number of its parameters
   and whether it returns a value.
4. **Lambdas**: now it is known that a `Predicate<? super Channel>` is expected. So `c` is a `Channel`, and the analysis checks the body
   of the lambda like that of a loop.
5. **Call**: in the execution, the lambda becomes a Java object that implements `Predicate` (a `Proxy`). When `filter` calls it, its body
   is evaluated.

**The handler of a lambda learns from its `Expectation` what it has to be.** Whoever evaluates a node can pass on what is
expected at this place: a parameter type, the type of the variable in an assignment, or the return type of a method. Most handlers do not
need this. A lambda has no type of its own, and neither has a method reference such as `Channel::getName`.

In `channels.stream().map(c -> c.getName())`, information also flows in the other direction: `map` returns a `Stream<R>`, and only the body of
the lambda tells that `R` is `String`. This is the task of `TypeInference`. It collects conditions such as "`String` is assigned
to `R`" and then determines `R`. The [Architecture](Architecture.md#values) describes the steps.

**The result of the selection is stored in the `ResolutionCache`**, together with the node and the types of the arguments. In the script,
`startsWith` is selected in the analysis, and all three iterations use this result.

## 6. Statements

**A statement is evaluated like an expression, but its value is always `VOID`.** Two things are special.

**Variables** live in a `Scope`, the class from the core. Each block, each iteration of a loop and each call of a lambda gets a child of
the current scope. So `channel` is unknown after the loop. Declaring `count` again within the loop is an error, as in Java.

**Jumps** such as `break` must leave any number of handlers at once. Therefore, they are exceptions:

- The handler of `break` throws a `BreakSignal`, and the loop catches it. `return` throws a `ReturnSignal` with its value, which is
  caught by the lambda, the method or, for the script itself, the `Interpreter`.
- An analysis throws none of them. Otherwise, it would not check the rest of the script.
- The context knows the possible targets (`JumpTargets`). A loop allows `break` for its body, and a lambda starts afresh. So a `break`
  outside of a loop or in a lambda within a loop is an error in the analysis.

The alternative would be a special result such as "break" that each handler has to check after each child. If one forgot this, the
script would continue at the wrong place. The exceptions have no stack trace, so they are cheap.

## 7. Errors and exceptions

**A script can catch exceptions as in Java, but nothing that is meant to stop it.** There are four cases, and each has its own class
inside the interpreter:

| What happens | Inside | Can the script catch it? | The application gets |
|---|---|---|---|
| The text is wrong, e.g. an unknown method. | `NodeException` | The script is not executed (except for [dynamic typing](#8-expressions)). | `SyntaxException` or `SemanticException` |
| Something fails in the execution, e.g. `channels.get(7)`, or the script uses `throw`. | `ScriptException` | yes, with `try` | `EvaluationException` |
| An access listener denies an access. | `AccessDenied` | no | `EvaluationException` |
| The timeout is exceeded. | `ExecutionAbortedError` | no | `ExecutionAbortedException` |

- The four exceptions in the last column are subclasses of `ParseException`, with a message and a position in the text. For
  `EvaluationException`, `getCause()` returns the original exception.
- The handler of `try` only catches `ScriptException`. So a script cannot circumvent a denied access or the timeout with
  `catch (Throwable t)`.
- Handlers create errors in the text with `ctx.error(node, message)`. The node provides the position.

## 8. Expressions

**For an expression, the application chooses how much the current values matter.** This makes a difference if a declared type says
little. In the example, `device` has the field `Object lastValue` and the method `Object read()`, and both contain or return a `String`:

| Expression | Static typing | Mixed typing (default) | Dynamic typing |
|---|---|---|---|
| `device.lastValue.length()` | error | 3 | 3 |
| `device.read().length()` | error | error | 3 |
| Checked before the execution | yes | yes | only the syntax |
| Does completion call methods? | no | no | yes |

- **Static typing** treats expressions like code: an `Object` has no method `length()`.
- **Mixed typing** also reads fields and array elements in the analysis, because this has no side effects. It uses the class of the
  object found there. It does not call `read()`, so nothing but `Object` is known about its result.
- **Dynamic typing** has no analysis before `evaluate`. When `length()` is evaluated, `read()` has already been called.

Mixed typing suits e.g. a debugger, where the user wants to see the members of the actual objects, but typing must not change anything.

**The current value of a variable or a field never causes an error in the analysis.** `device.channel` is `null`, but the following expression is
valid, because `isOpen()` returns `false`:

```java
device.isOpen() && device.channel.next != null
```

The analysis does not know what `isOpen()` returns. If it reported the access to `null`, it would reject a correct expression. So the
result of `device.channel.next` is simply unknown, and only the execution reports an exception if it gets there. The price is that an
exception that could have been predicted may come after side effects, as in Java.

Code always uses static typing. A script is written as Java, and it should be checked completely before it does anything.

## 9. Completion

**A completion run is an analysis that stops at the caret.** For `for (var channel : channels) { if (channel.get¦`, where `¦` is the
caret:

1. The parser creates a complete tree, although `)` and `}` are missing.
2. The `Interpreter` looks for the innermost node at the caret that can be completed. This is the `NameNode` `get`.
3. The handlers run as in an analysis. So `channel` is a `Channel` here, too.
4. The handler for the method call or field access evaluates `channel` and then calls `completeIfTarget` for the name. As this is the node
   at the caret, the context asks the registered `CompletionProvider`s and ends the run with their suggestions, by an exception as for `break`.

No code is written twice for this: whatever the analysis knows, completion knows as well. In `channels.stream().filter(c -> c.get¦`, the
parameter `c` has the type `Channel`, because the lambda is evaluated as described in [chapter 5](#5-calls-and-lambdas).

**The expectation determines the order of the suggestions.** After `double mean = channels.get(0).¦`, `getMean()` comes first,
after `String name = channels.get(0).¦`, it is `getName()`. `getCompletions` returns the suggestions with a rating, and the application
sorts them with `Parsers.COMPLETION_COMPARATOR`.

**Errors only matter if they prevent the suggestions.** After `channels.foo();`, completion works in the next statement. For
`chanels.get(0).get¦`, the run does not reach the caret, because `chanels` is unknown. Then the application gets this error.

## 10. Compiled texts

**`compile` performs the analysis once and keeps its result for many executions.**

```java
CompiledExpression compiled = parser.compile(script);
Object count = compiled.evaluate();
Object otherCount = compiled.evaluate(null, otherVariables);
```

`parser` is a `CodeParser` as in the introduction. The first parameter of `evaluate` is the object for `this`, here none.
`otherVariables` contains another list with the name `channels`.

Internally, the text is a `ParsedText`: the tree, `this`, the variables and the `ResolutionCache`. Each execution exchanges the values, but
not their types, because the analysis relies on them. So `evaluate` rejects variables that have other types than those used for compiling. The
values of `this` and the variables are neither in the tree nor in the cache. Several threads can therefore execute the same compiled text, each
with its own variables.

No bytecode is generated. That would probably make long calculations much faster. But the timeout is checked before each node, listeners are
called before each access, and handlers of extensions work on the tree. Generated code would have to contain all of this, and each
extension would have to provide a second implementation.

## 11. Limits

**What can be added easily? What has only syntax and meaning of its own is a new parselet with a handler. It becomes difficult where the
Java layer relies on something that holds for all types or calls.** The features are items of the
[Backlog](../../zenodot-core/docs/Backlog.md). None of them has been tried out; the assessment follows from the structure of the code.

**Easy**: new classes and registrations, existing code remains nearly unchanged.

| Feature | What is needed |
|---|---|
| `synchronized`, `assert` | a statement parselet and a handler each; for `assert` also a setting |
| Text blocks | a token rule and the conversion of the text |
| try-with-resources | the parselet and the handler of `try` |
| Operator `??`, module for `?.` | an extension |

**Several places**: the ideas stay the same, but existing classes have to be extended.

| Feature | What is needed |
|---|---|
| Labels for `break` and `continue` | The signals and `JumpTargets` have to contain the label. |
| Patterns, e.g. `x instanceof Channel c` | Here, an expression declares a variable, and where it is visible depends on `!`, `&&` and `if`. |
| Extension methods, e.g. `channel.mean()` for a static method | The search for methods has to find them. Calls are prepared for this: `GeneralizedExecutable` need not be a method of the target. |
| Loops in extensions | `EvaluationContext` has to offer jump targets. So far, only the Java layer can use them. |
| Own class loader | Classes are loaded in one place, but this place does not know the settings. |

**Restructuring**: an assumption of the Java layer no longer holds.

| Feature | Assumption |
|---|---|
| Classes declared in the script | Members are found by reflection, so each type needs a Java class. `JavaType` is an interface and could describe others, but Java code can only call a class that exists as bytecode. |
| Generic methods in the script | `TypeInference` reads type variables from a Java method. |
| Selecting overloads like Java in all cases | Methods are selected by the classes of the arguments, type arguments are inferred separately. Java does both together. |

**Not reliable with this architecture**: a limit for the memory of a script. It runs in the Java process of the application. Java can at most
tell how much a thread has allocated, but not how much of it is still in use, and a single call of a Java method can already allocate
too much. A reliable limit requires a process of its own.

How to write an extension is described in the [Extension Guide](ExtensionGuide.md).
