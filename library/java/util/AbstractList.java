package java.util;

public abstract class AbstractList<E> extends AbstractCollection<E> implements List<E> {
    /** Changes with the number of elements, so that iterators notice it. */
    protected transient int modCount = 0;

    protected AbstractList() {
    }

    public boolean add(E e) {
        add(size(), e);
        return true;
    }

    public abstract E get(int index);

    public E set(int index, E element) {
        throw new UnsupportedOperationException();
    }

    public void add(int index, E element) {
        throw new UnsupportedOperationException();
    }

    public E remove(int index) {
        throw new UnsupportedOperationException();
    }

    public int indexOf(Object o) {
        for (ListIterator<E> it = listIterator(); it.hasNext(); ) if (Objects.equals(o, it.next())) return it.previousIndex();
        return -1;
    }

    public int lastIndexOf(Object o) {
        for (ListIterator<E> it = listIterator(size()); it.hasPrevious(); ) if (Objects.equals(o, it.previous())) return it.nextIndex();
        return -1;
    }

    public void clear() {
        removeRange(0, size());
    }

    public boolean addAll(int index, Collection<? extends E> c) {
        checkPosition(index, size());
        boolean changed = false;
        for (E element : c) {
            add(index++, element);
            changed = true;
        }
        return changed;
    }

    public Iterator<E> iterator() {
        return new Itr(0);
    }

    public ListIterator<E> listIterator() {
        return listIterator(0);
    }

    public ListIterator<E> listIterator(int index) {
        checkPosition(index, size());
        return new ListItr(index);
    }

    public List<E> subList(int fromIndex, int toIndex) {
        checkRange(fromIndex, toIndex, size());
        return this instanceof RandomAccess ? new RandomAccessSubList<>(this, null, fromIndex, toIndex) : new SubList<>(this, null, fromIndex, toIndex);
    }

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof List)) return false;
        Iterator<E> mine = iterator();
        Iterator<?> other = ((List<?>) o).iterator();
        while (mine.hasNext() && other.hasNext()) if (!Objects.equals(mine.next(), other.next())) return false;
        return !mine.hasNext() && !other.hasNext();
    }

    public int hashCode() {
        int hash = 1;
        for (E element : this) hash = 31 * hash + (element == null ? 0 : element.hashCode());
        return hash;
    }

    protected void removeRange(int fromIndex, int toIndex) {
        ListIterator<E> it = listIterator(fromIndex);
        for (int i = fromIndex; i < toIndex; i++) {
            it.next();
            it.remove();
        }
    }

    /** The size for an iterator, which does not look for changes when it asks. */
    int count() {
        return size();
    }

    /** For a place between two elements, which can be the end. */
    static void checkPosition(int index, int size) {
        if (index < 0 || index > size) throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
    }

    static void checkRange(int fromIndex, int toIndex, int size) {
        if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex = " + fromIndex);
        if (toIndex > size) throw new IndexOutOfBoundsException("toIndex = " + toIndex);
        if (fromIndex > toIndex) throw new IllegalArgumentException("fromIndex(" + fromIndex + ") > toIndex(" + toIndex + ")");
    }

    private class Itr implements Iterator<E> {
        int next;
        /** The index of the element that the last call gave, or -1. */
        int last = -1;
        int expected = modCount;

        Itr(int next) {
            this.next = next;
        }

        public boolean hasNext() {
            return next != count();
        }

        public E next() {
            check();
            E element = at(next);
            last = next++;
            return element;
        }

        E at(int index) {
            try {
                return get(index);
            } catch (IndexOutOfBoundsException e) {
                check();
                throw new NoSuchElementException(e);
            }
        }

        public void remove() {
            if (last < 0) throw new IllegalStateException();
            check();
            try {
                AbstractList.this.remove(last);
            } catch (IndexOutOfBoundsException e) {
                throw new ConcurrentModificationException();
            }
            if (last < next) next--;
            last = -1;
            expected = modCount;
        }

        void check() {
            if (modCount != expected) throw new ConcurrentModificationException();
        }
    }

    private class ListItr extends Itr implements ListIterator<E> {
        ListItr(int next) {
            super(next);
        }

        public boolean hasPrevious() {
            return next != 0;
        }

        public E previous() {
            check();
            E element = at(next - 1);
            last = --next;
            return element;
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
            try {
                AbstractList.this.set(last, e);
            } catch (IndexOutOfBoundsException ex) {
                throw new ConcurrentModificationException();
            }
            expected = modCount;
        }

        public void add(E e) {
            check();
            try {
                AbstractList.this.add(next, e);
            } catch (IndexOutOfBoundsException ex) {
                throw new ConcurrentModificationException();
            }
            next++;
            last = -1;
            expected = modCount;
        }
    }

    /** A part of {@code list}. A part of a part changes the list itself and tells the other one. */
    static class SubList<E> extends AbstractList<E> {
        final AbstractList<E> list;
        private final SubList<E> outer;
        final int offset;
        int size;

        /** The range counts from the start of {@code outer}, if there is one. */
        SubList(AbstractList<E> list, SubList<E> outer, int fromIndex, int toIndex) {
            this.list = list;
            this.outer = outer;
            offset = (outer == null ? 0 : outer.offset) + fromIndex;
            size = toIndex - fromIndex;
            modCount = list.modCount;
        }

        public int size() {
            check();
            return size;
        }

        int count() {
            return size;
        }

        public E get(int index) {
            Objects.checkIndex(index, size);
            check();
            return list.get(offset + index);
        }

        public E set(int index, E element) {
            Objects.checkIndex(index, size);
            check();
            return list.set(offset + index, element);
        }

        public void add(int index, E element) {
            checkPosition(index, size);
            check();
            list.add(offset + index, element);
            grew(1);
        }

        public E remove(int index) {
            Objects.checkIndex(index, size);
            check();
            E old = list.remove(offset + index);
            grew(-1);
            return old;
        }

        public boolean addAll(Collection<? extends E> c) {
            return addAll(size, c);
        }

        public boolean addAll(int index, Collection<? extends E> c) {
            checkPosition(index, size);
            int count = c.size();
            if (count == 0) return false;
            check();
            list.addAll(offset + index, c);
            grew(count);
            return true;
        }

        protected void removeRange(int fromIndex, int toIndex) {
            check();
            list.removeRange(offset + fromIndex, offset + toIndex);
            grew(fromIndex - toIndex);
        }

        public Iterator<E> iterator() {
            return listIterator();
        }

        public List<E> subList(int fromIndex, int toIndex) {
            checkRange(fromIndex, toIndex, size);
            return part(fromIndex, toIndex);
        }

        List<E> part(int fromIndex, int toIndex) {
            return new SubList<>(list, this, fromIndex, toIndex);
        }

        final void check() {
            if (list.modCount != modCount) throw new ConcurrentModificationException();
        }

        final void grew(int by) {
            for (SubList<E> it = this; it != null; it = it.outer) {
                it.size += by;
                it.modCount = list.modCount;
            }
        }
    }

    static class RandomAccessSubList<E> extends SubList<E> implements RandomAccess {
        RandomAccessSubList(AbstractList<E> list, SubList<E> outer, int fromIndex, int toIndex) {
            super(list, outer, fromIndex, toIndex);
        }

        List<E> part(int fromIndex, int toIndex) {
            return new RandomAccessSubList<>(list, this, fromIndex, toIndex);
        }
    }
}
