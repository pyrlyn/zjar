package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.Queue;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class ConcurrentLinkedQueue<E> extends AbstractQueue<E> implements Queue<E>, Serializable {
    private static final long serialVersionUID = 196745693267521676L;

    private transient Line<E> line = new Line<>();

    public ConcurrentLinkedQueue() {}

    public ConcurrentLinkedQueue(Collection<? extends E> c) {
        addAll(c);
    }

    public boolean add(E e) {
        return offer(e);
    }

    public boolean offer(E e) {
        line.addLast(Blocking.checked(e));
        return true;
    }

    public E poll() {
        return line.poll(true);
    }

    public E peek() {
        return line.peek(true);
    }

    public int size() {
        return line.size();
    }

    public boolean contains(Object o) {
        return line.find(o, true) != Line.NONE;
    }

    public boolean remove(Object o) {
        return line.remove(o, true);
    }

    /** All or none, if there is a null. */
    public boolean addAll(Collection<? extends E> c) {
        if (c == this) throw new IllegalArgumentException();
        Line<E> all = new Line<>();
        for (E e : c) all.addLast(Blocking.checked(e));
        int count = all.size();
        for (int i = 0; i < count; i++) line.addLast(all.poll(true));
        return count != 0;
    }

    public boolean isEmpty() {
        return line.size() == 0;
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
        return line.removeIf(filter, true);
    }

    public boolean removeAll(Collection<?> c) {
        return line.removeAll(c, true, true);
    }

    public boolean retainAll(Collection<?> c) {
        return line.removeAll(c, false, true);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        for (E e : this) s.writeObject(e);
        s.writeObject(null);
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        line = new Line<>();
        for (E e; (e = (E) s.readObject()) != null; ) line.addLast(e);
    }
}
