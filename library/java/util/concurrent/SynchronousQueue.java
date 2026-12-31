package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.concurrent.locks.ReentrantLock;

public class SynchronousQueue<E> extends AbstractQueue<E> implements BlockingQueue<E>, Serializable {
    private static final long serialVersionUID = -3223113410248163686L;

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("qlock", ReentrantLock.class),
        new ObjectStreamField("waitingProducers", WaitQueue.class),
        new ObjectStreamField("waitingConsumers", WaitQueue.class),
    };

    /** The names of these say in a stream whether a queue is fair. */
    static class WaitQueue implements Serializable {
        private static final long serialVersionUID = 1;
    }

    static class LifoWaitQueue extends WaitQueue {
        private static final long serialVersionUID = 1;
    }

    static class FifoWaitQueue extends WaitQueue {
        private static final long serialVersionUID = 1;
    }

    private transient boolean fair;
    private transient Blocking<E> line;

    public SynchronousQueue() {
        this(false);
    }

    public SynchronousQueue(boolean fair) {
        this.fair = fair;
        line = new Blocking<>(0, !fair);
    }

    public void put(E e) throws InterruptedException {
        line.give(e, false, -1);
    }

    public boolean offer(E e, long timeout, TimeUnit unit) throws InterruptedException {
        return line.give(Blocking.checked(e), false, Blocking.nanos(timeout, unit));
    }

    public boolean offer(E e) {
        return line.give(e, false);
    }

    public E take() throws InterruptedException {
        return line.take(true, -1);
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        return line.take(true, Blocking.nanos(timeout, unit));
    }

    public E poll() {
        return line.take(true);
    }

    public boolean isEmpty() {
        return true;
    }

    public int size() {
        return 0;
    }

    public int remainingCapacity() {
        return 0;
    }

    public void clear() {}

    public boolean contains(Object o) {
        return false;
    }

    public boolean remove(Object o) {
        return false;
    }

    public boolean containsAll(Collection<?> c) {
        return c.isEmpty();
    }

    public boolean removeAll(Collection<?> c) {
        return false;
    }

    public boolean retainAll(Collection<?> c) {
        return false;
    }

    public E peek() {
        return null;
    }

    public Iterator<E> iterator() {
        return Collections.emptyIterator();
    }

    public Spliterator<E> spliterator() {
        return Spliterators.emptySpliterator();
    }

    public Object[] toArray() {
        return new Object[0];
    }

    public <T> T[] toArray(T[] a) {
        if (a.length > 0) a[0] = null;
        return a;
    }

    public String toString() {
        return "[]";
    }

    public int drainTo(Collection<? super E> c) {
        return line.drainTo(c, Integer.MAX_VALUE, this);
    }

    public int drainTo(Collection<? super E> c, int maxElements) {
        return line.drainTo(c, maxElements, this);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("qlock", new ReentrantLock(fair));
        fields.put("waitingProducers", fair ? new FifoWaitQueue() : new LifoWaitQueue());
        fields.put("waitingConsumers", fair ? new FifoWaitQueue() : new LifoWaitQueue());
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        fair = s.readFields().get("waitingProducers", null) instanceof FifoWaitQueue;
        line = new Blocking<>(0, !fair);
    }
}
