package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public class CopyOnWriteArrayList<E> implements List<E>, RandomAccess, Cloneable, Serializable {
    private static final long serialVersionUID = 8673264195747942595L;

    private transient Object lock = new Object();
    /** Never changes. Who changes the list makes another one. */
    private transient Object[] array;

    public CopyOnWriteArrayList() {
        array = new Object[0];
    }

    public CopyOnWriteArrayList(Collection<? extends E> c) {
        array = copyOf(c);
    }

    public CopyOnWriteArrayList(E[] toCopyIn) {
        array = copyOf(toCopyIn);
    }

    /** Not the array that the program can still have. */
    private static Object[] copyOf(Collection<?> c) {
        if (c.getClass() == CopyOnWriteArrayList.class) return ((CopyOnWriteArrayList<?>) c).array;
        return copyOf(c.toArray());
    }

    private static Object[] copyOf(Object[] all) {
        Object[] copy = new Object[all.length];
        System.arraycopy(all, 0, copy, 0, all.length);
        return copy;
    }

    @SuppressWarnings("unchecked")
    private static <E> E at(Object[] all, int i) {
        return (E) all[i];
    }

    private static int find(Object o, Object[] all, int from, int to) {
        for (int i = from; i < to; i++) if (Objects.equals(o, all[i])) return i;
        return -1;
    }

    private static int findLast(Object o, Object[] all, int from, int to) {
        for (int i = to - 1; i >= from; i--) if (Objects.equals(o, all[i])) return i;
        return -1;
    }

    private static String outOfBounds(int index, int size) {
        return "Index: " + index + ", Size: " + size;
    }

    public int size() {
        return array.length;
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    public boolean contains(Object o) {
        return indexOf(o) >= 0;
    }

    public int indexOf(Object o) {
        Object[] all = array;
        return find(o, all, 0, all.length);
    }

    public int indexOf(E e, int index) {
        Object[] all = array;
        return find(e, all, index, all.length);
    }

    public int lastIndexOf(Object o) {
        Object[] all = array;
        return findLast(o, all, 0, all.length);
    }

    public int lastIndexOf(E e, int index) {
        return findLast(e, array, 0, index + 1);
    }

    public Object[] toArray() {
        return array.clone();
    }

    public <T> T[] toArray(T[] a) {
        Object[] all = array;
        if (a.length < all.length) a = Arrays.copyOf(a, all.length);
        System.arraycopy(all, 0, a, 0, all.length);
        if (a.length > all.length) a[all.length] = null;
        return a;
    }

    public E get(int index) {
        return at(array, index);
    }

    public E set(int index, E element) {
        synchronized (lock) {
            E old = get(index);
            if (old != element) {
                Object[] all = array.clone();
                all[index] = element;
                array = all;
            }
            return old;
        }
    }

    /** Puts these in the place of those from {@code from} to {@code to}. */
    private void splice(int from, int to, Object[] these) {
        Object[] old = array;
        Object[] all = new Object[old.length - (to - from) + these.length];
        System.arraycopy(old, 0, all, 0, from);
        System.arraycopy(these, 0, all, from, these.length);
        System.arraycopy(old, to, all, from + these.length, old.length - to);
        array = all;
    }

    public boolean add(E e) {
        synchronized (lock) {
            Object[] all = Arrays.copyOf(array, array.length + 1);
            all[all.length - 1] = e;
            array = all;
        }
        return true;
    }

    public void add(int index, E element) {
        synchronized (lock) {
            if (index > size() || index < 0) throw new IndexOutOfBoundsException(outOfBounds(index, size()));
            splice(index, index, new Object[] {element});
        }
    }

    public E remove(int index) {
        synchronized (lock) {
            E old = get(index);
            splice(index, index + 1, new Object[0]);
            return old;
        }
    }

    public boolean remove(Object o) {
        synchronized (lock) {
            int index = indexOf(o);
            if (index < 0) return false;
            remove(index);
            return true;
        }
    }

    public boolean addIfAbsent(E e) {
        synchronized (lock) {
            return indexOf(e) < 0 && add(e);
        }
    }

    public boolean containsAll(Collection<?> c) {
        Object[] all = array;
        for (Object e : c) if (find(e, all, 0, all.length) < 0) return false;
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

    public int addAllAbsent(Collection<? extends E> c) {
        Object[] all = copyOf(c);
        if (all.length == 0) return 0;
        synchronized (lock) {
            Object[] added = new Object[all.length];
            int count = 0;
            for (Object e : all) if (indexOf(e) < 0 && find(e, added, 0, count) < 0) added[count++] = e;
            if (count > 0) splice(size(), size(), Arrays.copyOf(added, count));
            return count;
        }
    }

    public void clear() {
        synchronized (lock) {
            array = new Object[0];
        }
    }

    public boolean addAll(Collection<? extends E> c) {
        Object[] all = copyOf(c);
        if (all.length == 0) return false;
        synchronized (lock) {
            splice(size(), size(), all);
        }
        return true;
    }

    public boolean addAll(int index, Collection<? extends E> c) {
        Object[] all = copyOf(c);
        synchronized (lock) {
            if (index > size() || index < 0) throw new IndexOutOfBoundsException(outOfBounds(index, size()));
            if (all.length == 0) return false;
            splice(index, index, all);
        }
        return true;
    }

    public void forEach(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        for (Object e : array) {
            @SuppressWarnings("unchecked") E element = (E) e;
            action.accept(element);
        }
    }

    public boolean removeIf(Predicate<? super E> filter) {
        Objects.requireNonNull(filter);
        synchronized (lock) {
            return removeIf(filter, 0, size());
        }
    }

    private boolean removeIf(Predicate<? super E> filter, int from, int to) {
        Object[] old = array;
        Object[] kept = new Object[to - from];
        int count = 0;
        for (int i = from; i < to; i++) if (!filter.test(at(old, i))) kept[count++] = old[i];
        if (count == kept.length) return false;
        splice(from, to, Arrays.copyOf(kept, count));
        return true;
    }

    public void replaceAll(UnaryOperator<E> operator) {
        Objects.requireNonNull(operator);
        synchronized (lock) {
            replaceAll(operator, 0, size());
        }
    }

    private void replaceAll(UnaryOperator<E> operator, int from, int to) {
        Object[] all = array.clone();
        for (int i = from; i < to; i++) all[i] = operator.apply(at(all, i));
        array = all;
    }

    public void sort(Comparator<? super E> c) {
        synchronized (lock) {
            sort(c, 0, size());
        }
    }

    @SuppressWarnings("unchecked")
    private void sort(Comparator<? super E> c, int from, int to) {
        Object[] all = array.clone();
        Arrays.sort((E[]) all, from, to, c);
        array = all;
    }

    public String toString() {
        return Arrays.toString(array);
    }

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof List)) return false;
        Iterator<?> other = ((List<?>) o).iterator();
        for (Object e : array) if (!other.hasNext() || !Objects.equals(e, other.next())) return false;
        return !other.hasNext();
    }

    public int hashCode() {
        return Arrays.hashCode(array);
    }

    public Iterator<E> iterator() {
        return new Each<>(array, 0, 0, size());
    }

    public ListIterator<E> listIterator() {
        return new Each<>(array, 0, 0, size());
    }

    public ListIterator<E> listIterator(int index) {
        Object[] all = array;
        if (index < 0 || index > all.length) throw new IndexOutOfBoundsException(outOfBounds(index, all.length));
        return new Each<>(all, index, 0, all.length);
    }

    /** Of the elements that there were. */
    private static final class Each<E> implements ListIterator<E> {
        private final Object[] all;
        private final int from;
        private final int to;
        private int next;

        Each(Object[] all, int next, int from, int to) {
            this.all = all;
            this.next = next;
            this.from = from;
            this.to = to;
        }

        public boolean hasNext() {
            return next < to;
        }

        public boolean hasPrevious() {
            return next > from;
        }

        public E next() {
            if (!hasNext()) throw new NoSuchElementException();
            return at(all, next++);
        }

        public E previous() {
            if (!hasPrevious()) throw new NoSuchElementException();
            return at(all, --next);
        }

        public int nextIndex() {
            return next - from;
        }

        public int previousIndex() {
            return next - from - 1;
        }

        public void remove() {
            throw new UnsupportedOperationException();
        }

        public void set(E e) {
            throw new UnsupportedOperationException();
        }

        public void add(E e) {
            throw new UnsupportedOperationException();
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            while (next < to) action.accept(at(all, next++));
        }
    }

    public Spliterator<E> spliterator() {
        return Spliterators.spliterator(array, Spliterator.IMMUTABLE | Spliterator.ORDERED);
    }

    public List<E> subList(int fromIndex, int toIndex) {
        synchronized (lock) {
            if (fromIndex < 0 || toIndex > size() || fromIndex > toIndex) throw new IndexOutOfBoundsException();
            return new Part(fromIndex, toIndex - fromIndex);
        }
    }

    /** Only the changes through this one itself keep it alive. */
    private final class Part extends AbstractList<E> implements RandomAccess {
        private final int offset;
        private int size;
        private Object[] expected = array;

        Part(int offset, int size) {
            this.offset = offset;
            this.size = size;
        }

        private void check() {
            if (array != expected) throw new ConcurrentModificationException();
        }

        private void check(int index, int end) {
            if (index < 0 || index >= end) throw new IndexOutOfBoundsException(outOfBounds(index, size));
        }

        private void changed(int count) {
            expected = array;
            size += count;
        }

        public int size() {
            synchronized (lock) {
                check();
                return size;
            }
        }

        public E get(int index) {
            synchronized (lock) {
                check(index, size);
                check();
                return at(expected, offset + index);
            }
        }

        public E set(int index, E element) {
            synchronized (lock) {
                check(index, size);
                check();
                E old = CopyOnWriteArrayList.this.set(offset + index, element);
                changed(0);
                return old;
            }
        }

        public void add(int index, E element) {
            synchronized (lock) {
                check();
                check(index, size + 1);
                CopyOnWriteArrayList.this.add(offset + index, element);
                changed(1);
            }
        }

        public boolean addAll(Collection<? extends E> c) {
            return addAll(size, c);
        }

        public boolean addAll(int index, Collection<? extends E> c) {
            Object[] all = copyOf(c);
            synchronized (lock) {
                check(index, size + 1);
                check();
                splice(offset + index, offset + index, all);
                changed(all.length);
                return all.length != 0;
            }
        }

        public E remove(int index) {
            synchronized (lock) {
                check(index, size);
                check();
                E old = CopyOnWriteArrayList.this.remove(offset + index);
                changed(-1);
                return old;
            }
        }

        public boolean remove(Object o) {
            synchronized (lock) {
                check();
                int index = indexOf(o);
                if (index < 0) return false;
                remove(index);
                return true;
            }
        }

        public void clear() {
            synchronized (lock) {
                check();
                splice(offset, offset + size, new Object[0]);
                changed(-size);
            }
        }

        public boolean removeIf(Predicate<? super E> filter) {
            Objects.requireNonNull(filter);
            synchronized (lock) {
                check();
                int before = array.length;
                boolean any = CopyOnWriteArrayList.this.removeIf(filter, offset, offset + size);
                changed(array.length - before);
                return any;
            }
        }

        public boolean removeAll(Collection<?> c) {
            Objects.requireNonNull(c);
            return removeIf(e -> c.contains(e));
        }

        public boolean retainAll(Collection<?> c) {
            Objects.requireNonNull(c);
            return removeIf(e -> !c.contains(e));
        }

        public void replaceAll(UnaryOperator<E> operator) {
            Objects.requireNonNull(operator);
            synchronized (lock) {
                check();
                CopyOnWriteArrayList.this.replaceAll(operator, offset, offset + size);
                changed(0);
            }
        }

        public void sort(Comparator<? super E> c) {
            synchronized (lock) {
                check();
                CopyOnWriteArrayList.this.sort(c, offset, offset + size);
                changed(0);
            }
        }

        public int indexOf(Object o) {
            synchronized (lock) {
                check();
                int index = find(o, expected, offset, offset + size);
                return index < 0 ? -1 : index - offset;
            }
        }

        public int lastIndexOf(Object o) {
            synchronized (lock) {
                check();
                int index = findLast(o, expected, offset, offset + size);
                return index < 0 ? -1 : index - offset;
            }
        }

        public boolean contains(Object o) {
            return indexOf(o) >= 0;
        }

        public Object[] toArray() {
            synchronized (lock) {
                check();
                return Arrays.copyOfRange(expected, offset, offset + size);
            }
        }

        public Iterator<E> iterator() {
            return listIterator(0);
        }

        public ListIterator<E> listIterator(int index) {
            synchronized (lock) {
                check();
                check(index, size + 1);
                return new Each<>(expected, offset + index, offset, offset + size);
            }
        }

        public Spliterator<E> spliterator() {
            synchronized (lock) {
                check();
                return Spliterators.spliterator(expected, offset, offset + size, Spliterator.IMMUTABLE | Spliterator.ORDERED);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            CopyOnWriteArrayList<E> copy = (CopyOnWriteArrayList<E>) super.clone();
            copy.lock = new Object();
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        Object[] all = array;
        s.writeInt(all.length);
        for (Object e : all) s.writeObject(e);
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        lock = new Object();
        int size = s.readInt();
        if (size < 0) throw new NegativeArraySizeException();
        Object[] all = new Object[size];
        for (int i = 0; i < size; i++) all[i] = s.readObject();
        array = all;
    }
}
