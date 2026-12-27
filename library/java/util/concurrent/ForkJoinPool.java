package java.util.concurrent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * A thread that waits for a task runs it if that has not begun. If it has, another thread takes the place of the one that
 * waits, so there are always enough that work. The constructor with limits for that is missing.
 */
public class ForkJoinPool extends AbstractExecutorService {
    public interface ForkJoinWorkerThreadFactory {
        ForkJoinWorkerThread newThread(ForkJoinPool pool);
    }

    public interface ManagedBlocker {
        boolean block() throws InterruptedException;

        boolean isReleasable();
    }

    private static final class DefaultForkJoinWorkerThreadFactory implements ForkJoinWorkerThreadFactory {
        public ForkJoinWorkerThread newThread(ForkJoinPool pool) {
            return new ForkJoinWorkerThread(pool);
        }
    }

    private static final int RUNNING = 0, SHUTDOWN = 1, STOP = 2, TERMINATED = 3;
    private static final long KEEP_ALIVE = 60_000_000_000L;

    public static final ForkJoinWorkerThreadFactory defaultForkJoinWorkerThreadFactory = new DefaultForkJoinWorkerThreadFactory();
    private static int count;
    private static final ForkJoinPool common = new ForkJoinPool(System.getProperty("java.util.concurrent.ForkJoinPool.common.parallelism"));

    private int state;
    private final int parallelism;
    private final ForkJoinWorkerThreadFactory factory;
    private final Thread.UncaughtExceptionHandler handler;
    private final boolean asyncMode;
    private final String prefix;
    private int names;
    private int indices;
    // Empty when the pool has ended (`endsWithThread` in library.zig).
    private final Line<ForkJoinWorkerThread> workers = new Line<>();
    final Line<ForkJoinTask<?>> submissions = new Line<>();
    private final Line<Want<Void>> idle = new Line<>();
    /** Those that a task has wait. */
    private int blocked;
    private long steals;
    /** They wait until no task is left, or until the pool has ended. */
    private final Line<Want<Void>> quiet = new Line<>();
    private final Line<Want<Void>> terminations = new Line<>();

    /** The common one, with the number of threads that the system property asks for. */
    private ForkJoinPool(String asked) {
        int wanted = -1;
        try {
            if (asked != null) wanted = Integer.parseInt(asked);
        } catch (NumberFormatException ignored) {
        }
        if (wanted < 0) wanted = Math.max(Runtime.getRuntime().availableProcessors() - 1, 1);
        parallelism = Math.min(wanted, 0x7fff);
        factory = defaultForkJoinWorkerThreadFactory;
        handler = null;
        asyncMode = false;
        prefix = "ForkJoinPool.commonPool-worker-";
    }

    public ForkJoinPool() {
        this(Math.min(Runtime.getRuntime().availableProcessors(), 0x7fff));
    }

    public ForkJoinPool(int parallelism) {
        this(parallelism, defaultForkJoinWorkerThreadFactory, null, false);
    }

    public ForkJoinPool(int parallelism, ForkJoinWorkerThreadFactory factory, Thread.UncaughtExceptionHandler handler, boolean asyncMode) {
        if (factory == null) throw new NullPointerException();
        if (parallelism <= 0 || parallelism > 0x7fff) throw new IllegalArgumentException();
        this.parallelism = parallelism;
        this.factory = factory;
        this.handler = handler;
        this.asyncMode = asyncMode;
        prefix = "ForkJoinPool-" + ++count + "-worker-";
    }

    public static ForkJoinPool commonPool() {
        return common;
    }

    final String nextName() {
        return prefix + ++names;
    }

    final int add(ForkJoinWorkerThread worker) {
        workers.addLast(worker);
        return indices++;
    }

    /** There is a new task. */
    private void signal() {
        Want<Void> one = idle.poll(false);
        if (one != null) one.finish();
        else if (workers.size() - blocked < Math.max(parallelism, 1) && state < STOP) start();
    }

    private void start() {
        ForkJoinWorkerThread it = factory.newThread(this);
        if (it != null) it.start();
    }

    /** The thread of a task is going to wait. */
    final void block() {
        blocked++;
        if (hasQueuedTasks()) signal();
    }

    final void unblock() {
        blocked--;
    }

    private boolean hasQueuedTasks() {
        if (submissions.size() != 0) return true;
        for (Iterator<ForkJoinWorkerThread> all = workers.iterator(true); all.hasNext();) if (all.next().tasks.size() != 0) return true;
        return false;
    }

    final void push(ForkJoinWorkerThread worker, ForkJoinTask<?> task) {
        task.number = worker.tasks.addLast(task);
        signal();
    }

    final <T> ForkJoinTask<T> submitted(ForkJoinTask<T> task) {
        if (task == null) throw new NullPointerException();
        Thread it = Thread.currentThread();
        if (it instanceof ForkJoinWorkerThread && ((ForkJoinWorkerThread) it).getPool() == this) {
            push((ForkJoinWorkerThread) it, task);
            return task;
        }
        if (state != RUNNING) throw new RejectedExecutionException();
        task.number = submissions.addLast(task);
        signal();
        return task;
    }

    /** Takes a task that has not begun out of its queue. */
    final boolean claim(ForkJoinWorkerThread worker, ForkJoinTask<?> task) {
        if (worker.tasks.remove(task.number, task) || submissions.remove(task.number, task)) return true;
        for (Iterator<ForkJoinWorkerThread> all = workers.iterator(true); all.hasNext();) if (all.next().tasks.remove(task.number, task)) return true;
        return false;
    }

    /** Its own tasks come first, then those of others. */
    final ForkJoinTask<?> next(ForkJoinWorkerThread worker) {
        ForkJoinTask<?> task = worker.tasks.poll(asyncMode);
        if (task != null) return task;
        steals++;
        for (Iterator<ForkJoinWorkerThread> all = workers.iterator(true); all.hasNext();) {
            task = all.next().tasks.poll(true);
            if (task != null) return task;
        }
        task = submissions.poll(true);
        if (task == null) steals--;
        return task;
    }

    final void work(ForkJoinWorkerThread worker) {
        while (state < STOP) {
            ForkJoinTask<?> task = next(worker);
            if (task != null) {
                Thread.interrupted();
                task.execute();
                continue;
            }
            Want<Void> it = new Want<>(null, true);
            long number = idle.addLast(it);
            settle();
            try {
                if (!it.await(idle, number, this, KEEP_ALIVE)) return;
            } catch (InterruptedException e) {
            }
        }
    }

    final int idle() {
        return idle.size();
    }

    /** When nothing is left to do. */
    private void settle() {
        if (!isQuiescent()) return;
        wake(quiet);
        if (state == RUNNING || state == TERMINATED) return;
        state = STOP;
        wake(idle);
        if (workers.size() != 0) return;
        state = TERMINATED;
        wake(terminations);
    }

    private static void wake(Line<Want<Void>> all) {
        while (all.size() != 0) all.poll(true).finish();
    }

    final void leave(ForkJoinWorkerThread worker, Throwable failure) {
        workers.remove(worker, true);
        for (ForkJoinTask<?> left; (left = worker.tasks.poll(true)) != null;) left.number = submissions.addLast(left);
        if (submissions.size() != 0 && state < STOP) signal();
        settle();
        if (failure != null) ForkJoinPool.<RuntimeException>rethrow(failure);
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void rethrow(Throwable e) throws T {
        throw (T) e;
    }

    /** Runs tasks until none is left, for so long or without an end if that is below 0. */
    final boolean help(ForkJoinWorkerThread worker, long nanos) {
        long end = System.nanoTime() + nanos;
        for (;;) {
            ForkJoinTask<?> task = next(worker);
            if (task != null) task.execute();
            else if (workers.size() - idle.size() <= blocked + 1) return true;
            else if (nanos >= 0 && end - System.nanoTime() <= 0) return false;
            else Thread.yield();
        }
    }

    public <T> T invoke(ForkJoinTask<T> task) {
        return submitted(task).join();
    }

    public void execute(ForkJoinTask<?> task) {
        submitted(task);
    }

    public void execute(Runnable task) {
        ForkJoinTask<?> it = task instanceof ForkJoinTask<?> ? (ForkJoinTask<?>) task : new ForkJoinTask.RunnableExecuteAction(task);
        submitted(it);
    }

    public <T> ForkJoinTask<T> submit(ForkJoinTask<T> task) {
        return submitted(task);
    }

    public <T> ForkJoinTask<T> submit(Callable<T> task) {
        return submitted(ForkJoinTask.adapt(task));
    }

    public <T> ForkJoinTask<T> submit(Runnable task, T result) {
        return submitted(ForkJoinTask.adapt(task, result));
    }

    public ForkJoinTask<?> submit(Runnable task) {
        ForkJoinTask<?> it = task instanceof ForkJoinTask<?> ? (ForkJoinTask<?>) task : ForkJoinTask.adapt(task);
        return submitted(it);
    }

    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) {
        ArrayList<Future<T>> futures = new ArrayList<>(tasks.size());
        try {
            for (Callable<T> t : tasks) futures.add(submit(t));
            for (int i = futures.size() - 1; i >= 0; i--) ((ForkJoinTask<?>) futures.get(i)).quietlyJoin();
            return futures;
        } catch (Throwable e) {
            for (Future<T> f : futures) f.cancel(true);
            throw e;
        }
    }

    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) throws InterruptedException {
        return super.invokeAll(tasks, timeout, unit);
    }

    public <T> T invokeAny(Collection<? extends Callable<T>> tasks) throws InterruptedException, ExecutionException {
        return super.invokeAny(tasks);
    }

    public <T> T invokeAny(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        return super.invokeAny(tasks, timeout, unit);
    }

    public ForkJoinWorkerThreadFactory getFactory() {
        return factory;
    }

    public Thread.UncaughtExceptionHandler getUncaughtExceptionHandler() {
        return handler;
    }

    public int getParallelism() {
        return Math.max(parallelism, 1);
    }

    public static int getCommonPoolParallelism() {
        return common.parallelism;
    }

    public int getPoolSize() {
        return workers.size();
    }

    public boolean getAsyncMode() {
        return asyncMode;
    }

    public int getRunningThreadCount() {
        return workers.size() - idle.size() - blocked;
    }

    public int getActiveThreadCount() {
        return workers.size() - idle.size();
    }

    public boolean isQuiescent() {
        return workers.size() == idle.size() && !hasQueuedTasks();
    }

    public long getStealCount() {
        return steals;
    }

    public long getQueuedTaskCount() {
        long n = 0;
        for (Iterator<ForkJoinWorkerThread> all = workers.iterator(true); all.hasNext();) n += all.next().tasks.size();
        return n;
    }

    public int getQueuedSubmissionCount() {
        return submissions.size();
    }

    public boolean hasQueuedSubmissions() {
        return submissions.size() != 0;
    }

    protected ForkJoinTask<?> pollSubmission() {
        return submissions.poll(true);
    }

    protected int drainTasksTo(Collection<? super ForkJoinTask<?>> c) {
        int n = 0;
        for (ForkJoinTask<?> t; (t = submissions.poll(true)) != null; n++) c.add(t);
        for (Iterator<ForkJoinWorkerThread> all = workers.iterator(true); all.hasNext();) {
            ForkJoinWorkerThread worker = all.next();
            for (ForkJoinTask<?> t; (t = worker.tasks.poll(true)) != null; n++) c.add(t);
        }
        return n;
    }

    public String toString() {
        String now = state == TERMINATED ? "Terminated" : state == STOP ? "Terminating" : state == SHUTDOWN ? "Shutting down" : "Running";
        return super.toString() + "[" + now + ", parallelism = " + parallelism + ", size = " + getPoolSize() + ", active = " + getActiveThreadCount()
            + ", running = " + getRunningThreadCount() + ", steals = " + steals + ", tasks = " + getQueuedTaskCount() + ", submissions = " + submissions.size() + "]";
    }

    public void shutdown() {
        if (this == common) return;
        state = Math.max(state, SHUTDOWN);
        settle();
    }

    public List<Runnable> shutdownNow() {
        if (this == common) return Collections.emptyList();
        state = Math.max(state, STOP);
        for (ForkJoinTask<?> t; (t = submissions.poll(true)) != null;) t.cancel(false);
        for (Iterator<ForkJoinWorkerThread> all = workers.iterator(true); all.hasNext();) {
            ForkJoinWorkerThread worker = all.next();
            for (ForkJoinTask<?> t; (t = worker.tasks.poll(true)) != null;) t.cancel(false);
            worker.interrupt();
        }
        wake(idle);
        settle();
        return Collections.emptyList();
    }

    public boolean isTerminated() {
        return state == TERMINATED;
    }

    public boolean isTerminating() {
        return state == STOP;
    }

    public boolean isShutdown() {
        return state != RUNNING;
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = Blocking.nanos(timeout, unit);
        if (this == common) {
            awaitQuiescence(timeout, unit);
            return false;
        }
        if (state == TERMINATED) return true;
        if (Thread.interrupted()) throw new InterruptedException();
        Want<Void> it = new Want<>(null, true);
        return it.await(terminations, terminations.addLast(it), this, nanos);
    }

    public boolean awaitQuiescence(long timeout, TimeUnit unit) {
        long nanos = Blocking.nanos(timeout, unit);
        Thread thread = Thread.currentThread();
        if (thread instanceof ForkJoinWorkerThread && ((ForkJoinWorkerThread) thread).getPool() == this) return help((ForkJoinWorkerThread) thread, nanos);
        boolean interrupted = false;
        try {
            while (!isQuiescent()) {
                Want<Void> it = new Want<>(null, true);
                try {
                    if (!it.await(quiet, quiet.addLast(it), this, nanos)) return false;
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            return true;
        } finally {
            if (interrupted) thread.interrupt();
        }
    }

    public static void managedBlock(ManagedBlocker blocker) throws InterruptedException {
        if (blocker == null) throw new NullPointerException();
        Thread it = Thread.currentThread();
        ForkJoinPool pool = it instanceof ForkJoinWorkerThread ? ((ForkJoinWorkerThread) it).getPool() : null;
        while (!blocker.isReleasable()) {
            if (pool != null) pool.block();
            try {
                if (blocker.block()) return;
            } finally {
                if (pool != null) pool.unblock();
            }
        }
    }

    protected <T> RunnableFuture<T> newTaskFor(Runnable runnable, T value) {
        return (RunnableFuture<T>) ForkJoinTask.adapt(runnable, value);
    }

    protected <T> RunnableFuture<T> newTaskFor(Callable<T> callable) {
        return (RunnableFuture<T>) ForkJoinTask.<T>adapt(callable);
    }
}
