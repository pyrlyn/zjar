# Next slice: JIT

This note is the following slice. It is not a decision, and it does not implement anything.

Standalone AOT stays the primary path. It uses reference counting with weak references and no garbage collector once objects exist. Milestone 1 allocates nothing, so that runtime is not in the current compiler. How a field becomes weak is plan.md open question 13 and is not chosen here.

JIT is a separate variant: LLVM together with [ZJIT](https://github.com/pyrlyn/zjit) and [ZGC](https://github.com/pyrlyn/zgc). On that path a garbage collector is added. It does not replace AOT. Nothing selects AOT, JIT, or a JVM because another mode failed. The choice has to be explicit.

plan.md open question 12 is still open: the JIT milestones, and whether the JIT shares the milestone 1 subset. Until that boundary is chosen, this slice does not add a mode flag, a dependency, or a test. The parity test, once the boundary exists, is the same corpus as the AOT fixtures: stdout, stderr, and exit status against `java -jar`.
