package java.util;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import jdk.internal.access.JavaUtilCollectionAccess;
import jdk.internal.access.SharedSecrets;

/** What the methods {@code of} and {@code copyOf} of List, Set and Map return. They have no null, and nothing changes them. */
class ImmutableCollections {
    private static final List<Object> EMPTY = new ListN<>(new Object[0]);

    static {
        SharedSecrets.setJavaUtilCollectionAccess(new Access());
    }

    private ImmutableCollections() {}

    private static final class Access implements JavaUtilCollectionAccess {
        @SuppressWarnings("unchecked")
        public <E> List<E> listFromTrustedArrayNullsAllowed(Object[] array) {
            return new ListN<>((E[]) array, true);
        }
    }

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
        public boolean add(E e) {
            throw refused();
        }

        public boolean addAll(Collection<? extends E> c) {
            throw refused();
        }

        public void clear() {
            throw refused();
        }

        public boolean remove(Object o) {
            throw refused();
        }

        public boolean removeAll(Collection<?> c) {
            throw refused();
        }

        public boolean removeIf(Predicate<? super E> filter) {
            throw refused();
        }

        public boolean retainAll(Collection<?> c) {
            throw refused();
        }
    }

    abstract static class AbstractImmutableList<E> extends AbstractImmutableCollection<E> implements List<E>, RandomAccess {
        public void add(int index, E element) {
            throw refused();
        }

        public boolean addAll(int index, Collection<? extends E> c) {
            throw refused();
        }

        public E remove(int index) {
            throw refused();
        }

        public void replaceAll(UnaryOperator<E> operator) {
            throw refused();
        }

        public E set(int index, E element) {
            throw refused();
        }

        public void sort(Comparator<? super E> c) {
            throw refused();
        }

        public boolean isEmpty() {
            return size() == 0;
        }

        /** Whether it can have a null, and can be asked for it. */
        boolean allowsNull() {
            return false;
        }

        public boolean contains(Object o) {
            return indexOf(o) >= 0;
        }

        public int indexOf(Object o) {
            if (!allowsNull()) Objects.requireNonNull(o);
            for (int i = 0, size = size(); i < size; i++) if (Objects.equals(o, get(i))) return i;
            return -1;
        }

        public int lastIndexOf(Object o) {
            if (!allowsNull()) Objects.requireNonNull(o);
            for (int i = size() - 1; i >= 0; i--) if (Objects.equals(o, get(i))) return i;
            return -1;
        }

        public Iterator<E> iterator() {
            return new ListItr<>(this, 0, false);
        }

        public ListIterator<E> listIterator() {
            return listIterator(0);
        }

        public ListIterator<E> listIterator(int index) {
            if (index < 0 || index > size()) throw outside(index);
            return new ListItr<>(this, index, true);
        }

        public List<E> subList(int fromIndex, int toIndex) {
            AbstractList.checkRange(fromIndex, toIndex, size());
            return new SubList<>(this, fromIndex, toIndex - fromIndex);
        }

        public Object[] toArray() {
            Object[] array = new Object[size()];
            for (int i = 0; i < array.length; i++) array[i] = get(i);
            return array;
        }

        @SuppressWarnings("unchecked")
        public <T> T[] toArray(T[] a) {
            int size = size();
            T[] array = a.length < size ? Arrays.copyOf(a, size) : a;
            for (int i = 0; i < size; i++) array[i] = (T) get(i);
            if (array.length > size) array[size] = null;
            return array;
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            if (!(o instanceof List)) return false;
            Iterator<?> others = ((List<?>) o).iterator();
            for (int i = 0, size = size(); i < size; i++) if (!others.hasNext() || !Objects.equals(get(i), others.next())) return false;
            return !others.hasNext();
        }

        public int hashCode() {
            int hash = 1;
            for (int i = 0, size = size(); i < size; i++) hash = 31 * hash + Objects.hashCode(get(i));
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

        public boolean hasNext() {
            return next != size;
        }

        public E next() {
            if (next == size) throw new NoSuchElementException();
            return list.get(next++);
        }

        public boolean hasPrevious() {
            if (!both) throw refused();
            return next != 0;
        }

        public E previous() {
            if (!both) throw refused();
            if (next == 0) throw new NoSuchElementException();
            return list.get(--next);
        }

        public int nextIndex() {
            if (!both) throw refused();
            return next;
        }

        public int previousIndex() {
            if (!both) throw refused();
            return next - 1;
        }

        public void remove() {
            throw refused();
        }

        public void set(E e) {
            throw refused();
        }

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

        boolean allowsNull() {
            return whole.allowsNull();
        }

        public E get(int index) {
            return whole.get(from + Objects.checkIndex(index, size));
        }

        public int size() {
            return size;
        }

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

        private void readObject(ObjectInputStream s) throws InvalidObjectException {
            throw new InvalidObjectException("not serial proxy");
        }

        private Object writeReplace() {
            return second == null ? new CollSer(CollSer.LIST, first) : new CollSer(CollSer.LIST, first, second);
        }

        public E get(int index) {
            if (index == 0) return first;
            if (index == 1 && second != null) return second;
            throw outside(index);
        }

        public int size() {
            return second == null ? 1 : 2;
        }

        /** The others compare the references first. */
        public int indexOf(Object o) {
            Objects.requireNonNull(o);
            if (o.equals(first)) return 0;
            return second != null && o.equals(second) ? 1 : -1;
        }

        public int lastIndexOf(Object o) {
            Objects.requireNonNull(o);
            if (second != null && o.equals(second)) return 1;
            return o.equals(first) ? 0 : -1;
        }
    }

    static final class ListN<E> extends AbstractImmutableList<E> implements Serializable {
        private static final long serialVersionUID = 1L;

        private final transient E[] elements;
        /** That of a stream. */
        private final boolean allowsNull;

        ListN(E[] elements) {
            this(elements, false);
        }

        ListN(E[] elements, boolean allowsNull) {
            this.elements = elements;
            this.allowsNull = allowsNull;
        }

        private void readObject(ObjectInputStream s) throws InvalidObjectException {
            throw new InvalidObjectException("not serial proxy");
        }

        private Object writeReplace() {
            return new CollSer(allowsNull ? CollSer.LIST_WITH_NULLS : CollSer.LIST, elements);
        }

        boolean allowsNull() {
            return allowsNull;
        }

        public E get(int index) {
            return elements[index];
        }

        public int size() {
            return elements.length;
        }
    }

    /** The order of the elements is no more than what their hash codes make it. In Java it is another one in each run. */
    static <E> Set<E> setOf(E[] elements) {
        return elements.length == 1 || elements.length == 2 ? new Set12<>(elements) : new SetN<>(elements);
    }

    /** Java has one of its own for one or two elements. */
    static final class Set12<E> extends SetN<E> {
        private static final long serialVersionUID = 1L;

        @SafeVarargs
        @SuppressWarnings("varargs")
        Set12(E... elements) {
            super(elements);
        }

        private void readObject(ObjectInputStream s) throws InvalidObjectException {
            throw new InvalidObjectException("not serial proxy");
        }

        private Object writeReplace() {
            return proxy();
        }
    }

    static class SetN<E> extends AbstractImmutableCollection<E> implements Set<E>, Serializable {
        private static final long serialVersionUID = 1L;

        private final transient Object[] table;
        private final int size;

        @SafeVarargs
        @SuppressWarnings("varargs")
        SetN(E... elements) {
            size = elements.length;
            table = new Object[size * 2 + 1];
            if (size == 1) Objects.requireNonNull(elements[0]);
            if (size == 2) {
                E e0 = elements[0];
                E e1 = elements[1];
                if (e0.equals(Objects.requireNonNull(e1))) throw new IllegalArgumentException("duplicate element: " + e0);
            }
            for (E element : elements) {
                int at = probe(element);
                if (table[at] != null) throw new IllegalArgumentException("duplicate element: " + element);
                table[at] = element;
            }
        }

        private void readObject(ObjectInputStream s) throws InvalidObjectException {
            throw new InvalidObjectException("not serial proxy");
        }

        private Object writeReplace() {
            return proxy();
        }

        final CollSer proxy() {
            return new CollSer(CollSer.SET, toArray());
        }

        public int size() {
            return size;
        }

        public boolean isEmpty() {
            return size == 0;
        }

        public boolean contains(Object o) {
            return table[probe(Objects.requireNonNull(o))] != null;
        }

        /** The place of the element, or of a null where it would be: the table has one. */
        private int probe(Object pe) {
            int at = Math.floorMod(pe.hashCode(), table.length);
            while (table[at] != null && !pe.equals(table[at])) at = at + 1 == table.length ? 0 : at + 1;
            return at;
        }

        @SuppressWarnings("unchecked")
        public Iterator<E> iterator() {
            return new TableIterator<>(table, 1) {
                E take(int at) {
                    return (E) table[at];
                }
            };
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            if (!(o instanceof Set) || ((Collection<?>) o).size() != size) return false;
            for (Object element : (Collection<?>) o) if (element == null || !contains(element)) return false;
            return true;
        }

        public int hashCode() {
            int hash = 0;
            for (Object element : table) if (element != null) hash += element.hashCode();
            return hash;
        }
    }

    abstract static class TableIterator<T> implements Iterator<T> {
        final Object[] table;
        private final int step;
        private int at;

        TableIterator(Object[] table, int step) {
            this.table = table;
            this.step = step;
            skip();
        }

        abstract T take(int at);

        private void skip() {
            while (at < table.length && table[at] == null) at += step;
        }

        public final boolean hasNext() {
            return at < table.length;
        }

        public final T next() {
            if (at >= table.length) throw new NoSuchElementException();
            T taken = take(at);
            at += step;
            skip();
            return taken;
        }
    }

    static <K, V> Map<K, V> mapOf(Object[] entries) {
        return entries.length == 2 ? new Map1<>(entries) : new MapN<>(entries);
    }

    /** Java has one of its own for one entry. */
    static final class Map1<K, V> extends MapN<K, V> {
        private static final long serialVersionUID = 1L;

        Map1(Object... entry) {
            super(entry);
        }

        private void readObject(ObjectInputStream s) throws InvalidObjectException {
            throw new InvalidObjectException("not serial proxy");
        }

        private Object writeReplace() {
            return proxy();
        }
    }

    /** A key and its value are next to each other in the table. */
    static class MapN<K, V> extends AbstractMap<K, V> implements Serializable {
        private static final long serialVersionUID = 1L;

        private final transient Object[] table;
        private final int size;

        MapN(Object... entries) {
            size = entries.length / 2;
            table = new Object[(size * 2 + 1) * 2];
            for (int i = 0; i < entries.length; i += 2) {
                Object key = Objects.requireNonNull(entries[i]);
                Object value = Objects.requireNonNull(entries[i + 1]);
                int at = probe(key);
                if (table[at] != null) throw new IllegalArgumentException("duplicate key: " + key);
                table[at] = key;
                table[at + 1] = value;
            }
        }

        private void readObject(ObjectInputStream s) throws InvalidObjectException {
            throw new InvalidObjectException("not serial proxy");
        }

        private Object writeReplace() {
            return proxy();
        }

        final CollSer proxy() {
            Object[] all = new Object[size * 2];
            int count = 0;
            for (int i = 0; i < table.length; i += 2) {
                if (table[i] == null) continue;
                all[count++] = table[i];
                all[count++] = table[i + 1];
            }
            return new CollSer(CollSer.MAP, all);
        }

        public int size() {
            return size;
        }

        public boolean isEmpty() {
            return size == 0;
        }

        @SuppressWarnings("unchecked")
        public V get(Object o) {
            return (V) table[probe(o) + 1];
        }

        private int probe(Object pk) {
            int at = Math.floorMod(pk.hashCode(), table.length / 2) * 2;
            while (table[at] != null && !pk.equals(table[at])) at = at + 2 == table.length ? 0 : at + 2;
            return at;
        }

        public boolean containsKey(Object o) {
            return table[probe(Objects.requireNonNull(o))] != null;
        }

        public boolean containsValue(Object o) {
            Objects.requireNonNull(o);
            for (int i = 1; i < table.length; i += 2) if (table[i] != null && o.equals(table[i])) return true;
            return false;
        }

        public int hashCode() {
            int hash = 0;
            for (int i = 0; i < table.length; i += 2) if (table[i] != null) hash += table[i].hashCode() ^ table[i + 1].hashCode();
            return hash;
        }

        public Set<Map.Entry<K, V>> entrySet() {
            return new AbstractSet<>() {
                public int size() {
                    return size;
                }

                @SuppressWarnings("unchecked")
                public Iterator<Map.Entry<K, V>> iterator() {
                    return new TableIterator<>(table, 2) {
                        Map.Entry<K, V> take(int at) {
                            return new KeyValueHolder<>((K) table[at], (V) table[at + 1]);
                        }
                    };
                }
            };
        }

        public V put(K key, V value) {
            throw refused();
        }

        public V putIfAbsent(K key, V value) {
            throw refused();
        }

        public void putAll(Map<? extends K, ? extends V> m) {
            throw refused();
        }

        public V remove(Object key) {
            throw refused();
        }

        public boolean remove(Object key, Object value) {
            throw refused();
        }

        public void clear() {
            throw refused();
        }

        public boolean replace(K key, V oldValue, V newValue) {
            throw refused();
        }

        public V replace(K key, V value) {
            throw refused();
        }

        public void replaceAll(BiFunction<? super K, ? super V, ? extends V> f) {
            throw refused();
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mf) {
            throw refused();
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> rf) {
            throw refused();
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> rf) {
            throw refused();
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> rf) {
            throw refused();
        }
    }
}
