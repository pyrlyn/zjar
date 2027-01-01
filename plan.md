# Zjar — JAR-to-native compiler roadmap

Status: milestone 1 (section 2) is implemented for the subset in [docs/support.md](docs/support.md). Everything after it is a plan. No general compatibility, performance or release claim has been verified.

## 1. Product and scope

Zjar is an ahead-of-time compiler written in Zig. It takes an existing application JAR and, where supported, turns its JVM bytecode into a native executable using LLVM. The first target is Apple Silicon, producing an arm64 Mach-O on macOS. The executable must not start, embed, or dynamically link a JVM. A small Zjar runtime and normal operating-system libraries are allowed. A JDK is useful to build fixtures and serve as the differential-test oracle; it is not required by a compiled program at runtime.

Zjar is not a Java source compiler, a JAR launcher, or an automatic converter for every library. Input language is irrelevant once compiled, but Kotlin, Scala, and other JVM languages only become supported to the extent that their bytecode patterns and libraries are covered.

### Starting alternatives

| Variant | Delivers | Decision |
| --- | --- | --- |
| Inspector | JAR inventory, entry point, dependencies, bytecode diagnostics | Build as a small tool and use it to explain compiler refusals. |
| Standalone AOT | JAR → verified subset → LLVM IR → native executable | Primary architecture. Start with a deliberately small executable subset. |
| JVM-assisted launcher | Native stub plus a JVM for full Java execution | Not part of the AOT milestone. Never fall back to it silently. |
| JIT variant (separate) | JIT compilation using LLVM together with [ZJIT](https://github.com/pyrlyn/zjit) (AsmJit-style machine code generator in Zig) and [ZGC](https://github.com/pyrlyn/zgc) (general-purpose garbage collection and memory management library in Zig and C) — Ivan's own libraries in the pyrlyn org (not upstream LLVM components; ZGC is not the OpenJDK ZGC collector) | Separate variant from standalone AOT. Does not replace it and is never selected silently. |

### JIT variant (separate from standalone AOT)

A second variant is JIT compilation using LLVM together with [ZJIT](https://github.com/pyrlyn/zjit) and [ZGC](https://github.com/pyrlyn/zgc) — Ivan's own libraries in the pyrlyn org (not upstream LLVM components; ZGC here is not the OpenJDK ZGC collector). ZJIT is an AsmJit-style machine code generator in Zig; ZGC is a general-purpose garbage collection and memory management library in Zig and C, with a stable C ABI. This variant is separate from the standalone AOT architecture: it does not replace standalone AOT, standalone AOT remains the primary architecture, and neither variant falls back to the other silently. Memory management differs by path (decision 2026-12-13, section 12): the AOT path uses reference counting (ARC) with weak references and no GC, while in the JIT path a GC is added. Its scope, milestones and relationship to the milestone 1 subset are not defined yet; see the open questions.

### Public CLI, provisional

~~~text
zjar inspect app.jar
zjar build app.jar -o app
zjar build app.jar --main-class com.example.Main -o app
zjar build app.jar --emit-llvm -o app.ll
~~~

Keep stdout and stderr separable, return the [documented CLI exit codes](docs/support.md#cli-exit-codes), and include the JAR entry, class, method descriptor and bytecode offset in relevant errors. The native executable must not be left at its final path after a failed build. Defer configuration, package-manager integration and dependency downloading until they are necessary.

## 2. Milestone 1: a real executable on macOS arm64

### Input and compatibility contract

- One seekable JAR, no external classpath ([added later](docs/support.md#class-path), section 3.1). Compile fixtures with `javac --release 17`. Require version 61.0 (Java 17) for every class in the JAR at build time. Reject all other versions, including preview classes. ([Versions 45 to 61](docs/support.md#class-file-versions) came later, section 3.2)
- Parse the ZIP central directory and stored/deflated entries. Limit expansion, total bytes, entry count and nesting; reject duplicate class entries, truncated data and invalid CRC. Do not extract archive paths to disk or execute anything from the input.
- Read `META-INF/MANIFEST.MF` including folded lines and CRLF. Resolve `Main-Class` or a CLI override. Require `public static void main(String[])`. Milestone 1 executables ignore command-line arguments and refuse bytecode that uses the argument array; both work since [strings](docs/support.md#strings) do (section 3.2). Refuse manifests that require unsupported classpath behavior and reject multi-release JARs in this milestone.
- Decode class files and constant pools with checked bounds, checked references and method descriptors. Understand the attributes needed by the subset; preserve Java rules for optional attributes and do not silently ignore a required semantic feature.
- Make the initial subset explicit in a checked-in opcode table: integer constants, local integer load/store, stack operations needed by fixtures, 32-bit arithmetic/bitwise operations, comparisons, branches and loops, return, and same-JAR static calls with supported signatures. Support static helper methods across classes and recursion within the subset. Reject unsupported reachable initialization, fields, exception handling and allocation instead of substituting approximations.
- Milestone 1 supports `System.out.println(int)` and rejects `println(String)` even for string literals; that was added after it (section 3.2). Since section 3.2, `System`, `PrintStream` and `String` are classes of `src/library.zig` with the members that `docs/support.md` lists; every other member is refused. Do not claim that they are complete.
- Test integer wrapping, masked shifts and signed comparisons. Milestone 1 refuses reachable `idiv`, `irem`, `ldiv` and `lrem`; they were added after it, with a zero divisor ending the program as an uncaught `ArithmeticException` (section 3.2, open question 1).
- Do not support heap objects, actual argument arrays, reflection, JNI, dynamic loading, threads, full exceptions, `invokedynamic` or the general JDK in this milestone.

### Compiler architecture and tasks

1. Set up minimal CI and pin Zig 0.17.1 in `mise.toml` for AOT builds. Fix the deployment target to macOS 15 on arm64. Record what is needed on the host and disallow implicit network installation during compilation.
2. Implement bounded JAR and class-file readers. Test them independently on small byte fixtures before connecting them to the compiler. Emit stable diagnostics for malformed archives, versions, constants and descriptors.
3. Decode instruction boundaries, branch targets, local slots and operand effects. Build basic blocks and a control-flow graph. Validate stack types and merges against required `StackMapTable` frames. Reject missing or inconsistent required frames. Treat unreachable code deliberately; archive structural validation is separate from support checks on reachable methods.
4. Resolve `main` and enumerate statically reachable methods. Reject unsupported instructions and unresolved symbols with actionable diagnostics. Avoid compiling unused library methods merely because their class is present.
5. Lower stack operations to a typed, testable internal IR with explicit block edges and value merges. Define integer semantics there, then emit textual LLVM IR. Revisit the LLVM C API only when diagnostics, packaging or timings justify it. Do not couple the class-file parser to LLVM.
6. Match the target triple and data layout of Zig 0.17.1. Compile textual LLVM IR into an arm64 object with `zig clang`. Compile the C entry shim and link the Mach-O executable with `zig cc`. Surface compiler and linker diagnostics. First produce a debuggable unoptimized binary; exercise an optimized build too to catch semantic errors. Run toolchain processes without a shell, in an isolated scratch directory.
7. Make `inspect` share the parser and verifier with `build`. Report entry-point selection, version, reachable methods and unsupported items without executing bytecode, invoking the linker, or writing into the input archive.
8. Extend CI with the full fixture suite. Build every example JAR from source and document the commands. Record SHA, target, installed toolchain and which coverage ran; do not count platform skips as passes.

### Milestone 1 acceptance checklist

`mise run test` checks every item below except the clean checkout; CI runs it on a fresh macOS arm64 runner for each pull request.

- [x] A clean Apple Silicon checkout builds the compiler and the fixture JARs using documented tools.
- [x] At least one fixture uses a loop, both sides of a branch, locals, and a static call in another class. Its native stdout, stderr and exit status match the reference JVM run. (`fixtures/m1/loop-branch-call`)
- [x] Integer edge cases, branch joins and recursive static calls pass differential tests at the supported optimization levels. Process tests are time-bounded. (all of `fixtures/m1`, at `--opt none` and `--opt speed`)
- [x] The produced binary is arm64 Mach-O, runs on a machine or isolated environment with no JVM on the runtime path, and has no JVM linkage in the binary inspection. (empty environment, and a sandbox in which the JDK cannot be read or started)
- [x] Bad archive/class bytes, invalid branch/stack state, missing entry point or class, unsupported bytecode, and wrong target each produce a distinct diagnosable failure with no final artifact. The host check has a unit test. Only macOS arm64 is supported and there is no `--target` option.
- [x] The same input produces equivalent output/metadata across repeat builds, excluding declared linker/signature nondeterminism. A small documented sample demonstrates the full JAR → executable path.
- [x] Tests and scope table are green at the exact commit; commands and current limitations appear in the documentation.

## 3. Additional roadmap toward full support

Implement these in dependency order. Each stage needs an explicit compatibility boundary, positive and negative fixtures, and a release note. Implementing one opcode or one class does not imply the corresponding feature family works.

### 3.1 Inputs, resolution and packaging

Support JARs plus directories of class files, explicit classpaths, deterministic precedence, manifest classpath rules, multi-release selection, modular JARs, JPMS module paths and visibility, duplicate policy, and resources. Add explicit packaging profiles for shaded and nested/fat JARs. Preserve service descriptors, resource lookup behavior, locale bundles and required metadata. Treat signed JARs and runtime signature checks as a separate verified policy. Keep remote resolution opt-in; if added, pin versions, provenance and hashes. Reject unsupported package layouts with alternatives rather than guessing.

Done: JARs and class directories from `Class-Path` and `--class-path`, first file wins, multi-release JARs, sealed packages and the packages of the JDK as in Java ([class path](docs/support.md#class-path)). `Class.getResourceAsStream` reads [resources](docs/support.md#resources), which are part of the executable (`fixtures/resources`). Signed JARs are refused until there is a policy for them. A [module path](docs/support.md#modules) gives the modules that Java 17 finds, with what they may use of each other (`fixtures/modules`). [Services](docs/support.md#services) are found when the program is built (`fixtures/services`). The [JARs in a JAR](docs/support.md#jars-in-a-jar) of Spring Boot are found as its launcher finds them (`fixtures/nested-jars`). Not done: other layouts, signed JARs.

### 3.2 Bytecode and JVM execution semantics

Complete the verifier and resolution rules for each claimed class-file version. Cover category-2 values, numeric conversions, Java floating-point and NaNs, arrays, wide instructions, switches, object creation, field access, references, casts, monitors, exceptions, virtual/interface/special dispatch, `invokedynamic`, method handles, dynamic constants, and their bootstrap semantics. Preserve Java integer wraparound and traps, IEEE behavior where required, evaluation order, null checks, class/member accessibility and the distinction between verification, linkage and execution errors. Maintain an opcode and attribute matrix with tests rather than a blanket claim.

Progress (the boundary is in [docs/support.md](docs/support.md)):

- Stack instructions, `i2b`/`i2c`/`i2s`, `wide` forms of the integer instructions, and `byte`/`char`/`short` in static method signatures are done (`fixtures/ints`). No allocation.
- `tableswitch` and `lookupswitch` are done (`fixtures/ints/switch`).
- `long` values, locals, signatures and `println(long)` are done (`fixtures/ints/long`).
- [Integer division and remainder](docs/support.md#division) are done for both widths (`fixtures/ints/division`, `fixtures/throws`, and the `div` and `rem` probes of the generated programs). A zero divisor throws an `ArithmeticException` that a handler can catch (open question 1).
- `double` locals, arguments, results, constants, `ddiv` and comparisons are done (`fixtures/doubles/divide-compare`), including NaN, signed zeros and subnormals. `ddiv` was the first operation because it creates all three and never throws.
- `dadd`, `dsub`, `dmul`, `dneg` and the conversions between `double` and `int`/`long` are done (`fixtures/doubles/arithmetic`).
- `float` is done with the same checks, with `f2d` and `d2f` (`fixtures/floats/arithmetic`). A `float` operation is rounded once, in single precision. `drem` and `frem` are done for both types (`fixtures/doubles/remainder`, `fixtures/floats/remainder`). `println(double)` and `println(float)` print the digits of Java 17 (`fixtures/doubles/println`, `fixtures/floats/println`).
- [Static fields of primitive types and class initialization](docs/support.md#static-fields-and-initialization) are done (`fixtures/statics`, `fixtures/throws`), in the order of JVMS 5.5, also when threads wait for each other, with `ExceptionInInitializerError` for a failure and `NoClassDefFoundError` for each use after it.
- [Arrays](docs/support.md#arrays) of primitive types and of classes in the JAR, with any number of dimensions, are done (`fixtures/arrays`, `fixtures/throws`), with null, bounds and size checks and the messages of Java 17. They are the first objects on the heap (section 3.3).
- [Objects with instance fields and constructors](docs/support.md#objects) are done (`fixtures/objects`, `fixtures/throws`, `fixtures/negative`): `new`, `getfield`, `putfield` and `invokespecial` of constructors, with the rules for objects that are not initialized yet. [Method calls](docs/support.md#method-calls) are done too, with interfaces and default methods. So are [casts and `instanceof`](docs/support.md#casts-and-instanceof).
- [Exceptions](docs/support.md#exceptions) are done (`fixtures/exceptions`, `fixtures/throws`, `fixtures/negative`) with `athrow`, handlers and `finally`, for classes of the program and 30 of `java.base`, with their messages and causes, and subclasses that override `getMessage`, `getCause` or `toString`. `try` with resources works, with suppressed exceptions. [Stack traces](docs/support.md#stack-traces) are the JVM's without the methods of `java.base`. [Endless recursion](docs/support.md#stack-overflow) throws a `StackOverflowError`. `OutOfMemoryError` cannot be caught.
- [Class files of Java 1.1 to 17](docs/support.md#class-file-versions) are done (`fixtures/versions`), with inferred types and copied subroutines for those before Java 7.
- [`synchronized`](docs/support.md#monitors) is done (`fixtures/exceptions/monitors`, `fixtures/threads`). All instructions that a class file of version 61.0 can have are compiled now, `invokedynamic` with any [bootstrap method](docs/support.md#bootstrap-methods) (`fixtures/handles`).
- [`enum`](docs/support.md#enums) is done with `values()`, `valueOf`, `switch` and `compareTo` (`fixtures/objects/enums`, `fixtures/objects/enum-names`), and so is `clone()` of an array (`fixtures/arrays/clone`) and of any other object (`fixtures/objects/clone`).
- [Records](docs/support.md#records) are done (`fixtures/objects/records`). zjar writes the methods that a JVM makes for them while the program runs.
- [Lambdas and method references](docs/support.md#lambdas) are done (`fixtures/lambdas`), with the interfaces of `java/util/function` and `Comparator`. zjar writes the classes that a JVM makes for them while the program runs.
- [Objects of `java/lang/Class`](docs/support.md#class-objects) are done as constants of the program (`fixtures/objects/classes`), with names, kinds, modifiers, interfaces, outer classes, `isInstance`, `isAssignableFrom`, `cast` and `getEnumConstants`, and `assert` that is off. [Reflection](docs/support.md#reflection) belongs to section 3.6.
- [Boxing](docs/support.md#wrapper-classes) is done with `Number` and the eight wrapper classes, their caches and what reads and writes numbers (`fixtures/boxes`).
- [Classes and cases of characters](docs/support.md#characters) are done for `Character` and `String` (`fixtures/library/characters`, `fixtures/strings/cases`), with tables made from Java 17. [Code points](docs/support.md#code-points) of strings, builders and arrays are done too (`fixtures/strings/code-points`). [Locales](docs/support.md#locales) are complete with their numbers, weeks, currencies and cases (`fixtures/library/locale*`). The words of languages other than English are not there yet: the program stops when it asks for them.
- [`Math`, `StrictMath` and `Objects`](docs/support.md#math-and-objects) are done (`fixtures/library`), with the results of fdlibm for `sin`, `exp`, `pow` and the like.
- [`Random` and `RandomGenerator`](docs/support.md#random-numbers) are done with the numbers of Java for each seed (`fixtures/library/random*`), except what `RandomGenerator` calls Gaussian and exponential.
- [Regular expressions](docs/support.md#patterns) are done with `java/util/regex` and the methods of `String` (`fixtures/strings/patterns`, `fixtures/library/regex-*`). `\b{g}` and `CANON_EQ` are open.
- [Properties, the environment and `Runtime`](docs/support.md#system) are done (`fixtures/library/system-properties`), with shutdown hooks, also after a signal (`fixtures/signals`), and `Console` (`fixtures/console`).
- [Checksums, digests and compressed files](docs/support.md#checksums-digests-and-compressed-files) are done: `java.util.zip`, `MessageDigest`, `Base64`, `HexFormat` and `UUID` (`fixtures/library/zip-*`, `deflate`, `inflate*`, `digests`). So are [ciphers, codes and keys from passwords](docs/support.md#ciphers-and-keys) with AES, RSA, HMAC, PBKDF2 and ECDH (`ciphers`, `macs`, `rsa-cipher`, `key-agreement`, `sealed-objects`, `crypto-stops`), and [signatures and pairs of keys](docs/support.md#signatures-and-pairs-of-keys) of RSA and EC (`signatures`, `key-pairs`, `signature-stops`). Providers of security are open.
- [JAR files](docs/support.md#jar-files) are done as data of a program: `java.util.jar` without signatures (`fixtures/library/jar-*`).
- [Class loaders](docs/support.md#class-loaders) find resources, services and the classes of the program (`fixtures/library/class-loaders`). [Resource bundles](docs/support.md#resource-bundles) are done for programs without modules (`fixtures/library/bundles`, `fixtures/bundles`).
- [`ServiceLoader`](docs/support.md#services) is done (`fixtures/library/services`, `fixtures/services`), with the providers of modules and of `META-INF/services`. So are [`URI`, `URLEncoder` and `URLDecoder`](docs/support.md#addresses) (`fixtures/library/uris`, `url-encoding`, `file-uris`), and [`URL`, `InetAddress` and connections with files and JARs](docs/support.md#addresses) (`urls`, `internet-addresses`, `url-connections`). So are [sockets](docs/support.md#sockets) (`sockets`, `socket-addresses`, `socket-threads`), [datagrams and network interfaces](docs/support.md#datagrams-and-network-interfaces) (`datagrams`, `multicasts`, `network-interfaces`) and [channels of sockets](docs/support.md#channels-of-sockets) (`socket-channels`, `datagram-channels`, `pipes`, `selectors`, `channel-threads`). So is [HTTP](docs/support.md#http) with `HttpURLConnection`, proxies, passwords and cookies (`http`, `proxy-properties`, `cookies`). So are [HTTPS and TLS](docs/support.md#https-and-tls) for clients, by the TLS of macOS (`fixtures/https`). So is [`java.net.http`](docs/support.md#javanethttp) with HTTP/1.1 (`http-client`, `fixtures/https`). HTTP/2, `WebSocket`, the server side of TLS and certificates as objects are open.
- [Logs](docs/support.md#logs) are done with `java.util.logging` (`fixtures/library/logging*`, `fixtures/logging`). Handlers of the program that only a configuration names need the names of classes at run time and are open, as are the beans for management.
- Updaters of volatile fields, `System.Logger`, `Locale.LanguageRange`, `Class.getPackage`, views of the attributes of files, `StackWalker` and `ClassValue` are done (`fixtures/reflect/field-updaters`, `packages`, `stack-walker`, `fixtures/library/system-logger`, `language-ranges`, `file-attributes`, `class-values`).
- [Processes](docs/support.md#processes) are done: `ProcessBuilder`, `Process`, `ProcessHandle` and `Runtime.exec` (`fixtures/library/process*`).
- [`Scanner`](docs/support.md#scanner) is done for texts, streams, readers and files (`fixtures/library/scanner*`).
- [Files](docs/support.md#files) of `java.io` are done (`fixtures/library/files`, `file-streams`), with strict decoders for readers. So are [paths](docs/support.md#paths) and `Files` of `java.nio.file` (`fixtures/library/paths`, `nio-*`), with strict encoders for writers. The other streams of `java.io` are done too (`data-streams`, `random-access-file`, `more-streams`, `stream-tokenizer`, `pipes`). [Buffers](docs/support.md#buffers) and [channels](docs/support.md#channels) of files are done as well (`buffers`, `charset-buffers`, `channels`, `buffer-users`). So are the locks of files (`file-locks`). [Objects in streams](docs/support.md#streams-of-objects) are done (`fixtures/serial`), without lambdas, proxies and `ObjectInputFilter`. Mapped files and `WatchService` are open.
- [`java.time`](docs/support.md#dates-and-times) is done for the calendar of ISO 8601 (`fixtures/library/time-*`), with the zones of Java and texts in English. So are `java/util/Date`, `Calendar` and `TimeZone` (`dates`, `calendars`, `calendar-changes`, `time-zone-*`, `simple-time-zones`) and `%t` in formats (`format-dates`). The other calendars and other languages are open.
- [`java.text`](docs/support.md#formats-of-javatext) is done for numbers, dates, messages and attributed texts, with `java/util/Currency`, `Normalizer` and `CompactNumberFormat` (`fixtures/library/text-*`), for collators (`collators`, `collator-*`), and for `BreakIterator` (`breaks`), but not for Thai words, and for `Bidi` (`bidi`).
- [`System.exit`, the two clocks and three small methods](docs/support.md#system) are done (`fixtures/library/system`, `fixtures/exceptions/exit*`).
- [`Arrays` and `System.arraycopy`](docs/support.md#methods-for-arrays) are done (`fixtures/library/arrays` and `array-*`), except what needs a class that is known only when the program runs.
- [String constants](docs/support.md#strings) with interning, the arguments of `main` and `println(String)` are done (`fixtures/strings`), and so are the methods of `String` that compare, search, cut, replace and join, with `CharSequence` and `Comparable`. So are its constructors and `getBytes`, with all [charsets](docs/support.md#bytes-and-charsets) of Java and those of the program (`fixtures/strings/bytes` and `charsets`, `fixtures/library/charset-*`, `named-charsets` and `own-charset`). [`StringBuilder` and `StringBuffer`](docs/support.md#stringbuilder) and `intern` are done. `invokedynamic` for [`+`](docs/support.md#text-of-values) is done, and [`print` and `println`](docs/support.md#printing) take all of these. [Streams of bytes](docs/support.md#streams-of-bytes), `System.in`, [readers](docs/support.md#readers) and [writers and print streams](docs/support.md#writers-and-print-streams) are done (`fixtures/library/streams`, `readers` and `writers`), but no file. [`format` and `printf`](docs/support.md#formats) are done (`fixtures/library/format*`), but no dates. [`equals`, `hashCode` and `toString` of `Object`](docs/support.md#methods-of-object) are done for all objects and arrays.

### 3.3 Objects, initialization and runtime

Specify object headers/layout, vtables and interface dispatch, type metadata, array covariance and bounds checks, string representation/interning, boxing, identity/hash behavior, class initialization ordering and failure semantics, per-class static storage, and thread-safe initialization. Support exceptions, tables, finally, unwinding, stack traces, suppressed exceptions and cleanup. Start with a simple correctness-first allocator as soon as heap support lands; in the AOT path objects are managed by reference counting (ARC) with weak references, and no garbage collector is added; in the JIT path a garbage collector is added instead (see the subsection below and section 12). Define LLVM-safe root tracking, safepoints and object lifetime before optimizing. Weak references come with ARC compilation and are tested from the start; add soft/phantom references, cleaners, finalization policy and runtime instrumentation only with tests. Never assume deterministic reclamation.

#### Reference counting in the AOT path (required)

Reference counting is a REQUIRED component of the standalone AOT path through LLVM, so that memory management works without a garbage collector. Milestone 1 rejects allocation, so this requirement applies once allocation and objects are supported: from that point on, the AOT runtime manages heap objects with reference counting rather than a tracing garbage collector. Reference cycles are a known risk of reference counting. Decision (2026-12-12): cycles are prevented by design using weak references on back-pointers, so strong reference cycles do not form in the first place (see section 12 and open question 10). Decision (2026-12-13): weak references are used. In the owner's words, weak references are needed when compiling ARC, and no GC is added with ARC because weak references are there and there is no GC. How a field becomes weak was decided on 2026-12-20 (question 13): by declaration only, as set out in [docs/arc-weak-policy.md](docs/arc-weak-policy.md). This applies to AOT compilation only: in the JIT path a GC is added (decision 2026-12-13, section 12).

Progress: arrays and objects are counted, and programs built with `--opt none` report leaked ones at exit (rule 5 of the policy). A program whose objects could form a cycle is refused (rules 2 and 3), except through fields and arrays that are [set once](docs/support.md#fields-that-are-set-once), unless its [ownership file](docs/support.md#ownership-file) declares weak fields, which are checked when they are read (rule 4), or classes without cycles. [`WeakReference`, `SoftReference`, `PhantomReference`, `Cleaner` and `WeakHashMap`](docs/support.md#references) are done (`fixtures/library/references`, `fixtures/threads/cleaner`, `fixtures/collections/weak-hash-map`). `finalize` is open.

### 3.4 Concurrency and OS integration

Implement the Java memory model for monitors, wait/notify, interrupts, volatile fields, atomics, publication and synchronization, then platform threads, thread-local state, executors and requested virtual threads. Verify optimized as well as unoptimized outputs. Add time, signals, paths, file I/O, sockets, subprocesses, encodings, locale, timezone and native TLS/cryptographic providers where supported. Document sandboxing, permission and target differences, and validate cleanup, shutdown hooks and exit semantics.

[Threads](docs/support.md#threads) are done (`fixtures/threads`), with monitors, `wait` and `notify`, interrupts, thread locals, shutdown hooks and nearly all of `java/util/concurrent`. One thread runs code of the program at a time (open question 15), so they wait side by side but do not compute side by side. Running them in parallel is later work, and so are the parts that need reflection or `java/util/Date`. Virtual threads are not part of Java 17.

### 3.5 Java class library and launcher

Define the library strategy before promising full support: independently implement a subset or reuse compatible OpenJDK code after reviewing licenses, dependencies and native hooks. Track packages and methods rather than saying “the JDK works.” Cover core `java.lang`, collections, I/O/NIO, networking, math, time, text, regex, security, XML, logging and concurrency. Track unsupported modules separately, especially desktop GUI, management, tooling, compiler APIs, incubation and platform-specific extensions. Support command-line arguments, environment, properties, stdio, shutdown, resource discovery and classpath behavior in executable mode. Test realistic apps and their dependencies, not only hand-written demos.

Decision (2026-12-26): the collections (`ArrayList`, `HashMap` and the others) are Zjar's own Java sources, compiled to a JAR that is committed to the repository ([docs/Build.md](docs/Build.md#library-jar)). The rules are:

- The sources are written for Zjar. Nothing is copied from OpenJDK.
- Rebuilding this JAR is the one use of the pinned JDK besides the fixtures and the oracle. `zig build` embeds the committed JAR, so neither building Zjar nor running a compiled program needs a JDK.
- CI rebuilds the JAR from the sources with the pinned `javac` and requires the same bytes.
- A library class that can form a reference cycle, such as a linked list, gets reviewed `weak` or `acyclic` declarations ([docs/arc-weak-policy.md](docs/arc-weak-policy.md)). The AOT path gets no garbage collector.

[`ArrayList`](docs/support.md#collections) is done (`fixtures/collections`) with its iterators and sublists, and with `Iterable`, `Collection`, `List`, `AbstractCollection` and `AbstractList` for classes of the program. So are `List.of`, `List.copyOf` and `Arrays.asList`. `HashMap`, `HashSet`, `LinkedHashMap`, `LinkedHashSet`, `Set.of` and `Map.of` are done too: their entries are linked by numbers and not by references. So are `ArrayDeque`, `LinkedList`, `PriorityQueue`, `TreeMap`, `TreeSet`, `EnumMap`, `EnumSet`, `Vector`, `Stack`, `BitSet`, `Hashtable`, `Properties`, `IdentityHashMap` and `ConcurrentHashMap`, `ConcurrentSkipListMap` and those of `java/util/concurrent`, and `Collections` with all its views. None of them needs a declaration of its own. `Optional`, `StringJoiner` and `StringTokenizer` are written in the same way.

[`java/util/stream`](docs/support.md#streams) is done (`fixtures/streams`) with the collectors and spliterators. A parallel stream works in the thread that calls it.

[`java/math`](docs/support.md#big-numbers) is done (`fixtures/library/big-integer`, `big-decimal` and `format-big`), written for Zjar like the collections.

### 3.6 Dynamic Java and native interoperability

Define a closed-world mode and a way to declare reflective classes/members, services, serialization metadata, resources and proxy types. Add metadata generation and diagnostics for missing declarations. Treat arbitrary custom class loaders, runtime bytecode generation, agents, instrumentation/redefinition and unbounded dynamic linking as a distinct architecture decision: fully emulating them may require a runtime interpreter/compiler or predeclaration, and not every dynamic behavior can be purely precompiled. An optional compatibility execution mode may be designed separately, never activated silently. For JNI or foreign-function support, verify symbol and library loading, thread attach, exceptions, local/global references, callbacks, pinning, data layout, varargs and failure paths on each ABI. Do not claim JNI support because a single call works.

Progress: [reflection](docs/support.md#reflection) is done for classes by name, fields, methods, constructors, the components of records, annotations, generic types, `Proxy` and `Array` (`fixtures/reflect`, `fixtures/plugins`). The members of the program need no declaration, names that are no strings of the program are in the file of `--reflect`, and what is missing stops the program with a message. [Method handles](docs/support.md#method-handles) are done on top of it (`fixtures/handles`), but for classes that are made while the program runs. Annotated types, members of other modules, serialization and JNI are open.

### 3.7 Code generation, targets and developer tooling

Add optimization only after establishing semantics: reachability, devirtualization, bounds-check elimination, inlining, dead-code elimination, LTO, caching and incremental builds. Validate optimized binaries against the JVM and preserve useful diagnostics. Produce debug information, bytecode/source mappings and symbolized crash traces. After macOS arm64, evaluate macOS x86_64, Linux and Windows separately with target-specific object formats, calling conventions, unwinding, linkers, runtime dependencies and CI. Add reproducible distribution, checksums, dependency disclosure and signing/notarization only as deliberate release work. Keep profiles for debug, release and size as measured choices; do not invent performance goals.

Progress: the generated code is measured against the reference JVM ([docs/Benchmarks.md](docs/Benchmarks.md), `mise run bench`). What the measurements showed was changed first: methods borrow their arguments, a reference that was only read is counted only if something could free it, small objects come from a pool, and the check whether a class is initialized is inline. A call that can find one or two methods calls them directly, and LLVM knows enough about types and lengths to find more such calls and to drop the checks of an index that cannot fail. `zjar build --debug` writes the files, lines and methods of Java for a debugger ([docs/Usage.md](docs/Usage.md#debugging)), without the variables. Caching and other targets are open.

## 4. Test strategy and definition of “full”

- Maintain a versioned support matrix: class-file version, attributes/opcodes, runtime feature, library API/module, packaging mode and host/target. Levels: unsupported, recognized, implemented, tested, and conformance-verified. List known deviations and platform skips by name.
- Use official JVM behavior as the oracle for stdout/stderr, exit codes, exception type/order, class initialization, values and concurrency invariants. Do not compare nondeterministic outputs literally. Expand from small hand-authored fixtures to generated valid programs, curated language/library corpora, corrupt inputs and regression bugs.
- Add unit, differential, integration and packaging tests; fuzz ZIP, manifest, constant-pool and method decoders with bounded resources. Use deterministic seeds and preserve minimized regressions. Include binary portability checks, negative compilation tests and unoptimized/optimized comparisons.
- Benchmark compile time, startup, runtime, peak memory and artifact size against declared baselines. Publish hardware, compiler flags, warm/cold state, sample count and distributions. Correctness (including false-success detection) comes before performance.
- Treat “full” as an explicit compatibility profile tied to a named Java release and tested feature/module/target set. Claim broad compatibility only after the matrix and representative suites are green, with proper review of any applicable conformance-suite licensing. Closed-world AOT limits, deliberately unsupported functionality and JDK-specific behavior must remain visible.
- Stop/go rule: if the tiny subset cannot reach reliable differential parity, fix the parser/verifier/IR before increasing coverage. If a feature needs a different execution model, document the tradeoff and keep it out of the default standalone profile until verified.

## 5. First implementation sequence

1. Repository structure, pinned build/test entry points and minimal CI.
2. One deliberately tiny Java source fixture and its JVM oracle.
3. Safe JAR reader, manifest parser, class-file reader and `inspect`.
4. CFG and verifier, then IR lowering for one integer-returning static helper.
5. LLVM object emission, runtime entry shim, arm64 link and first native execution.
6. Expand to branches, loops, calls and output; add negative tests and write the versioned support matrix.
7. Extend the existing CI job to cover all milestone 1 checks and document the exact successful replay. Do not start claiming full Java support.

Progress (see README.md for commands):

- Step 1 done: `build.zig`, `mise.toml` (Zig 0.17.1 with its bundled Clang, Temurin 17.0.21.1+2, CUE 0.18.0) and `mise run test`.
- Step 2 done: the fixtures in `fixtures/m1`, built with `javac --release 17` at test time, with the JVM oracle recorded by `scripts/fixtures.sh`.
- Step 3 done: bounded ZIP reader (`src/zip.zig`), manifest parser (`src/manifest.zig`), class-file parser (`src/classfile.zig`) and `zjar inspect` (`src/inspect.zig`).
- Step 4 done: instruction decoder and verifier (`src/bytecode.zig`), reachable methods (`src/program.zig`) and SSA lowering (`src/lower.zig`).
- Step 5 done: `src/llvm_emit.zig` emits textual LLVM IR. `src/link.zig` invokes `zig clang` and `zig cc` from the Zig 0.17.1 executable that built zjar.
- Step 6 done: branches, loops, calls, `System.out.println(int)`, negative fixtures (`fixtures/negative`) and the support table ([docs/support.md](docs/support.md)), which a unit test compares with `src/opcode.zig`.
- Step 7 done: CI runs the unit, fixture and fuzz smoke tests; the commands are in the README and in docs/support.md.

## 6. Goals and non-goals

### Goals

- Milestone 1: compile a single JAR whose reachable code stays inside the milestone 1 subset into a standalone arm64 Mach-O executable on macOS that matches the reference JVM's stdout, stderr and exit status on the differential fixtures.
- Give precise, reproducible refusals: every input outside the supported subset fails with a diagnostic that names the JAR entry, class, method descriptor and bytecode offset, and produces no final artifact.
- Provide `zjar inspect` as the tool that explains what a JAR contains and why `build` would refuse it, sharing the parser and verifier with `build`.
- Keep the supported surface explicit and versioned through the opcode table and the support matrix, so every compatibility statement can be traced to tests.
- Keep the architecture layered (archive and class-file readers, verifier and CFG, internal IR, LLVM lowering, linking) so later milestones in section 3 extend it without rewriting the front end.

### Non-goals

- Compiling Java (or other JVM language) source code; Zjar consumes bytecode.
- Launching or embedding a JVM, or falling back to one when compilation is not possible.
- Supporting every library or every JVM language automatically.
- Heap objects, argument arrays, reflection, JNI, dynamic loading, threads, full exceptions, `invokedynamic` and the general JDK in milestone 1, as listed above.
- Configuration files, package-manager integration and dependency downloading before they are necessary.
- Performance targets before correctness is established; profiles for debug, release and size stay measured choices.
- Targets other than macOS arm64 until each additional target is evaluated separately.

## 7. Success criteria per roadmap stage

Milestone 1 is complete when every item of its acceptance checklist is checked at one commit. For the stages in section 3, a stage is complete only when all of the following hold at the same commit:

| Criterion | Evidence |
| --- | --- |
| Compatibility boundary written down | A stage document lists what is accepted, what is refused, and the diagnostics for refusals. |
| Support matrix updated | Rows for the stage's opcodes, attributes, runtime features, library APIs, packaging modes and targets move to the reached level; known deviations are named. |
| Positive fixtures | Fixtures built from source exercise the new feature and match the JVM oracle on stdout, stderr and exit status, unoptimized and optimized. |
| Negative fixtures | Inputs just outside the boundary are refused with distinct diagnostics and leave no final artifact. |
| No regression | All earlier stages' tests stay green; platform skips are listed by name and not counted as passes. |
| Release note | States what changed, the new limitations, and that nothing beyond the tested set is claimed. |

## 8. Risks and mitigations

| Risk | Impact | Mitigation |
| --- | --- | --- |
| Hand-written parsing of ZIP, manifest and class files accepts malformed input or reads out of bounds | Crashes, wrong code, or unsafe handling of untrusted JARs | Checked bounds and references everywhere, explicit resource limits, independent byte-fixture tests, fuzzing of each decoder. |
| ZIP edge cases (data descriptors, ZIP64, overlapping or duplicate entries, path tricks) | Misread classes or archive confusion | Parse the central directory, reject duplicates and inconsistencies, never extract paths to disk, document accepted ZIP features. |
| JVM integer semantics differ from native or LLVM semantics (wrapping, masked shifts, division by zero, `MIN_VALUE / -1`) | Silent wrong results | Define integer semantics in the internal IR, test edge cases differentially, never emit undefined LLVM behavior. |
| Verifier gaps let invalid stack or branch states through | Miscompilation | Validate stack shapes and merge states on the CFG; keep structural validation separate from support checks; negative fixtures. |
| LLVM or linker toolchain drift (Zig, LLVM/Clang versions, deployment target, SDK) | Non-reproducible builds or broken output | Pin and record toolchains, verify LLVM IR, run processes without a shell in scratch directories, record versions in CI. |
| Output intrinsics for `println` accidentally become a partial `PrintStream` implementation with divergent behavior | False compatibility claims | Declare each supported member in `src/library.zig`, refuse the others by name, compare with the JVM, and list both in `docs/support.md`. |
| Scope growth toward "full Java" before the subset is reliable | Unstable base for later stages | Apply the section 4 stop/go rule; grow the opcode table one tested item at a time. |
| Closed-world assumptions break on reflection, service loading or dynamic class loading | Later stages need a different execution model | Treat these as explicit architecture decisions; never activate an optional compatibility mode silently. |
| Licensing of reused OpenJDK library code or conformance suites | Distribution limits | Review licenses before reuse; track library coverage per package and method. |
| macOS code signing and notarization requirements for produced binaries | Executables refused by Gatekeeper on other machines | Treat signing and notarization as deliberate release work; document the current behavior of produced binaries. |
| Reference counting in the AOT path cannot reclaim reference cycles on its own | Leaked objects in programs that build cyclic object graphs, once allocation is supported | Decided: back-pointers are weak references, so strong cycles do not form; test the weak-reference policy before claiming object support; measure leaks in differential and runtime tests. |

## 9. Testing details for milestone 1

Section 4 defines the overall strategy. For milestone 1 it maps to these test layers:

- **Unit tests:** ZIP central-directory and entry parsing (stored and deflated), manifest parsing (folded lines, CRLF, `Main-Class`), constant-pool and descriptor decoding, instruction-boundary decoding, CFG construction, stack-shape validation, and IR lowering of integer operations. Each reader is tested on small byte fixtures before it is connected to the compiler.
- **Oracle fixtures:** Java 17 sources (`javac --release 17`) compiled into JARs at test time, run on the pinned reference JDK and on the Zjar-built executable; compare stdout, stderr and exit status.
- **Differential tests:** integer wrapping, masked shifts, signed comparisons, branch joins, loops and recursive static calls, at the supported optimization levels, with time bounds on every process.
- **Integer division and remainder** (added after milestone 1). Compare both widths with Java 17 at `--opt none` and `--opt speed` for all sign combinations, `MIN_VALUE / -1`, `MIN_VALUE % -1` and zero divisors. A zero divisor must give the JVM's exit status 1 and the first line of its stderr; the stack trace is not compared (open question 18). A caught `ArithmeticException` is tested in `fixtures/exceptions`.
- **Negative tests:** truncated archives, bad CRC, duplicate class entries, limit violations, unsupported class-file versions, preview classes, unsupported manifest classpath behavior, missing `Main-Class` or class, invalid `main` signature, invalid branch targets or stack states, unsupported opcodes, unresolved symbols and a wrong target. Each must give its distinct diagnostic, the exact documented exit code and no new output file. A failed build must preserve any existing output.
- **Fuzzing:** ZIP, manifest, constant-pool and method decoders with bounded time and memory, deterministic seeds, and minimized crashing or diverging inputs checked in as regressions.
- **Binary checks:** `file`/`otool` inspection that the output is arm64 Mach-O with no JVM linkage, and a run with no JVM on the runtime path.
- **Repeatability:** build the same input twice and compare output and metadata, excluding declared linker/signature nondeterminism.

## 10. Continuous integration

Minimal CI starts with step 1 of section 5. Later steps extend the checks as features land.

- Describe CI workflows in CUE and generate the GitHub Actions YAML from it; check in CI that the committed YAML matches the CUE source.
- Install Zig 0.17.1, the JDK and CUE through mise at the pinned versions. The AOT job uses `zig clang` and `zig cc` without a separate LLVM installation.
- Run on GitHub-hosted runners. The first target is macOS arm64, so the milestone 1 job needs a macOS arm64 runner; add other hosts only when they are in scope.
- Trigger CI on `pull_request` (opened, reopened or marked ready for review, never a draft) and `workflow_dispatch`, which a `/ci` comment on the pull request starts. Not on pushes to `main` or to the pull request.
- Order: the check of the generated YAML on Linux, then the macOS job. A failed job stops the rest.
- Branch protection requires the GitHub Actions check `macOS arm64` to pass on a branch up to date with `main` before merging. This applies to administrators too. If `main` advances, update the PR branch and rerun the check with `/ci`.
- Do not add security-scan workflows.
- CI builds the compiler and fixture JARs from source, runs unit, differential, negative and a bounded fuzz smoke run, performs the binary checks, and records the commit SHA, target, installed toolchain versions and which coverage ran. Platform skips are reported by name, not counted as passes.

## 11. Rollout, release and versioning

- No release is planned before milestone 1 meets its acceptance checklist. Until then Zjar is a design and development project.
- Use semantic versioning with `0.x.y` versions before any declared compatibility profile: minor bumps may change CLI behavior or the supported subset, and each release note lists such changes.
- Tag releases from `main` only after CI is green on the release commit; publish the target, toolchain versions, checksums of artifacts and the support matrix for that tag.
- Every release note states the current limitations and does not claim compatibility or performance that the matrix and benchmarks do not show.
- Distribution details such as signing and notarization are deliberate release work, as noted in section 3.7.

## 12. Ownership and decision log

- Owner and decision maker: the repository owner. Changes to scope, the supported subset, CLI behavior or exit codes are recorded here.
- Decisions already stated in this plan: standalone AOT is the primary architecture; the inspector is built as a small tool; a JVM-assisted launcher is not part of the AOT milestone and is never used as a silent fallback; the first target is macOS arm64; the initial Java baseline is Java 17 class files (major version 61); AOT uses textual LLVM IR and the compiler drivers bundled with Zig 0.17.1.

| Date | Decision | Status |
| --- | --- | --- |
| 2026-12-12 | Standalone AOT via LLVM, first target macOS arm64, Java 17 baseline for milestone 1 | Recorded in sections 1 and 2 |
| 2026-12-12 | Reference counting is a required component of the AOT path through LLVM, so memory management works without a GC (applies once allocation and objects are supported) | Dictated by the owner |
| 2026-12-12 | Separate JIT variant: JIT compilation using LLVM together with [ZJIT](https://github.com/pyrlyn/zjit) and [ZGC](https://github.com/pyrlyn/zgc), Ivan's own libraries in the pyrlyn org; does not replace standalone AOT | Dictated by the owner |
| 2026-12-12 | Reference cycles under reference counting are handled with weak references on back-pointers, so strong cycles do not form in the first place | Dictated by the owner; resolves open question 10 |
| 2026-12-13 | Memory management by compilation path: AOT compilation uses reference counting (ARC) with weak references and no GC; JIT compilation adds a GC. Owner's words: «слабые ссылки нужны при компиляции ARC», «не добавляется GC при ARC, потому что там слабые ссылки, и там нету GC», «там слабые ссылки при AOT-компиляции. А если компиляция JIT, то туда добавляется GC» | Dictated by the owner; resolves open question 11, the weak-reference part of question 14 and the memory-management part of question 12; recorded in sections 1 and 3.3; how fields become weak stays open (question 13) |
| 2026-12-13 | License: Apache License 2.0 (`LICENSE` at the repository root) | Dictated by the owner; resolves open question 19 |
| 2026-12-16 | Keep `idiv`, `irem`, `ldiv` and `lrem` unsupported until Java exception handling can preserve both caught and uncaught `ArithmeticException`. | Owner decision resolving question 1; superseded later the same day by the row below |
| 2026-12-16 | M1 excludes `println(String)`, including string literals. | Resolves question 2 for M1 |
| 2026-12-16 | M1 builds require Java 17 class files (61.0) throughout the JAR. | Resolves question 3 for M1 |
| 2026-12-16 | M1 builds target the macOS arm64 host with no target selector. | Resolves question 5 for M1 |
| 2026-12-16 | M1 executables ignore arguments. The entry point must leave its argument array unused. | Resolves question 6 for M1 |
| 2026-12-16 | The M1 verifier rejects missing or inconsistent required stack map frames. | Resolves question 7 for M1 |
| 2026-12-16 | Minimal CI starts at step 1 and grows with the M1 implementation. | Resolves question 9 for M1 |
| 2026-12-16 | Protect `main` with the required `macOS arm64` check and require PR branches to be up to date before merging. Do not use a merge queue. | Owner decision resolving question 17 |
| 2026-12-16 | Use `zig clang` and `zig cc` from Zig 0.17.1 for standalone AOT. No separate LLVM distribution is required. | Owner decision resolving question 16 |
| 2026-12-16 | Adopt CLI exit codes 0–5 as proposed and reserve 6 for internal errors. Successful inspections with notes return 0. | Owner decision resolving question 4 |
| 2026-12-16 | Support `idiv`, `irem`, `ldiv` and `lrem` with JVM semantics. Exception handlers stay refused, so a zero divisor is always an uncaught `ArithmeticException`: the program prints `Exception in thread "main" java.lang.ArithmeticException: / by zero` on stderr, without a stack trace, and exits with status 1. Tests match the first stderr line and the exit status of `java -jar`, not the stack trace. | Owner decision; resolves questions 1 and 18 and supersedes the earlier row on division |
| 2026-12-20 | Under ARC, `build` refuses any possible reference cycle reachable from `main` that is neither broken by a weak field nor asserted acyclic (rule 3 of [docs/arc-weak-policy.md](docs/arc-weak-policy.md)); it does not only warn. | Owner decision; partly resolves question 13. The other rules were adopted in the next row |
| 2026-12-20 | Adopt all rules of [docs/arc-weak-policy.md](docs/arc-weak-policy.md) for the AOT path: (1) a field is weak only when declared in an ownership file passed to `build` or in Zjar's reviewed library declarations, never inferred; (2) possible cycles are the strongly connected components of the closed-world strong-field graph; (3) as decided above; (4) weak fields are zeroing, and reading a slot the runtime cleared stops the program with a diagnostic in every build mode; (5) debug and test builds report leaked cycles at exit, release builds do not; (6) suggested weak fields are text only. | Owner decision; resolves question 13. Still open: the ownership file's name and format, and whether rule 4's check may ever be turned off |
| 2026-12-26 | Write the collections as Zjar's own Java sources, compiled to a committed JAR that CI rebuilds with the pinned `javac` and compares byte for byte. This extends the rule that the JDK is only for fixtures and the oracle by this one use. `zig build` and compiled programs need no JDK, no code comes from OpenJDK, and classes with possible cycles get reviewed `weak` or `acyclic` declarations instead of a GC. | Owner decision; recorded in section 3.5 |

## 13. Open questions and known inconsistencies

Questions are open unless marked RESOLVED; resolutions are recorded in section 12 and in the section they affect.

Questions 1, 4, 10, 11, 13, 16, 17, 18 and 19 are resolved. Questions 2, 3, 5, 6, 7 and 9 are resolved for M1. Questions 12 and 14 are partly resolved. All other questions remain open. Questions 13–19 were added in the repository review of 2026-12-12.

1. **Integer division and remainder — RESOLVED (2026-12-16).** `idiv`, `irem`, `ldiv` and `lrem` are supported with JVM semantics: the quotient rounds toward zero, a nonzero remainder has the sign of the dividend, `MIN_VALUE / -1` is `MIN_VALUE` and `MIN_VALUE % -1` is 0. A zero divisor ends the program with the first line of the JVM's report for an uncaught `ArithmeticException` on stderr and exit status 1 (section 12). An earlier decision deferred them because ending the process would bypass a Java handler in the current method or a caller. Until 2026-12-23 every method with an exception handler was refused, so that could not happen. Since then a zero divisor throws a real `ArithmeticException` that handlers can catch (`fixtures/exceptions/arithmetic`).
2. **String literals — RESOLVED for M1 (2026-12-16).** M1 rejects `println(String)` even when the argument is a constant literal. Constants and `println(String)` were added after it (section 3.2).
3. **Accepted class-file versions — RESOLVED for M1 (2026-12-16).** `build` accepts only 61.0 for every class in the JAR. `inspect` can report other readable versions. After M1 `build` accepts [45 to 61](docs/support.md#class-file-versions), because libraries are often compiled for an older Java.
4. **CLI exit codes — RESOLVED (2026-12-16).** `zjar` returns `0` for success, `1` for an invalid command line or I/O error, `2` for malformed input or an invalid entry point, `3` for unsupported input or class-file versions, `4` for a toolchain or linker failure, `5` for an unsupported target and `6` for an internal error. See [CLI exit codes](docs/support.md#cli-exit-codes).
5. **Host and target — RESOLVED for M1 (2026-12-16).** `build` checks for a macOS arm64 host and produces an arm64 Mach-O. There is no `--target` option.
6. **Program arguments — RESOLVED for M1 (2026-12-16).** The executable ignores arguments. A program that reads the `String[]` passed to `main` is outside the subset. Since [strings](docs/support.md#strings) work, `main` gets the arguments, read as UTF-8 whatever the locale.
7. **Stack maps — RESOLVED for M1 (2026-12-16).** At each reachable branch target, the verifier checks the inferred state against its frame. Missing or incompatible required frames are errors. The verifier does not synthesize replacements.
8. **Output path with `--emit-llvm`:** `-o app.ll` writes LLVM IR rather than an executable; state whether the "no final artifact after a failed build" rule applies to it in the same way.
9. **Order of CI — RESOLVED for M1 (2026-12-16).** Minimal CI starts at step 1. Step 7 completes the milestone checks and replay instructions.
10. **Reference cycles under reference counting — RESOLVED (2026-12-12):** reference counting is required for the AOT path once objects are supported, but plain reference counting does not reclaim cycles. Decision: back-pointers are weak references, so strong reference cycles do not form in the first place (recorded in section 12).
11. **Reference counting and section 3.3 — RESOLVED (2026-12-13):** section 3.3 said to "start with a simple correctness-first allocator and collector as soon as heap support lands". Decision: no GC is added with ARC, because weak references are used instead; section 3.3 now names an allocator plus reference counting with weak references for the AOT path (recorded in section 12). The "no GC" rule is specific to AOT compilation: in the JIT path a GC is added (decision 2026-12-13).
12. **JIT variant scope — partly RESOLVED (2026-12-13):** the JIT variant (LLVM together with ZJIT and ZGC) is recorded as a separate variant. Memory-management model: decided — in the JIT path a GC is added, while the AOT path keeps reference counting with weak references and no GC (recorded in section 12). Still open: its milestones, and whether it shares the milestone 1 subset.
13. **Which fields are weak back-pointers — RESOLVED (2026-12-20):** the decision for question 10 makes back-pointers weak, but JVM bytecode does not mark back-pointers, and library classes the user did not write (for example the `prev` link of a doubly linked list node) contain them too. Decision: all rules of [docs/arc-weak-policy.md](docs/arc-weak-policy.md) are adopted (section 12). A field is weak only when an ownership file or Zjar's reviewed library declarations say so; a possible cycle with no answer refuses the build rather than producing a warning; a weak field is zeroing, and reading one after the runtime cleared it stops the program; leaks are reported in debug and test builds only. This concerns the AOT path (ARC); the JIT path adds a GC (decision 2026-12-13). The ownership file's name and format, and whether the cleared-read check may be turned off, are settled when objects are implemented.
14. **Section 3.3 wording versus reference counting — partly RESOLVED (2026-12-13):** weak references are needed when compiling ARC, so they come with ARC rather than later; section 3.3 now says so (recorded in section 12). Still open: section 3.3 says "never assume deterministic reclamation", while reference counting reclaims deterministically. Decide whether deterministic reclamation is a guarantee or only an implementation detail programs must not observe. [docs/arc-weak-policy.md](docs/arc-weak-policy.md) suggests treating it as an implementation detail.
15. **Reference counting with threads and exceptions:** once section 3.4 threads exist, counts must be atomic or ownership must be thread-confined; decrements must also run on exception-unwinding paths. The second half is done without landing pads: a function returns the exception next to its result, and each exit of an instruction that can throw releases what the frame holds. At `--opt speed` the checks cost nothing measurable in a recursive method, a loop over an array and one that calls a method of each object in an array, compared with the same program without a handler. The first half is done, too: [one thread runs code of the program at a time](docs/support.md#threads) and gives the turn away only where no count is being changed, so counts stay plain numbers and a program without threads pays nothing. The price is that threads do not make a program faster. To run them in parallel, counts must become atomic, and reading a field while another thread replaces it needs a protocol of its own. Still open: whether that is worth it, and how finalization/`Cleaner` timing relates to counting.
16. **AOT toolchain — RESOLVED (2026-12-16).** Zig 0.17.1 provides `zig clang` for LLVM IR compilation and `zig cc` for compiling the entry shim and linking. AOT needs no separate `opt`, `llc` or `clang` installation. The role of LLVM in the JIT remains open (see [docs/jit-next.md](docs/jit-next.md)).
17. **Verifying changes to `main` — RESOLVED (2026-12-16).** Require an up-to-date PR branch and a passing `macOS arm64` check before merging (section 10). No merge queue or `merge_group` trigger is needed. Merging does not start a separate CI run on the resulting `main` commit.
18. **Intrinsic bytecode pattern and stderr of uncaught exceptions — RESOLVED (2026-12-16).** Until section 3.2, `getstatic java/lang/System.out` was accepted only as the receiver of a recognized `println` call. Now `System.out` and `System.err` are objects of a library class with `print`, `println` and `flush`, and can be used as any other object. `ldc` and `ldc_w` accept `int`, `float` and string constants, and `ldc2_w` `long` and `double` constants; milestone 1 refused strings (question 2). For an uncaught exception, the tests compare stdout in full, the exit status (1, as `java -jar` gives) and the first stderr line, `Exception in thread "main" <class>: <message>`. They do not compare stack traces or line numbers, and zjar prints neither: its stderr is that one line (section 12). The first case is a zero divisor in `idiv`, `irem`, `ldiv` or `lrem` (`fixtures/throws`, harness rule `expected.exception` in `scripts/fixtures.sh`). If section 3.3 adds stack traces, this rule must be decided again.
19. **License — RESOLVED (2026-12-13):** the repository is licensed under the Apache License 2.0 (`LICENSE`, recorded in section 12). Reuse of OpenJDK library code (GPLv2 with Classpath Exception) under section 3.5 still needs a license review before any code is taken over, as section 8 requires.

## 14. Glossary

| Term | Meaning |
| --- | --- |
| AOT | Ahead-of-time compilation: JVM bytecode is compiled to native code before the program runs. |
| JAR | Java archive, a ZIP file holding class files, resources and `META-INF/MANIFEST.MF`. |
| Class-file major version | Version field of a class file; 61 corresponds to Java 17. |
| Oracle | The reference JVM run whose stdout, stderr and exit status Zjar's output is compared against. |
| Differential test | A test that runs the same fixture on the oracle and on the Zjar-built executable and compares results. |
| Opcode table | The checked-in list of JVM instructions the milestone supports. |
| Support matrix | The versioned table of feature support levels defined in section 4. |
| CFG | Control-flow graph of basic blocks built from a method's bytecode. |
| Intrinsic | A recognized call into the Java library (such as `System.out.println(int)`) that Zjar lowers directly instead of compiling the library. |
| Closed world | Assumption that all code the program can reach is known at compile time. |
| Mach-O | The executable file format used on macOS. |
| Reference counting | Memory management that frees an object when its reference count reaches zero; required for the AOT path once objects are supported. |
| ZJIT | [ZJIT](https://github.com/pyrlyn/zjit) (pyrlyn/zjit), Ivan's own library in the pyrlyn org, an AsmJit-style machine code generator in Zig, used by the separate JIT variant. |
| ZGC | [ZGC](https://github.com/pyrlyn/zgc) (pyrlyn/zgc), Ivan's own library in the pyrlyn org, a general-purpose garbage collection and memory management library in Zig and C, used by the separate JIT variant; not the OpenJDK ZGC collector. |

## 15. References


- [Java Virtual Machine Specification: class file format](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html)
- [Java Virtual Machine Specification: loading, linking and initialization](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-5.html)
- [Java Virtual Machine Specification: instruction set](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-6.html)
- [JAR File Specification](https://docs.oracle.com/en/java/javase/17/docs/specs/jar/jar.html)
- [LLVM Language Reference Manual](https://llvm.org/docs/LangRef.html)
