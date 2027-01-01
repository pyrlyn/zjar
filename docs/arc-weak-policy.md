---
title: "Policy: weak fields and cycles under ARC"
tags:
  - zjar
  - adr
---

# Policy: weak fields and cycles under ARC

Status: **adopted, implemented for the classes of the application.** Arrays and objects are counted, and rule 5 reports them when they leak ([[support#Arrays]], [[support#Objects]]). Rules 2 and 3 refuse a program with a possible cycle, and `inspect` reports the same; every field in the message is a candidate for a weak one. [[support#Ownership file]] describes the file of rule 1 and what rule 4 does. zjar has one declaration for library classes: the links that `initCause` and `addSuppressed` make between exceptions count as acyclic as long as no field of the program is part of the circle, because `javac` writes `addSuppressed` for every `try` with resources ([[support#Exceptions]]). Not there yet: the hash of the file in the build metadata, since a build writes none. The owner decided rule 3 and then the remaining rules on 2026-12-20; both decisions are in [plan.md section 12](../plan.md#12-ownership-and-decision-log). They bind the object support of plan.md section 3.3. Still open: whether rule 4's check may ever be turned off. This document resolves [plan.md question 13](../plan.md#13-open-questions-and-known-inconsistencies) and touches questions 14 and 15, which stay open.

Scope: the standalone AOT path, which uses reference counting (ARC) with weak references and no garbage collector (plan.md section 12, decisions of 2026-12-12 and 2026-12-13). The JIT path adds a GC and is not covered.

## The problem in one paragraph

Java has no weak fields: every reference field is strong, and the JVM reclaims cycles with its collector. Zjar decided to prevent cycles by making back-pointers weak, but bytecode does not say which field is a back-pointer. If Zjar guesses wrong, either a cycle leaks (memory only), or a weak field is read after its referent was freed while Java would still see the object. The second case changes program behavior. This policy makes weakness explicit, finds possible cycles at build time, and turns every case Zjar cannot prove safe into a diagnostic. Nothing becomes weak silently.

## Rules

### 1. A field is weak only when declared weak

- Field strength comes from a **declaration**, never from inference. Inference only produces suggestions (rule 6).
- Declarations live in an **ownership file** passed to `zjar build --ownership <file>` and checked into the application's repository. Each entry names a class, a field and its descriptor, for example `com/example/Node.parent:Lcom/example/Tree; weak`. This works for third-party JARs the user cannot edit.
- The file is validated against the JAR. A declaration that names a missing field, a static field, a primitive field or a descriptor that does not match is an error (exit 2). Its hash goes into the build metadata, so equal inputs still give equal builds.
- Library classes that Zjar itself provides (plan.md section 3.5) ship their own reviewed declarations, for example the `prev` link of a doubly linked list node. A user file may add declarations for classes in the application JAR but may not change Zjar's library declarations.
- An annotation such as a class-retention `@zjar.Weak` could be added later as a second source. It is not proposed first, because it requires editing and recompiling sources and does not cover third-party JARs.

### 2. Possible cycles are found at build time

AOT is closed-world: every class is known at build time. The compiler builds a **strong-field graph** with one node per class. Each instance reference field adds an edge to every class that can be stored in it, meaning the declared type and its loaded subtypes. Array fields (`[L…;`) count as references to their element classes. Weak fields add no edge.

Every strongly connected component of this graph is a **possible cycle**. It shows where cycles can form, not that they do: a singly linked `Node.next` is a self-loop, although a normal list is acyclic.

> **What zjar does instead of the two paragraphs above.** They refuse every program that stores in an `Object[]`, and so any list like `ArrayList`. That is why zjar looks closer. The owner has not confirmed these two refinements yet. Both are proofs about the whole program and not guesses, so they need no declaration and make nothing weak.
>
> - *Nodes and edges.* A node is not a class but the objects that one instruction makes, in methods called for objects that one instruction makes. For a static method of the library, the instruction that calls it counts too. Where the library calls one, that is so only if the method makes nothing itself, as `Objects.requireNonNull`. Exceptions, and objects that refer to nothing, are one node per class. A lambda like `x -> x` is such an object, and all who use it share it. So its methods count by the instruction that calls them too, if they make nothing or are of the library. An edge goes only to the nodes that some reachable instruction can store in the field or the array, which is never more than the types above allow. Which objects get where is found by following all assignments, calls and returns, without regard to their order ([[Modules#flow.zig]]). A value that comes from the runtime can be every object that fits its type.
> - *Edges that cannot change.* An edge that cannot change is a field or an array element that is only written by the code that makes the object, before that object is stored or passed anywhere ([[support#Fields that are set once]]). A circle of such edges alone is impossible: each object in it would have to be complete before the one that refers to it, all the way round. So a component counts only if one of its edges can change. The links that `initCause` and `addSuppressed` make can change, unless the exception is new and only the calling method knows it. The cause that a constructor takes cannot: it was known before the new exception.
>
> *Objects from a stream* ([[support#Streams of objects]]) are the exception to all of this. Any of them could refer to any other one, so rule 2 would refuse every program that reads objects. A component with such objects is not refused if it would be fine without them. Instead the program looks for a circle at each write that could close one, and stops with exit code 70 if there is one. What [[support#Reflection|reflection]] and [[support#Method handles|method handles]] store is checked in the same way, since the program does not say what that is. The owner has not confirmed that either.

### 3. Every possible cycle needs an explicit answer

For each possible cycle reachable from `main`, the ownership file must give one of two answers:

- **break it:** declare a field on the cycle weak (rule 1), or
- **assert it acyclic:** `acyclic com/example/Node`, meaning the owner states that instances never form a reference cycle at runtime. It can name the type of an array too, since an `Object[]` can hold itself without any field. Lists, trees with parent pointers already weak, and immutable values are typical.

**Decided (2026-12-20):** a possible cycle with no answer makes `build` fail with exit 3 (outside the supported subset). It does not only warn. The error names the classes and fields of the component and suggests candidates. This is strict on purpose: the alternative is an unbounded leak that nobody chose.

`zjar inspect` reports the same components and suggestions without failing, so users can write the file before building.

### 4. Weak fields are zeroing and checked

- A weak field never dangles. When its referent is freed, the slot reads as cleared, as with Swift `weak` and Objective-C `__weak`. A freed object keeps its memory until no weak slot holds it, with a second count for those.
- A slot the **program** set to `null` and a slot the **runtime** cleared are different states. Reading a runtime-cleared slot means Zjar freed an object that Java would still keep. That is a broken declaration, not Java behavior. The runtime then stops the program with a diagnostic naming the field and the declaration, and returns a dedicated exit status. It never hands the program a `null` that Java could not have produced. Swift's `unowned` traps in the same way when it is read after deinit.
- The check stays on in optimized builds. A cheaper unchecked mode could be considered later, but only as an explicit opt-in with its own name, never as a default.

As a result, a wrong declaration shows up as a crash with a clear message in tests, not as different output.

### 5. Debug builds report leaked cycles

An `acyclic` assertion can be wrong too, and that leaks. In test and debug builds, the runtime walks the heap from the roots (statics and live stack slots) at exit. It reports objects that still have a nonzero count but are unreachable, grouped by class. This is a leak report, not a collector: it frees nothing and does not run in release builds. The differential tests run with it enabled, and a reported leak fails the test.

### 6. Suggestions, never silent changes

`inspect` and the `build` error may suggest which field to make weak. Useful signals include field names (`parent`, `owner`, `prev`, `outer`), the synthetic `this$0` of inner classes, and fields whose declared type is the class that holds the only strong edge into the component. A suggestion is text only. It changes nothing until it is copied into the ownership file.

`this$0` is a good example of why: making it weak is right for a listener that never outlives its outer object, and wrong for an iterator returned to a caller after the outer object is gone. Rule 4 catches the wrong case. Rule 6 keeps Zjar from making that choice on its own.

## What this does not cover

- `java.lang.ref.WeakReference` and `SoftReference` are library classes ([[support#References]]). Their referent slot is weak, and clearing it is legal Java behavior, so rule 4's trap does not apply to them. Under ARC a soft reference clears as soon as the last strong reference is gone, which is earlier than on a JVM. Tests must not depend on that timing.
- Weak array elements, weak static fields and per-instance strength are not proposed. Each can be added later with its own declaration form.
- Finalization stays with question 15. `Cleaner` runs its actions in a thread of its own. Decrements on the way of an exception are [done](support.md#exceptions), and [threads](support.md#threads) need no atomic counts, because one runs at a time.
- A field of a library class that is emptied when its thread, task, lock or pool is done, or when a `Reference` gets into its queue or a `Cleaner` has run the action, does not count for rule 2 (`endsWithThread` in `src/library.zig`). The same holds for the parent of a `ResourceBundle` and of a `Logger`, which the library sets to one that was there before; a program that makes a circle with `setParent` keeps it. And it holds for the fields of `WriteAbortedException` and `InvocationTargetException` that have a cause under another name, since [a circle of causes](support.md#exceptions) is allowed too. A pool that is never shut down can so keep objects until the program ends. The leak report shows them. The owner has not confirmed that.
- Deterministic reclamation (question 14, still open): this policy suggests treating the timing of frees as an implementation detail that programs must not observe. Only rule 4's check and the debug leak report observe it, and both report errors rather than produce behavior.

## Decisions recorded

plan.md section 12 records, on 2026-12-20:

1. Weak fields are declared in an ownership file (plus Zjar's own library declarations) and are never inferred.
2. `build` refuses any possible cycle reachable from `main` that is neither broken by a weak field nor asserted `acyclic`.
3. Weak fields are zeroing, and reading one the runtime cleared stops the program with a diagnostic, in every build mode.
4. Debug and test builds report leaked cycles at exit; release builds do not.

They are recorded as two entries: the first for rule 3, the second for all rules, including rule 6 (suggestions are text only).

Still open: whether rule 4's check may be turned off. The file has the format of the examples above and any name, since `--ownership` names it; the owner has not confirmed that.

## References

- [The Swift Programming Language: Automatic Reference Counting](https://docs.swift.org/swift-book/documentation/the-swift-programming-language/automaticreferencecounting/) — `weak` and `unowned` references.
- [Clang: Objective-C Automatic Reference Counting](https://clang.llvm.org/docs/AutomaticReferenceCounting.html) — `__weak` zeroing semantics.
- [JVMS 17, chapter 4](https://docs.oracle.com/javase/specs/jvms/se17/html/jvms-4.html) — field descriptors and attributes used to identify fields.
- David F. Bacon and V. T. Rajan, *Concurrent Cycle Collection in Reference Counted Systems*, ECOOP 2001 — the cycle collector this policy deliberately does not add.
