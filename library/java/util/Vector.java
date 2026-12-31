package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** A list of which a program can see how much room it has. */
public class Vector<E> extends AbstractList<E> implements List<E>, RandomAccess, Cloneable, Serializable {
    private static final long serialVersionUID = 1;
    @SuppressWarnings("serial")
    protected Object[] elementData;
    protected int elementCount;
    protected int capacityIncrement;

    public Vector(int initialCapacity, int capacityIncrement) {
        if (initialCapacity < 0) throw new IllegalArgumentException("Illegal Capacity: " + initialCapacity);
        elementData = new Object[initialCapacity];
        this.capacityIncrement = capacityIncrement;
    }

    public Vector(int initialCapacity) {
        this(initialCapacity, 0);
    }

    public Vector() {
        this(10);
    }

    public Vector(Collection<? extends E> c) {
        Object[] elements = c.toArray();
        elementCount = elements.length;
        elementData = new Object[elementCount];
        System.arraycopy(elements, 0, elementData, 0, elementCount);
    }

    @SuppressWarnings("unchecked")
    private E at(int index) {
        return (E) elementData[index];
    }

    /** Room for more elements. */
    private void grow(int more) {
        int need = elementCount + more;
        if (need <= elementData.length) return;
        int by = capacityIncrement > 0 ? capacityIncrement : elementData.length;
        elementData = Arrays.copyOf(elementData, elementData.length + Math.max(need - elementData.length, by));
    }

    /** Takes the elements from one index to another out. */
    private void cut(int from, int to) {
        System.arraycopy(elementData, to, elementData, from, elementCount - to);
        int count = elementCount - (to - from);
        Arrays.fill(elementData, count, elementCount, null);
        elementCount = count;
    }

    public synchronized void copyInto(Object[] anArray) {
        System.arraycopy(elementData, 0, anArray, 0, elementCount);
    }

    public synchronized void trimToSize() {
        modCount++;
        if (elementCount < elementData.length) elementData = Arrays.copyOf(elementData, elementCount);
    }

    public synchronized void ensureCapacity(int minCapacity) {
        if (minCapacity > 0) {
            modCount++;
            if (minCapacity > elementData.length) grow(minCapacity - elementCount);
        }
    }

    public synchronized void setSize(int newSize) {
        modCount++;
        if (newSize > elementData.length) grow(newSize - elementCount);
        for (int i = newSize; i < elementCount; i++) elementData[i] = null;
        elementCount = newSize;
    }

    public synchronized int capacity() {
        return elementData.length;
    }

    public synchronized int size() {
        return elementCount;
    }

    public synchronized boolean isEmpty() {
        return elementCount == 0;
    }

    public Enumeration<E> elements() {
        return new Elements<>(this);
    }

    private static final class Elements<E> implements Enumeration<E> {
        private final Vector<E> vector;
        private int next;

        Elements(Vector<E> vector) {
            this.vector = vector;
        }

        public boolean hasMoreElements() {
            return next < vector.elementCount;
        }

        public E nextElement() {
            if (next >= vector.elementCount) throw new NoSuchElementException("Vector Enumeration");
            return vector.at(next++);
        }
    }

    public boolean contains(Object o) {
        return indexOf(o, 0) >= 0;
    }

    public int indexOf(Object o) {
        return indexOf(o, 0);
    }

    public synchronized int indexOf(Object o, int index) {
        for (int i = index; i < elementCount; i++) {
            if (o == null ? elementData[i] == null : o.equals(elementData[i])) return i;
        }
        return -1;
    }

    public synchronized int lastIndexOf(Object o) {
        return lastIndexOf(o, elementCount - 1);
    }

    public synchronized int lastIndexOf(Object o, int index) {
        if (index >= elementCount) throw new IndexOutOfBoundsException(index + " >= " + elementCount);
        for (int i = index; i >= 0; i--) {
            if (o == null ? elementData[i] == null : o.equals(elementData[i])) return i;
        }
        return -1;
    }

    private void below(int index) {
        if (index >= elementCount) throw new ArrayIndexOutOfBoundsException(index + " >= " + elementCount);
    }

    public synchronized E elementAt(int index) {
        below(index);
        return at(index);
    }

    public synchronized E firstElement() {
        if (elementCount == 0) throw new NoSuchElementException();
        return at(0);
    }

    public synchronized E lastElement() {
        if (elementCount == 0) throw new NoSuchElementException();
        return at(elementCount - 1);
    }

    public synchronized void setElementAt(E obj, int index) {
        below(index);
        elementData[index] = obj;
    }

    public synchronized void removeElementAt(int index) {
        below(index);
        if (index < 0) throw new ArrayIndexOutOfBoundsException(index);
        cut(index, index + 1);
        modCount++;
    }

    public synchronized void insertElementAt(E obj, int index) {
        if (index > elementCount) throw new ArrayIndexOutOfBoundsException(index + " > " + elementCount);
        modCount++;
        grow(1);
        System.arraycopy(elementData, index, elementData, index + 1, elementCount - index);
        elementData[index] = obj;
        elementCount++;
    }

    public synchronized void addElement(E obj) {
        modCount++;
        grow(1);
        elementData[elementCount++] = obj;
    }

    public synchronized boolean removeElement(Object obj) {
        modCount++;
        int at = indexOf(obj);
        if (at < 0) return false;
        removeElementAt(at);
        return true;
    }

    public synchronized void removeAllElements() {
        cut(0, elementCount);
        modCount++;
    }

    public synchronized Object[] toArray() {
        return Arrays.copyOf(elementData, elementCount);
    }

    public synchronized <T> T[] toArray(T[] a) {
        // One of the same type. The elements replace what it copies.
        T[] result = a.length < elementCount ? Arrays.copyOf(a, elementCount) : a;
        System.arraycopy(elementData, 0, result, 0, elementCount);
        if (elementCount < result.length) result[elementCount] = null;
        return result;
    }

    public synchronized E get(int index) {
        if (index >= elementCount) throw new ArrayIndexOutOfBoundsException(index);
        return at(index);
    }

    public synchronized E set(int index, E element) {
        if (index >= elementCount) throw new ArrayIndexOutOfBoundsException(index);
        E old = at(index);
        elementData[index] = element;
        return old;
    }

    public synchronized boolean add(E e) {
        addElement(e);
        return true;
    }

    public boolean remove(Object o) {
        return removeElement(o);
    }

    public void add(int index, E element) {
        insertElementAt(element, index);
    }

    public synchronized E remove(int index) {
        modCount++;
        if (index >= elementCount) throw new ArrayIndexOutOfBoundsException(index);
        E old = at(index);
        cut(index, index + 1);
        return old;
    }

    public void clear() {
        removeAllElements();
    }

    public synchronized boolean containsAll(Collection<?> c) {
        return super.containsAll(c);
    }

    public boolean addAll(Collection<? extends E> c) {
        Object[] added = c.toArray();
        modCount++;
        if (added.length == 0) return false;
        grow(added.length);
        System.arraycopy(added, 0, elementData, elementCount, added.length);
        elementCount += added.length;
        return true;
    }

    public boolean removeAll(Collection<?> c) {
        Objects.requireNonNull(c);
        return keep(e -> !c.contains(e));
    }

    public boolean retainAll(Collection<?> c) {
        Objects.requireNonNull(c);
        return keep(e -> c.contains(e));
    }

    public boolean removeIf(Predicate<? super E> filter) {
        Objects.requireNonNull(filter);
        return keep(e -> !filter.test(e));
    }

    /** Asks for all elements before it takes any out. */
    private synchronized boolean keep(Predicate<? super E> wanted) {
        int expected = modCount;
        int count = elementCount;
        boolean[] kept = new boolean[count];
        int left = 0;
        for (int i = 0; i < count; i++) {
            kept[i] = wanted.test(at(i));
            if (kept[i]) left++;
        }
        if (modCount != expected) throw new ConcurrentModificationException();
        if (left == count) return false;
        modCount++;
        int to = 0;
        for (int i = 0; i < count; i++) if (kept[i]) elementData[to++] = elementData[i];
        cut(left, count);
        return true;
    }

    public synchronized boolean addAll(int index, Collection<? extends E> c) {
        if (index < 0 || index > elementCount) throw new ArrayIndexOutOfBoundsException(index);
        Object[] added = c.toArray();
        modCount++;
        if (added.length == 0) return false;
        grow(added.length);
        System.arraycopy(elementData, index, elementData, index + added.length, elementCount - index);
        System.arraycopy(added, 0, elementData, index, added.length);
        elementCount += added.length;
        return true;
    }

    public synchronized boolean equals(Object o) {
        return super.equals(o);
    }

    public synchronized int hashCode() {
        return super.hashCode();
    }

    public synchronized String toString() {
        return super.toString();
    }

    public synchronized List<E> subList(int fromIndex, int toIndex) {
        return super.subList(fromIndex, toIndex);
    }

    protected synchronized void removeRange(int fromIndex, int toIndex) {
        modCount++;
        cut(fromIndex, toIndex);
    }

    public synchronized ListIterator<E> listIterator(int index) {
        if (index < 0 || index > elementCount) throw new IndexOutOfBoundsException("Index: " + index);
        return new ListItr(index);
    }

    public synchronized ListIterator<E> listIterator() {
        return new ListItr(0);
    }

    public synchronized Iterator<E> iterator() {
        return new Itr();
    }

    private class Itr implements Iterator<E> {
        int next;
        /** The index of the element that the last call gave, or -1. */
        int last = -1;
        int expected = modCount;

        void check() {
            if (modCount != expected) throw new ConcurrentModificationException();
        }

        public boolean hasNext() {
            return next != elementCount;
        }

        public E next() {
            check();
            if (next >= elementCount) throw new NoSuchElementException();
            last = next++;
            return at(last);
        }

        public void remove() {
            if (last < 0) throw new IllegalStateException();
            check();
            Vector.this.remove(last);
            expected = modCount;
            next = last;
            last = -1;
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            int count = elementCount;
            if (next >= count) return;
            while (next < count && modCount == expected) action.accept(at(next++));
            last = next - 1;
            check();
        }
    }

    private final class ListItr extends Itr implements ListIterator<E> {
        ListItr(int index) {
            next = index;
        }

        public boolean hasPrevious() {
            return next != 0;
        }

        public E previous() {
            check();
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
            check();
            Vector.this.set(last, e);
        }

        public void add(E e) {
            check();
            Vector.this.add(next++, e);
            expected = modCount;
            last = -1;
        }
    }

    public synchronized void forEach(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        int expected = modCount;
        int count = elementCount;
        for (int i = 0; modCount == expected && i < count; i++) action.accept(at(i));
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    public synchronized void replaceAll(UnaryOperator<E> operator) {
        Objects.requireNonNull(operator);
        int expected = modCount;
        int count = elementCount;
        for (int i = 0; modCount == expected && i < count; i++) elementData[i] = operator.apply(at(i));
        if (modCount != expected) throw new ConcurrentModificationException();
        modCount++;
    }

    @SuppressWarnings("unchecked")
    public synchronized void sort(Comparator<? super E> c) {
        int expected = modCount;
        Arrays.sort((E[]) elementData, 0, elementCount, c);
        if (modCount != expected) throw new ConcurrentModificationException();
        modCount++;
    }

    public Spliterator<E> spliterator() {
        return new Each();
    }

    private final class Each extends Spliterators.Places<E> {
        Each() {
            super(ORDERED | SIZED | SUBSIZED);
        }

        int count() {
            return elementCount;
        }

        E at(int index) {
            return elementAt(index);
        }

        int changes() {
            return modCount;
        }

        Spliterators.Places<E> again() {
            return new Each();
        }
    }

    @SuppressWarnings("unchecked")
    public synchronized Object clone() {
        try {
            Vector<E> copy = (Vector<E>) super.clone();
            copy.elementData = Arrays.copyOf(elementData, elementCount);
            copy.modCount = 0;
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        synchronized (this) {
            fields.put("capacityIncrement", capacityIncrement);
            fields.put("elementCount", elementCount);
            fields.put("elementData", elementData.clone());
        }
        s.writeFields();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = s.readFields();
        int count = fields.get("elementCount", 0);
        Object[] data = (Object[]) fields.get("elementData", null);
        if (count < 0 || data == null || count > data.length) throw new StreamCorruptedException("Inconsistent vector internals");
        elementCount = count;
        elementData = data.clone();
    }
}
