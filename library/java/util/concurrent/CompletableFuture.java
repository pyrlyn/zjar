package java.util.concurrent;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Only what is called here can lose the turn (`isAtomic` in library.zig). */
public class CompletableFuture<T> implements Future<T>, CompletionStage<T> {
    public interface AsynchronousCompletionTask {}

    private boolean done;
    private T value;
    private Throwable failure;
    /** What to do when this is done. Empty after that (`endsWithThread` in library.zig). */
    private Dependents stack;
    private Line<Want<Void>> waiters;

    /** The last one that came is the first one. */
    private static final class Dependents {
        final Step<?, ?> step;
        /** Which of the two that the step waits for this is, or below 0 if the step can begin. */
        final int side;
        final Dependents next;

        Dependents(Step<?, ?> step, int side, Dependents next) {
            this.step = step;
            this.side = side;
            this.next = next;
        }
    }

    /** What completes a future after another one, whose outcome it gets. */
    private abstract static class Step<T, V> implements Runnable, AsynchronousCompletionTask {
        final Executor executor;
        CompletableFuture<V> dep;
        private boolean begun;
        T value;
        Throwable failure;

        Step(Executor executor) {
            this.executor = executor;
        }

        /** Whether it can begin. */
        @SuppressWarnings("unchecked")
        boolean arrived(int side, CompletableFuture<?> source) {
            if (begun) return false;
            begun = true;
            value = (T) source.value;
            failure = source.failure;
            return true;
        }

        /** Whether it does not run after a failure. */
        boolean passes() {
            return true;
        }

        abstract void act(T value, Throwable failure) throws Throwable;

        private void go() {
            T value = this.value;
            Throwable failure = this.failure;
            this.value = null;
            this.failure = null;
            if (dep.done) return;
            try {
                act(value, failure);
            } catch (Throwable e) {
                dep.fail(wrapped(e));
            }
        }

        /** Gives the future if others wait for that now. */
        final CompletableFuture<?> begin() {
            if (dep.done) return null;
            if (failure != null && passes()) {
                dep.fail(wrapped(failure));
            } else if (executor == null) {
                go();
            } else {
                try {
                    executor.execute(this);
                } catch (Throwable e) {
                    dep.fail(wrapped(e));
                }
            }
            return dep.done && dep.stack != null ? dep : null;
        }

        public final void run() {
            go();
            if (dep.done) dep.trigger();
        }
    }

    private static final class Apply<T, V> extends Step<T, V> {
        private final Function<? super T, ? extends V> fn;

        Apply(Executor executor, Function<? super T, ? extends V> fn) {
            super(executor);
            this.fn = fn;
        }

        void act(T value, Throwable failure) {
            dep.finish(fn.apply(value));
        }
    }

    private static final class Accept<T> extends Step<T, Void> {
        private final Consumer<? super T> fn;

        Accept(Executor executor, Consumer<? super T> fn) {
            super(executor);
            this.fn = fn;
        }

        void act(T value, Throwable failure) {
            fn.accept(value);
            dep.finish(null);
        }
    }

    private static final class Run<T> extends Step<T, Void> {
        private final Runnable fn;

        Run(Executor executor, Runnable fn) {
            super(executor);
            this.fn = fn;
        }

        void act(T value, Throwable failure) {
            fn.run();
            dep.finish(null);
        }
    }

    private static final class Handle<T, V> extends Step<T, V> {
        private final BiFunction<? super T, Throwable, ? extends V> fn;

        Handle(Executor executor, BiFunction<? super T, Throwable, ? extends V> fn) {
            super(executor);
            this.fn = fn;
        }

        boolean passes() {
            return false;
        }

        void act(T value, Throwable failure) {
            dep.finish(fn.apply(value, failure));
        }
    }

    private static final class When<T> extends Step<T, T> {
        private final BiConsumer<? super T, ? super Throwable> fn;

        When(Executor executor, BiConsumer<? super T, ? super Throwable> fn) {
            super(executor);
            this.fn = fn;
        }

        boolean passes() {
            return false;
        }

        void act(T value, Throwable failure) throws Throwable {
            try {
                fn.accept(value, failure);
            } catch (Throwable e) {
                if (failure == null) throw e;
                if (failure != e) failure.addSuppressed(e);
            }
            if (failure != null) dep.fail(wrapped(failure));
            else dep.finish(value);
        }
    }

    private static final class Compose<T, V> extends Step<T, V> {
        private final Function<? super T, ? extends CompletionStage<V>> fn;

        Compose(Executor executor, Function<? super T, ? extends CompletionStage<V>> fn) {
            super(executor);
            this.fn = fn;
        }

        void act(T value, Throwable failure) {
            dep.follow(fn.apply(value).toCompletableFuture());
        }
    }

    private static final class Recover<T> extends Step<T, T> {
        private final Function<Throwable, ? extends T> fn;

        Recover(Executor executor, Function<Throwable, ? extends T> fn) {
            super(executor);
            this.fn = fn;
        }

        boolean passes() {
            return false;
        }

        void act(T value, Throwable failure) {
            dep.finish(failure != null ? fn.apply(failure) : value);
        }
    }

    private static final class RecoverCompose<T> extends Step<T, T> {
        private final Function<Throwable, ? extends CompletionStage<T>> fn;

        RecoverCompose(Executor executor, Function<Throwable, ? extends CompletionStage<T>> fn) {
            super(executor);
            this.fn = fn;
        }

        boolean passes() {
            return false;
        }

        void act(T value, Throwable failure) {
            if (failure != null) dep.follow(fn.apply(failure).toCompletableFuture());
            else dep.finish(value);
        }
    }

    /** The same outcome. */
    private static final class Relay<T> extends Step<T, T> {
        Relay() {
            super(null);
        }

        void act(T value, Throwable failure) {
            dep.finish(value);
        }
    }

    /** After two others. */
    private abstract static class Both<T, U, V> extends Step<T, V> {
        U second;
        private Throwable other;
        private int left = 2;

        Both(Executor executor) {
            super(executor);
        }

        @SuppressWarnings("unchecked")
        boolean arrived(int side, CompletableFuture<?> source) {
            if (side == 0) {
                super.arrived(side, source);
            } else {
                second = (U) source.value;
                other = source.failure;
            }
            if (--left != 0) return false;
            if (failure == null) failure = other;
            other = null;
            return true;
        }

        final U second() {
            U it = second;
            second = null;
            return it;
        }
    }

    private static final class Combine<T, U, V> extends Both<T, U, V> {
        private final BiFunction<? super T, ? super U, ? extends V> fn;

        Combine(Executor executor, BiFunction<? super T, ? super U, ? extends V> fn) {
            super(executor);
            this.fn = fn;
        }

        void act(T value, Throwable failure) {
            dep.finish(fn.apply(value, second()));
        }
    }

    private static final class AcceptBoth<T, U> extends Both<T, U, Void> {
        private final BiConsumer<? super T, ? super U> fn;

        AcceptBoth(Executor executor, BiConsumer<? super T, ? super U> fn) {
            super(executor);
            this.fn = fn;
        }

        void act(T value, Throwable failure) {
            fn.accept(value, second());
            dep.finish(null);
        }
    }

    private static final class RunBoth extends Both<Object, Object, Void> {
        private final Runnable fn;

        RunBoth(Executor executor, Runnable fn) {
            super(executor);
            this.fn = fn;
        }

        void act(Object value, Throwable failure) {
            second();
            fn.run();
            dep.finish(null);
        }
    }

    /** After all others. Of their failures that of the first one counts. */
    private static final class All extends Step<Object, Void> {
        private int left;
        private int first = Integer.MAX_VALUE;

        All(int left) {
            super(null);
            this.left = left;
        }

        boolean arrived(int side, CompletableFuture<?> source) {
            if (source.failure != null && side < first) {
                failure = source.failure;
                first = side;
            }
            return --left == 0;
        }

        void act(Object value, Throwable failure) {
            dep.finish(null);
        }
    }

    private static final class AsyncSupply<T> implements Runnable, AsynchronousCompletionTask {
        private final CompletableFuture<T> dep;
        private final Supplier<? extends T> fn;

        AsyncSupply(CompletableFuture<T> dep, Supplier<? extends T> fn) {
            this.dep = dep;
            this.fn = fn;
        }

        public void run() {
            if (!dep.done) {
                try {
                    dep.finish(fn.get());
                } catch (Throwable e) {
                    dep.fail(wrapped(e));
                }
            }
            dep.trigger();
        }
    }

    private static final class AsyncRun implements Runnable, AsynchronousCompletionTask {
        private final CompletableFuture<Void> dep;
        private final Runnable fn;

        AsyncRun(CompletableFuture<Void> dep, Runnable fn) {
            this.dep = dep;
            this.fn = fn;
        }

        public void run() {
            if (!dep.done) {
                try {
                    fn.run();
                    dep.finish(null);
                } catch (Throwable e) {
                    dep.fail(wrapped(e));
                }
            }
            dep.trigger();
        }
    }

    /** When there is no other thread in the common pool to wait for. */
    private static final class ThreadPerTaskExecutor implements Executor {
        public void execute(Runnable r) {
            if (r == null) throw new NullPointerException();
            new Thread(r).start();
        }
    }

    private static final class Pool {
        static final Executor async = ForkJoinPool.getCommonPoolParallelism() > 1 ? ForkJoinPool.commonPool() : new ThreadPerTaskExecutor();
    }

    /** One thread that waits for the times to come. */
    private static final class Delayer implements ThreadFactory {
        private static final ScheduledThreadPoolExecutor delayer = new ScheduledThreadPoolExecutor(1, new Delayer());

        static {
            delayer.setRemoveOnCancelPolicy(true);
        }

        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "CompletableFutureDelayScheduler");
            t.setDaemon(true);
            return t;
        }

        static ScheduledFuture<?> delay(Runnable command, long delay, TimeUnit unit) {
            return delayer.schedule(command, delay, unit);
        }
    }

    private static final class DelayedExecutor implements Executor {
        private final long delay;
        private final TimeUnit unit;
        private final Executor executor;

        DelayedExecutor(long delay, TimeUnit unit, Executor executor) {
            this.delay = delay;
            this.unit = unit;
            this.executor = executor;
        }

        public void execute(Runnable r) {
            Executor executor = this.executor;
            Delayer.delay(() -> executor.execute(r), delay, unit);
        }
    }

    /** Its user cannot complete it or ask for the result. */
    private static final class MinimalStage<T> extends CompletableFuture<T> {
        public <U> CompletableFuture<U> newIncompleteFuture() {
            return new MinimalStage<U>();
        }

        public T get() {
            throw new UnsupportedOperationException();
        }

        public T get(long timeout, TimeUnit unit) {
            throw new UnsupportedOperationException();
        }

        public T getNow(T valueIfAbsent) {
            throw new UnsupportedOperationException();
        }

        public T join() {
            throw new UnsupportedOperationException();
        }

        public boolean complete(T value) {
            throw new UnsupportedOperationException();
        }

        public boolean completeExceptionally(Throwable ex) {
            throw new UnsupportedOperationException();
        }

        public boolean cancel(boolean mayInterruptIfRunning) {
            throw new UnsupportedOperationException();
        }

        public void obtrudeValue(T value) {
            throw new UnsupportedOperationException();
        }

        public void obtrudeException(Throwable ex) {
            throw new UnsupportedOperationException();
        }

        public boolean isDone() {
            throw new UnsupportedOperationException();
        }

        public boolean isCancelled() {
            throw new UnsupportedOperationException();
        }

        public boolean isCompletedExceptionally() {
            throw new UnsupportedOperationException();
        }

        public int getNumberOfDependents() {
            throw new UnsupportedOperationException();
        }

        public CompletableFuture<T> completeAsync(Supplier<? extends T> supplier, Executor executor) {
            throw new UnsupportedOperationException();
        }

        public CompletableFuture<T> completeAsync(Supplier<? extends T> supplier) {
            throw new UnsupportedOperationException();
        }

        public CompletableFuture<T> orTimeout(long timeout, TimeUnit unit) {
            throw new UnsupportedOperationException();
        }

        public CompletableFuture<T> completeOnTimeout(T value, long timeout, TimeUnit unit) {
            throw new UnsupportedOperationException();
        }

        public CompletableFuture<T> toCompletableFuture() {
            CompletableFuture<T> d = new CompletableFuture<>();
            d.follow(this);
            return d;
        }
    }

    public CompletableFuture() {}

    private static Executor checked(Executor e) {
        if (e == null) throw new NullPointerException();
        return ForkJoinPool.getCommonPoolParallelism() <= 1 && e == ForkJoinPool.commonPool() ? Pool.async : e;
    }

    private static Throwable wrapped(Throwable e) {
        return e instanceof CompletionException ? e : new CompletionException(e);
    }

    private boolean finish(T value) {
        if (done) return false;
        this.value = value;
        end();
        return true;
    }

    private boolean fail(Throwable e) {
        if (done) return false;
        failure = e;
        end();
        return true;
    }

    private void end() {
        done = true;
        while (waiters != null && waiters.size() != 0) waiters.poll(true).finish();
        waiters = null;
    }

    /**
     * Begins all that waits for this, and what waits for that, without calls in calls. Those that wait for another one
     * than this come before the rest here, and the first one that came is the first one of them.
     */
    private void trigger() {
        CompletableFuture<?> at = this;
        for (;;) {
            Dependents first = at.stack;
            if (first == null) {
                if (at == this) return;
                at = this;
                continue;
            }
            at.stack = first.next;
            boolean ready = first.side < 0 || first.step.arrived(first.side, at);
            if (at != this && first.next != null) {
                if (ready) stack = new Dependents(first.step, -1, stack);
                continue;
            }
            CompletableFuture<?> next = ready ? first.step.begin() : null;
            at = next == null ? this : next;
        }
    }

    /** The step comes after this. */
    private void before(Step<?, ?> step, int side) {
        if (!done) stack = new Dependents(step, side, stack);
        else if (step.arrived(side, this)) step.begin();
    }

    private <V> CompletableFuture<V> then(Step<?, V> step) {
        CompletableFuture<V> d = newIncompleteFuture();
        step.dep = d;
        before(step, 0);
        return d;
    }

    private <V> CompletableFuture<V> both(CompletionStage<?> o, Step<?, V> step) {
        CompletableFuture<?> b = o.toCompletableFuture();
        if (b == null) throw new NullPointerException();
        CompletableFuture<V> d = newIncompleteFuture();
        step.dep = d;
        // The other one comes first in the order of its own dependents.
        before(step, 0);
        b.before(step, 1);
        return d;
    }

    private <V> CompletableFuture<V> either(CompletionStage<?> o, Step<?, V> step) {
        CompletableFuture<?> b = o.toCompletableFuture();
        if (b == null) throw new NullPointerException();
        if (!done && b.done) {
            CompletableFuture<V> d = b.newIncompleteFuture();
            step.dep = d;
            b.before(step, 0);
            return d;
        }
        CompletableFuture<V> d = then(step);
        if (!done) b.before(step, 0);
        return d;
    }

    private void follow(CompletableFuture<T> other) {
        Relay<T> relay = new Relay<>();
        relay.dep = this;
        other.before(relay, 0);
    }

    private static <U> CompletableFuture<U> supply(Executor e, Supplier<U> f) {
        if (f == null) throw new NullPointerException();
        CompletableFuture<U> d = new CompletableFuture<>();
        e.execute(new AsyncSupply<U>(d, f));
        return d;
    }

    private static CompletableFuture<Void> run(Executor e, Runnable f) {
        if (f == null) throw new NullPointerException();
        CompletableFuture<Void> d = new CompletableFuture<>();
        e.execute(new AsyncRun(d, f));
        return d;
    }

    public static <U> CompletableFuture<U> supplyAsync(Supplier<U> supplier) {
        return supply(Pool.async, supplier);
    }

    public static <U> CompletableFuture<U> supplyAsync(Supplier<U> supplier, Executor executor) {
        return supply(checked(executor), supplier);
    }

    public static CompletableFuture<Void> runAsync(Runnable runnable) {
        return run(Pool.async, runnable);
    }

    public static CompletableFuture<Void> runAsync(Runnable runnable, Executor executor) {
        return run(checked(executor), runnable);
    }

    public static <U> CompletableFuture<U> completedFuture(U value) {
        CompletableFuture<U> d = new CompletableFuture<>();
        d.finish(value);
        return d;
    }

    public boolean isDone() {
        return done;
    }

    private void await(long nanos) throws InterruptedException {
        if (done) return;
        if (Thread.interrupted()) throw new InterruptedException();
        if (waiters == null) waiters = new Line<>();
        Want<Void> it = new Want<>(null, true);
        long number = waiters.addLast(it);
        Thread thread = Thread.currentThread();
        ForkJoinPool pool = thread instanceof ForkJoinWorkerThread ? ((ForkJoinWorkerThread) thread).getPool() : null;
        if (pool != null) pool.block();
        try {
            it.await(waiters, number, this, nanos);
        } finally {
            if (pool != null) pool.unblock();
        }
    }

    private T report() throws ExecutionException {
        if (failure == null) return value;
        if (failure instanceof CancellationException) throw (CancellationException) failure;
        Throwable cause = failure instanceof CompletionException ? failure.getCause() : null;
        throw new ExecutionException(cause != null ? cause : failure);
    }

    public T get() throws InterruptedException, ExecutionException {
        await(-1);
        return report();
    }

    public T get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        await(Blocking.nanos(timeout, unit));
        if (!done) throw new TimeoutException();
        return report();
    }

    private T unchecked() {
        if (failure == null) return value;
        if (failure instanceof CancellationException) throw (CancellationException) failure;
        throw (CompletionException) wrapped(failure);
    }

    public T join() {
        boolean interrupted = false;
        while (!done) {
            try {
                await(-1);
            } catch (InterruptedException e) {
                interrupted = true;
            }
        }
        if (interrupted) Thread.currentThread().interrupt();
        return unchecked();
    }

    public T getNow(T valueIfAbsent) {
        return done ? unchecked() : valueIfAbsent;
    }

    public boolean complete(T value) {
        boolean triggered = finish(value);
        trigger();
        return triggered;
    }

    public boolean completeExceptionally(Throwable ex) {
        if (ex == null) throw new NullPointerException();
        boolean triggered = fail(ex);
        trigger();
        return triggered;
    }

    public <U> CompletableFuture<U> thenApply(Function<? super T, ? extends U> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Apply<T, U>(null, fn));
    }

    public <U> CompletableFuture<U> thenApplyAsync(Function<? super T, ? extends U> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Apply<T, U>(defaultExecutor(), fn));
    }

    public <U> CompletableFuture<U> thenApplyAsync(Function<? super T, ? extends U> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return then(new Apply<T, U>(checked(executor), fn));
    }

    public CompletableFuture<Void> thenAccept(Consumer<? super T> action) {
        if (action == null) throw new NullPointerException();
        return then(new Accept<T>(null, action));
    }

    public CompletableFuture<Void> thenAcceptAsync(Consumer<? super T> action) {
        if (action == null) throw new NullPointerException();
        return then(new Accept<T>(defaultExecutor(), action));
    }

    public CompletableFuture<Void> thenAcceptAsync(Consumer<? super T> action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return then(new Accept<T>(checked(executor), action));
    }

    public CompletableFuture<Void> thenRun(Runnable action) {
        if (action == null) throw new NullPointerException();
        return then(new Run<T>(null, action));
    }

    public CompletableFuture<Void> thenRunAsync(Runnable action) {
        if (action == null) throw new NullPointerException();
        return then(new Run<T>(defaultExecutor(), action));
    }

    public CompletableFuture<Void> thenRunAsync(Runnable action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return then(new Run<T>(checked(executor), action));
    }

    public <U> CompletableFuture<U> handle(BiFunction<? super T, Throwable, ? extends U> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Handle<T, U>(null, fn));
    }

    public <U> CompletableFuture<U> handleAsync(BiFunction<? super T, Throwable, ? extends U> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Handle<T, U>(defaultExecutor(), fn));
    }

    public <U> CompletableFuture<U> handleAsync(BiFunction<? super T, Throwable, ? extends U> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return then(new Handle<T, U>(checked(executor), fn));
    }

    public CompletableFuture<T> whenComplete(BiConsumer<? super T, ? super Throwable> action) {
        if (action == null) throw new NullPointerException();
        return then(new When<T>(null, action));
    }

    public CompletableFuture<T> whenCompleteAsync(BiConsumer<? super T, ? super Throwable> action) {
        if (action == null) throw new NullPointerException();
        return then(new When<T>(defaultExecutor(), action));
    }

    public CompletableFuture<T> whenCompleteAsync(BiConsumer<? super T, ? super Throwable> action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return then(new When<T>(checked(executor), action));
    }

    public <U> CompletableFuture<U> thenCompose(Function<? super T, ? extends CompletionStage<U>> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Compose<T, U>(null, fn));
    }

    public <U> CompletableFuture<U> thenComposeAsync(Function<? super T, ? extends CompletionStage<U>> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Compose<T, U>(defaultExecutor(), fn));
    }

    public <U> CompletableFuture<U> thenComposeAsync(Function<? super T, ? extends CompletionStage<U>> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return then(new Compose<T, U>(checked(executor), fn));
    }

    public CompletableFuture<T> exceptionally(Function<Throwable, ? extends T> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Recover<T>(null, fn));
    }

    public CompletableFuture<T> exceptionallyAsync(Function<Throwable, ? extends T> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new Recover<T>(defaultExecutor(), fn));
    }

    public CompletableFuture<T> exceptionallyAsync(Function<Throwable, ? extends T> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return then(new Recover<T>(checked(executor), fn));
    }

    public CompletableFuture<T> exceptionallyCompose(Function<Throwable, ? extends CompletionStage<T>> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new RecoverCompose<T>(null, fn));
    }

    public CompletableFuture<T> exceptionallyComposeAsync(Function<Throwable, ? extends CompletionStage<T>> fn) {
        if (fn == null) throw new NullPointerException();
        return then(new RecoverCompose<T>(defaultExecutor(), fn));
    }

    public CompletableFuture<T> exceptionallyComposeAsync(Function<Throwable, ? extends CompletionStage<T>> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return then(new RecoverCompose<T>(checked(executor), fn));
    }

    public <U, V> CompletableFuture<V> thenCombine(CompletionStage<? extends U> other, BiFunction<? super T, ? super U, ? extends V> fn) {
        if (fn == null) throw new NullPointerException();
        return both(other, new Combine<T, U, V>(null, fn));
    }

    public <U, V> CompletableFuture<V> thenCombineAsync(CompletionStage<? extends U> other, BiFunction<? super T, ? super U, ? extends V> fn) {
        if (fn == null) throw new NullPointerException();
        return both(other, new Combine<T, U, V>(defaultExecutor(), fn));
    }

    public <U, V> CompletableFuture<V> thenCombineAsync(CompletionStage<? extends U> other, BiFunction<? super T, ? super U, ? extends V> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return both(other, new Combine<T, U, V>(checked(executor), fn));
    }

    public <U> CompletableFuture<Void> thenAcceptBoth(CompletionStage<? extends U> other, BiConsumer<? super T, ? super U> action) {
        if (action == null) throw new NullPointerException();
        return both(other, new AcceptBoth<T, U>(null, action));
    }

    public <U> CompletableFuture<Void> thenAcceptBothAsync(CompletionStage<? extends U> other, BiConsumer<? super T, ? super U> action) {
        if (action == null) throw new NullPointerException();
        return both(other, new AcceptBoth<T, U>(defaultExecutor(), action));
    }

    public <U> CompletableFuture<Void> thenAcceptBothAsync(CompletionStage<? extends U> other, BiConsumer<? super T, ? super U> action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return both(other, new AcceptBoth<T, U>(checked(executor), action));
    }

    public CompletableFuture<Void> runAfterBoth(CompletionStage<?> other, Runnable action) {
        if (action == null) throw new NullPointerException();
        return both(other, new RunBoth(null, action));
    }

    public CompletableFuture<Void> runAfterBothAsync(CompletionStage<?> other, Runnable action) {
        if (action == null) throw new NullPointerException();
        return both(other, new RunBoth(defaultExecutor(), action));
    }

    public CompletableFuture<Void> runAfterBothAsync(CompletionStage<?> other, Runnable action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return both(other, new RunBoth(checked(executor), action));
    }

    public <U> CompletableFuture<U> applyToEither(CompletionStage<? extends T> other, Function<? super T, U> fn) {
        if (fn == null) throw new NullPointerException();
        return either(other, new Apply<T, U>(null, fn));
    }

    public <U> CompletableFuture<U> applyToEitherAsync(CompletionStage<? extends T> other, Function<? super T, U> fn) {
        if (fn == null) throw new NullPointerException();
        return either(other, new Apply<T, U>(defaultExecutor(), fn));
    }

    public <U> CompletableFuture<U> applyToEitherAsync(CompletionStage<? extends T> other, Function<? super T, U> fn, Executor executor) {
        if (fn == null) throw new NullPointerException();
        return either(other, new Apply<T, U>(checked(executor), fn));
    }

    public CompletableFuture<Void> acceptEither(CompletionStage<? extends T> other, Consumer<? super T> action) {
        if (action == null) throw new NullPointerException();
        return either(other, new Accept<T>(null, action));
    }

    public CompletableFuture<Void> acceptEitherAsync(CompletionStage<? extends T> other, Consumer<? super T> action) {
        if (action == null) throw new NullPointerException();
        return either(other, new Accept<T>(defaultExecutor(), action));
    }

    public CompletableFuture<Void> acceptEitherAsync(CompletionStage<? extends T> other, Consumer<? super T> action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return either(other, new Accept<T>(checked(executor), action));
    }

    public CompletableFuture<Void> runAfterEither(CompletionStage<?> other, Runnable action) {
        if (action == null) throw new NullPointerException();
        return either(other, new Run<Object>(null, action));
    }

    public CompletableFuture<Void> runAfterEitherAsync(CompletionStage<?> other, Runnable action) {
        if (action == null) throw new NullPointerException();
        return either(other, new Run<Object>(defaultExecutor(), action));
    }

    public CompletableFuture<Void> runAfterEitherAsync(CompletionStage<?> other, Runnable action, Executor executor) {
        if (action == null) throw new NullPointerException();
        return either(other, new Run<Object>(checked(executor), action));
    }

    public CompletableFuture<T> toCompletableFuture() {
        return this;
    }

    public static CompletableFuture<Void> allOf(CompletableFuture<?>... cfs) {
        CompletableFuture<Void> d = new CompletableFuture<>();
        if (cfs.length == 0) {
            d.finish(null);
            return d;
        }
        for (CompletableFuture<?> each : cfs) if (each == null) throw new NullPointerException();
        All all = new All(cfs.length);
        all.dep = d;
        for (int i = 0; i < cfs.length; i++) cfs[i].before(all, i);
        return d;
    }

    @SuppressWarnings("unchecked")
    public static CompletableFuture<Object> anyOf(CompletableFuture<?>... cfs) {
        CompletableFuture<Object> d = new CompletableFuture<>();
        Relay<Object> any = new Relay<>();
        any.dep = d;
        for (CompletableFuture<?> each : cfs) {
            if (each.done) {
                each.before(any, 0);
                return d;
            }
        }
        for (CompletableFuture<?> each : cfs) each.before(any, 0);
        return d;
    }

    public boolean cancel(boolean mayInterruptIfRunning) {
        boolean cancelled = !done && fail(new CancellationException());
        trigger();
        return cancelled || isCancelled();
    }

    public boolean isCancelled() {
        return failure instanceof CancellationException;
    }

    public boolean isCompletedExceptionally() {
        return failure != null;
    }

    public void obtrudeValue(T value) {
        this.value = value;
        failure = null;
        end();
        trigger();
    }

    public void obtrudeException(Throwable ex) {
        if (ex == null) throw new NullPointerException();
        value = null;
        failure = ex;
        end();
        trigger();
    }

    private int count() {
        int n = waiters == null ? 0 : waiters.size();
        for (Dependents at = stack; at != null; at = at.next) n++;
        return n;
    }

    public int getNumberOfDependents() {
        return count();
    }

    public String toString() {
        int n = count();
        return super.toString() + (failure != null ? "[Completed exceptionally: " + failure + "]" : done ? "[Completed normally]"
            : n == 0 ? "[Not completed]" : "[Not completed, " + n + " dependents]");
    }

    public <U> CompletableFuture<U> newIncompleteFuture() {
        return new CompletableFuture<>();
    }

    public Executor defaultExecutor() {
        return Pool.async;
    }

    public CompletableFuture<T> copy() {
        return then(new Relay<T>());
    }

    public CompletionStage<T> minimalCompletionStage() {
        CompletableFuture<T> d = new MinimalStage<>();
        d.follow(this);
        return d;
    }

    public CompletableFuture<T> completeAsync(Supplier<? extends T> supplier, Executor executor) {
        if (supplier == null || executor == null) throw new NullPointerException();
        executor.execute(new AsyncSupply<T>(this, supplier));
        return this;
    }

    public CompletableFuture<T> completeAsync(Supplier<? extends T> supplier) {
        return completeAsync(supplier, defaultExecutor());
    }

    /** The time has no meaning any more when this is done in another way. */
    private CompletableFuture<T> limited(Runnable late, long timeout, TimeUnit unit) {
        ScheduledFuture<?> clock = Delayer.delay(late, timeout, unit);
        whenComplete((ignored, ex) -> {
            if (ex == null && !clock.isDone()) clock.cancel(false);
        });
        return this;
    }

    public CompletableFuture<T> orTimeout(long timeout, TimeUnit unit) {
        if (unit == null) throw new NullPointerException();
        return done ? this : limited(() -> completeExceptionally(new TimeoutException()), timeout, unit);
    }

    public CompletableFuture<T> completeOnTimeout(T value, long timeout, TimeUnit unit) {
        if (unit == null) throw new NullPointerException();
        return done ? this : limited(() -> complete(value), timeout, unit);
    }

    public static Executor delayedExecutor(long delay, TimeUnit unit, Executor executor) {
        if (unit == null || executor == null) throw new NullPointerException();
        return new DelayedExecutor(delay, unit, executor);
    }

    public static Executor delayedExecutor(long delay, TimeUnit unit) {
        if (unit == null) throw new NullPointerException();
        return new DelayedExecutor(delay, unit, Pool.async);
    }

    public static <U> CompletionStage<U> completedStage(U value) {
        CompletableFuture<U> d = new MinimalStage<>();
        d.finish(value);
        return d;
    }

    public static <U> CompletableFuture<U> failedFuture(Throwable ex) {
        if (ex == null) throw new NullPointerException();
        CompletableFuture<U> d = new CompletableFuture<>();
        d.fail(ex);
        return d;
    }

    public static <U> CompletionStage<U> failedStage(Throwable ex) {
        if (ex == null) throw new NullPointerException();
        CompletableFuture<U> d = new MinimalStage<>();
        d.fail(ex);
        return d;
    }
}
