package java.util.concurrent.locks;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.Collection;
import java.util.concurrent.TimeUnit;

public class ReentrantLock implements Lock, Serializable {
    private static final long serialVersionUID = 7373984872572414699L;

    private final Sync sync;

    /** The state is how often the owner has locked it. */
    private abstract static class Sync extends AbstractQueuedSynchronizer {
        private static final long serialVersionUID = 1;

        final boolean isFair() {
            return this instanceof FairSync;
        }

        /** Nobody has the lock that comes from a stream. */
        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            s.defaultReadObject();
            setState(0);
        }

        /** With {@code first}, others can have to go before. */
        boolean take(boolean first) {
            int held = getState();
            if (held == 0) {
                if (first && hasQueuedPredecessors()) return false;
                setExclusiveOwnerThread(Thread.currentThread());
            } else if (!isHeldExclusively()) {
                return false;
            }
            if (held + 1 < 0) throw new Error("Maximum lock count exceeded");
            setState(held + 1);
            return true;
        }

        /** After a wait for a condition it gets back all that it had. */
        protected boolean tryAcquire(int arg) {
            if (arg == 1) return take(isFair());
            if (getState() != 0 || isFair() && hasQueuedPredecessors()) return false;
            setExclusiveOwnerThread(Thread.currentThread());
            setState(arg);
            return true;
        }

        protected boolean tryRelease(int arg) {
            if (getExclusiveOwnerThread() != Thread.currentThread()) throw new IllegalMonitorStateException();
            int held = getState() - arg;
            if (held == 0) setExclusiveOwnerThread(null);
            setState(held);
            return held == 0;
        }

        protected boolean isHeldExclusively() {
            return getExclusiveOwnerThread() == Thread.currentThread();
        }

        Thread owner() {
            return getExclusiveOwnerThread();
        }

        int count() {
            return getState();
        }

        ConditionObject newCondition() {
            return new ConditionObject();
        }
    }

    private static final class NonfairSync extends Sync {
        private static final long serialVersionUID = 1;
    }

    private static final class FairSync extends Sync {
        private static final long serialVersionUID = 1;
    }

    public ReentrantLock() {
        this(false);
    }

    public ReentrantLock(boolean fair) {
        sync = fair ? new FairSync() : new NonfairSync();
    }

    public void lock() {
        sync.acquire(1);
    }

    public void lockInterruptibly() throws InterruptedException {
        sync.acquireInterruptibly(1);
    }

    public boolean tryLock() {
        return sync.take(false);
    }

    public boolean tryLock(long timeout, TimeUnit unit) throws InterruptedException {
        return sync.tryAcquireNanos(1, unit.toNanos(timeout));
    }

    public void unlock() {
        sync.release(1);
    }

    public Condition newCondition() {
        return sync.newCondition();
    }

    public int getHoldCount() {
        return isHeldByCurrentThread() ? sync.count() : 0;
    }

    public boolean isHeldByCurrentThread() {
        return sync.isHeldExclusively();
    }

    public boolean isLocked() {
        return sync.count() != 0;
    }

    public final boolean isFair() {
        return sync.isFair();
    }

    protected Thread getOwner() {
        return sync.owner();
    }

    public final boolean hasQueuedThreads() {
        return sync.hasQueuedThreads();
    }

    public final boolean hasQueuedThread(Thread thread) {
        return sync.isQueued(thread);
    }

    public final int getQueueLength() {
        return sync.getQueueLength();
    }

    protected Collection<Thread> getQueuedThreads() {
        return sync.getQueuedThreads();
    }

    /** What the program gives must be one of an {@code AbstractQueuedSynchronizer}. */
    static AbstractQueuedSynchronizer.ConditionObject checked(Condition condition) {
        if (condition == null) throw new NullPointerException();
        if (!(condition instanceof AbstractQueuedSynchronizer.ConditionObject)) throw new IllegalArgumentException("not owner");
        return (AbstractQueuedSynchronizer.ConditionObject) condition;
    }

    public boolean hasWaiters(Condition condition) {
        return sync.hasWaiters(checked(condition));
    }

    public int getWaitQueueLength(Condition condition) {
        return sync.getWaitQueueLength(checked(condition));
    }

    protected Collection<Thread> getWaitingThreads(Condition condition) {
        return sync.getWaitingThreads(checked(condition));
    }

    static String lockedBy(Thread owner) {
        return owner == null ? "[Unlocked]" : "[Locked by thread " + owner.getName() + "]";
    }

    public String toString() {
        return super.toString() + lockedBy(sync.owner());
    }
}
