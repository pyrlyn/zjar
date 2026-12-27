package java.util.concurrent;

public class Exchanger<V> {
    /** Each has its item until the other thread puts its own one there. */
    private final Line<Want<V>> waiting = new Line<>();

    public Exchanger() {}

    private V exchange(V x, long nanos) throws InterruptedException, TimeoutException {
        if (Thread.interrupted()) throw new InterruptedException();
        Want<V> other = waiting.poll(true);
        if (other != null) {
            V item = other.item;
            other.item = x;
            other.finish();
            return item;
        }
        Want<V> it = new Want<>(x, true);
        if (!it.await(waiting, waiting.addLast(it), this, nanos)) throw new TimeoutException();
        return it.item;
    }

    public V exchange(V x) throws InterruptedException {
        try {
            return exchange(x, -1);
        } catch (TimeoutException cannotHappen) {
            return null;
        }
    }

    public V exchange(V x, long timeout, TimeUnit unit) throws InterruptedException, TimeoutException {
        return exchange(x, Blocking.nanos(timeout, unit));
    }
}
