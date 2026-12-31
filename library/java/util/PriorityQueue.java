package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** A heap in an array: the element {@code i} is not greater than {@code 2i + 1} and {@code 2i + 2}. A program sees the order. */
public class PriorityQueue<E> extends AbstractQueue<E> implements Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 11;

    private transient Object[] queue;
    private int size;
    @SuppressWarnings("serial")
    private final Comparator<? super E> comparator;
    private transient int modCount;

    public PriorityQueue() {
        this(FIRST_CAPACITY, null);
    }

    public PriorityQueue(int initialCapacity) {
        this(initialCapacity, null);
    }

    public PriorityQueue(Comparator<? super E> comparator) {
        this(FIRST_CAPACITY, comparator);
    }

    public PriorityQueue(int initialCapacity, Comparator<? super E> comparator) {
        if (initialCapacity < 1) throw new IllegalArgumentException();
        queue = new Object[initialCapacity];
        this.comparator = comparator;
    }

    @SuppressWarnings("unchecked")
    public PriorityQueue(Collection<? extends E> c) {
        boolean ordered = true;
        if (c instanceof SortedSet) {
            comparator = (Comparator<? super E>) ((SortedSet<? extends E>) c).comparator();
        } else if (c instanceof PriorityQueue) {
            comparator = (Comparator<? super E>) ((PriorityQueue<? extends E>) c).comparator();
        } else {
            comparator = null;
            ordered = false;
        }
        take(c);
        if (!ordered) heapify();
    }

    @SuppressWarnings("unchecked")
    public PriorityQueue(PriorityQueue<? extends E> c) {
        comparator = (Comparator<? super E>) c.comparator();
        take(c);
    }

    @SuppressWarnings("unchecked")
    public PriorityQueue(SortedSet<? extends E> c) {
        comparator = (Comparator<? super E>) c.comparator();
        take(c);
    }

    private void take(Collection<? extends E> c) {
        Object[] all = c.toArray();
        queue = new Object[all.length + 1];
        for (Object e : all) {
            // Otherwise the first comparison finds it, as in Java.
            if (e == null && (all.length == 1 || comparator != null)) throw new NullPointerException();
            queue[size++] = e;
        }
    }

    @SuppressWarnings("unchecked")
    private E at(int i) {
        return (E) queue[i];
    }

    @SuppressWarnings("unchecked")
    private int compare(Object key, Object e) {
        return comparator == null ? ((Comparable<Object>) key).compareTo(e) : comparator.compare((E) key, (E) e);
    }

    private void up(int i, Object e) {
        if (comparator == null) {
            // Java refuses a first element of another type too.
            Comparable<?> key = (Comparable<?>) e;
        }
        while (i > 0) {
            int parent = i - 1 >>> 1;
            if (compare(e, queue[parent]) >= 0) break;
            queue[i] = queue[parent];
            i = parent;
        }
        queue[i] = e;
    }

    private void down(int i, Object e) {
        while (i < size >>> 1) {
            int child = 2 * i + 1;
            if (child + 1 < size && compare(queue[child], queue[child + 1]) > 0) child++;
            if (compare(e, queue[child]) <= 0) break;
            queue[i] = queue[child];
            i = child;
        }
        queue[i] = e;
    }

    private void heapify() {
        for (int i = (size >>> 1) - 1; i >= 0; i--) down(i, queue[i]);
    }

    public boolean add(E e) {
        return offer(e);
    }

    public boolean offer(E e) {
        if (e == null) throw new NullPointerException();
        modCount++;
        if (size == queue.length) queue = Arrays.copyOf(queue, size * 2 + 2);
        up(size, e);
        size++;
        return true;
    }

    public E peek() {
        return at(0);
    }

    public E poll() {
        E first = at(0);
        if (first == null) return null;
        modCount++;
        size--;
        Object moved = queue[size];
        queue[size] = null;
        if (size > 0) down(0, moved);
        return first;
    }

    /** The last element takes the place. Returns it if it got before the place, where an iterator was already. */
    private E removeAt(int i) {
        modCount++;
        size--;
        E moved = at(size);
        queue[size] = null;
        if (size == i) return null;
        down(i, moved);
        if (queue[i] != moved) return null;
        up(i, moved);
        return queue[i] == moved ? null : moved;
    }

    private int indexOf(Object o) {
        if (o != null) for (int i = 0; i < size; i++) if (o.equals(queue[i])) return i;
        return -1;
    }

    public boolean remove(Object o) {
        int i = indexOf(o);
        if (i < 0) return false;
        removeAt(i);
        return true;
    }

    public boolean contains(Object o) {
        return indexOf(o) >= 0;
    }

    public Object[] toArray() {
        return toArray(new Object[size]);
    }

    public <T> T[] toArray(T[] a) {
        if (a.length < size) a = Arrays.copyOf(a, size);
        else if (a.length > size) a[size] = null;
        System.arraycopy(queue, 0, a, 0, size);
        return a;
    }

    public Iterator<E> iterator() {
        return new Itr();
    }

    private final class Itr implements Iterator<E> {
        private int next;
        /** The place of the last one, or -1. */
        private int returned = -1;
        /** What went to a place where this was already. They come at the end. */
        private ArrayDeque<E> missed;
        private E returnedLate;
        private int expected = modCount;

        private void check() {
            if (modCount != expected) throw new ConcurrentModificationException();
        }

        public boolean hasNext() {
            return next < size || missed != null && !missed.isEmpty();
        }

        public E next() {
            check();
            if (next < size) {
                returned = next++;
                return at(returned);
            }
            returned = -1;
            if (missed != null) {
                returnedLate = missed.poll();
                if (returnedLate != null) return returnedLate;
            }
            throw new NoSuchElementException();
        }

        public void remove() {
            check();
            if (returned >= 0) {
                E moved = removeAt(returned);
                returned = -1;
                if (moved == null) {
                    next--;
                } else {
                    if (missed == null) missed = new ArrayDeque<>();
                    missed.add(moved);
                }
            } else {
                if (returnedLate == null) throw new IllegalStateException();
                int i = 0;
                while (i < size && queue[i] != returnedLate) i++;
                if (i < size) removeAt(i);
                returnedLate = null;
            }
            expected = modCount;
        }
    }

    public int size() {
        return size;
    }

    public void clear() {
        modCount++;
        Arrays.fill(queue, null);
        size = 0;
    }

    public Comparator<? super E> comparator() {
        return comparator;
    }

    public boolean removeIf(Predicate<? super E> filter) {
        Objects.requireNonNull(filter);
        int expected = ++modCount;
        int count = size;
        boolean[] gone = new boolean[count];
        boolean any = false;
        for (int i = 0; i < count; i++) any |= gone[i] = filter.test(at(i));
        if (modCount != expected) throw new ConcurrentModificationException();
        if (!any) return false;
        size = 0;
        for (int i = 0; i < count; i++) if (!gone[i]) queue[size++] = queue[i];
        for (int i = size; i < count; i++) queue[i] = null;
        heapify();
        return true;
    }

    public boolean removeAll(Collection<?> c) {
        Objects.requireNonNull(c);
        return removeIf(e -> c.contains(e));
    }

    public boolean retainAll(Collection<?> c) {
        Objects.requireNonNull(c);
        return removeIf(e -> !c.contains(e));
    }

    public void forEach(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        int expected = modCount;
        for (int i = 0, count = size; i < count; i++) action.accept(at(i));
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    public final Spliterator<E> spliterator() {
        return new Each();
    }

    private final class Each extends Spliterators.Places<E> {
        Each() {
            super(NONNULL | SIZED | SUBSIZED);
        }

        int count() {
            return size;
        }

        E at(int index) {
            return PriorityQueue.this.at(index);
        }

        int changes() {
            return modCount;
        }

        Spliterators.Places<E> again() {
            return new Each();
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        // The room that an old Java needed.
        s.writeInt(Math.max(2, size + 1));
        for (int i = 0; i < size; i++) s.writeObject(queue[i]);
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        s.readInt();
        queue = new Object[size == 0 ? 1 : size];
        for (int i = 0; i < size; i++) queue[i] = s.readObject();
        heapify();
    }
}
