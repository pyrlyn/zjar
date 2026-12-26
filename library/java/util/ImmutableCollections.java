package java.util;

import java.io.Serializable;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/** The lists that List.of and List.copyOf return. They have no null, and nothing changes them. */
class ImmutableCollections {
    private static final List<Object> EMPTY = new ListN<>(new Object[0]);

    private ImmutableCollections() {}

    @SuppressWarnings("unchecked")
    static <E> List<E> empty() {
        return (List<E>) EMPTY;
    }

    /** Keeps the array, so nobody else may have it. */
    @SafeVarargs
    @SuppressWarnings("varargs")
    static <E> List<E> of(E... elements) {
        for (E element : elements) Objects.requireNonNull(element);
        return new ListN<>(elements);
    }

    /** Takes the elements of an array that others have. */
    @SuppressWarnings("unchecked")
    static <E> List<E> copyOf(Object[] elements) {
        switch (elements.length) {
            case 0:
                return empty();
            case 1:
                return new List12<>((E) elements[0]);
            case 2:
                return new List12<>((E) elements[0], (E) elements[1]);
            default:
                Object[] copy = new Object[elements.length];
                for (int i = 0; i < copy.length; i++) copy[i] = Objects.requireNonNull(elements[i]);
                return new ListN<>((E[]) copy);
        }
    }

    static UnsupportedOperationException refused() {
        return new UnsupportedOperationException();
    }

    abstract static class AbstractImmutableCollection<E> extends AbstractCollection<E> {
        @Override
        public boolean add(E e) {
            throw refused();
        }

        @Override
        public boolean addAll(Collection<? extends E> c) {
            throw refused();
        }

        @Override
        public void clear() {
            throw refused();
        }

        @Override
        public boolean remove(Object o) {
            throw refused();
        }

        @Override
        public boolean removeAll(Collection<?> c) {
            throw refused();
        }

        @Override
        public boolean removeIf(Predicate<? super E> filter) {
            throw refused();
        }

        @Override
        public boolean retainAll(Collection<?> c) {
            throw refused();
        }
    }

    abstract static class AbstractImmutableList<E> extends AbstractImmutableCollection<E> implements List<E>, RandomAccess {
        @Override
        public void add(int index, E element) {
            throw refused();
        }

        @Override
        public boolean addAll(int index, Collection<? extends E> c) {
            throw refused();
        }

        @Override
        public E remove(int index) {
            throw refused();
        }

        @Override
        public void replaceAll(UnaryOperator<E> operator) {
            throw refused();
        }

        @Override
        public E set(int index, E element) {
            throw refused();
        }

        @Override
        public void sort(Comparator<? super E> c) {
            throw refused();
        }

        @Override
        public boolean isEmpty() {
            return size() == 0;
        }

        @Override
        public boolean contains(Object o) {
            return indexOf(o) >= 0;
        }

        @Override
        public int indexOf(Object o) {
            Objects.requireNonNull(o);
            for (int i = 0, size = size(); i < size; i++) if (o.equals(get(i))) return i;
            return -1;
        }

        @Override
        public int lastIndexOf(Object o) {
            Objects.requireNonNull(o);
            for (int i = size() - 1; i >= 0; i--) if (o.equals(get(i))) return i;
            return -1;
        }

        @Override
        public Iterator<E> iterator() {
            return new ListItr<>(this, 0, false);
        }

        @Override
        public ListIterator<E> listIterator() {
            return listIterator(0);
        }

        @Override
        public ListIterator<E> listIterator(int index) {
            if (index < 0 || index > size()) throw outside(index);
            return new ListItr<>(this, index, true);
        }

        @Override
        public List<E> subList(int fromIndex, int toIndex) {
            AbstractList.checkRange(fromIndex, toIndex, size());
            return new SubList<>(this, fromIndex, toIndex - fromIndex);
        }

        @Override
        public Object[] toArray() {
            Object[] array = new Object[size()];
            for (int i = 0; i < array.length; i++) array[i] = get(i);
            return array;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T[] toArray(T[] a) {
            int size = size();
            T[] array = a.length < size ? Arrays.copyOf(a, size) : a;
            for (int i = 0; i < size; i++) array[i] = (T) get(i);
            if (array.length > size) array[size] = null;
            return array;
        }

        @Override
        public boolean equals(Object o) {
            if (o == this) return true;
            if (!(o instanceof List)) return false;
            Iterator<?> others = ((List<?>) o).iterator();
            for (int i = 0, size = size(); i < size; i++) if (!others.hasNext() || !Objects.equals(get(i), others.next())) return false;
            return !others.hasNext();
        }

        @Override
        public int hashCode() {
            int hash = 1;
            for (int i = 0, size = size(); i < size; i++) hash = 31 * hash + get(i).hashCode();
            return hash;
        }

        IndexOutOfBoundsException outside(int index) {
            return new IndexOutOfBoundsException("Index: " + index + " Size: " + size());
        }
    }

    static final class ListItr<E> implements ListIterator<E> {
        private final List<E> list;
        private final int size;
        /** Whether it is from listIterator(). The one from iterator() goes forward only. */
        private final boolean both;
        private int next;

        ListItr(List<E> list, int next, boolean both) {
            this.list = list;
            this.size = list.size();
            this.next = next;
            this.both = both;
        }

        @Override
        public boolean hasNext() {
            return next != size;
        }

        @Override
        public E next() {
            if (next == size) throw new NoSuchElementException();
            return list.get(next++);
        }

        @Override
        public boolean hasPrevious() {
            if (!both) throw refused();
            return next != 0;
        }

        @Override
        public E previous() {
            if (!both) throw refused();
            if (next == 0) throw new NoSuchElementException();
            return list.get(--next);
        }

        @Override
        public int nextIndex() {
            if (!both) throw refused();
            return next;
        }

        @Override
        public int previousIndex() {
            if (!both) throw refused();
            return next - 1;
        }

        @Override
        public void remove() {
            throw refused();
        }

        @Override
        public void set(E e) {
            throw refused();
        }

        @Override
        public void add(E e) {
            throw refused();
        }
    }

    /** A part of another list, never of a part. */
    static final class SubList<E> extends AbstractImmutableList<E> {
        private final AbstractImmutableList<E> whole;
        private final int from;
        private final int size;

        SubList(AbstractImmutableList<E> whole, int from, int size) {
            this.whole = whole;
            this.from = from;
            this.size = size;
        }

        @Override
        public E get(int index) {
            return whole.get(from + Objects.checkIndex(index, size));
        }

        @Override
        public int size() {
            return size;
        }

        @Override
        public List<E> subList(int fromIndex, int toIndex) {
            AbstractList.checkRange(fromIndex, toIndex, size);
            return new SubList<>(whole, from + fromIndex, toIndex - fromIndex);
        }
    }

    static final class List12<E> extends AbstractImmutableList<E> implements Serializable {
        private static final long serialVersionUID = 1L;

        private final transient E first;
        /** Null if there is one element. */
        private final transient E second;

        List12(E first) {
            this.first = Objects.requireNonNull(first);
            second = null;
        }

        List12(E first, E second) {
            this.first = Objects.requireNonNull(first);
            this.second = Objects.requireNonNull(second);
        }

        @Override
        public E get(int index) {
            if (index == 0) return first;
            if (index == 1 && second != null) return second;
            throw outside(index);
        }

        @Override
        public int size() {
            return second == null ? 1 : 2;
        }
    }

    static final class ListN<E> extends AbstractImmutableList<E> implements Serializable {
        private static final long serialVersionUID = 1L;

        private final transient E[] elements;

        ListN(E[] elements) {
            this.elements = elements;
        }

        @Override
        public E get(int index) {
            return elements[index];
        }

        @Override
        public int size() {
            return elements.length;
        }
    }
}
