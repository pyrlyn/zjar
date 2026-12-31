package java.util.concurrent;

import java.io.Serializable;
import java.util.Collection;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;

public class Semaphore implements Serializable {
    private static final long serialVersionUID = -3222578661600680210L;

    private final Sync sync;

    private abstract static class Sync extends AbstractQueuedSynchronizer {
        private static final long serialVersionUID = 1192457210091910933L;

        Sync(int permits) {
            setState(permits);
        }

        final boolean isFair() {
            return this instanceof FairSync;
        }

        int take(int permits, boolean first) {
            if (first && hasQueuedPredecessors()) return -1;
            int left = getState() - permits;
            if (left >= 0) setState(left);
            return left;
        }

        protected int tryAcquireShared(int arg) {
            return take(arg, isFair());
        }

        protected boolean tryReleaseShared(int arg) {
            int now = getState();
            if (now + arg < now) throw new Error("Maximum permit count exceeded");
            setState(now + arg);
            return true;
        }

        int permits() {
            return getState();
        }

        void reduce(int reductions) {
            int now = getState();
            if (now - reductions > now) throw new Error("Permit count underflow");
            setState(now - reductions);
        }

        int drain() {
            int now = getState();
            setState(0);
            return now;
        }
    }

    private static final class NonfairSync extends Sync {
        private static final long serialVersionUID = 1;

        NonfairSync(int permits) {
            super(permits);
        }
    }

    private static final class FairSync extends Sync {
        private static final long serialVersionUID = 1;

        FairSync(int permits) {
            super(permits);
        }
    }

    public Semaphore(int permits) {
        this(permits, false);
    }

    public Semaphore(int permits, boolean fair) {
        sync = fair ? new FairSync(permits) : new NonfairSync(permits);
    }

    private static int checked(int permits) {
        if (permits < 0) throw new IllegalArgumentException();
        return permits;
    }

    public void acquire() throws InterruptedException {
        sync.acquireSharedInterruptibly(1);
    }

    public void acquireUninterruptibly() {
        sync.acquireShared(1);
    }

    public boolean tryAcquire() {
        return sync.take(1, false) >= 0;
    }

    public boolean tryAcquire(long timeout, TimeUnit unit) throws InterruptedException {
        return sync.tryAcquireSharedNanos(1, unit.toNanos(timeout));
    }

    public void release() {
        sync.releaseShared(1);
    }

    public void acquire(int permits) throws InterruptedException {
        sync.acquireSharedInterruptibly(checked(permits));
    }

    public void acquireUninterruptibly(int permits) {
        sync.acquireShared(checked(permits));
    }

    public boolean tryAcquire(int permits) {
        return sync.take(checked(permits), false) >= 0;
    }

    public boolean tryAcquire(int permits, long timeout, TimeUnit unit) throws InterruptedException {
        return sync.tryAcquireSharedNanos(checked(permits), unit.toNanos(timeout));
    }

    public void release(int permits) {
        sync.releaseShared(checked(permits));
    }

    public int availablePermits() {
        return sync.permits();
    }

    public int drainPermits() {
        return sync.drain();
    }

    protected void reducePermits(int reduction) {
        sync.reduce(checked(reduction));
    }

    public boolean isFair() {
        return sync.isFair();
    }

    public final boolean hasQueuedThreads() {
        return sync.hasQueuedThreads();
    }

    public final int getQueueLength() {
        return sync.getQueueLength();
    }

    protected Collection<Thread> getQueuedThreads() {
        return sync.getQueuedThreads();
    }

    public String toString() {
        return super.toString() + "[Permits = " + sync.permits() + "]";
    }
}
