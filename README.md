# Zjar

Zjar is a planned ahead-of-time compiler, written in Zig, that turns the JVM bytecode of an application JAR into a native executable through LLVM. The first target is macOS on Apple Silicon (arm64 Mach-O). The produced executable must not start, embed or link a JVM.

**Status:** early development. `zjar build` does not exist yet, and no compatibility or performance claim is made. The roadmap, scope and decisions are in [plan.md](plan.md).

## What works today

- `zjar inspect app.jar [--main-class <name>]` reads a JAR with a bounded, read-only ZIP reader (stored and deflated entries, CRC-checked, size limits, no ZIP64, no extraction to disk) and parses the main section of `META-INF/MANIFEST.MF`.
- Every `.class` entry goes through the class-file parser that `build` will use (`src/classfile.zig`): bounded reads, constant-pool indices and kinds checked, modified UTF-8, class and member names, field and method descriptors, access flags, `Code` attributes (exception table ranges, `max_locals` against the arguments), `StackMapTable` kept raw for the verifier, `BootstrapMethods` and attribute lengths. Bytecode is not decoded or verified yet.
- The report lists entries, the entry point (`public static void main(String[])` of `Main-Class` or `--main-class`), methods, class-file versions and the things milestone 1 refuses (multi-release JARs, `Class-Path`, versions other than the Java 17 baseline, preview classes) or cannot load (a class stored under another name, a missing or non-static `main`).
- Errors name the input file, the JAR entry and, for the manifest, the line; for a class file, the field or method and the byte offset in the class file. Nothing is written to stdout when inspection fails.
- Two milestone 1 fixtures are built from Java source at test time and run on the reference JVM to record the oracle output.

```text
$ zjar inspect build/fixtures/m1/loop-branch-call/loop-branch-call.jar
archive: build/fixtures/m1/loop-branch-call/loop-branch-call.jar
entries: 6 (classes 2, directories 3, other 1)
main-class: com.example.Main
entry-point: com/example/Main.main([Ljava/lang/String;)V
methods: 6 (bytecode 100 bytes)
class-file versions:
  61.0: 2 class(es)
notes:
  none
```

Exit status is provisional: `0` on success, `1` on any failure, until the exit codes in plan.md open question 4 are decided.

## Build and test

Tools are pinned in [mise.toml](mise.toml): Zig 0.17.1, Temurin JDK 17 (fixtures and oracle only) and CUE (CI generation).

```bash
mise install
```

```bash
mise run build
```

```bash
mise run test
```

`mise run test` runs the unit tests (`zig build test`) and `scripts/fixtures.sh`, which compiles every fixture under `fixtures/` with `javac --release 17`, packs a repeatable JAR, records the JVM's stdout, stderr and exit status under `build/fixtures/`, checks `zjar inspect` on it and checks that damaged archives, a truncated class and a bad `--main-class` are refused. `mise run test:fuzz` runs a bounded fuzz smoke run of the inspect path and the class-file parser; `zig build test --fuzz` fuzzes without a bound.

## Layout

| Path | Contents |
| --- | --- |
| `src/zip.zig` | Bounded ZIP reader and its tests |
| `src/manifest.zig` | Manifest main-section parser and its tests |
| `src/classfile.zig` | Class-file parser, entry-point selection, a test class builder and their tests |
| `src/text.zig` | Escaping of names taken from the archive |
| `src/inspect.zig` | `zjar inspect` report |
| `src/main.zig` | Command-line entry point |
| `fixtures/<suite>/<name>/` | Java sources of a fixture and the expected JVM stdout |
| `scripts/fixtures.sh` | Builds fixtures and records the JVM oracle |
| `ci/ci.cue` | Source of `.github/workflows/ci.yml`; regenerate with `mise run ci:gen` |

## CI

CI runs on pull requests and manual dispatch on a GitHub-hosted macOS arm64 runner. It checks that the workflow YAML matches `ci/ci.cue`, runs the unit tests, the fixture tests and a bounded fuzz smoke run, and writes the commit, host, toolchain versions and skipped coverage to the job summary.

## License

Zjar is licensed under the [Apache License 2.0](LICENSE).
