package java.util.concurrent.locks;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.Collection;
import java.util.Date;
import java.util.concurrent.TimeUnit;

/**
 * No other thread has its turn while a method here runs, unless it calls the program or parks (`isAtomic` in
 * library.zig). So what it reads and writes needs no other care.
 */
public abstract class AbstractQueuedSynchronizer extends AbstractOwnableSynchronizer implements Serializable {
    private static final long serialVersionUID = 7373984972572414691L;

    /** Null until a thread has to wait. */
    private transient Waiters queue;
    private volatile int state;

    protected AbstractQueuedSynchronizer() {}

    protected final int getState() {
        return state;
    }

    protected final void setState(int newState) {
        state = newState;
    }

    protected final boolean compareAndSetState(int expect, int update) {
        if (state != expect) return false;
        state = update;
        return true;
    }

    protected boolean tryAcquire(int arg) {
        throw new UnsupportedOperationException();
    }

    protected boolean tryRelease(int arg) {
        throw new UnsupportedOperationException();
    }

    protected int tryAcquireShared(int arg) {
        throw new UnsupportedOperationException();
    }

    protected boolean tryReleaseShared(int arg) {
        throw new UnsupportedOperationException();
    }

    protected boolean isHeldExclusively() {
        throw new UnsupportedOperationException();
    }

    private Waiter enqueue(Waiter it) {
        if (queue == null) queue = new Waiters();
        queue.add(it);
        return it;
    }

    final void wake() {
        Waiter first = queue == null ? null : queue.first();
        if (first != null) LockSupport.unpark(first.thread);
    }

    /** Waits in the queue until it is the first one and gets what it wants, or for so long if that is not below 0. */
    private boolean await(Waiter it, int arg, boolean interruptible, long nanos) throws InterruptedException {
        long end = System.nanoTime() + nanos;
        boolean interrupted = false, done = false;
        try {
            for (;;) {
                if (queue.first() == it && (it.shared ? tryAcquireShared(arg) >= 0 : tryAcquire(arg))) {
                    queue.take();
                    done = true;
                    // The next one can perhaps go on too.
                    if (it.shared && queue.first() != null && queue.first().shared) wake();
                    return true;
                }
                if (nanos < 0) {
                    LockSupport.park(this);
                } else {
                    long left = end - System.nanoTime();
                    if (left <= 0) return false;
                    LockSupport.parkNanos(this, left);
                }
                if (Thread.interrupted()) {
                    if (interruptible) throw new InterruptedException();
                    interrupted = true;
                }
            }
        } finally {
            if (!done) {
                queue.remove(it);
                wake();
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private void awaitAlways(Waiter it, int arg) {
        try {
            await(it, arg, false, -1);
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    public final void acquire(int arg) {
        if (!tryAcquire(arg)) awaitAlways(enqueue(new Waiter(false)), arg);
    }

    public final void acquireInterruptibly(int arg) throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
        if (!tryAcquire(arg)) await(enqueue(new Waiter(false)), arg, true, -1);
    }

    public final boolean tryAcquireNanos(int arg, long nanosTimeout) throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
        return tryAcquire(arg) || nanosTimeout > 0 && await(enqueue(new Waiter(false)), arg, true, nanosTimeout);
    }

    public final boolean release(int arg) {
        if (!tryRelease(arg)) return false;
        wake();
        return true;
    }

    public final void acquireShared(int arg) {
        if (tryAcquireShared(arg) < 0) awaitAlways(enqueue(new Waiter(true)), arg);
    }

    public final void acquireSharedInterruptibly(int arg) throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
        if (tryAcquireShared(arg) < 0) await(enqueue(new Waiter(true)), arg, true, -1);
    }

    public final boolean tryAcquireSharedNanos(int arg, long nanosTimeout) throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
        return tryAcquireShared(arg) >= 0 || nanosTimeout > 0 && await(enqueue(new Waiter(true)), arg, true, nanosTimeout);
    }

    public final boolean releaseShared(int arg) {
        if (!tryReleaseShared(arg)) return false;
        wake();
        return true;
    }

    public final boolean hasQueuedThreads() {
        return getQueueLength() != 0;
    }

    public final boolean hasContended() {
        return queue != null;
    }

    public final Thread getFirstQueuedThread() {
        return hasQueuedThreads() ? queue.first().thread : null;
    }

    public final boolean isQueued(Thread thread) {
        if (thread == null) throw new NullPointerException();
        return queue != null && queue.has(thread);
    }

    final boolean isFirstExclusive() {
        return hasQueuedThreads() && !queue.first().shared;
    }

    public final boolean hasQueuedPredecessors() {
        return hasQueuedThreads() && queue.first().thread != Thread.currentThread();
    }

    public final int getQueueLength() {
        return queue == null ? 0 : queue.count();
    }

    private Collection<Thread> queued(boolean exclusive, boolean shared) {
        return (queue == null ? new Waiters() : queue).threads(false, exclusive, shared);
    }

    public final Collection<Thread> getQueuedThreads() {
        return queued(true, true);
    }

    public final Collection<Thread> getExclusiveQueuedThreads() {
        return queued(true, false);
    }

    public final Collection<Thread> getSharedQueuedThreads() {
        return queued(false, true);
    }

    public String toString() {
        return super.toString() + "[State = " + getState() + ", " + (hasQueuedThreads() ? "non" : "") + "empty queue]";
    }

    public final boolean owns(ConditionObject condition) {
        return condition.isOwnedBy(this);
    }

    private ConditionObject own(ConditionObject condition) {
        if (!owns(condition)) throw new IllegalArgumentException("Not owner");
        return condition;
    }

    public final boolean hasWaiters(ConditionObject condition) {
        return own(condition).hasWaiters();
    }

    public final int getWaitQueueLength(ConditionObject condition) {
        return own(condition).getWaitQueueLength();
    }

    public final Collection<Thread> getWaitingThreads(ConditionObject condition) {
        return own(condition).getWaitingThreads();
    }

    public class ConditionObject implements Condition, Serializable {
        private static final long serialVersionUID = 1173984872572414699L;

        private transient Waiters waiters = new Waiters();

        public ConditionObject() {}

        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            s.defaultReadObject();
            waiters = new Waiters();
        }

        final boolean isOwnedBy(AbstractQueuedSynchronizer sync) {
            return sync == AbstractQueuedSynchronizer.this;
        }

        private void check() {
            if (!isHeldExclusively()) throw new IllegalMonitorStateException();
        }

        /** Moves the first one to the queue of the synchronizer. It wakes up when that is released. */
        private boolean move() {
            Waiter it = waiters.take();
            if (it == null) return false;
            it.moved = true;
            enqueue(it);
            return true;
        }

        public final void signal() {
            check();
            move();
        }

        public final void signalAll() {
            check();
            while (move()) {}
        }

        /** Whether there was a signal before the end, which is a time of {@code nanoTime}. */
        private boolean await(boolean interruptible, boolean timed, long end) throws InterruptedException {
            if (interruptible && Thread.interrupted()) throw new InterruptedException();
            check();
            Waiter it = new Waiter(false);
            waiters.add(it);
            int saved = getState();
            boolean released = false;
            try {
                released = release(saved);
            } finally {
                if (!released) waiters.remove(it);
            }
            if (!released) throw new IllegalMonitorStateException();
            boolean interrupted = false;
            while (!it.moved) {
                if (timed) {
                    long left = end - System.nanoTime();
                    if (left <= 0) break;
                    LockSupport.parkNanos(this, left);
                } else LockSupport.park(this);
                if (Thread.interrupted()) {
                    interrupted = true;
                    if (interruptible) break;
                }
            }
            boolean signalled = it.moved;
            if (!signalled) {
                waiters.remove(it);
                enqueue(it);
            }
            awaitAlways(it, saved);
            if (interrupted && interruptible && !signalled) throw new InterruptedException();
            if (interrupted) Thread.currentThread().interrupt();
            return signalled;
        }

        public final void awaitUninterruptibly() {
            try {
                await(false, false, 0);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }

        public final void await() throws InterruptedException {
            await(true, false, 0);
        }

        public final long awaitNanos(long nanosTimeout) throws InterruptedException {
            long end = System.nanoTime() + Math.max(nanosTimeout, 0);
            await(true, true, end);
            long left = end - System.nanoTime();
            return left <= nanosTimeout ? left : Long.MIN_VALUE;
        }

        public final boolean await(long time, TimeUnit unit) throws InterruptedException {
            return await(true, true, System.nanoTime() + Math.max(unit.toNanos(time), 0));
        }

        public final boolean awaitUntil(Date deadline) throws InterruptedException {
            long left = Math.max(deadline.getTime(), 0) - System.currentTimeMillis();
            return await(Math.max(left, 0), TimeUnit.MILLISECONDS);
        }

        protected final boolean hasWaiters() {
            return getWaitQueueLength() != 0;
        }

        protected final int getWaitQueueLength() {
            check();
            return waiters.count();
        }

        protected final Collection<Thread> getWaitingThreads() {
            check();
            return waiters.threads(true, true, true);
        }
    }
}
