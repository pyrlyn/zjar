package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The elements are in a ring: after the last place of the array comes the first. */
public class ArrayDeque<E> extends AbstractCollection<E> implements Deque<E>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;

    private transient Object[] elements;
    /** The place of the first element. */
    private transient int head;
    private transient int size;

    public ArrayDeque() {
        elements = new Object[16];
    }

    public ArrayDeque(int numElements) {
        elements = new Object[Math.max(numElements, 1)];
    }

    public ArrayDeque(Collection<? extends E> c) {
        this(c.size());
        addAll(c);
    }

    /** The place of the element {@code i}. */
    private int place(int i) {
        int at = head + i;
        return at < 0 || at >= elements.length ? at - elements.length : at;
    }

    @SuppressWarnings("unchecked")
    private E at(int i) {
        return (E) elements[place(i)];
    }

    private void grow(int more) {
        if (more <= elements.length - size) return;
        Object[] grown = new Object[Math.max(size * 2, Math.addExact(size, more))];
        int first = elements.length - head;
        System.arraycopy(elements, head, grown, 0, first);
        System.arraycopy(elements, 0, grown, first, head);
        elements = grown;
        head = 0;
    }

    /** Moves the shorter side. */
    private void delete(int i) {
        if (i < size / 2) {
            for (int j = i; j > 0; j--) elements[place(j)] = elements[place(j - 1)];
            elements[head] = null;
            head = place(1);
        } else {
            for (int j = i; j < size - 1; j++) elements[place(j)] = elements[place(j + 1)];
            elements[place(size - 1)] = null;
        }
        size--;
    }

    public void addFirst(E e) {
        if (e == null) throw new NullPointerException();
        grow(1);
        head = head == 0 ? elements.length - 1 : head - 1;
        elements[head] = e;
        size++;
    }

    public void addLast(E e) {
        if (e == null) throw new NullPointerException();
        grow(1);
        elements[place(size)] = e;
        size++;
    }

    public boolean addAll(Collection<? extends E> c) {
        int before = size;
        grow(c.size());
        c.forEach(this::addLast);
        return size > before;
    }

    public boolean offerFirst(E e) {
        addFirst(e);
        return true;
    }

    public boolean offerLast(E e) {
        addLast(e);
        return true;
    }

    public E removeFirst() {
        E e = pollFirst();
        if (e == null) throw new NoSuchElementException();
        return e;
    }

    public E removeLast() {
        E e = pollLast();
        if (e == null) throw new NoSuchElementException();
        return e;
    }

    public E pollFirst() {
        if (size == 0) return null;
        E e = at(0);
        delete(0);
        return e;
    }

    public E pollLast() {
        if (size == 0) return null;
        E e = at(size - 1);
        elements[place(--size)] = null;
        return e;
    }

    public E getFirst() {
        if (size == 0) throw new NoSuchElementException();
        return at(0);
    }

    public E getLast() {
        if (size == 0) throw new NoSuchElementException();
        return at(size - 1);
    }

    public E peekFirst() {
        return size == 0 ? null : at(0);
    }

    public E peekLast() {
        return size == 0 ? null : at(size - 1);
    }

    public boolean removeFirstOccurrence(Object o) {
        if (o == null) return false;
        for (int i = 0; i < size; i++) {
            if (!o.equals(at(i))) continue;
            delete(i);
            return true;
        }
        return false;
    }

    public boolean removeLastOccurrence(Object o) {
        if (o == null) return false;
        for (int i = size - 1; i >= 0; i--) {
            if (!o.equals(at(i))) continue;
            delete(i);
            return true;
        }
        return false;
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

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public Iterator<E> iterator() {
        return new DeqIterator(true);
    }

    public Iterator<E> descendingIterator() {
        return new DeqIterator(false);
    }

    private final class DeqIterator implements Iterator<E> {
        private final boolean up;
        /** Of the next element. A change by others can move it, and as in Java nothing tells of that unless none is left there. */
        private int at;
        private int left = size;
        private boolean taken;

        DeqIterator(boolean up) {
            this.up = up;
            at = up ? 0 : size - 1;
        }

        public boolean hasNext() {
            return left > 0;
        }

        public E next() {
            if (left <= 0) throw new NoSuchElementException();
            if (at < 0 || at >= size) throw new ConcurrentModificationException();
            E e = at(at);
            at += up ? 1 : -1;
            left--;
            taken = true;
            return e;
        }

        private E at(int i) {
            return ArrayDeque.this.at(i);
        }

        public void remove() {
            if (!taken) throw new IllegalStateException();
            taken = false;
            delete(up ? --at : at + 1);
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            while (left > 0) action.accept(next());
        }
    }

    public void forEach(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        for (int i = 0, count = size; i < count; i++) {
            if (i >= size) throw new ConcurrentModificationException();
            action.accept(at(i));
        }
    }

    public boolean removeIf(Predicate<? super E> filter) {
        Objects.requireNonNull(filter);
        boolean[] gone = new boolean[size];
        boolean any = false;
        for (int i = 0; i < gone.length; i++) any |= gone[i] = filter.test(at(i));
        if (!any) return false;
        if (gone.length != size) throw new ConcurrentModificationException();
        int kept = 0;
        for (int i = 0; i < gone.length; i++) if (!gone[i]) elements[place(kept++)] = at(i);
        for (int i = kept; i < gone.length; i++) elements[place(i)] = null;
        size = kept;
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

    public boolean contains(Object o) {
        if (o == null) return false;
        for (int i = 0; i < size; i++) if (o.equals(at(i))) return true;
        return false;
    }

    public boolean remove(Object o) {
        return removeFirstOccurrence(o);
    }

    public void clear() {
        Arrays.fill(elements, null);
        head = 0;
        size = 0;
    }

    public Object[] toArray() {
        return toArray(new Object[size]);
    }

    @SuppressWarnings("unchecked")
    public <T> T[] toArray(T[] a) {
        if (a.length < size) a = Arrays.copyOf(a, size);
        else if (a.length > size) a[size] = null;
        for (int i = 0; i < size; i++) a[i] = (T) at(i);
        return a;
    }

    public Spliterator<E> spliterator() {
        return new Each();
    }

    private final class Each extends Spliterators.Places<E> {
        Each() {
            super(NONNULL | ORDERED | SIZED | SUBSIZED);
        }

        int count() {
            return size;
        }

        E at(int index) {
            return found(index);
        }

        int changes() {
            return 0;
        }

        Spliterators.Places<E> again() {
            return new Each();
        }
    }

    /** Java finds no element where one was taken meanwhile. */
    private E found(int index) {
        E element = index < size ? at(index) : null;
        if (element == null) throw new ConcurrentModificationException();
        return element;
    }

    @SuppressWarnings("unchecked")
    public ArrayDeque<E> clone() {
        try {
            ArrayDeque<E> copy = (ArrayDeque<E>) super.clone();
            copy.elements = elements.clone();
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeInt(size);
        for (int i = 0; i < size; i++) s.writeObject(at(i));
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        int count = s.readInt();
        elements = new Object[Math.max(count, 1)];
        for (size = 0; size < count; size++) elements[size] = s.readObject();
    }
}
