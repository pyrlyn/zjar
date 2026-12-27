package java.lang.ref;

public class ReferenceQueue<T> {
    // The runtime knows the order of the fields, and puts references first in the list at any time.
    Reference<? extends T> head;
    private final Object lock = new Object();

    public ReferenceQueue() {}

    /** Whether the reference was still in the list. */
    private static native boolean take(ReferenceQueue<?> queue, Reference<?> it);

    public Reference<? extends T> poll() {
        for (;;) {
            Reference<? extends T> first = head;
            if (first == null || take(this, first)) return first;
        }
    }

    public Reference<? extends T> remove(long timeout) throws IllegalArgumentException, InterruptedException {
        if (timeout < 0) throw new IllegalArgumentException("Negative timeout value");
        synchronized (lock) {
            long start = System.nanoTime();
            for (long rest = timeout;;) {
                Reference<? extends T> first = poll();
                if (first != null || timeout != 0 && rest <= 0) return first;
                lock.wait(rest);
                if (timeout != 0) rest = timeout - (System.nanoTime() - start) / 1_000_000;
            }
        }
    }

    public Reference<? extends T> remove() throws InterruptedException {
        return remove(0);
    }
}
