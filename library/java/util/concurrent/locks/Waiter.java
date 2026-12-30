package java.util.concurrent.locks;

/** A thread in one of the queues of a synchronizer. */
final class Waiter {
    final Thread thread;
    final boolean shared;
    /** A signal has moved it from the queue of a condition to that of the synchronizer. */
    boolean moved;

    Waiter(boolean shared) {
        thread = Thread.currentThread();
        this.shared = shared;
    }
}
