# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build Commands

```bash
# 1. Generate parser from grammar (only needed when LANSet.g4 changes)
./generateParser.sh

# 2. Build compiler and produce lansetc.jar
./build.sh

# 3. Run all tests
./runTests.sh
```

No build framework (Maven/Gradle) is used — plain `javac` with shell scripts.

**Prerequisites**: JDK 8+, `lib/antlr-4.9.2-complete.jar` present.

## Compiling and Running a LANSet Program

```bash
java -jar lansetc.jar example.lans   # produces example.class
java example                          # run the compiled program
```

## Testing

Tests live in `tests/`. `runTests.sh` compiles each `.lans` file, runs the resulting `.class`, and diffs stdout against `tests/results/expectedOut/<name>.expected`. Interactive tests supply stdin from `tests/interactiveInput/<name>.lans.in`.

To test a single program manually:
```bash
java -jar lansetc.jar tests/SelectionSort.lans
java SelectionSort
```

If `runTests.sh` detects diffs it generates `acceptance.sh` to accept new output as baseline.

## Architecture

LANSet is an ANTLR4 compiler that walks its own parse tree and directly emits JVM bytecode (no intermediate AST).

### Compilation Pipeline

```
source.lans
  → ANTLR4 Lexer/Parser (generated into src/generated/ from LANSet.g4)
  → LANSetBaseVisitorImpl  (semantic analysis + code generation, single-pass)
  → Bytecode / BytecodeWriter  (low-level JVM .class file construction)
  → example.class
```

### Key Source Files (`src/LANSet/`)

| File | Role |
|------|------|
| `LANSet.java` | Entry point; ANTLR pipeline setup |
| `LANSet.g4` | Lexer + parser grammar (Catalan keywords) |
| `LANSetBaseVisitorImpl.java` | The core visitor: type-checks every node and emits bytecode inline |
| `BytecodeWriter.java` | Thin helper that delegates to `Bytecode` for common instruction sequences |
| `SymTable.java` | Scoped symbol table (HashMap-based) |
| `Registre.java` | Symbol entry: name, type, JVM local index, etc. |
| `ReturnStruct.java` | Value passed between visitor methods (type + metadata) |
| `C_TYPE.java` / `C_SUPERTYPE.java` | Enums for the type system |
| `Constants.java` | String constants for type names |
| `Companion.java` | Static utilities: type coercion checks, error reporting |

### Bytecode Library (`lib/LANSet/Bytecode/`)

A hand-written JVM `.class` file emitter (no ASM/BCEL dependency):

| File | Role |
|------|------|
| `Bytecode.java` | Builds the full `.class` binary: constant pool, methods, attributes |
| `ConstantPool.java` | Tracks constant pool entries; deduplicates via a cache |
| `CMethod.java` | Accumulates instructions for a single method |
| `Constants.java` | JVM opcode IDs |

### Language Summary (LANSet syntax)

- **Types**: `car` (char), `enter` (int), `real` (float), `boolea` (bool), `vector`, `tupla`
- **I/O**: `llegir` (read), `escriure` / `escriureln` (write / writeln)
- **Control**: `si…llavors…altrament…fsi`, `per`, `mentre`
- **Parameters**: `ent` (by value), `entsor` (by reference)
- **Program wrapper**: `programa <name> … fprograma`

Generated parser code lives in `src/generated/` (git-ignored; recreate with `./generateParser.sh`).
