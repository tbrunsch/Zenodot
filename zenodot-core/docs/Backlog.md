# Zenodot v2: Backlog

Items postponed on purpose and points not decided yet. See [Concept](Concept.md).

## Next

| Item | Note |
|---|---|
| Method references (`::`) | `String::valueOf`, `list::add`, `ArrayList::new`, `int[]::new`. Not supported yet: `String::valueOf` fails with "Expected an expression, but found type 'java.lang.String'". Needs an infix parselet for `::` and a handler that selects the method by the functional interface, like lambdas. |

## Postponed

| Item | Note |
|---|---|
| `switch` statement | Additional statement parselet. |
| Labels for `break`/`continue` | Additional statement parselet. |
| try-with-resources | Extension of the `try` parselet. |
| `var` | Java 10 syntax; first version parses Java 8 syntax. |
| Local and anonymous classes | Needs types declared in the script (type model) and, for classes that are not interfaces, bytecode generation. |
| Full compilation units (class and method declarations) | Same as above. |
| Generics in the type model | The type interface leaves room for it. |
| Tags for reflective calls | Map `Method.invoke(m, ...)` and similar calls to the tags of `m` in the runtime callback. |
| Constant variables | `final int x = 5; byte b = x;` is rejected; Java accepts it because `x` is a constant variable (JLS 4.12.4). Narrowing currently considers only literals and operators on them. |
| Default methods of lambdas | A lambda implements only the functional method (plus `toString`, `hashCode`, `equals`). |
| `instanceof` completion after a name in code | In code, `names inst` is parsed as the declaration `names inst;`, so `instanceof` is not suggested. In expressions it is. |

## Not decided yet

| Point | Note |
|---|---|
| None at the moment | Decided on 2026-12-21: postfix `++`/`--` and `? :` are included; the tokenizer skips trivia; the API names of the concept are used. |
