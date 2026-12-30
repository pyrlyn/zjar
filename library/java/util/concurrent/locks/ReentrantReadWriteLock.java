package java.util.concurrent.locks;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.Arrays;
import java.util.Collection;
import java.util.concurrent.TimeUnit;

public class ReentrantReadWriteLock implements ReadWriteLock, Serializable {
    private static final long serialVersionUID = -6992448646407690164L;

    private final Sync sync;
    private final ReadLock readerLock;
    private final WriteLock writerLock;

    /** A thread that has the read lock, and how often it has. */
    private static final class Hold {
        final Thread thread = Thread.currentThread();
        int count;
    }

    /**
     * The low half of the state is how often the owner has the write lock, and the high half how often all threads
     * together have the read lock.
     */
    private abstract static class Sync extends AbstractQueuedSynchronizer {
        private static final long serialVersionUID = 1;
        private static final int MOST = 65535;
        private static final int READ = MOST + 1;

        private transient Hold[] holds = new Hold[2];
        private transient int threads;

        final boolean isFair() {
            return this instanceof FairSync;
        }

        /** Nobody has the lock that comes from a stream. */
        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            s.defaultReadObject();
            setState(0);
            holds = new Hold[2];
        }

        boolean takeWrite(int arg, boolean first) {
            int held = getState();
            if (held == 0) {
                if (first && hasQueuedPredecessors()) return false;
                setExclusiveOwnerThread(Thread.currentThread());
            } else if (writes() == 0 || !isHeldExclusively()) {
                return false;
            }
            if (writes() + (arg & MOST) > MOST) throw new Error("Maximum lock count exceeded");
            setState(held + arg);
            return true;
        }

        protected boolean tryAcquire(int arg) {
            return takeWrite(arg, isFair());
        }

        protected boolean tryRelease(int arg) {
            if (!isHeldExclusively()) throw new IllegalMonitorStateException();
            setState(getState() - arg);
            if (writes() != 0) return false;
            setExclusiveOwnerThread(null);
            return true;
        }

        /** Where the hold of the current thread is, or could be. */
        private int own() {
            int i = 0;
            while (i < threads && holds[i].thread != Thread.currentThread()) i++;
            return i;
        }

        boolean takeRead(boolean first) {
            if (writes() != 0 && !isHeldExclusively()) return false;
            int i = own();
            // One that has it already must not wait for those that wait for it.
            if (first && i == threads && writes() == 0 && (isFair() ? hasQueuedPredecessors() : isFirstExclusive())) return false;
            if (reads() == MOST) throw new Error("Maximum lock count exceeded");
            if (i == holds.length) holds = Arrays.copyOf(holds, i * 2);
            if (i == threads) holds[threads++] = new Hold();
            holds[i].count++;
            setState(getState() + READ);
            return true;
        }

        protected int tryAcquireShared(int arg) {
            return takeRead(true) ? 1 : -1;
        }

        protected boolean tryReleaseShared(int arg) {
            int i = own();
            if (i == threads) throw new IllegalMonitorStateException("attempt to unlock read lock, not locked by current thread");
            setState(getState() - READ);
            if (--holds[i].count == 0) {
                holds[i] = holds[--threads];
                holds[threads] = null;
            }
            return getState() == 0;
        }

        protected boolean isHeldExclusively() {
            return getExclusiveOwnerThread() == Thread.currentThread();
        }

        Thread owner() {
            return getExclusiveOwnerThread();
        }

        int writes() {
            return getState() & MOST;
        }

        int reads() {
            return getState() >>> 16;
        }

        int ownReads() {
            int i = own();
            return i == threads ? 0 : holds[i].count;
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

    public ReentrantReadWriteLock() {
        this(false);
    }

    public ReentrantReadWriteLock(boolean fair) {
        sync = fair ? new FairSync() : new NonfairSync();
        readerLock = new ReadLock(this);
        writerLock = new WriteLock(this);
    }

    public ReentrantReadWriteLock.WriteLock writeLock() {
        return writerLock;
    }

    public ReentrantReadWriteLock.ReadLock readLock() {
        return readerLock;
    }

    public static class ReadLock implements Lock, Serializable {
        private static final long serialVersionUID = -5992448646407690164L;

        private final Sync sync;

        protected ReadLock(ReentrantReadWriteLock lock) {
            sync = lock.sync;
        }

        public void lock() {
            sync.acquireShared(1);
        }

        public void lockInterruptibly() throws InterruptedException {
            sync.acquireSharedInterruptibly(1);
        }

        public boolean tryLock() {
            return sync.takeRead(false);
        }

        public boolean tryLock(long timeout, TimeUnit unit) throws InterruptedException {
            return sync.tryAcquireSharedNanos(1, unit.toNanos(timeout));
        }

        public void unlock() {
            sync.releaseShared(1);
        }

        public Condition newCondition() {
            throw new UnsupportedOperationException();
        }

        public String toString() {
            return super.toString() + "[Read locks = " + sync.reads() + "]";
        }
    }

    public static class WriteLock implements Lock, Serializable {
        private static final long serialVersionUID = -4992448646407690164L;

        private final Sync sync;

        protected WriteLock(ReentrantReadWriteLock lock) {
            sync = lock.sync;
        }

        public void lock() {
            sync.acquire(1);
        }

        public void lockInterruptibly() throws InterruptedException {
            sync.acquireInterruptibly(1);
        }

        public boolean tryLock() {
            return sync.takeWrite(1, false);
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

        public String toString() {
            return super.toString() + ReentrantLock.lockedBy(sync.owner());
        }

        public boolean isHeldByCurrentThread() {
            return sync.isHeldExclusively();
        }

        public int getHoldCount() {
            return isHeldByCurrentThread() ? sync.writes() : 0;
        }
    }

    public final boolean isFair() {
        return sync.isFair();
    }

    protected Thread getOwner() {
        return sync.owner();
    }

    public int getReadLockCount() {
        return sync.reads();
    }

    public boolean isWriteLocked() {
        return sync.writes() != 0;
    }

    public boolean isWriteLockedByCurrentThread() {
        return sync.isHeldExclusively();
    }

    public int getWriteHoldCount() {
        return writerLock.getHoldCount();
    }

    public int getReadHoldCount() {
        return sync.ownReads();
    }

    protected Collection<Thread> getQueuedWriterThreads() {
        return sync.getExclusiveQueuedThreads();
    }

    protected Collection<Thread> getQueuedReaderThreads() {
        return sync.getSharedQueuedThreads();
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

    public boolean hasWaiters(Condition condition) {
        return sync.hasWaiters(ReentrantLock.checked(condition));
    }

    public int getWaitQueueLength(Condition condition) {
        return sync.getWaitQueueLength(ReentrantLock.checked(condition));
    }

    protected Collection<Thread> getWaitingThreads(Condition condition) {
        return sync.getWaitingThreads(ReentrantLock.checked(condition));
    }

    public String toString() {
        return super.toString() + "[Write locks = " + sync.writes() + ", Read locks = " + sync.reads() + "]";
    }
}
