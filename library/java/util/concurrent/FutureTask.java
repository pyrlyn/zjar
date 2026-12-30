package java.util.concurrent;

public class FutureTask<V> implements RunnableFuture<V> {
    private static final int NEW = 0, NORMAL = 1, EXCEPTIONAL = 2, CANCELLED = 3, INTERRUPTED = 4;

    private int state;
    /** Null when it is done. */
    private Callable<V> callable;
    private V result;
    private Throwable exception;
    /** While it runs. */
    private Thread runner;
    private Line<Want<V>> waiters;

    public FutureTask(Callable<V> callable) {
        if (callable == null) throw new NullPointerException();
        this.callable = callable;
    }

    public FutureTask(Runnable runnable, V result) {
        callable = Executors.callable(runnable, result);
    }

    public boolean isCancelled() {
        return state >= CANCELLED;
    }

    public boolean isDone() {
        return state != NEW;
    }

    public boolean cancel(boolean mayInterruptIfRunning) {
        if (state != NEW) return false;
        if (mayInterruptIfRunning && runner != null) runner.interrupt();
        finish(mayInterruptIfRunning ? INTERRUPTED : CANCELLED);
        return true;
    }

    private V report() throws ExecutionException {
        if (state == NORMAL) return result;
        if (state >= CANCELLED) throw new CancellationException();
        throw new ExecutionException(exception);
    }

    private boolean await(long nanos) throws InterruptedException {
        if (state != NEW) return true;
        if (Thread.interrupted()) throw new InterruptedException();
        if (waiters == null) waiters = new Line<>();
        Want<V> it = new Want<>(null, true);
        return it.await(waiters, waiters.addLast(it), this, nanos);
    }

    public V get() throws InterruptedException, ExecutionException {
        await(-1);
        return report();
    }

    public V get(long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        if (unit == null) throw new NullPointerException();
        if (!await(Blocking.nanos(timeout, unit))) throw new TimeoutException();
        return report();
    }

    protected void done() {}

    protected void set(V v) {
        if (state != NEW) return;
        result = v;
        finish(NORMAL);
    }

    protected void setException(Throwable t) {
        if (state != NEW) return;
        exception = t;
        finish(EXCEPTIONAL);
    }

    private void finish(int how) {
        state = how;
        while (waiters != null && waiters.size() != 0) waiters.poll(true).finish();
        waiters = null;
        done();
        callable = null;
    }

    public void run() {
        if (state != NEW || runner != null) return;
        runner = Thread.currentThread();
        try {
            V v;
            try {
                v = callable.call();
            } catch (Throwable e) {
                setException(e);
                return;
            }
            set(v);
        } finally {
            runner = null;
        }
    }

    protected boolean runAndReset() {
        if (state != NEW || runner != null) return false;
        runner = Thread.currentThread();
        try {
            callable.call();
            return state == NEW;
        } catch (Throwable e) {
            setException(e);
            return false;
        } finally {
            runner = null;
        }
    }

    public String toString() {
        String now;
        if (state == NORMAL) now = "[Completed normally]";
        else if (state == EXCEPTIONAL) now = "[Completed exceptionally: " + exception + "]";
        else if (state >= CANCELLED) now = "[Cancelled]";
        else now = callable == null ? "[Not completed]" : "[Not completed, task = " + callable + "]";
        return super.toString() + now;
    }
}
