# Nova source language in the 0.1.0 toolchain

A script mod has a single source entry selected by the manifest. The entry declares one mod. [Parser.java](../../nova-compiler/src/main/java/dev/nova/compiler/Parser.java) defines syntax. [Checker.java](../../nova-compiler/src/main/java/dev/nova/compiler/Checker.java) checks types, declaration schemas and handler signatures. [JavaBackend.java](../../nova-compiler/src/main/java/dev/nova/compiler/JavaBackend.java) emits a JVM program through javac. There is no separate runtime interpreter.

## Core grammar

This is a compact grammar of the working subset. Brackets mean optional and braces mean repetition outside quoted terminals.

~~~text
program     = { declaration } ;
declaration = "mod" string properties | function | handler | command | content | import | module ;
function    = "fn" id "(" [ param { "," param } ] ")" [ "->" type ] block ;
param       = id ":" type ;
handler     = "on" id "(" [ id { "," id } ] ")" block ;
properties  = "{" { id "=" expression } "}" ;
block       = "{" { statement } "}" ;
statement   = ("let" | "var") id [ ":" type ] "=" expression
            | id "=" expression | call | "return" [ expression ]
            | conditional | "while" expression block
            | "for" "(" "var" id "in" expression ")" block ;
conditional = "if" expression block [ "else" (block | conditional) ] ;
import      = "import" id [ "{" [ id { "," id } ] "}" ] ;
module      = "module" id "{" { ("export" | "open") id } "}" ;
~~~

The [event example](../../examples/06-game-events/src/main.nova) demonstrates typed functions, assignment, branches and a loop. Compare [a command with execute](../../examples/05-custom-command/src/main.nova), [an item](../../examples/03-custom-item/src/main.nova) and [a block](../../examples/04-custom-block/src/main.nova). Compilation alone cannot show whether a particular game registry accepts a declaration.

## Expressions and types

Use `int`, `float`, `bool` and `string` for scalar values. Functions default to a void result. `let` prevents rebinding and `var` permits assignment. A list bound with let can still receive elements. Operator groups, from lowest to highest precedence, are logical OR, logical AND, equality, comparisons, addition/subtraction, multiplication/division/remainder, unary and postfix access/calls. Use parentheses for grouping. There are no user-defined classes, structs or catch blocks in the entry grammar.

The built-in calls include `log`, `list()`, `map()` and `set()`. Generated collections use integers for list and set elements, and string keys with integer values for maps. The following handler body is exercised by [CompilerTests.java](../../nova-compiler/src/test/java/dev/nova/compiler/CompilerTests.java) with a mod declaration. It logs `sum 7` per dispatch.

~~~text
on tick(n) {
    let values = list()
    values.add(3)
    values.add(4)
    var total = 0
    for (var value in values) {
        total = total + value
    }
    log(" SUM ".trim().to_lower() + " " + total)
}
~~~

`Player` exposes player data and methods in applicable callbacks. A host test double exercises player methods in isolation. Real game bindings require their own checks. Module and import declarations produce metadata. An import emits NOVA2074 because no source linker resolves external symbols. Project dependencies use the manifest and CLI resolver independently.

## Diagnostics

Use `nova check src/main.nova` for source diagnostics, `nova validate` for project and graph checks and `nova build` for JVM generation. Parser recovery synchronizes at top-level declarations. Fix syntax errors first. Semantic analysis runs after syntax succeeds. NOVA9001 reports a failure compiling generated Java. Retain the smallest failing source, compiler version and diagnostic when reporting it. Enable the JVM property `nova.compiler.trace=true` only for local classpath diagnosis because its output may reveal local paths.
