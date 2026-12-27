package java.util.concurrent;

public class ForkJoinWorkerThread extends Thread {
    private final ForkJoinPool pool;
    final int index;
    final Line<ForkJoinTask<?>> tasks = new Line<>();

    protected ForkJoinWorkerThread(ForkJoinPool pool) {
        super(null, null, pool.nextName(), 0);
        this.pool = pool;
        index = pool.add(this);
        setDaemon(true);
        if (pool.getUncaughtExceptionHandler() != null) setUncaughtExceptionHandler(pool.getUncaughtExceptionHandler());
    }

    public ForkJoinPool getPool() {
        return pool;
    }

    public int getPoolIndex() {
        return index;
    }

    protected void onStart() {}

    protected void onTermination(Throwable exception) {}

    public void run() {
        Throwable failure = null;
        try {
            onStart();
            pool.work(this);
        } catch (Throwable e) {
            failure = e;
        } finally {
            try {
                onTermination(failure);
            } catch (Throwable e) {
                if (failure == null) failure = e;
            } finally {
                pool.leave(this, failure);
            }
        }
    }
}
