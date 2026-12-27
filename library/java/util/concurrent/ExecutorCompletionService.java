package java.util.concurrent;

public class ExecutorCompletionService<V> implements CompletionService<V> {
    private final Executor executor;
    private final AbstractExecutorService aes;
    private final BlockingQueue<Future<V>> completionQueue;

    /** Puts the future into the queue when that is done. */
    private static final class QueueingFuture<V> extends FutureTask<Void> {
        private final Future<V> task;
        /** Null when it is done. */
        private BlockingQueue<Future<V>> completionQueue;

        QueueingFuture(RunnableFuture<V> task, BlockingQueue<Future<V>> completionQueue) {
            super(task, null);
            this.task = task;
            this.completionQueue = completionQueue;
        }

        protected void done() {
            BlockingQueue<Future<V>> queue = completionQueue;
            completionQueue = null;
            queue.add(task);
        }
    }

    public ExecutorCompletionService(Executor executor) {
        this(executor, new LinkedBlockingQueue<>());
    }

    public ExecutorCompletionService(Executor executor, BlockingQueue<Future<V>> completionQueue) {
        if (executor == null || completionQueue == null) throw new NullPointerException();
        this.executor = executor;
        this.aes = executor instanceof AbstractExecutorService ? (AbstractExecutorService) executor : null;
        this.completionQueue = completionQueue;
    }

    private Future<V> start(RunnableFuture<V> f) {
        executor.execute(new QueueingFuture<>(f, completionQueue));
        return f;
    }

    public Future<V> submit(Callable<V> task) {
        if (task == null) throw new NullPointerException();
        return start(aes == null ? new FutureTask<>(task) : aes.newTaskFor(task));
    }

    public Future<V> submit(Runnable task, V result) {
        if (task == null) throw new NullPointerException();
        return start(aes == null ? new FutureTask<>(task, result) : aes.newTaskFor(task, result));
    }

    public Future<V> take() throws InterruptedException {
        return completionQueue.take();
    }

    public Future<V> poll() {
        return completionQueue.poll();
    }

    public Future<V> poll(long timeout, TimeUnit unit) throws InterruptedException {
        return completionQueue.poll(timeout, unit);
    }
}
