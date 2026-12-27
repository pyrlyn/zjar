package java.util.concurrent;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/** Only what is called here, such as a queue of the program, can lose the turn (`isAtomic` in library.zig). */
public class ThreadPoolExecutor extends AbstractExecutorService {
    private static final int RUNNING = 0, SHUTDOWN = 1, STOP = 2, TIDYING = 3, TERMINATED = 4;
    private static final RejectedExecutionHandler defaultHandler = new AbortPolicy();

    private int state;
    /** Also those that are about to start. */
    private int workerCount;
    private final BlockingQueue<Runnable> workQueue;
    private final Line<Worker> workers = new Line<>();
    private final ReentrantLock mainLock = new ReentrantLock();
    private final Condition termination = mainLock.newCondition();
    private int largestPoolSize;
    private long completedTaskCount;
    private ThreadFactory threadFactory;
    private RejectedExecutionHandler handler;
    private long keepAliveTime;
    private boolean allowCoreThreadTimeOut;
    private int corePoolSize;
    private int maximumPoolSize;

    private static final class Worker implements Runnable {
        final ThreadPoolExecutor pool;
        final Thread thread;
        Runnable firstTask;
        long completedTasks;
        /** It has a task. Before it starts, nobody must interrupt it either. */
        boolean busy = true;
        boolean started;

        Worker(ThreadPoolExecutor pool, Runnable firstTask) {
            this.pool = pool;
            this.firstTask = firstTask;
            thread = pool.threadFactory.newThread(this);
        }

        public void run() {
            pool.runWorker(this);
        }
    }

    public ThreadPoolExecutor(int corePoolSize, int maximumPoolSize, long keepAliveTime, TimeUnit unit, BlockingQueue<Runnable> workQueue) {
        this(corePoolSize, maximumPoolSize, keepAliveTime, unit, workQueue, Executors.defaultThreadFactory(), defaultHandler);
    }

    public ThreadPoolExecutor(int corePoolSize, int maximumPoolSize, long keepAliveTime, TimeUnit unit, BlockingQueue<Runnable> workQueue, ThreadFactory threadFactory) {
        this(corePoolSize, maximumPoolSize, keepAliveTime, unit, workQueue, threadFactory, defaultHandler);
    }

    public ThreadPoolExecutor(int corePoolSize, int maximumPoolSize, long keepAliveTime, TimeUnit unit, BlockingQueue<Runnable> workQueue, RejectedExecutionHandler handler) {
        this(corePoolSize, maximumPoolSize, keepAliveTime, unit, workQueue, Executors.defaultThreadFactory(), handler);
    }

    public ThreadPoolExecutor(int corePoolSize, int maximumPoolSize, long keepAliveTime, TimeUnit unit, BlockingQueue<Runnable> workQueue, ThreadFactory threadFactory, RejectedExecutionHandler handler) {
        if (corePoolSize < 0 || maximumPoolSize <= 0 || maximumPoolSize < corePoolSize || keepAliveTime < 0) throw new IllegalArgumentException();
        if (workQueue == null || threadFactory == null || handler == null) throw new NullPointerException();
        this.corePoolSize = corePoolSize;
        this.maximumPoolSize = maximumPoolSize;
        this.workQueue = workQueue;
        this.keepAliveTime = unit.toNanos(keepAliveTime);
        this.threadFactory = threadFactory;
        this.handler = handler;
    }

    /** Ends the pool if nothing is left to do. */
    private void tryTerminate() {
        if (state == RUNNING || state >= TIDYING || state == SHUTDOWN && !workQueue.isEmpty()) return;
        if (workerCount != 0) {
            // That one goes on with the next one.
            interruptIdleWorkers(true);
            return;
        }
        state = TIDYING;
        try {
            terminated();
        } finally {
            mainLock.lock();
            state = TERMINATED;
            termination.signalAll();
            mainLock.unlock();
        }
    }

    private void interruptIdleWorkers(boolean onlyOne) {
        for (Iterator<Worker> all = workers.iterator(true); all.hasNext();) {
            Worker w = all.next();
            if (!w.busy) w.thread.interrupt();
            if (onlyOne) break;
        }
    }

    final void reject(Runnable command) {
        handler.rejectedExecution(command, this);
    }

    /** For {@code ScheduledThreadPoolExecutor}. */
    void onShutdown() {}

    final boolean isStopped() {
        return state >= STOP;
    }

    private boolean addWorker(Runnable firstTask, boolean core) {
        if (state >= STOP || state == SHUTDOWN && (firstTask != null || workQueue.isEmpty())) return false;
        if (workerCount >= (core ? corePoolSize : maximumPoolSize)) return false;
        workerCount++;
        Worker w = null;
        boolean started = false;
        try {
            w = new Worker(this, firstTask);
            if (w.thread == null) return false;
            if (state >= STOP || state == SHUTDOWN && firstTask != null) return false;
            if (w.thread.getState() != Thread.State.NEW) throw new IllegalThreadStateException();
            workers.addLast(w);
            largestPoolSize = Math.max(largestPoolSize, workers.size());
            w.thread.start();
            started = true;
            return true;
        } finally {
            if (!started) {
                if (w != null) workers.remove(w, true);
                workerCount--;
                tryTerminate();
            }
        }
    }

    final void ensurePrestart() {
        if (workerCount < corePoolSize) addWorker(null, true);
        else if (workerCount == 0) addWorker(null, false);
    }

    /** The next task, or null if the thread has to end. It does not count any more then. */
    private Runnable getTask() {
        boolean timedOut = false;
        for (;;) {
            boolean timed = allowCoreThreadTimeOut || workerCount > corePoolSize;
            if (state >= STOP || state == SHUTDOWN && workQueue.isEmpty()
                || (workerCount > maximumPoolSize || timed && timedOut) && (workerCount > 1 || workQueue.isEmpty())) {
                workerCount--;
                return null;
            }
            try {
                Runnable r = timed ? workQueue.poll(keepAliveTime, TimeUnit.NANOSECONDS) : workQueue.take();
                if (r != null) return r;
                timedOut = true;
            } catch (InterruptedException retry) {
                timedOut = false;
            }
        }
    }

    private void runWorker(Worker w) {
        w.started = true;
        Runnable task = w.firstTask;
        w.firstTask = null;
        w.busy = false;
        boolean abrupt = true;
        try {
            while (task != null || (task = getTask()) != null) {
                w.busy = true;
                // An interruption while it was idle is not for the task.
                Thread.interrupted();
                if (state >= STOP) w.thread.interrupt();
                try {
                    runTask(w.thread, task);
                } finally {
                    task = null;
                    w.completedTasks++;
                    w.busy = false;
                }
            }
            abrupt = false;
        } finally {
            exit(w, abrupt);
        }
    }

    private void runTask(Thread thread, Runnable task) {
        beforeExecute(thread, task);
        try {
            task.run();
        } catch (Throwable e) {
            afterExecute(task, e);
            throw e;
        }
        afterExecute(task, null);
    }

    private void exit(Worker w, boolean abrupt) {
        if (abrupt) workerCount--;
        completedTaskCount += w.completedTasks;
        workers.remove(w, true);
        tryTerminate();
        if (state >= STOP) return;
        if (!abrupt) {
            int min = allowCoreThreadTimeOut ? 0 : corePoolSize;
            if (min == 0 && !workQueue.isEmpty()) min = 1;
            if (workerCount >= min) return;
        }
        addWorker(null, false);
    }

    public void execute(Runnable command) {
        if (command == null) throw new NullPointerException();
        if (workerCount < corePoolSize && addWorker(command, true)) return;
        if (state == RUNNING && workQueue.offer(command)) {
            if (state != RUNNING && remove(command)) reject(command);
            else if (workerCount == 0) addWorker(null, false);
        } else if (!addWorker(command, false)) {
            reject(command);
        }
    }

    public void shutdown() {
        state = Math.max(state, SHUTDOWN);
        interruptIdleWorkers(false);
        onShutdown();
        tryTerminate();
    }

    public List<Runnable> shutdownNow() {
        state = Math.max(state, STOP);
        for (Iterator<Worker> all = workers.iterator(true); all.hasNext();) {
            Worker w = all.next();
            if (w.started) w.thread.interrupt();
        }
        ArrayList<Runnable> left = new ArrayList<>();
        workQueue.drainTo(left);
        // A queue can have some that it does not give yet.
        if (!workQueue.isEmpty()) for (Runnable r : workQueue.toArray(new Runnable[0])) if (workQueue.remove(r)) left.add(r);
        tryTerminate();
        return left;
    }

    public boolean isShutdown() {
        return state != RUNNING;
    }

    public boolean isTerminating() {
        return state != RUNNING && state != TERMINATED;
    }

    public boolean isTerminated() {
        return state == TERMINATED;
    }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        mainLock.lock();
        try {
            while (state != TERMINATED) {
                if (nanos <= 0) return false;
                nanos = termination.awaitNanos(nanos);
            }
            return true;
        } finally {
            mainLock.unlock();
        }
    }

    public void setThreadFactory(ThreadFactory threadFactory) {
        if (threadFactory == null) throw new NullPointerException();
        this.threadFactory = threadFactory;
    }

    public ThreadFactory getThreadFactory() {
        return threadFactory;
    }

    public void setRejectedExecutionHandler(RejectedExecutionHandler handler) {
        if (handler == null) throw new NullPointerException();
        this.handler = handler;
    }

    public RejectedExecutionHandler getRejectedExecutionHandler() {
        return handler;
    }

    public void setCorePoolSize(int corePoolSize) {
        if (corePoolSize < 0 || maximumPoolSize < corePoolSize) throw new IllegalArgumentException();
        int more = corePoolSize - this.corePoolSize;
        this.corePoolSize = corePoolSize;
        if (workerCount > corePoolSize) {
            interruptIdleWorkers(false);
        } else if (more > 0) {
            for (int k = Math.min(more, workQueue.size()); k > 0 && addWorker(null, true) && !workQueue.isEmpty(); k--) {}
        }
    }

    public int getCorePoolSize() {
        return corePoolSize;
    }

    public boolean prestartCoreThread() {
        return workerCount < corePoolSize && addWorker(null, true);
    }

    public int prestartAllCoreThreads() {
        int n = 0;
        while (addWorker(null, true)) n++;
        return n;
    }

    public boolean allowsCoreThreadTimeOut() {
        return allowCoreThreadTimeOut;
    }

    public void allowCoreThreadTimeOut(boolean value) {
        if (value && keepAliveTime <= 0) throw new IllegalArgumentException("Core threads must have nonzero keep alive times");
        if (value == allowCoreThreadTimeOut) return;
        allowCoreThreadTimeOut = value;
        if (value) interruptIdleWorkers(false);
    }

    public void setMaximumPoolSize(int maximumPoolSize) {
        if (maximumPoolSize <= 0 || maximumPoolSize < corePoolSize) throw new IllegalArgumentException();
        this.maximumPoolSize = maximumPoolSize;
        if (workerCount > maximumPoolSize) interruptIdleWorkers(false);
    }

    public int getMaximumPoolSize() {
        return maximumPoolSize;
    }

    public void setKeepAliveTime(long time, TimeUnit unit) {
        if (time < 0) throw new IllegalArgumentException();
        if (time == 0 && allowsCoreThreadTimeOut()) throw new IllegalArgumentException("Core threads must have nonzero keep alive times");
        long nanos = unit.toNanos(time);
        boolean less = nanos < keepAliveTime;
        keepAliveTime = nanos;
        if (less) interruptIdleWorkers(false);
    }

    public long getKeepAliveTime(TimeUnit unit) {
        return unit.convert(keepAliveTime, TimeUnit.NANOSECONDS);
    }

    public BlockingQueue<Runnable> getQueue() {
        return workQueue;
    }

    public boolean remove(Runnable task) {
        boolean removed = workQueue.remove(task);
        tryTerminate();
        return removed;
    }

    public void purge() {
        for (Object r : workQueue.toArray()) if (r instanceof Future<?> && ((Future<?>) r).isCancelled()) workQueue.remove(r);
        tryTerminate();
    }

    public int getPoolSize() {
        return state >= TIDYING ? 0 : workers.size();
    }

    public int getActiveCount() {
        int n = 0;
        for (Iterator<Worker> all = workers.iterator(true); all.hasNext();) {
            Worker w = all.next();
            if (w.busy && w.started) n++;
        }
        return n;
    }

    public int getLargestPoolSize() {
        return largestPoolSize;
    }

    public long getTaskCount() {
        return getCompletedTaskCount() + getActiveCount() + workQueue.size();
    }

    public long getCompletedTaskCount() {
        long n = completedTaskCount;
        for (Iterator<Worker> all = workers.iterator(true); all.hasNext();) {
            Worker w = all.next();
            n += w.completedTasks;
        }
        return n;
    }

    public String toString() {
        String now = state == RUNNING ? "Running" : state == TERMINATED ? "Terminated" : "Shutting down";
        return super.toString() + "[" + now + ", pool size = " + workers.size() + ", active threads = " + getActiveCount()
            + ", queued tasks = " + workQueue.size() + ", completed tasks = " + getCompletedTaskCount() + "]";
    }

    protected void beforeExecute(Thread t, Runnable r) {}

    protected void afterExecute(Runnable r, Throwable t) {}

    protected void terminated() {}

    public static class CallerRunsPolicy implements RejectedExecutionHandler {
        public CallerRunsPolicy() {}

        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) {
            if (!e.isShutdown()) r.run();
        }
    }

    public static class AbortPolicy implements RejectedExecutionHandler {
        public AbortPolicy() {}

        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) {
            throw new RejectedExecutionException("Task " + r.toString() + " rejected from " + e.toString());
        }
    }

    public static class DiscardPolicy implements RejectedExecutionHandler {
        public DiscardPolicy() {}

        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) {}
    }

    public static class DiscardOldestPolicy implements RejectedExecutionHandler {
        public DiscardOldestPolicy() {}

        public void rejectedExecution(Runnable r, ThreadPoolExecutor e) {
            if (e.isShutdown()) return;
            e.getQueue().poll();
            e.execute(r);
        }
    }
}
