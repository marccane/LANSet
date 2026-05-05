# LANSet

An ANTLR4 compiler for a toy language with Catalan keywords that generates JVM bytecode directly — no intermediate AST, no bytecode libraries.

## Building

Requires JDK 8 or newer and `lib/antlr-4.9.2-complete.jar` (already included).

```bash
# 1. Generate parser from grammar (only needed when LANSet.g4 changes)
./generateParser.sh

# 2. Build compiler and produce lansetc.jar
./build.sh
```

## Compiling and running a LANSet program

```bash
java -jar lansetc.jar example.lans   # produces example.class
java example                          # run it
```

### Hello world

```
programa example
    escriureln("Hello world!");
fprograma
```

## Testing

```bash
./runTests.sh
```

Tests live in `tests/` (non-interactive) and `tests/interactive/` (read from stdin). The script compiles each `.lans` file, runs it, and diffs stdout against the expected output in `tests/results/expectedOut/`. If differences are found, an `acceptance.sh` script is generated to accept the new output as baseline.

## Language reference

### Types

| Keyword  | Meaning        |
|----------|----------------|
| `enter`  | integer        |
| `real`   | floating-point |
| `car`    | character      |
| `boolea` | boolean        |

User-defined types are declared in a `tipus` block before the program:

```
tipus
    natural: enter;
    IntArr: vector enter mida 10;
    IntArr1: vector enter mida 10 inici 1;   -- 1-based indexing
    Point: tupla real x; real y; ftupla;
ftipus
```

### Program structure

```
tipus ... ftipus             -- optional type declarations

funcio f(...) retorna enter; -- forward declarations
accio  g(...);               --   (required before programa)

constants
    enter MAX = 100;
fconstants

programa MyProgram
variables
    enter n;
    IntArr v;
fvariables

    -- statements

fprograma

funcio f(...) retorna enter  -- implementations
    retorna ...;
ffuncio

accio g(...)
    -- statements
faccio
```

### Statements

```
n = 5;                          -- assignment
llegir(n);                      -- read from stdin (also: llegir(v[i]), llegir(p.x))
escriure("val: ", n);           -- write without newline
escriureln("val: ", n);         -- write with newline
escriureln();                   -- blank line

si n > 0 llavors                -- if / else if
    escriureln("positive");
altrament
    escriureln("non-positive");
fsi

per i de 0 fins n - 1 fer       -- for loop (inclusive range)
    escriureln(v[i]);
fper

mentre n > 0 fer                -- while loop
    n = n - 1;
fmentre
```

### Expressions

```
3 + 4 * 2          -- arithmetic: + - * / (real div)  \ (int div)  % (modulo)
~n                 -- integer or float negation
a == b             -- equality: == != < <= > >=
cert & fals        -- short-circuit AND
cert | fals        -- short-circuit OR
no cert            -- boolean NOT
n > 0 ? n : ~n     -- ternary (nestable)
v[i]               -- vector element
p.x                -- tuple field
factorial(n)       -- function call as expression
```

Boolean literals are `cert` (true) and `fals` (false).

### Functions and actions

```
-- Function: returns a value
funcio quadrat(enter n) retorna enter
    retorna n * n;
ffuncio

-- Action: void, no return value
accio swap(entsor enter a, entsor enter b)
variables
    enter tmp;
fvariables
    tmp = a;
    a = b;
    b = tmp;
faccio
```

Parameter passing modes:
- `ent` (or no keyword) — by value (default)
- `entsor` — by reference; changes are written back to the caller's variable

Supported parameter types: all base types, vectors (passed as array reference), tuples (fields passed individually as consecutive parameters).

Recursion is supported for both functions and actions.

## Architecture

```
source.lans
  → ANTLR4 Lexer/Parser        (src/generated/, from LANSet.g4)
  → LANSetBaseVisitorImpl       (single-pass semantic analysis + codegen)
  → Bytecode / BytecodeWriter   (hand-written JVM .class file emitter)
  → example.class
```

Key source files under `src/LANSet/`:

| File | Role |
|------|------|
| `LANSet.g4` | Lexer + parser grammar |
| `LANSetBaseVisitorImpl.java` | Type checking and bytecode emission |
| `BytecodeWriter.java` | Helper for common instruction sequences |
| `SymTable.java` | Scoped symbol table |
| `Registre.java` | Symbol entry (name, type, JVM local index, …) |

The bytecode library under `lib/LANSet/Bytecode/` is a self-contained JVM `.class` file builder — no ASM or BCEL dependency.

## Troubleshooting

- **`NoClassDefFoundError: org/antlr/v4/runtime/TokenSource`** — `lib/antlr-4.9.2-complete.jar` must be in the current directory when running `lansetc.jar`.
- **Parser not found after editing the grammar** — re-run `./generateParser.sh` to regenerate `src/generated/`.
