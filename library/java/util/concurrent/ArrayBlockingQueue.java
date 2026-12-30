package java.util.concurrent;

import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class ArrayBlockingQueue<E> extends AbstractQueue<E> implements BlockingQueue<E>, Serializable {
    private static final long serialVersionUID = -817911632652898426L;

    private final transient Blocking<E> line;

    public ArrayBlockingQueue(int capacity) {
        this(capacity, false);
    }

    public ArrayBlockingQueue(int capacity, boolean fair) {
        if (capacity <= 0) throw new IllegalArgumentException();
        line = new Blocking<>(capacity, false);
    }

    public ArrayBlockingQueue(int capacity, boolean fair, Collection<? extends E> c) {
        this(capacity, fair);
        for (E e : c) if (!line.give(e, false)) throw new IllegalArgumentException();
    }

    public boolean add(E e) {
        return super.add(e);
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
}
