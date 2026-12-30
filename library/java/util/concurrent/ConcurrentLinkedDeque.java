package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.AbstractCollection;
import java.util.Collection;
import java.util.Deque;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class ConcurrentLinkedDeque<E> extends AbstractCollection<E> implements Deque<E>, Serializable {
    private static final long serialVersionUID = 876323262645176354L;

    private transient Line<E> line = new Line<>();

    public ConcurrentLinkedDeque() {}

    public ConcurrentLinkedDeque(Collection<? extends E> c) {
        addAll(c);
    }

    public void addFirst(E e) {
        line.add(Blocking.checked(e), true);
    }

    public boolean offerFirst(E e) {
        addFirst(e);
        return true;
    }

    public E pollFirst() {
        return line.poll(true);
    }

    public E removeFirst() {
        return there(pollFirst());
    }

    public E peekFirst() {
        return line.peek(true);
    }

    public E getFirst() {
        return there(peekFirst());
    }

    public boolean removeFirstOccurrence(Object o) {
        return line.remove(Blocking.checked(o), true);
    }

    public void addLast(E e) {
        line.add(Blocking.checked(e), false);
    }

    public boolean offerLast(E e) {
        addLast(e);
        return true;
    }

    public E pollLast() {
        return line.poll(false);
    }

    public E removeLast() {
        return there(pollLast());
    }

    public E peekLast() {
        return line.peek(false);
    }

    public E getLast() {
        return there(peekLast());
    }

    public boolean removeLastOccurrence(Object o) {
        return line.remove(Blocking.checked(o), false);
    }

    private static <E> E there(E e) {
        if (e == null) throw new NoSuchElementException();
        return e;
    }

    public boolean add(E e) {
        addLast(e);
        return true;
    }

    public boolean offer(E e) {
        return offerLast(e);
    }

    public E remove() {
        return removeFirst();
    }

    public E poll() {
        return pollFirst();
    }

    public E element() {
        return getFirst();
    }

    public E peek() {
        return peekFirst();
    }

    public void push(E e) {
        addFirst(e);
    }

    public E pop() {
        return removeFirst();
    }

    public boolean remove(Object o) {
        return removeFirstOccurrence(o);
    }

    public boolean contains(Object o) {
        return line.find(o, true) != Line.NONE;
    }

    public int size() {
        return line.size();
    }

    public Iterator<E> descendingIterator() {
        return line.iterator(false);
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
