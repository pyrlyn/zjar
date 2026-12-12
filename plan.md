# Zjar — JAR-to-native compiler roadmap

Status: design plan. No compatibility, performance, or release claims have been verified yet.

## 1. Product and scope

Zjar is an ahead-of-time compiler written in Zig. It takes an existing application JAR and, where supported, turns its JVM bytecode into a native executable using LLVM. The first target is Apple Silicon, producing an arm64 Mach-O on macOS. The executable must not start, embed, or dynamically link a JVM. A small Zjar runtime and normal operating-system libraries are allowed. A JDK is useful to build fixtures and serve as the differential-test oracle; it is not required by a compiled program at runtime.

Zjar is not a Java source compiler, a JAR launcher, or an automatic converter for every library. Input language is irrelevant once compiled, but Kotlin, Scala, and other JVM languages only become supported to the extent that their bytecode patterns and libraries are covered.

### Starting alternatives

| Variant | Delivers | Decision |
| --- | --- | --- |
| Inspector | JAR inventory, entry point, dependencies, bytecode diagnostics | Build as a small tool and use it to explain compiler refusals. |
| Standalone AOT | JAR → verified subset → LLVM IR → native executable | Primary architecture. Start with a deliberately small executable subset. |
| JVM-assisted launcher | Native stub plus a JVM for full Java execution | Not part of the AOT milestone. Never fall back to it silently. |

### Public CLI, provisional

~~~text
zjar inspect app.jar
zjar build app.jar -o app
zjar build app.jar --main-class com.example.Main -o app
zjar build app.jar --emit-llvm -o app.ll
~~~

Keep stdout and stderr separable, return documented exit codes, and include the JAR entry, class, method descriptor and bytecode offset in relevant errors. The native executable must not be left at its final path after a failed build. Defer configuration, package-manager integration and dependency downloading until they are necessary.

## 2. Milestone 1: a real executable on macOS arm64

### Input and compatibility contract

- One seekable JAR, no external classpath. Choose a single initial Java baseline: fixtures compiled with Java 17 (`javac --release 17`, class-file major version 61). Test and document the exact accepted class-file versions; reject anything outside that set. No preview classes.
- Parse the ZIP central directory and stored/deflated entries. Limit expansion, total bytes, entry count and nesting; reject duplicate class entries, truncated data and invalid CRC. Do not extract archive paths to disk or execute anything from the input.
- Read `META-INF/MANIFEST.MF` including folded lines and CRLF. Resolve `Main-Class` or a CLI override. Require `public static void main(String[])`. Initially accept unused arguments, not a fake Java array with observable semantics. Refuse manifests that require unsupported classpath behavior and reject multi-release JARs in this milestone.
- Decode class files and constant pools with checked bounds, checked references and method descriptors. Understand the attributes needed by the subset; preserve Java rules for optional attributes and do not silently ignore a required semantic feature.
- Make the initial subset explicit in a checked-in opcode table: integer constants, local integer load/store, stack operations needed by fixtures, 32-bit arithmetic/bitwise operations, comparisons, branches and loops, return, and same-JAR static calls with supported signatures. Support static helper methods across classes and recursion within the subset. Reject unsupported reachable initialization, fields, exception handling and allocation instead of substituting approximations.
- Support exactly documented output intrinsics, initially `System.out.println(int)` and, if the literal-only path fits, `println(String)` for constant literals. Match the whole recognized bytecode pattern and reject unsupported uses of those library values. Do not claim a functional implementation of `System`, `PrintStream` or Java strings.
- Test integer wrapping, masked shifts, signed comparisons and the Java `MIN_VALUE / -1` rule. Implement divide-by-zero with matching documented observable semantics or make division an explicitly unimplemented opcode for milestone 1; do not emit undefined LLVM behavior or silently change the result.
- Do not support heap objects, actual argument arrays, reflection, JNI, dynamic loading, threads, full exceptions, `invokedynamic` or the general JDK in this milestone.

### Compiler architecture and tasks

1. Pin the Zig compiler, supported LLVM/Clang toolchain and deployment target in a reproducible setup. Record what is needed on the host and disallow implicit network installation during compilation.
2. Implement bounded JAR and class-file readers. Test them independently on small byte fixtures before connecting them to the compiler. Emit stable diagnostics for malformed archives, versions, constants and descriptors.
3. Decode instruction boundaries, branch targets, local slots and operand effects. Build basic blocks and a control-flow graph. Validate stack shapes/types and compatible merge states, including malformed or inconsistent stack-map information as required by the subset. Treat unreachable code deliberately; archive structural validation is separate from support checks on reachable methods.
4. Resolve `main` and enumerate statically reachable methods. Reject unsupported instructions and unresolved symbols with actionable diagnostics. Avoid compiling unused library methods merely because their class is present.
5. Lower stack operations to a typed, testable internal IR with explicit block edges and value merges. Define integer semantics there, then lower to LLVM IR. Start with textual LLVM IR and a pinned external LLVM/Clang invocation; revisit the LLVM C API only when diagnostics, packaging or timings justify it. Do not couple the class-file parser to LLVM.
6. Generate the target triple and data layout using the pinned toolchain. Verify the LLVM IR, generate an arm64 object, link a Mach-O with a small Zig/C-ABI entry shim, and surface linker diagnostics. First produce a debuggable unoptimized binary; exercise an optimized build too to catch semantic errors. Run toolchain processes without a shell, in an isolated scratch directory.
7. Make `inspect` share the parser and verifier with `build`. Report entry-point selection, version, reachable methods and unsupported items without executing bytecode, invoking the linker, or writing into the input archive.
8. Add CI, example JAR sources and documented commands. Build fixture JARs from source, not from unexplained binaries. Record SHA, target, installed toolchain and which coverage ran; do not count platform skips as passes.

### Milestone 1 acceptance checklist

- [ ] A clean Apple Silicon checkout builds the compiler and the fixture JARs using documented tools.
- [ ] At least one fixture uses a loop, both sides of a branch, locals, and a static call in another class. Its native stdout, stderr and exit status match the reference JVM run.
- [ ] Integer edge cases, branch joins and recursive static calls pass differential tests at the supported optimization levels. Process tests are time-bounded.
- [ ] The produced binary is arm64 Mach-O, runs on a machine or isolated environment with no JVM on the runtime path, and has no JVM linkage in the binary inspection.
- [ ] Bad archive/class bytes, invalid branch/stack state, missing entry point or class, unsupported bytecode, and wrong target each produce a distinct diagnosable failure with no final artifact.
- [ ] The same input produces equivalent output/metadata across repeat builds, excluding declared linker/signature nondeterminism. A small documented sample demonstrates the full JAR → executable path.
- [ ] Tests and scope table are green at the exact commit; commands and current limitations appear in the documentation.

## 3. Additional roadmap toward full support

Implement these in dependency order. Each stage needs an explicit compatibility boundary, positive and negative fixtures, and a release note. Implementing one opcode or one class does not imply the corresponding feature family works.

### 3.1 Inputs, resolution and packaging

Support JARs plus directories of class files, explicit classpaths, deterministic precedence, manifest classpath rules, multi-release selection, modular JARs, JPMS module paths and visibility, duplicate policy, and resources. Add explicit packaging profiles for shaded and nested/fat JARs. Preserve service descriptors, resource lookup behavior, locale bundles and required metadata. Treat signed JARs and runtime signature checks as a separate verified policy. Keep remote resolution opt-in; if added, pin versions, provenance and hashes. Reject unsupported package layouts with alternatives rather than guessing.

### 3.2 Bytecode and JVM execution semantics

Complete the verifier and resolution rules for each claimed class-file version. Cover category-2 values, numeric conversions, Java floating-point and NaNs, arrays, wide instructions, switches, object creation, field access, references, casts, monitors, exceptions, virtual/interface/special dispatch, `invokedynamic`, method handles, dynamic constants, and their bootstrap semantics. Preserve Java integer wraparound and traps, IEEE behavior where required, evaluation order, null checks, class/member accessibility and the distinction between verification, linkage and execution errors. Maintain an opcode and attribute matrix with tests rather than a blanket claim.

### 3.3 Objects, initialization and runtime

Specify object headers/layout, vtables and interface dispatch, type metadata, array covariance and bounds checks, string representation/interning, boxing, identity/hash behavior, class initialization ordering and failure semantics, per-class static storage, and thread-safe initialization. Support exceptions, tables, finally, unwinding, stack traces, suppressed exceptions and cleanup. Start with a simple correctness-first allocator and collector as soon as heap support lands; define LLVM-safe root tracking, safepoints and object lifetime before optimizing. Add weak/soft/phantom references, cleaners, finalization policy and runtime instrumentation only with tests. Never assume deterministic reclamation.

### 3.4 Concurrency and OS integration

Implement the Java memory model for monitors, wait/notify, interrupts, volatile fields, atomics, publication and synchronization, then platform threads, thread-local state, executors and requested virtual threads. Verify optimized as well as unoptimized outputs. Add time, signals, paths, file I/O, sockets, subprocesses, encodings, locale, timezone and native TLS/cryptographic providers where supported. Document sandboxing, permission and target differences, and validate cleanup, shutdown hooks and exit semantics.

### 3.5 Java class library and launcher

Define the library strategy before promising full support: independently implement a subset or reuse compatible OpenJDK code after reviewing licenses, dependencies and native hooks. Track packages and methods rather than saying “the JDK works.” Cover core `java.lang`, collections, I/O/NIO, networking, math, time, text, regex, security, XML, logging and concurrency. Track unsupported modules separately, especially desktop GUI, management, tooling, compiler APIs, incubation and platform-specific extensions. Support command-line arguments, environment, properties, stdio, shutdown, resource discovery and classpath behavior in executable mode. Test realistic apps and their dependencies, not only hand-written demos.

### 3.6 Dynamic Java and native interoperability

Define a closed-world mode and a way to declare reflective classes/members, services, serialization metadata, resources and proxy types. Add metadata generation and diagnostics for missing declarations. Treat arbitrary custom class loaders, runtime bytecode generation, agents, instrumentation/redefinition and unbounded dynamic linking as a distinct architecture decision: fully emulating them may require a runtime interpreter/compiler or predeclaration, and not every dynamic behavior can be purely precompiled. An optional compatibility execution mode may be designed separately, never activated silently. For JNI or foreign-function support, verify symbol and library loading, thread attach, exceptions, local/global references, callbacks, pinning, data layout, varargs and failure paths on each ABI. Do not claim JNI support because a single call works.

### 3.7 Code generation, targets and developer tooling

Add optimization only after establishing semantics: reachability, devirtualization, bounds-check elimination, inlining, dead-code elimination, LTO, caching and incremental builds. Validate optimized binaries against the JVM and preserve useful diagnostics. Produce debug information, bytecode/source mappings and symbolized crash traces. After macOS arm64, evaluate macOS x86_64, Linux and Windows separately with target-specific object formats, calling conventions, unwinding, linkers, runtime dependencies and CI. Add reproducible distribution, checksums, dependency disclosure and signing/notarization only as deliberate release work. Keep profiles for debug, release and size as measured choices; do not invent performance goals.

## 4. Test strategy and definition of “full”

- Maintain a versioned support matrix: class-file version, attributes/opcodes, runtime feature, library API/module, packaging mode and host/target. Levels: unsupported, recognized, implemented, tested, and conformance-verified. List known deviations and platform skips by name.
- Use official JVM behavior as the oracle for stdout/stderr, exit codes, exception type/order, class initialization, values and concurrency invariants. Do not compare nondeterministic outputs literally. Expand from small hand-authored fixtures to generated valid programs, curated language/library corpora, corrupt inputs and regression bugs.
- Add unit, differential, integration and packaging tests; fuzz ZIP, manifest, constant-pool and method decoders with bounded resources. Use deterministic seeds and preserve minimized regressions. Include binary portability checks, negative compilation tests and unoptimized/optimized comparisons.
- Benchmark compile time, startup, runtime, peak memory and artifact size against declared baselines. Publish hardware, compiler flags, warm/cold state, sample count and distributions. Correctness (including false-success detection) comes before performance.
- Treat “full” as an explicit compatibility profile tied to a named Java release and tested feature/module/target set. Claim broad compatibility only after the matrix and representative suites are green, with proper review of any applicable conformance-suite licensing. Closed-world AOT limits, deliberately unsupported functionality and JDK-specific behavior must remain visible.
- Stop/go rule: if the tiny subset cannot reach reliable differential parity, fix the parser/verifier/IR before increasing coverage. If a feature needs a different execution model, document the tradeoff and keep it out of the default standalone profile until verified.

## 5. First implementation sequence

1. Repository structure and pinned build/test entry points.
2. One deliberately tiny Java source fixture and its JVM oracle.
3. Safe JAR reader, manifest parser, class-file reader and `inspect`.
4. CFG and verifier, then IR lowering for one integer-returning static helper.
5. LLVM object emission, runtime entry shim, arm64 link and first native execution.
6. Expand to branches, loops, calls and output; add negative tests and write the versioned support matrix.
7. Add CI and document the exact successful replay. Do not start claiming full Java support.

## References

- [Java Virtual Machine Specification: class file format](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html)
- [Java Virtual Machine Specification: loading, linking and initialization](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-5.html)
- [Java Virtual Machine Specification: instruction set](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-6.html)
- [JAR File Specification](https://docs.oracle.com/en/java/javase/17/docs/specs/jar/jar.html)
- [LLVM Language Reference Manual](https://llvm.org/docs/LangRef.html)
