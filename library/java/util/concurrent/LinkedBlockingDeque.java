package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class LinkedBlockingDeque<E> extends AbstractQueue<E> implements BlockingDeque<E>, Serializable {
    private static final long serialVersionUID = -387911632671998426L;

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("capacity", int.class),
        new ObjectStreamField("lock", ReentrantLock.class),
        new ObjectStreamField("notEmpty", Condition.class),
        new ObjectStreamField("notFull", Condition.class),
    };

    private transient Blocking<E> line;

    public LinkedBlockingDeque() {
        this(Integer.MAX_VALUE);
    }

    public LinkedBlockingDeque(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException();
        line = new Blocking<>(capacity, false);
    }

    public LinkedBlockingDeque(Collection<? extends E> c) {
        this(Integer.MAX_VALUE);
        addAll(c);
    }

    public void addFirst(E e) {
        if (!line.give(e, true)) throw new IllegalStateException("Deque full");
    }

    public boolean offerFirst(E e) {
        return line.give(e, true);
    }

    public void putFirst(E e) throws InterruptedException {
        line.give(e, true, -1);
    }

    public boolean offerFirst(E e, long timeout, TimeUnit unit) throws InterruptedException {
        return line.give(Blocking.checked(e), true, Blocking.nanos(timeout, unit));
    }

    public E takeFirst() throws InterruptedException {
        return line.take(true, -1);
    }

    public E pollFirst(long timeout, TimeUnit unit) throws InterruptedException {
        return line.take(true, Blocking.nanos(timeout, unit));
    }

    public E pollFirst() {
        return line.take(true);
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
        return line.remove(o, true);
    }

    public void addLast(E e) {
        if (!line.give(e, false)) throw new IllegalStateException("Deque full");
    }

    public boolean offerLast(E e) {
        return line.give(e, false);
    }

    public void putLast(E e) throws InterruptedException {
        line.give(e, false, -1);
    }

    public boolean offerLast(E e, long timeout, TimeUnit unit) throws InterruptedException {
        return line.give(Blocking.checked(e), false, Blocking.nanos(timeout, unit));
    }

    public E takeLast() throws InterruptedException {
        return line.take(false, -1);
    }

    public E pollLast(long timeout, TimeUnit unit) throws InterruptedException {
        return line.take(false, Blocking.nanos(timeout, unit));
    }

    public E pollLast() {
        return line.take(false);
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
        return line.remove(o, false);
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

    public void put(E e) throws InterruptedException {
        putLast(e);
    }

    public boolean offer(E e, long timeout, TimeUnit unit) throws InterruptedException {
        return offerLast(e, timeout, unit);
    }

    public E take() throws InterruptedException {
        return takeFirst();
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        return pollFirst(timeout, unit);
    }

    public int remainingCapacity() {
        return line.room();
    }

    /** All or none, if there is a null. */
    public boolean addAll(Collection<? extends E> c) {
        if (c == this) throw new IllegalArgumentException();
        for (E e : c) Blocking.checked(e);
        return super.addAll(c);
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
        ReentrantLock lock = new ReentrantLock();
        lock.lock();
        fields.put("lock", lock);
        fields.put("notEmpty", lock.newCondition());
        fields.put("notFull", lock.newCondition());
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
