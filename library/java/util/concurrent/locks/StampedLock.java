package java.util.concurrent.locks;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.concurrent.TimeUnit;

/**
 * A stamp has the version in its high bits, then a bit for the write lock and then the number of readers, up to
 * {@code MOST}. A write lock begins and ends with a new version.
 */
public class StampedLock implements Serializable {
    private static final long serialVersionUID = -6001602636862214147L;
    private static final long WRITE = 128, READERS = WRITE - 1, FIRST = 2 * WRITE;
    private static final int MOST = 126;

    private transient Sync sync = new Sync();

    private static final class Sync extends AbstractQueuedSynchronizer {
        private static final long serialVersionUID = 1;

        /** With the bit for the write lock. */
        long version = FIRST;
        int readers;

        protected boolean tryAcquire(int arg) {
            if (isWritten() || readers != 0) return false;
            version += WRITE;
            return true;
        }

        protected boolean tryRelease(int arg) {
            version += WRITE;
            // No stamp is 0.
            if (version == 0) version = FIRST;
            return true;
        }

        protected int tryAcquireShared(int arg) {
            if (isWritten()) return -1;
            readers++;
            return 1;
        }

        protected boolean tryReleaseShared(int arg) {
            return --readers == 0;
        }

        boolean isWritten() {
            return (version & WRITE) != 0;
        }

        long stamp() {
            return version + Math.min(readers, MOST);
        }

        /** The version of the stamp is still the one of the lock. */
        boolean isNow(long stamp) {
            return (stamp & ~READERS) == version;
        }

        boolean isWriter(long stamp) {
            return isWritten() && stamp == version;
        }

        boolean isReader(long stamp) {
            return (stamp & READERS) != 0 && isNow(stamp) && readers != 0;
        }
    }

    public StampedLock() {}

    public long writeLock() {
        sync.acquire(1);
        return sync.stamp();
    }

    public long tryWriteLock() {
        return sync.tryAcquire(1) ? sync.stamp() : 0;
    }

    public long tryWriteLock(long time, TimeUnit unit) throws InterruptedException {
        return sync.tryAcquireNanos(1, unit.toNanos(time)) ? sync.stamp() : 0;
    }

    public long writeLockInterruptibly() throws InterruptedException {
        sync.acquireInterruptibly(1);
        return sync.stamp();
    }

    public long readLock() {
        sync.acquireShared(1);
        return sync.stamp();
    }

    public long tryReadLock() {
        return sync.tryAcquireShared(1) < 0 ? 0 : sync.stamp();
    }

    public long tryReadLock(long time, TimeUnit unit) throws InterruptedException {
        return sync.tryAcquireSharedNanos(1, unit.toNanos(time)) ? sync.stamp() : 0;
    }

    public long readLockInterruptibly() throws InterruptedException {
        sync.acquireSharedInterruptibly(1);
        return sync.stamp();
    }

    public long tryOptimisticRead() {
        return sync.isWritten() ? 0 : sync.version;
    }

    public boolean validate(long stamp) {
        return sync.isNow(stamp);
    }

    private static void check(boolean held) {
        if (!held) throw new IllegalMonitorStateException();
    }

    public void unlockWrite(long stamp) {
        check(sync.isWriter(stamp));
        sync.release(1);
    }

    public void unlockRead(long stamp) {
        check(sync.isReader(stamp));
        sync.releaseShared(1);
    }

    public void unlock(long stamp) {
        if (isWriteLockStamp(stamp)) unlockWrite(stamp);
        else unlockRead(stamp);
    }

    public long tryConvertToWriteLock(long stamp) {
        if (sync.isWriter(stamp)) return stamp;
        if (sync.isWritten()) return 0;
        if (sync.isReader(stamp) && sync.readers == 1) sync.readers = 0;
        else if (sync.version != stamp || sync.readers != 0) return 0;
        return tryWriteLock();
    }

    public long tryConvertToReadLock(long stamp) {
        if (sync.isReader(stamp)) return stamp;
        if (sync.isWriter(stamp)) {
            // The readers that wait can go on too, but no writer comes first.
            sync.tryRelease(1);
            long read = tryReadLock();
            sync.wake();
            return read;
        }
        return sync.version == stamp ? tryReadLock() : 0;
    }

    public long tryConvertToOptimisticRead(long stamp) {
        if (sync.isWriter(stamp)) sync.release(1);
        else if (sync.isReader(stamp)) sync.releaseShared(1);
        else return sync.version == stamp ? stamp : 0;
        return sync.version;
    }

    public boolean tryUnlockWrite() {
        if (!sync.isWritten()) return false;
        sync.release(1);
        return true;
    }

    public boolean tryUnlockRead() {
        if (sync.readers == 0) return false;
        sync.releaseShared(1);
        return true;
    }

    public boolean isWriteLocked() {
        return sync.isWritten();
    }

    public boolean isReadLocked() {
        return sync.readers != 0;
    }

    public static boolean isWriteLockStamp(long stamp) {
        return (stamp & (WRITE | READERS)) == WRITE;
    }

    public static boolean isReadLockStamp(long stamp) {
        return (stamp & READERS) != 0;
    }

    public static boolean isLockStamp(long stamp) {
        return (stamp & (WRITE | READERS)) != 0;
    }

    public static boolean isOptimisticReadStamp(long stamp) {
        return stamp != 0 && !isLockStamp(stamp);
    }

    public int getReadLockCount() {
        return sync.readers;
    }

    public String toString() {
        return super.toString() + (isWriteLocked() ? "[Write-locked]" : isReadLocked() ? "[Read-locks:" + getReadLockCount() + "]" : "[Unlocked]");
    }

    public Lock asReadLock() {
        return new View(this, false);
    }

    public Lock asWriteLock() {
        return new View(this, true);
    }

    public ReadWriteLock asReadWriteLock() {
        return new Views(this);
    }

    private static final class Views implements ReadWriteLock {
        private final StampedLock of;

        Views(StampedLock of) {
            this.of = of;
        }

        public Lock readLock() {
            return of.asReadLock();
        }

        public Lock writeLock() {
            return of.asWriteLock();
        }
    }

    private static final class View implements Lock {
        private final StampedLock of;
        private final boolean write;

        View(StampedLock of, boolean write) {
            this.of = of;
            this.write = write;
        }

        public void lock() {
            if (write) of.writeLock();
            else of.readLock();
        }

        public void lockInterruptibly() throws InterruptedException {
            if (write) of.writeLockInterruptibly();
            else of.readLockInterruptibly();
        }

        public boolean tryLock() {
            return (write ? of.tryWriteLock() : of.tryReadLock()) != 0;
        }

        public boolean tryLock(long time, TimeUnit unit) throws InterruptedException {
            return (write ? of.tryWriteLock(time, unit) : of.tryReadLock(time, unit)) != 0;
        }

        public void unlock() {
            check(write ? of.tryUnlockWrite() : of.tryUnlockRead());
        }

        public Condition newCondition() {
            throw new UnsupportedOperationException();
        }
    }

    /** Nobody has the lock that comes from a stream. */
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        sync = new Sync();
    }
}
