package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class LinkedBlockingQueue<E> extends AbstractQueue<E> implements BlockingQueue<E>, Serializable {
    private static final long serialVersionUID = -6903933977591709194L;

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("capacity", int.class),
        new ObjectStreamField("count", AtomicInteger.class),
        new ObjectStreamField("takeLock", ReentrantLock.class),
        new ObjectStreamField("putLock", ReentrantLock.class),
        new ObjectStreamField("notEmpty", Condition.class),
        new ObjectStreamField("notFull", Condition.class),
    };

    private transient Blocking<E> line;

    public LinkedBlockingQueue() {
        this(Integer.MAX_VALUE);
    }

    public LinkedBlockingQueue(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException();
        line = new Blocking<>(capacity, false);
    }

    public LinkedBlockingQueue(Collection<? extends E> c) {
        this(Integer.MAX_VALUE);
        for (E e : c) line.give(e, false);
    }

    public boolean offer(E e) {
        return line.give(e, false);
    }

    public void put(E e) throws InterruptedException {
        line.give(e, false, -1);
    }

    public boolean offer(E e, long timeout, TimeUnit unit) throws InterruptedException {
        return line.give(Blocking.checked(e), false, Blocking.nanos(timeout, unit));
    }

    public E poll() {
        return line.take(true);
    }

    public E take() throws InterruptedException {
        return line.take(true, -1);
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        return line.take(true, Blocking.nanos(timeout, unit));
    }

    public E peek() {
        return line.peek(true);
    }

    public int size() {
        return line.size();
    }

    public int remainingCapacity() {
        return line.room();
    }

    public boolean remove(Object o) {
        return line.remove(o, true);
    }

    public boolean contains(Object o) {
        return line.find(o, true) != Line.NONE;
    }

    public int drainTo(Collection<? super E> c) {
        return line.drainTo(c, Integer.MAX_VALUE, this);
    }

    public int drainTo(Collection<? super E> c, int maxElements) {
        return line.drainTo(c, maxElements, this);
    }

    public void clear() {
        line.clear();
    }

    public Object[] toArray() {
        return line.toArray();
    }

    public <T> T[] toArray(T[] a) {
        return line.toArray(a);
    }

    public String toString() {
        return super.toString();
    }

    public Iterator<E> iterator() {
        return line.iterator(true);
    }

    public Spliterator<E> spliterator() {
        return Spliterators.spliterator(this, Spliterator.ORDERED | Spliterator.NONNULL | Spliterator.CONCURRENT);
    }

    public void forEach(Consumer<? super E> action) {
        line.forEach(action);
    }

    public boolean removeIf(Predicate<? super E> filter) {
        return line.removeIf(filter, false);
    }

    public boolean removeAll(Collection<?> c) {
        return line.removeAll(c, true, false);
    }

    public boolean retainAll(Collection<?> c) {
        return line.removeAll(c, false, false);
    }

    /** With the locks that Java has, while it holds them. */
    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("capacity", line.capacity);
        ReentrantLock taking = new ReentrantLock();
        ReentrantLock putting = new ReentrantLock();
        taking.lock();
        putting.lock();
        fields.put("count", new AtomicInteger(line.size()));
        fields.put("takeLock", taking);
        fields.put("putLock", putting);
        fields.put("notEmpty", taking.newCondition());
        fields.put("notFull", putting.newCondition());
        s.writeFields();
        for (E e : this) s.writeObject(e);
        s.writeObject(null);
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        line = new Blocking<>(s.readFields().get("capacity", 0), false);
        for (E e; (e = (E) s.readObject()) != null; ) add(e);
    }
}
