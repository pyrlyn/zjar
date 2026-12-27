package java.util.concurrent;

import java.util.concurrent.locks.LockSupport;

/** A thread that waits for an element, or for one to be taken. */
final class Want<E> {
    final Thread thread = Thread.currentThread();
    final boolean first;
    E item;
    /** That of the element that it waits for to go. */
    long number;
    private boolean done;

    Want(E item, boolean first) {
        this.item = item;
        this.first = first;
    }

    void finish() {
        done = true;
        LockSupport.unpark(thread);
    }

    /** For so long, or without an end if that is below 0. Whether it got what it waits for. */
    boolean await(Line<Want<E>> all, long number, Object blocker, long nanos) throws InterruptedException {
        long end = System.nanoTime() + nanos;
        while (!done) {
            long left = nanos < 0 ? 0 : end - System.nanoTime();
            if (nanos >= 0 && left <= 0) {
                all.remove(number);
                return false;
            }
            if (nanos < 0) LockSupport.park(blocker);
            else LockSupport.parkNanos(blocker, left);
            if (!done && Thread.interrupted()) {
                all.remove(number);
                throw new InterruptedException();
            }
        }
        return true;
    }
}
