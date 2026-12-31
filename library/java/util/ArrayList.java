package java.util;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public class ArrayList<E> extends AbstractList<E> implements List<E>, RandomAccess, Cloneable, Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 10;

    /**
     * What is behind the last element is null. No two lists ever share an array, not even an empty
     * one: zjar would take the elements of one list for those of the other.
     */
    private transient Object[] elements;
    private int size;

    public ArrayList(int initialCapacity) {
        if (initialCapacity < 0) throw new IllegalArgumentException("Illegal Capacity: " + initialCapacity);
        elements = new Object[initialCapacity];
    }

    public ArrayList() {
        elements = new Object[FIRST_CAPACITY];
    }

    public ArrayList(Collection<? extends E> c) {
        Object[] given = c.toArray();
        size = given.length;
        elements = new Object[size];
        System.arraycopy(given, 0, elements, 0, size);
    }

    public void trimToSize() {
        modCount++;
        if (size < elements.length) elements = Arrays.copyOf(elements, size);
    }

    public void ensureCapacity(int minCapacity) {
        if (minCapacity <= elements.length) return;
        modCount++;
        grow(minCapacity);
    }

    /**
     * Makes room for this many elements, and for half as many again as there were. The number is
     * negative if it does not fit in an int. No array has so many.
     */
    private void grow(int needed) {
        int more = elements.length + (elements.length >> 1);
        elements = Arrays.copyOf(elements, needed < 0 ? needed : Math.max(FIRST_CAPACITY, Math.max(needed, more)));
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public boolean contains(Object o) {
        return indexOf(o) >= 0;
    }

    public int indexOf(Object o) {
        return firstOf(o, 0, size);
    }

    private int firstOf(Object o, int from, int to) {
        Object[] all = elements;
        for (int i = from; i < to; i++) if (o == null ? all[i] == null : o.equals(all[i])) return i;
        return -1;
    }

    public int lastIndexOf(Object o) {
        return lastOf(o, 0, size);
    }

    private int lastOf(Object o, int from, int to) {
        Object[] all = elements;
        for (int i = to - 1; i >= from; i--) if (o == null ? all[i] == null : o.equals(all[i])) return i;
        return -1;
    }

    public Object[] toArray() {
        return copy(0, size);
    }

    /** Not with {@code Arrays.copyOf}: for zjar that is {@code elements} again. */
    private Object[] copy(int from, int to) {
        Object[] result = new Object[to - from];
        System.arraycopy(elements, from, result, 0, result.length);
        return result;
    }

    public <T> T[] toArray(T[] a) {
        return copy(0, size, a);
    }

    private <T> T[] copy(int from, int to, T[] a) {
        int count = to - from;
        // One of the same type. The elements replace what it copies.
        T[] result = a.length < count ? Arrays.copyOf(a, count) : a;
        System.arraycopy(elements, from, result, 0, count);
        if (count < result.length) result[count] = null;
        return result;
    }

    @SuppressWarnings("unchecked")
    private E at(int index) {
        return (E) elements[index];
    }

    public E get(int index) {
        Objects.checkIndex(index, size);
        return at(index);
    }

    public E set(int index, E element) {
        Objects.checkIndex(index, size);
        E old = at(index);
        elements[index] = element;
        return old;
    }

    public boolean add(E e) {
        modCount++;
        if (size == elements.length) grow(size + 1);
        elements[size++] = e;
        return true;
    }

    public void add(int index, E element) {
        checkPosition(index, size);
        modCount++;
        open(index, 1);
        elements[index] = element;
    }

    /** Moves the elements from this index on. */
    private void open(int index, int by) {
        if (by > elements.length - size) grow(size + by);
        System.arraycopy(elements, index, elements, index + by, size - index);
        size += by;
    }

    public E remove(int index) {
        Objects.checkIndex(index, size);
        E old = at(index);
        modCount++;
        close(index, index + 1);
        return old;
    }

    /** Takes out the elements of this range. */
    private void close(int from, int to) {
        System.arraycopy(elements, to, elements, from, size - to);
        int end = size - (to - from);
        Arrays.fill(elements, end, size, null);
        size = end;
    }

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof List)) return false;
        int expected = modCount;
        boolean equal = equalsPart((List<?>) o, 0, size);
        check(expected);
        return equal;
    }

    private boolean equalsPart(List<?> list, int from, int to) {
        Iterator<?> other = list.iterator();
        for (int i = from; i < to; i++) if (!other.hasNext() || !Objects.equals(elements[i], other.next())) return false;
        return !other.hasNext();
    }

    public int hashCode() {
        int expected = modCount;
        int hash = hashPart(0, size);
        check(expected);
        return hash;
    }

    private int hashPart(int from, int to) {
        int hash = 1;
        for (int i = from; i < to; i++) hash = 31 * hash + (elements[i] == null ? 0 : elements[i].hashCode());
        return hash;
    }

    private void check(int expected) {
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    public boolean remove(Object o) {
        int index = indexOf(o);
        if (index < 0) return false;
        modCount++;
        close(index, index + 1);
        return true;
    }

    public void clear() {
        modCount++;
        close(0, size);
    }

    public boolean addAll(Collection<? extends E> c) {
        return insert(size, c);
    }

    public boolean addAll(int index, Collection<? extends E> c) {
        checkPosition(index, size);
        return insert(index, c);
    }

    private boolean insert(int index, Collection<? extends E> c) {
        Object[] added = c.toArray();
        modCount++;
        if (added.length == 0) return false;
        open(index, added.length);
        System.arraycopy(added, 0, elements, index, added.length);
        return true;
    }

    protected void removeRange(int fromIndex, int toIndex) {
        if (fromIndex > toIndex) throw new IndexOutOfBoundsException("From Index: " + fromIndex + " > To Index: " + toIndex);
        modCount++;
        close(fromIndex, toIndex);
    }

    public boolean removeAll(Collection<?> c) {
        return removeThose(c, true, 0, size);
    }

    public boolean retainAll(Collection<?> c) {
        return removeThose(c, false, 0, size);
    }

    private boolean removeThose(Collection<?> c, boolean contained, int from, int to) {
        Objects.requireNonNull(c);
        int read = from;
        int kept = from;
        try {
            for (; read < to; read++) if (c.contains(elements[read]) != contained) elements[kept++] = elements[read];
        } finally {
            // contains() can throw. Then the elements that it did not see stay.
            if (kept != read) {
                modCount += read - kept;
                close(kept, read);
            }
        }
        return kept != read;
    }

    public boolean removeIf(Predicate<? super E> filter) {
        return removeIf(filter, 0, size);
    }

    /** Asks for all elements before it removes one. */
    private boolean removeIf(Predicate<? super E> filter, int from, int to) {
        Objects.requireNonNull(filter);
        int expected = modCount;
        boolean[] gone = new boolean[to - from];
        boolean any = false;
        for (int i = from; modCount == expected && i < to; i++) if (gone[i - from] = filter.test(at(i))) any = true;
        check(expected);
        if (!any) return false;
        modCount++;
        int kept = from;
        for (int i = from; i < to; i++) if (!gone[i - from]) elements[kept++] = elements[i];
        close(kept, to);
        return true;
    }

    public void forEach(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        int expected = modCount;
        int count = size;
        for (int i = 0; modCount == expected && i < count; i++) action.accept(at(i));
        check(expected);
    }

    public void replaceAll(UnaryOperator<E> operator) {
        replaceAll(operator, 0, size);
        modCount++;
    }

    private void replaceAll(UnaryOperator<E> operator, int from, int to) {
        Objects.requireNonNull(operator);
        int expected = modCount;
        for (int i = from; modCount == expected && i < to; i++) elements[i] = operator.apply(at(i));
        check(expected);
    }

    @SuppressWarnings("unchecked")
    public void sort(Comparator<? super E> c) {
        int expected = modCount;
        Arrays.sort((E[]) elements, 0, size, c);
        check(expected);
        modCount++;
    }

    public Iterator<E> iterator() {
        return new Itr();
    }

    public ListIterator<E> listIterator() {
        return new ListItr(0);
    }

    public ListIterator<E> listIterator(int index) {
        checkPosition(index, size);
        return new ListItr(index);
    }

    public List<E> subList(int fromIndex, int toIndex) {
        checkRange(fromIndex, toIndex, size);
        return new SubList<>(this, null, fromIndex, toIndex);
    }

    private class Itr implements Iterator<E> {
        int next;
        /** The index of the element that the last call gave, or -1. */
        int last = -1;
        int expected = modCount;

        public boolean hasNext() {
            return next != size;
        }

        public E next() {
            check(expected);
            if (next >= size) throw new NoSuchElementException();
            last = next++;
            return at(last);
        }

        public void remove() {
            if (last < 0) throw new IllegalStateException();
            check(expected);
            ArrayList.this.remove(last);
            next = last;
            last = -1;
            expected = modCount;
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            int count = size;
            if (next >= count) return;
            while (next < count && modCount == expected) action.accept(at(next++));
            last = next - 1;
            check(expected);
        }
    }

    private class ListItr extends Itr implements ListIterator<E> {
        ListItr(int index) {
            next = index;
        }

        public boolean hasPrevious() {
            return next != 0;
        }

        public E previous() {
            check(expected);
            if (next < 1) throw new NoSuchElementException();
            last = --next;
            return at(last);
        }

        public int nextIndex() {
            return next;
        }

        public int previousIndex() {
            return next - 1;
        }

        public void set(E e) {
            if (last < 0) throw new IllegalStateException();
            check(expected);
            ArrayList.this.set(last, e);
        }

        public void add(E e) {
            check(expected);
            ArrayList.this.add(next++, e);
            last = -1;
            expected = modCount;
        }
    }

    /** Asks the list itself for what it does at once and not element by element. */
    private static class SubList<E> extends RandomAccessSubList<E> {
        private final ArrayList<E> all;

        SubList(ArrayList<E> all, AbstractList.SubList<E> outer, int fromIndex, int toIndex) {
            super(all, outer, fromIndex, toIndex);
            this.all = all;
        }

        List<E> part(int fromIndex, int toIndex) {
            return new SubList<>(all, this, fromIndex, toIndex);
        }

        public boolean contains(Object o) {
            return indexOf(o) >= 0;
        }

        public int indexOf(Object o) {
            int index = all.firstOf(o, offset, offset + size);
            check();
            return index < 0 ? -1 : index - offset;
        }

        public int lastIndexOf(Object o) {
            int index = all.lastOf(o, offset, offset + size);
            check();
            return index < 0 ? -1 : index - offset;
        }

        public Object[] toArray() {
            check();
            return all.copy(offset, offset + size);
        }

        public <T> T[] toArray(T[] a) {
            check();
            return all.copy(offset, offset + size, a);
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            if (!(o instanceof List)) return false;
            boolean equal = all.equalsPart((List<?>) o, offset, offset + size);
            check();
            return equal;
        }

        public int hashCode() {
            int hash = all.hashPart(offset, offset + size);
            check();
            return hash;
        }

        public boolean removeAll(Collection<?> c) {
            return removeThose(c, true);
        }

        public boolean retainAll(Collection<?> c) {
            return removeThose(c, false);
        }

        private boolean removeThose(Collection<?> c, boolean contained) {
            check();
            int before = all.size;
            boolean changed = all.removeThose(c, contained, offset, offset + size);
            if (changed) grew(all.size - before);
            return changed;
        }

        public boolean removeIf(Predicate<? super E> filter) {
            check();
            int before = all.size;
            boolean changed = all.removeIf(filter, offset, offset + size);
            if (changed) grew(all.size - before);
            return changed;
        }
    }

    public Spliterator<E> spliterator() {
        return new Each();
    }

    private final class Each extends Spliterators.Places<E> {
        Each() {
            super(ORDERED | SIZED | SUBSIZED);
        }

        int count() {
            return size;
        }

        E at(int index) {
            return ArrayList.this.at(index);
        }

        int changes() {
            return modCount;
        }

        Spliterators.Places<E> again() {
            return new Each();
        }
    }

    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            ArrayList<E> copy = (ArrayList<E>) super.clone();
            copy.elements = Arrays.copyOf(elements, size);
            copy.modCount = 0;
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        int expected = modCount;
        s.defaultWriteObject();
        s.writeInt(size);
        for (int i = 0; i < size; i++) s.writeObject(elements[i]);
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        // What it had room for.
        s.readInt();
        if (size < 0) throw new InvalidObjectException("Invalid size: " + size);
        elements = new Object[size];
        for (int i = 0; i < size; i++) elements[i] = s.readObject();
    }
}
