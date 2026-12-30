package java.util.concurrent;

import java.io.Serializable;
import java.util.Collection;

public abstract class ForkJoinTask<V> implements Future<V>, Serializable {
    private static final long serialVersionUID = 1;

    private static final int NEW = 0, NORMAL = 1, EXCEPTIONAL = 2, CANCELLED = 3;

    private int state;
    private short tag;
    /** That of its place in a queue. */
    long number;
    private Throwable exception;
    /** The thread that threw it. */
    private long thrower;
    private Line<Want<Void>> waiters;

    public ForkJoinTask() {}

    private void finish(int how) {
        if (state != NEW) return;
        state = how;
        while (waiters != null && waiters.size() != 0) waiters.poll(true).finish();
        waiters = null;
    }

    /** Whether nothing had completed it before. */
    final boolean fail(Throwable e) {
        if (state != NEW) return false;
        exception = e;
        thrower = Thread.currentThread().getId();
        finish(EXCEPTIONAL);
        return true;
    }

    /** What else to do after a failure. */
    void failed(Throwable e) {}

    /** Runs it in this thread. */
    final void execute() {
        if (state != NEW) return;
        boolean completed;
        try {
            completed = exec();
        } catch (Throwable e) {
            if (fail(e)) failed(e);
            return;
        }
        if (completed) finish(NORMAL);
    }

    /** Waits until it is done, after an attempt to run it here. */
    private void await(boolean interruptible, long nanos) throws InterruptedException {
        ForkJoinWorkerThread worker = worker();
        if (worker != null && state == NEW && worker.getPool().claim(worker, this)) execute();
        if (state != NEW) return;
        if (interruptible && Thread.interrupted()) throw new InterruptedException();
        if (worker != null) worker.getPool().block();
        boolean interrupted = false;
        try {
            while (state == NEW) {
                if (waiters == null) waiters = new Line<>();
                Want<Void> it = new Want<>(null, true);
                try {
                    if (!it.await(waiters, waiters.addLast(it), this, nanos)) return;
                } catch (InterruptedException e) {
                    if (interruptible) throw e;
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) Thread.currentThread().interrupt();
            if (worker != null) worker.getPool().unblock();
        }
    }

    private static ForkJoinWorkerThread worker() {
        Thread it = Thread.currentThread();
        return it instanceof ForkJoinWorkerThread ? (ForkJoinWorkerThread) it : null;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void rethrow(Throwable e) throws T {
        throw (T) e;
    }

    private V report() {
        if (state >= EXCEPTIONAL) ForkJoinTask.<RuntimeException>rethrow(getException());
        return getRawResult();
    }

    public final ForkJoinTask<V> fork() {
        ForkJoinWorkerThread worker = worker();
        if (worker != null) worker.getPool().push(worker, this);
        else ForkJoinPool.commonPool().submitted(this);
        return this;
    }

    public final V join() {
        quietlyJoin();
        return report();
    }

    public final V invoke() {
        quietlyInvoke();
        return report();
    }

    public static void invokeAll(ForkJoinTask<?> t1, ForkJoinTask<?> t2) {
        if (t1 == null || t2 == null) throw new NullPointerException();
        t2.fork();
        t1.invoke();
        t2.join();
    }

    public static void invokeAll(ForkJoinTask<?>... tasks) {
        Throwable e = null;
        for (int i = tasks.length - 1; i >= 0 && e == null; i--) {
            ForkJoinTask<?> t = tasks[i];
            if (t == null) {
                e = new NullPointerException();
            } else if (i != 0) {
                t.fork();
            } else {
                t.quietlyInvoke();
                e = t.getException();
            }
        }
        for (int i = 1; i < tasks.length && e == null; i++) {
            tasks[i].quietlyJoin();
            e = tasks[i].getException();
        }
        if (e == null) return;
        for (int i = 1; i < tasks.length; i++) if (tasks[i] != null) tasks[i].cancel(false);
        ForkJoinTask.<RuntimeException>rethrow(e);
    }

    public static <T extends ForkJoinTask<?>> Collection<T> invokeAll(Collection<T> tasks) {
        invokeAll(tasks.toArray(new ForkJoinTask<?>[0]));
        return tasks;
    }

    public boolean cancel(boolean mayInterruptIfRunning) {
        finish(CANCELLED);
        return state == CANCELLED;
    }

    public final boolean isDone() {
        return state != NEW;
    }

    public final boolean isCancelled() {
        return state == CANCELLED;
    }

    public final boolean isCompletedAbnormally() {
        return state >= EXCEPTIONAL;
    }

    public final boolean isCompletedNormally() {
        return state == NORMAL;
    }

    public final Throwable getException() {
        if (state == CANCELLED) return new CancellationException();
        return state != EXCEPTIONAL || thrower == Thread.currentThread().getId() ? exception : again(exception);
    }

    /** For another thread than the one that threw it, so that the trace shows both. */
    private static Throwable again(Throwable e) {
        return e;
    }

    public void completeExceptionally(Throwable ex) {
        Throwable e = ex instanceof RuntimeException || ex instanceof Error ? ex : new RuntimeException(ex);
        if (fail(e)) failed(e);
    }

    public void complete(V value) {
        try {
            setRawResult(value);
        } catch (Throwable e) {
            if (fail(e)) failed(e);
            return;
        }
        finish(NORMAL);
    }

    public final void quietlyComplete() {
        finish(NORMAL);
    }

    private V reportChecked() throws ExecutionException {
        if (state == EXCEPTIONAL) throw new ExecutionException(getException());
        return report();
    }

    public final V get() throws InterruptedException, ExecutionException {
        await(true, -1);
        return reportChecked();
    }

    public final V get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        await(true, Blocking.nanos(timeout, unit));
        if (state == NEW) throw new TimeoutException();
        return reportChecked();
    }

    public final void quietlyJoin() {
        try {
            await(false, -1);
        } catch (InterruptedException cannotHappen) {
        }
    }

    public final void quietlyInvoke() {
        execute();
        quietlyJoin();
    }

    public static void helpQuiesce() {
        ForkJoinWorkerThread worker = worker();
        if (worker == null) ForkJoinPool.commonPool().awaitQuiescence(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
        else worker.getPool().help(worker, -1);
    }

    public void reinitialize() {
        state = NEW;
        exception = null;
    }

    public static ForkJoinPool getPool() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? null : worker.getPool();
    }

    public static boolean inForkJoinPool() {
        return worker() != null;
    }

    public boolean tryUnfork() {
        ForkJoinWorkerThread worker = worker();
        Line<ForkJoinTask<?>> queue = worker == null ? ForkJoinPool.commonPool().submissions : worker.tasks;
        return queue.peek(false) == this && queue.poll(false) != null;
    }

    public static int getQueuedTaskCount() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? ForkJoinPool.commonPool().submissions.size() : worker.tasks.size();
    }

    public static int getSurplusQueuedTaskCount() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? 0 : worker.tasks.size() - worker.getPool().idle();
    }

    public abstract V getRawResult();

    protected abstract void setRawResult(V value);

    protected abstract boolean exec();

    protected static ForkJoinTask<?> peekNextLocalTask() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? null : worker.tasks.peek(worker.getPool().getAsyncMode());
    }

    protected static ForkJoinTask<?> pollNextLocalTask() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? null : worker.tasks.poll(worker.getPool().getAsyncMode());
    }

    protected static ForkJoinTask<?> pollTask() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? null : worker.getPool().next(worker);
    }

    protected static ForkJoinTask<?> pollSubmission() {
        ForkJoinWorkerThread worker = worker();
        return worker == null ? null : worker.getPool().pollSubmission();
    }

    public final short getForkJoinTaskTag() {
        return tag;
    }

    public final short setForkJoinTaskTag(short newValue) {
        short old = tag;
        tag = newValue;
        return old;
    }

    public final boolean compareAndSetForkJoinTaskTag(short expect, short update) {
        if (tag != expect) return false;
        tag = update;
        return true;
    }

    private static class AdaptedRunnable<T> extends ForkJoinTask<T> implements RunnableFuture<T> {
        private static final long serialVersionUID = 1;

        final Runnable runnable;
        private T result;

        AdaptedRunnable(Runnable runnable, T result) {
            if (runnable == null) throw new NullPointerException();
            this.runnable = runnable;
            this.result = result;
        }

        public final T getRawResult() {
            return result;
        }

        public final void setRawResult(T v) {
            result = v;
        }

        public final boolean exec() {
            runnable.run();
            return true;
        }

        public final void run() {
            invoke();
        }

        public String toString() {
            return super.toString() + "[Wrapped task = " + runnable + "]";
        }
    }

    private static final class AdaptedRunnableAction extends AdaptedRunnable<Void> {
        private static final long serialVersionUID = 1;

        AdaptedRunnableAction(Runnable runnable) {
            super(runnable, null);
        }
    }

    /** Nobody asks for its result, so it tells the handler of the thread about a failure. */
    static final class RunnableExecuteAction extends AdaptedRunnable<Void> {
        private static final long serialVersionUID = 1;

        RunnableExecuteAction(Runnable runnable) {
            super(runnable, null);
        }

        void failed(Throwable e) {
            Thread it = Thread.currentThread();
            try {
                it.getUncaughtExceptionHandler().uncaughtException(it, e);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final class AdaptedCallable<T> extends ForkJoinTask<T> implements RunnableFuture<T> {
        private static final long serialVersionUID = 1;

        private final Callable<? extends T> callable;
        private T result;

        AdaptedCallable(Callable<? extends T> callable) {
            if (callable == null) throw new NullPointerException();
            this.callable = callable;
        }

        public T getRawResult() {
            return result;
        }

        public void setRawResult(T v) {
            result = v;
        }

        public boolean exec() {
            try {
                result = callable.call();
                return true;
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }

        public void run() {
            invoke();
        }

        public String toString() {
            return super.toString() + "[Wrapped task = " + callable + "]";
        }
    }

    public static ForkJoinTask<?> adapt(Runnable runnable) {
        return new AdaptedRunnableAction(runnable);
    }

    public static <T> ForkJoinTask<T> adapt(Runnable runnable, T result) {
        return new AdaptedRunnable<>(runnable, result);
    }

    public static <T> ForkJoinTask<T> adapt(Callable<? extends T> callable) {
        return new AdaptedCallable<>(callable);
    }
}
