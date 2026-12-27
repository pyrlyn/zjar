package java.lang.ref;

/**
 * A reference that keeps nothing in use. An object is freed when nothing else refers to it, and `src/runtime.c`
 * clears this at once and puts it in its queue.
 */
public abstract class Reference<T> {
    // The runtime knows the order of the fields.
    private T referent;
    private Reference<?> next;
    private ReferenceQueue<? super T> queue;
    private long link;
    private boolean enqueued;

    Reference(T referent, ReferenceQueue<? super T> queue) {
        this.referent = referent;
        this.queue = queue;
        // Never so here. It shows the compiler what the runtime does later.
        if (enqueued) queue.head = this;
    }

    private static native boolean enqueue(Reference<?> it);

    public T get() {
        return referent;
    }

    public final boolean refersTo(T obj) {
        return referent == obj;
    }

    public void clear() {
        referent = null;
    }

    public boolean isEnqueued() {
        return enqueued;
    }

    public boolean enqueue() {
        referent = null;
        return enqueue(this);
    }

    protected Object clone() throws CloneNotSupportedException {
        throw new CloneNotSupportedException();
    }

    public static void reachabilityFence(Object ref) {}
}
