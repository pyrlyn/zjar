package java.util.concurrent;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;

public abstract class AbstractExecutorService implements ExecutorService {
    public AbstractExecutorService() {}

    protected <T> RunnableFuture<T> newTaskFor(Runnable runnable, T value) {
        return new FutureTask<>(runnable, value);
    }

    protected <T> RunnableFuture<T> newTaskFor(Callable<T> callable) {
        return new FutureTask<>(callable);
    }

    private <T> Future<T> start(RunnableFuture<T> task) {
        execute(task);
        return task;
    }

    public Future<?> submit(Runnable task) {
        if (task == null) throw new NullPointerException();
        return start(this.<Void>newTaskFor(task, null));
    }

    public <T> Future<T> submit(Runnable task, T result) {
        if (task == null) throw new NullPointerException();
        return start(newTaskFor(task, result));
    }

    public <T> Future<T> submit(Callable<T> task) {
        if (task == null) throw new NullPointerException();
        return start(newTaskFor(task));
    }

    /** Starts one more only while none is done. */
    private <T> T invokeAny(Collection<? extends Callable<T>> tasks, boolean timed, long nanos) throws InterruptedException, ExecutionException, TimeoutException {
        if (tasks == null) throw new NullPointerException();
        int left = tasks.size();
        if (left == 0) throw new IllegalArgumentException();
        ArrayList<Future<T>> futures = new ArrayList<>(left);
        ExecutorCompletionService<T> ecs = new ExecutorCompletionService<>(this);
        try {
            ExecutionException failure = null;
            long end = timed ? System.nanoTime() + nanos : 0;
            Iterator<? extends Callable<T>> it = tasks.iterator();
            futures.add(ecs.submit(it.next()));
            left--;
            int active = 1;
            for (;;) {
                Future<T> f = ecs.poll();
                if (f == null) {
                    if (left > 0) {
                        left--;
                        futures.add(ecs.submit(it.next()));
                        active++;
                        continue;
                    }
                    if (active == 0) break;
                    if (timed) {
                        f = ecs.poll(end - System.nanoTime(), TimeUnit.NANOSECONDS);
                        if (f == null) throw new TimeoutException();
                    } else f = ecs.take();
                }
                active--;
                try {
                    return f.get();
                } catch (ExecutionException e) {
                    failure = e;
                } catch (RuntimeException e) {
                    failure = new ExecutionException(e);
                }
            }
            if (failure == null) failure = new ExecutionException((Throwable) null);
            throw failure;
        } finally {
            cancelAll(futures, 0);
        }
    }

    private static <T> void cancelAll(ArrayList<Future<T>> futures, int from) {
        for (int i = from; i < futures.size(); i++) futures.get(i).cancel(true);
    }

    public <T> T invokeAny(Collection<? extends Callable<T>> tasks) throws InterruptedException, ExecutionException {
        try {
            return invokeAny(tasks, false, 0);
        } catch (TimeoutException cannotHappen) {
            return null;
        }
    }

    public <T> T invokeAny(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) throws InterruptedException, ExecutionException, TimeoutException {
        return invokeAny(tasks, true, unit.toNanos(timeout));
    }

    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks) throws InterruptedException {
        if (tasks == null) throw new NullPointerException();
        return invokeAll(tasks, false, 0);
    }

    public <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks, long timeout, TimeUnit unit) throws InterruptedException {
        if (tasks == null) throw new NullPointerException();
        return invokeAll(tasks, true, unit.toNanos(timeout));
    }

    private <T> List<Future<T>> invokeAll(Collection<? extends Callable<T>> tasks, boolean timed, long nanos) throws InterruptedException {
        long end = timed ? System.nanoTime() + nanos : 0;
        ArrayList<Future<T>> futures = new ArrayList<>(tasks.size());
        int done = 0;
        try {
            if (timed) for (Callable<T> t : tasks) futures.add(newTaskFor(t));
            for (Callable<T> t : timed ? List.<Callable<T>>of() : tasks) {
                RunnableFuture<T> f = newTaskFor(t);
                futures.add(f);
                execute(f);
            }
            if (timed) for (int i = 0; i < futures.size(); i++) {
                if ((i == 0 ? nanos : end - System.nanoTime()) <= 0) return futures;
                execute((Runnable) futures.get(i));
            }
            for (; done < futures.size(); done++) {
                Future<T> f = futures.get(done);
                if (f.isDone()) continue;
                try {
                    if (timed) f.get(end - System.nanoTime(), TimeUnit.NANOSECONDS);
                    else f.get();
                } catch (CancellationException | ExecutionException ignore) {
                } catch (TimeoutException e) {
                    return futures;
                }
            }
            return futures;
        } finally {
            cancelAll(futures, done);
        }
    }
}
