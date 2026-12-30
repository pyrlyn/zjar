package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.reflect.Array;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

@SuppressWarnings({"rawtypes", "unchecked"})
public class Collections {
    public static final Set EMPTY_SET = new EmptySet<>();
    public static final List EMPTY_LIST = new EmptyList<>();
    public static final Map EMPTY_MAP = new EmptyMap<>();

    private Collections() {}

    private static UnsupportedOperationException refused() {
        return new UnsupportedOperationException();
    }

    public static <T extends Comparable<? super T>> void sort(List<T> list) {
        list.sort(null);
    }

    public static <T> void sort(List<T> list, Comparator<? super T> c) {
        list.sort(c);
    }

    public static <T> int binarySearch(List<? extends Comparable<? super T>> list, T key) {
        int low = 0;
        int high = list.size() - 1;
        while (low <= high) {
            int mid = low + high >>> 1;
            int order = list.get(mid).compareTo(key);
            if (order == 0) return mid;
            if (order < 0) low = mid + 1;
            else high = mid - 1;
        }
        return ~low;
    }

    public static <T> int binarySearch(List<? extends T> list, T key, Comparator<? super T> c) {
        if (c == null) return binarySearch((List<? extends Comparable<? super T>>) list, key);
        int low = 0;
        int high = list.size() - 1;
        while (low <= high) {
            int mid = low + high >>> 1;
            int order = c.compare(list.get(mid), key);
            if (order == 0) return mid;
            if (order < 0) low = mid + 1;
            else high = mid - 1;
        }
        return ~low;
    }

    public static void reverse(List<?> list) {
        for (int i = 0, j = list.size() - 1; i < j; i++, j--) swap(list, i, j);
    }

    public static void shuffle(List<?> list) {
        shuffle(list, new Random());
    }

    public static void shuffle(List<?> list, Random rnd) {
        for (int i = list.size(); i > 1; i--) swap(list, i - 1, rnd.nextInt(i));
    }

    public static void swap(List<?> list, int i, int j) {
        List all = list;
        all.set(i, all.set(j, all.get(i)));
    }

    public static <T> void fill(List<? super T> list, T obj) {
        for (int i = 0, size = list.size(); i < size; i++) list.set(i, obj);
    }

    public static <T> void copy(List<? super T> dest, List<? extends T> src) {
        int size = src.size();
        if (size > dest.size()) throw new IndexOutOfBoundsException("Source does not fit in dest");
        for (int i = 0; i < size; i++) dest.set(i, src.get(i));
    }

    public static <T extends Object & Comparable<? super T>> T min(Collection<? extends T> coll) {
        Iterator<? extends T> i = coll.iterator();
        T least = i.next();
        while (i.hasNext()) {
            T next = i.next();
            if (next.compareTo(least) < 0) least = next;
        }
        return least;
    }

    public static <T> T min(Collection<? extends T> coll, Comparator<? super T> comp) {
        if (comp == null) return (T) min((Collection) coll);
        Iterator<? extends T> i = coll.iterator();
        T least = i.next();
        while (i.hasNext()) {
            T next = i.next();
            if (comp.compare(next, least) < 0) least = next;
        }
        return least;
    }

    public static <T extends Object & Comparable<? super T>> T max(Collection<? extends T> coll) {
        Iterator<? extends T> i = coll.iterator();
        T most = i.next();
        while (i.hasNext()) {
            T next = i.next();
            if (next.compareTo(most) > 0) most = next;
        }
        return most;
    }

    public static <T> T max(Collection<? extends T> coll, Comparator<? super T> comp) {
        if (comp == null) return (T) max((Collection) coll);
        Iterator<? extends T> i = coll.iterator();
        T most = i.next();
        while (i.hasNext()) {
            T next = i.next();
            if (comp.compare(next, most) > 0) most = next;
        }
        return most;
    }

    public static void rotate(List<?> list, int distance) {
        int size = list.size();
        if (size == 0) return;
        int first = size - Math.floorMod(distance, size);
        if (first == size) return;
        reverse(list.subList(0, first));
        reverse(list.subList(first, size));
        reverse(list);
    }

    public static <T> boolean replaceAll(List<T> list, T oldVal, T newVal) {
        boolean found = false;
        for (int i = 0, size = list.size(); i < size; i++) {
            if (!AbstractMap.same(oldVal, list.get(i))) continue;
            list.set(i, newVal);
            found = true;
        }
        return found;
    }

    private static boolean isAt(List<?> source, int at, List<?> target) {
        for (int i = 0, size = target.size(); i < size; i++) if (!AbstractMap.same(target.get(i), source.get(at + i))) return false;
        return true;
    }

    public static int indexOfSubList(List<?> source, List<?> target) {
        for (int at = 0, last = source.size() - target.size(); at <= last; at++) if (isAt(source, at, target)) return at;
        return -1;
    }

    public static int lastIndexOfSubList(List<?> source, List<?> target) {
        for (int at = source.size() - target.size(); at >= 0; at--) if (isAt(source, at, target)) return at;
        return -1;
    }

    public static <T> Collection<T> unmodifiableCollection(Collection<? extends T> c) {
        if (c.getClass() == UnmodifiableCollection.class) return (Collection<T>) c;
        return new UnmodifiableCollection<>(c);
    }

    public static <T> Set<T> unmodifiableSet(Set<? extends T> s) {
        if (s.getClass() == UnmodifiableSet.class) return (Set<T>) s;
        return new UnmodifiableSet<>(s);
    }

    public static <T> List<T> unmodifiableList(List<? extends T> list) {
        if (list.getClass() == UnmodifiableList.class || list.getClass() == UnmodifiableRandomAccessList.class) return (List<T>) list;
        return list instanceof RandomAccess ? new UnmodifiableRandomAccessList<>(list) : new UnmodifiableList<>(list);
    }

    public static <K, V> Map<K, V> unmodifiableMap(Map<? extends K, ? extends V> m) {
        if (m.getClass() == UnmodifiableMap.class) return (Map<K, V>) m;
        return new UnmodifiableMap<>(m);
    }

    public static <T> SortedSet<T> unmodifiableSortedSet(SortedSet<T> s) {
        if (s.getClass() == UnmodifiableSortedSet.class) return s;
        return new UnmodifiableSortedSet<>(s);
    }

    public static <T> NavigableSet<T> unmodifiableNavigableSet(NavigableSet<T> s) {
        if (s.getClass() == UnmodifiableNavigableSet.class) return s;
        return new UnmodifiableNavigableSet<>(s);
    }

    @SuppressWarnings("unchecked")
    public static <K, V> SortedMap<K, V> unmodifiableSortedMap(SortedMap<K, ? extends V> m) {
        if (m.getClass() == UnmodifiableSortedMap.class) return (SortedMap<K, V>) m;
        return new UnmodifiableSortedMap<>(m);
    }

    @SuppressWarnings("unchecked")
    public static <K, V> NavigableMap<K, V> unmodifiableNavigableMap(NavigableMap<K, ? extends V> m) {
        if (m.getClass() == UnmodifiableNavigableMap.class) return (NavigableMap<K, V>) m;
        return new UnmodifiableNavigableMap<>(m);
    }

    static class UnmodifiableCollection<E> implements Collection<E>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        final Collection<? extends E> c;

        UnmodifiableCollection(Collection<? extends E> c) {
            this.c = Objects.requireNonNull(c);
        }

        @SuppressWarnings("unchecked")
        public Spliterator<E> spliterator() {
            return (Spliterator<E>) c.spliterator();
        }

        @SuppressWarnings("unchecked")
        public Stream<E> stream() {
            return (Stream<E>) c.stream();
        }

        @SuppressWarnings("unchecked")
        public Stream<E> parallelStream() {
            return (Stream<E>) c.parallelStream();
        }

        public int size() {
            return c.size();
        }

        public boolean isEmpty() {
            return c.isEmpty();
        }

        public boolean contains(Object o) {
            return c.contains(o);
        }

        public Object[] toArray() {
            return c.toArray();
        }

        public <T> T[] toArray(T[] a) {
            return c.toArray(a);
        }

        public String toString() {
            return c.toString();
        }

        public Iterator<E> iterator() {
            Iterator<? extends E> i = c.iterator();
            return new Iterator<>() {
                public boolean hasNext() {
                    return i.hasNext();
                }

                public E next() {
                    return i.next();
                }

                public void remove() {
                    throw refused();
                }

                public void forEachRemaining(Consumer<? super E> action) {
                    i.forEachRemaining(action);
                }
            };
        }

        public boolean add(E e) {
            throw refused();
        }

        public boolean remove(Object o) {
            throw refused();
        }

        public boolean containsAll(Collection<?> coll) {
            return c.containsAll(coll);
        }

        public boolean addAll(Collection<? extends E> coll) {
            throw refused();
        }

        public boolean removeAll(Collection<?> coll) {
            throw refused();
        }

        public boolean retainAll(Collection<?> coll) {
            throw refused();
        }

        public void clear() {
            throw refused();
        }

        public void forEach(Consumer<? super E> action) {
            c.forEach(action);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            throw refused();
        }
    }

    static class UnmodifiableSet<E> extends UnmodifiableCollection<E> implements Set<E> {
        private static final long serialVersionUID = 1;

        UnmodifiableSet(Set<? extends E> s) {
            super(s);
        }

        public boolean equals(Object o) {
            return o == this || c.equals(o);
        }

        public int hashCode() {
            return c.hashCode();
        }
    }

    static class UnmodifiableSortedSet<E> extends UnmodifiableSet<E> implements SortedSet<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final SortedSet<E> ss;

        UnmodifiableSortedSet(SortedSet<E> s) {
            super(s);
            ss = s;
        }

        public Comparator<? super E> comparator() {
            return ss.comparator();
        }

        public SortedSet<E> subSet(E fromElement, E toElement) {
            return new UnmodifiableSortedSet<>(ss.subSet(fromElement, toElement));
        }

        public SortedSet<E> headSet(E toElement) {
            return new UnmodifiableSortedSet<>(ss.headSet(toElement));
        }

        public SortedSet<E> tailSet(E fromElement) {
            return new UnmodifiableSortedSet<>(ss.tailSet(fromElement));
        }

        public E first() {
            return ss.first();
        }

        public E last() {
            return ss.last();
        }
    }

    static class UnmodifiableNavigableSet<E> extends UnmodifiableSortedSet<E> implements NavigableSet<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final NavigableSet<E> ns;
        static final NavigableSet<?> EMPTY = new EmptyNavigableSet<>();

        private static final class EmptyNavigableSet<E> extends UnmodifiableNavigableSet<E> {
            private static final long serialVersionUID = 1;

            EmptyNavigableSet() {
                super(new TreeSet<>());
            }

            private Object readResolve() {
                return EMPTY;
            }
        }

        UnmodifiableNavigableSet(NavigableSet<E> s) {
            super(s);
            ns = s;
        }

        public E lower(E e) {
            return ns.lower(e);
        }

        public E floor(E e) {
            return ns.floor(e);
        }

        public E ceiling(E e) {
            return ns.ceiling(e);
        }

        public E higher(E e) {
            return ns.higher(e);
        }

        public E pollFirst() {
            throw refused();
        }

        public E pollLast() {
            throw refused();
        }

        public NavigableSet<E> descendingSet() {
            return new UnmodifiableNavigableSet<>(ns.descendingSet());
        }

        public Iterator<E> descendingIterator() {
            return descendingSet().iterator();
        }

        public NavigableSet<E> subSet(E fromElement, boolean fromInclusive, E toElement, boolean toInclusive) {
            return new UnmodifiableNavigableSet<>(ns.subSet(fromElement, fromInclusive, toElement, toInclusive));
        }

        public NavigableSet<E> headSet(E toElement, boolean inclusive) {
            return new UnmodifiableNavigableSet<>(ns.headSet(toElement, inclusive));
        }

        public NavigableSet<E> tailSet(E fromElement, boolean inclusive) {
            return new UnmodifiableNavigableSet<>(ns.tailSet(fromElement, inclusive));
        }
    }

    static class UnmodifiableList<E> extends UnmodifiableCollection<E> implements List<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        final List<? extends E> list;

        UnmodifiableList(List<? extends E> list) {
            super(list);
            this.list = list;
        }

        /** What a stream has for the class below. */
        private Object readResolve() {
            return list instanceof RandomAccess ? new UnmodifiableRandomAccessList<>(list) : this;
        }

        public boolean equals(Object o) {
            return o == this || list.equals(o);
        }

        public int hashCode() {
            return list.hashCode();
        }

        public E get(int index) {
            return list.get(index);
        }

        public E set(int index, E element) {
            throw refused();
        }

        public void add(int index, E element) {
            throw refused();
        }

        public E remove(int index) {
            throw refused();
        }

        public int indexOf(Object o) {
            return list.indexOf(o);
        }

        public int lastIndexOf(Object o) {
            return list.lastIndexOf(o);
        }

        public boolean addAll(int index, Collection<? extends E> c) {
            throw refused();
        }

        public void replaceAll(UnaryOperator<E> operator) {
            throw refused();
        }

        public void sort(Comparator<? super E> c) {
            throw refused();
        }

        public ListIterator<E> listIterator() {
            return listIterator(0);
        }

        public ListIterator<E> listIterator(int index) {
            ListIterator<? extends E> i = list.listIterator(index);
            return new ListIterator<>() {
                public boolean hasNext() {
                    return i.hasNext();
                }

                public E next() {
                    return i.next();
                }

                public boolean hasPrevious() {
                    return i.hasPrevious();
                }

                public E previous() {
                    return i.previous();
                }

                public int nextIndex() {
                    return i.nextIndex();
                }

                public int previousIndex() {
                    return i.previousIndex();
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

                public void forEachRemaining(Consumer<? super E> action) {
                    i.forEachRemaining(action);
                }
            };
        }

        public List<E> subList(int fromIndex, int toIndex) {
            return new UnmodifiableList<>(list.subList(fromIndex, toIndex));
        }
    }

    static class UnmodifiableRandomAccessList<E> extends UnmodifiableList<E> implements RandomAccess {
        private static final long serialVersionUID = 1;

        UnmodifiableRandomAccessList(List<? extends E> list) {
            super(list);
        }

        private Object writeReplace() {
            return new UnmodifiableList<>(list);
        }

        public List<E> subList(int fromIndex, int toIndex) {
            return new UnmodifiableRandomAccessList<>(list.subList(fromIndex, toIndex));
        }
    }

    private static class UnmodifiableMap<K, V> implements Map<K, V>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final Map<? extends K, ? extends V> m;

        UnmodifiableMap(Map<? extends K, ? extends V> m) {
            this.m = Objects.requireNonNull(m);
        }

        public int size() {
            return m.size();
        }

        public boolean isEmpty() {
            return m.isEmpty();
        }

        public boolean containsKey(Object key) {
            return m.containsKey(key);
        }

        public boolean containsValue(Object val) {
            return m.containsValue(val);
        }

        public V get(Object key) {
            return m.get(key);
        }

        public V put(K key, V value) {
            throw refused();
        }

        public V remove(Object key) {
            throw refused();
        }

        public void putAll(Map<? extends K, ? extends V> m) {
            throw refused();
        }

        public void clear() {
            throw refused();
        }

        public Set<K> keySet() {
            return unmodifiableSet(m.keySet());
        }

        public Set<Map.Entry<K, V>> entrySet() {
            return new UnmodifiableEntrySet<>((Set) m.entrySet());
        }

        public Collection<V> values() {
            return unmodifiableCollection(m.values());
        }

        public boolean equals(Object o) {
            return o == this || m.equals(o);
        }

        public int hashCode() {
            return m.hashCode();
        }

        public String toString() {
            return m.toString();
        }

        public V getOrDefault(Object k, V defaultValue) {
            return ((Map<K, V>) m).getOrDefault(k, defaultValue);
        }

        public void forEach(BiConsumer<? super K, ? super V> action) {
            m.forEach(action);
        }

        public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
            throw refused();
        }

        public V putIfAbsent(K key, V value) {
            throw refused();
        }

        public boolean remove(Object key, Object value) {
            throw refused();
        }

        public boolean replace(K key, V oldValue, V newValue) {
            throw refused();
        }

        public V replace(K key, V value) {
            throw refused();
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
            throw refused();
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        /** Nor can its entries be changed. */
        private static final class UnmodifiableEntrySet<K, V> extends UnmodifiableSet<Map.Entry<K, V>> {
            private static final long serialVersionUID = 1;

            UnmodifiableEntrySet(Set<Map.Entry<K, V>> s) {
                super(s);
            }

            public Iterator<Map.Entry<K, V>> iterator() {
                Iterator<? extends Map.Entry<K, V>> i = c.iterator();
                return new Iterator<>() {
                    public boolean hasNext() {
                        return i.hasNext();
                    }

                    public Map.Entry<K, V> next() {
                        return new UnmodifiableEntry<>(i.next());
                    }

                    public void remove() {
                        throw refused();
                    }
                };
            }

            @SuppressWarnings("unchecked")
            public Spliterator<Map.Entry<K, V>> spliterator() {
                return new EntrySpliterator<>((Spliterator<Map.Entry<K, V>>) c.spliterator());
            }

            public Stream<Map.Entry<K, V>> stream() {
                return StreamSupport.stream(spliterator(), false);
            }

            public Stream<Map.Entry<K, V>> parallelStream() {
                return StreamSupport.stream(spliterator(), true);
            }

            private static final class EntrySpliterator<K, V> implements Spliterator<Map.Entry<K, V>> {
                private final Spliterator<Map.Entry<K, V>> s;

                EntrySpliterator(Spliterator<Map.Entry<K, V>> s) {
                    this.s = s;
                }

                public boolean tryAdvance(Consumer<? super Map.Entry<K, V>> action) {
                    Objects.requireNonNull(action);
                    return s.tryAdvance(entry -> action.accept(new UnmodifiableEntry<>(entry)));
                }

                public void forEachRemaining(Consumer<? super Map.Entry<K, V>> action) {
                    Objects.requireNonNull(action);
                    s.forEachRemaining(entry -> action.accept(new UnmodifiableEntry<>(entry)));
                }

                public Spliterator<Map.Entry<K, V>> trySplit() {
                    Spliterator<Map.Entry<K, V>> part = s.trySplit();
                    return part == null ? null : new EntrySpliterator<>(part);
                }

                public long estimateSize() {
                    return s.estimateSize();
                }

                public long getExactSizeIfKnown() {
                    return s.getExactSizeIfKnown();
                }

                public int characteristics() {
                    return s.characteristics();
                }

                public boolean hasCharacteristics(int characteristics) {
                    return s.hasCharacteristics(characteristics);
                }

                public Comparator<? super Map.Entry<K, V>> getComparator() {
                    return s.getComparator();
                }
            }

            public void forEach(Consumer<? super Map.Entry<K, V>> action) {
                Objects.requireNonNull(action);
                c.forEach(entry -> action.accept(new UnmodifiableEntry<>(entry)));
            }

            public Object[] toArray() {
                Object[] all = c.toArray();
                for (int i = 0; i < all.length; i++) all[i] = new UnmodifiableEntry<>((Map.Entry<K, V>) all[i]);
                return all;
            }

            public <T> T[] toArray(T[] a) {
                // An array of the same type that nobody else has.
                Object[] all = c.toArray(Arrays.copyOf(a, 0));
                for (int i = 0; i < all.length; i++) all[i] = new UnmodifiableEntry<>((Map.Entry<K, V>) all[i]);
                if (all.length > a.length) return (T[]) all;
                System.arraycopy(all, 0, a, 0, all.length);
                if (a.length > all.length) a[all.length] = null;
                return a;
            }
        }
    }

    static class UnmodifiableSortedMap<K, V> extends UnmodifiableMap<K, V> implements SortedMap<K, V> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final SortedMap<K, ? extends V> sm;

        UnmodifiableSortedMap(SortedMap<K, ? extends V> m) {
            super(m);
            sm = m;
        }

        public Comparator<? super K> comparator() {
            return sm.comparator();
        }

        public SortedMap<K, V> subMap(K fromKey, K toKey) {
            return new UnmodifiableSortedMap<>(sm.subMap(fromKey, toKey));
        }

        public SortedMap<K, V> headMap(K toKey) {
            return new UnmodifiableSortedMap<>(sm.headMap(toKey));
        }

        public SortedMap<K, V> tailMap(K fromKey) {
            return new UnmodifiableSortedMap<>(sm.tailMap(fromKey));
        }

        public K firstKey() {
            return sm.firstKey();
        }

        public K lastKey() {
            return sm.lastKey();
        }
    }

    static class UnmodifiableNavigableMap<K, V> extends UnmodifiableSortedMap<K, V> implements NavigableMap<K, V> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final NavigableMap<K, ? extends V> nm;
        static final NavigableMap<?, ?> EMPTY = new EmptyNavigableMap<>();

        private static final class EmptyNavigableMap<K, V> extends UnmodifiableNavigableMap<K, V> {
            private static final long serialVersionUID = 1;

            EmptyNavigableMap() {
                super(new TreeMap<>());
            }

            private Object readResolve() {
                return EMPTY;
            }
        }

        UnmodifiableNavigableMap(NavigableMap<K, ? extends V> m) {
            super(m);
            nm = m;
        }

        private static <K, V> Map.Entry<K, V> fixed(Map.Entry<K, ? extends V> entry) {
            return entry == null ? null : new UnmodifiableEntry<>(entry);
        }

        public K lowerKey(K key) {
            return nm.lowerKey(key);
        }

        public K floorKey(K key) {
            return nm.floorKey(key);
        }

        public K ceilingKey(K key) {
            return nm.ceilingKey(key);
        }

        public K higherKey(K key) {
            return nm.higherKey(key);
        }

        public Map.Entry<K, V> lowerEntry(K key) {
            return fixed(nm.lowerEntry(key));
        }

        public Map.Entry<K, V> floorEntry(K key) {
            return fixed(nm.floorEntry(key));
        }

        public Map.Entry<K, V> ceilingEntry(K key) {
            return fixed(nm.ceilingEntry(key));
        }

        public Map.Entry<K, V> higherEntry(K key) {
            return fixed(nm.higherEntry(key));
        }

        public Map.Entry<K, V> firstEntry() {
            return fixed(nm.firstEntry());
        }

        public Map.Entry<K, V> lastEntry() {
            return fixed(nm.lastEntry());
        }

        public Map.Entry<K, V> pollFirstEntry() {
            throw refused();
        }

        public Map.Entry<K, V> pollLastEntry() {
            throw refused();
        }

        public NavigableMap<K, V> descendingMap() {
            return unmodifiableNavigableMap(nm.descendingMap());
        }

        public NavigableSet<K> navigableKeySet() {
            return unmodifiableNavigableSet(nm.navigableKeySet());
        }

        public NavigableSet<K> descendingKeySet() {
            return unmodifiableNavigableSet(nm.descendingKeySet());
        }

        public NavigableMap<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
            return unmodifiableNavigableMap(nm.subMap(fromKey, fromInclusive, toKey, toInclusive));
        }

        public NavigableMap<K, V> headMap(K toKey, boolean inclusive) {
            return unmodifiableNavigableMap(nm.headMap(toKey, inclusive));
        }

        public NavigableMap<K, V> tailMap(K fromKey, boolean inclusive) {
            return unmodifiableNavigableMap(nm.tailMap(fromKey, inclusive));
        }
    }

    private static final class UnmodifiableEntry<K, V> implements Map.Entry<K, V> {
        private final Map.Entry<? extends K, ? extends V> e;

        UnmodifiableEntry(Map.Entry<? extends K, ? extends V> e) {
            this.e = Objects.requireNonNull(e);
        }

        public K getKey() {
            return e.getKey();
        }

        public V getValue() {
            return e.getValue();
        }

        public V setValue(V value) {
            throw refused();
        }

        public int hashCode() {
            return e.hashCode();
        }

        public boolean equals(Object o) {
            return o == this || AbstractMap.equalEntries(e, o);
        }

        public String toString() {
            return e.toString();
        }
    }

    public static <T> Collection<T> synchronizedCollection(Collection<T> c) {
        return new SynchronizedCollection<>(c);
    }

    public static <T> Set<T> synchronizedSet(Set<T> s) {
        return new SynchronizedSet<>(s);
    }

    public static <T> SortedSet<T> synchronizedSortedSet(SortedSet<T> s) {
        return new SynchronizedSortedSet<>(s);
    }

    public static <T> NavigableSet<T> synchronizedNavigableSet(NavigableSet<T> s) {
        return new SynchronizedNavigableSet<>(s);
    }

    public static <T> List<T> synchronizedList(List<T> list) {
        return list instanceof RandomAccess ? new SynchronizedRandomAccessList<>(list) : new SynchronizedList<>(list);
    }

    public static <K, V> Map<K, V> synchronizedMap(Map<K, V> m) {
        return new SynchronizedMap<>(m);
    }

    public static <K, V> SortedMap<K, V> synchronizedSortedMap(SortedMap<K, V> m) {
        return new SynchronizedSortedMap<>(m);
    }

    public static <K, V> NavigableMap<K, V> synchronizedNavigableMap(NavigableMap<K, V> m) {
        return new SynchronizedNavigableMap<>(m);
    }

    static class SynchronizedCollection<E> implements Collection<E>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        Collection<E> c;
        /** Null for this object, which must not refer to itself. */
        @SuppressWarnings("serial")
        private Object mutex;

        SynchronizedCollection(Collection<E> c) {
            this.c = Objects.requireNonNull(c);
            mutex = null;
        }

        SynchronizedCollection(Collection<E> c, Object mutex) {
            this.c = Objects.requireNonNull(c);
            this.mutex = Objects.requireNonNull(mutex);
        }

        private void writeObject(ObjectOutputStream s) throws IOException {
            synchronized (mutex()) {
                ObjectOutputStream.PutField fields = s.putFields();
                fields.put("c", c);
                fields.put("mutex", mutex());
                s.writeFields();
            }
        }

        @SuppressWarnings("unchecked")
        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            ObjectInputStream.GetField fields = s.readFields();
            c = (Collection<E>) fields.get("c", null);
            Object given = fields.get("mutex", null);
            mutex = given == this ? null : given;
        }

        final Object mutex() {
            return mutex == null ? this : mutex;
        }

        public int size() {
            synchronized (mutex()) {
                return c.size();
            }
        }

        public boolean isEmpty() {
            synchronized (mutex()) {
                return c.isEmpty();
            }
        }

        public boolean contains(Object o) {
            synchronized (mutex()) {
                return c.contains(o);
            }
        }

        public Object[] toArray() {
            synchronized (mutex()) {
                return c.toArray();
            }
        }

        public <T> T[] toArray(T[] a) {
            synchronized (mutex()) {
                return c.toArray(a);
            }
        }

        public boolean add(E e) {
            synchronized (mutex()) {
                return c.add(e);
            }
        }

        public boolean remove(Object o) {
            synchronized (mutex()) {
                return c.remove(o);
            }
        }

        public boolean containsAll(Collection<?> coll) {
            synchronized (mutex()) {
                return c.containsAll(coll);
            }
        }

        public boolean addAll(Collection<? extends E> coll) {
            synchronized (mutex()) {
                return c.addAll(coll);
            }
        }

        public boolean removeAll(Collection<?> coll) {
            synchronized (mutex()) {
                return c.removeAll(coll);
            }
        }

        public boolean retainAll(Collection<?> coll) {
            synchronized (mutex()) {
                return c.retainAll(coll);
            }
        }

        public void clear() {
            synchronized (mutex()) {
                c.clear();
            }
        }

        public String toString() {
            synchronized (mutex()) {
                return c.toString();
            }
        }

        public void forEach(Consumer<? super E> consumer) {
            synchronized (mutex()) {
                c.forEach(consumer);
            }
        }

        public boolean removeIf(Predicate<? super E> filter) {
            synchronized (mutex()) {
                return c.removeIf(filter);
            }
        }

        // The program locks for these itself.
        public Iterator<E> iterator() {
            return c.iterator();
        }

        public Spliterator<E> spliterator() {
            return c.spliterator();
        }

        public Stream<E> stream() {
            return c.stream();
        }

        public Stream<E> parallelStream() {
            return c.parallelStream();
        }
    }

    static class SynchronizedSet<E> extends SynchronizedCollection<E> implements Set<E> {
        private static final long serialVersionUID = 1;

        SynchronizedSet(Set<E> s) {
            super(s);
        }

        SynchronizedSet(Set<E> s, Object mutex) {
            super(s, mutex);
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            synchronized (mutex()) {
                return c.equals(o);
            }
        }

        public int hashCode() {
            synchronized (mutex()) {
                return c.hashCode();
            }
        }
    }

    static class SynchronizedSortedSet<E> extends SynchronizedSet<E> implements SortedSet<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final SortedSet<E> ss;

        SynchronizedSortedSet(SortedSet<E> s) {
            super(s);
            ss = s;
        }

        SynchronizedSortedSet(SortedSet<E> s, Object mutex) {
            super(s, mutex);
            ss = s;
        }

        public Comparator<? super E> comparator() {
            synchronized (mutex()) {
                return ss.comparator();
            }
        }

        public E first() {
            synchronized (mutex()) {
                return ss.first();
            }
        }

        public E last() {
            synchronized (mutex()) {
                return ss.last();
            }
        }

        public SortedSet<E> subSet(E fromElement, E toElement) {
            synchronized (mutex()) {
                return new SynchronizedSortedSet<>(ss.subSet(fromElement, toElement), mutex());
            }
        }

        public SortedSet<E> headSet(E toElement) {
            synchronized (mutex()) {
                return new SynchronizedSortedSet<>(ss.headSet(toElement), mutex());
            }
        }

        public SortedSet<E> tailSet(E fromElement) {
            synchronized (mutex()) {
                return new SynchronizedSortedSet<>(ss.tailSet(fromElement), mutex());
            }
        }
    }

    static class SynchronizedNavigableSet<E> extends SynchronizedSortedSet<E> implements NavigableSet<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final NavigableSet<E> ns;

        SynchronizedNavigableSet(NavigableSet<E> s) {
            super(s);
            ns = s;
        }

        SynchronizedNavigableSet(NavigableSet<E> s, Object mutex) {
            super(s, mutex);
            ns = s;
        }

        public E lower(E e) {
            synchronized (mutex()) {
                return ns.lower(e);
            }
        }

        public E floor(E e) {
            synchronized (mutex()) {
                return ns.floor(e);
            }
        }

        public E ceiling(E e) {
            synchronized (mutex()) {
                return ns.ceiling(e);
            }
        }

        public E higher(E e) {
            synchronized (mutex()) {
                return ns.higher(e);
            }
        }

        public E pollFirst() {
            synchronized (mutex()) {
                return ns.pollFirst();
            }
        }

        public E pollLast() {
            synchronized (mutex()) {
                return ns.pollLast();
            }
        }

        public NavigableSet<E> descendingSet() {
            synchronized (mutex()) {
                return new SynchronizedNavigableSet<>(ns.descendingSet(), mutex());
            }
        }

        public Iterator<E> descendingIterator() {
            synchronized (mutex()) {
                return descendingSet().iterator();
            }
        }

        public NavigableSet<E> subSet(E fromElement, E toElement) {
            return subSet(fromElement, true, toElement, false);
        }

        public NavigableSet<E> headSet(E toElement) {
            return headSet(toElement, false);
        }

        public NavigableSet<E> tailSet(E fromElement) {
            return tailSet(fromElement, true);
        }

        public NavigableSet<E> subSet(E fromElement, boolean fromInclusive, E toElement, boolean toInclusive) {
            synchronized (mutex()) {
                return new SynchronizedNavigableSet<>(ns.subSet(fromElement, fromInclusive, toElement, toInclusive), mutex());
            }
        }

        public NavigableSet<E> headSet(E toElement, boolean inclusive) {
            synchronized (mutex()) {
                return new SynchronizedNavigableSet<>(ns.headSet(toElement, inclusive), mutex());
            }
        }

        public NavigableSet<E> tailSet(E fromElement, boolean inclusive) {
            synchronized (mutex()) {
                return new SynchronizedNavigableSet<>(ns.tailSet(fromElement, inclusive), mutex());
            }
        }
    }

    static class SynchronizedList<E> extends SynchronizedCollection<E> implements List<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        final List<E> list;

        SynchronizedList(List<E> list) {
            super(list);
            this.list = list;
        }

        SynchronizedList(List<E> list, Object mutex) {
            super(list, mutex);
            this.list = list;
        }

        /** What a stream has for the class below. */
        private Object readResolve() {
            return list instanceof RandomAccess ? new SynchronizedRandomAccessList<>(list) : this;
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            synchronized (mutex()) {
                return list.equals(o);
            }
        }

        public int hashCode() {
            synchronized (mutex()) {
                return list.hashCode();
            }
        }

        public E get(int index) {
            synchronized (mutex()) {
                return list.get(index);
            }
        }

        public E set(int index, E element) {
            synchronized (mutex()) {
                return list.set(index, element);
            }
        }

        public void add(int index, E element) {
            synchronized (mutex()) {
                list.add(index, element);
            }
        }

        public E remove(int index) {
            synchronized (mutex()) {
                return list.remove(index);
            }
        }

        public int indexOf(Object o) {
            synchronized (mutex()) {
                return list.indexOf(o);
            }
        }

        public int lastIndexOf(Object o) {
            synchronized (mutex()) {
                return list.lastIndexOf(o);
            }
        }

        public boolean addAll(int index, Collection<? extends E> c) {
            synchronized (mutex()) {
                return list.addAll(index, c);
            }
        }

        public ListIterator<E> listIterator() {
            return list.listIterator();
        }

        public ListIterator<E> listIterator(int index) {
            return list.listIterator(index);
        }

        public List<E> subList(int fromIndex, int toIndex) {
            synchronized (mutex()) {
                return new SynchronizedList<>(list.subList(fromIndex, toIndex), mutex());
            }
        }

        public void replaceAll(UnaryOperator<E> operator) {
            synchronized (mutex()) {
                list.replaceAll(operator);
            }
        }

        public void sort(Comparator<? super E> c) {
            synchronized (mutex()) {
                list.sort(c);
            }
        }
    }

    static class SynchronizedRandomAccessList<E> extends SynchronizedList<E> implements RandomAccess {
        private static final long serialVersionUID = 1;

        SynchronizedRandomAccessList(List<E> list) {
            super(list);
        }

        SynchronizedRandomAccessList(List<E> list, Object mutex) {
            super(list, mutex);
        }

        private Object writeReplace() {
            return new SynchronizedList<>(list);
        }

        public List<E> subList(int fromIndex, int toIndex) {
            synchronized (mutex()) {
                return new SynchronizedRandomAccessList<>(list.subList(fromIndex, toIndex), mutex());
            }
        }
    }

    private static class SynchronizedMap<K, V> implements Map<K, V>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private Map<K, V> m;
        /** Null for this object, which must not refer to itself. */
        @SuppressWarnings("serial")
        private Object mutex;

        SynchronizedMap(Map<K, V> m) {
            this.m = Objects.requireNonNull(m);
            mutex = null;
        }

        SynchronizedMap(Map<K, V> m, Object mutex) {
            this.m = m;
            this.mutex = mutex;
        }

        private void writeObject(ObjectOutputStream s) throws IOException {
            synchronized (mutex()) {
                ObjectOutputStream.PutField fields = s.putFields();
                fields.put("m", m);
                fields.put("mutex", mutex());
                s.writeFields();
            }
        }

        @SuppressWarnings("unchecked")
        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            ObjectInputStream.GetField fields = s.readFields();
            m = (Map<K, V>) fields.get("m", null);
            Object given = fields.get("mutex", null);
            mutex = given == this ? null : given;
        }

        final Object mutex() {
            return mutex == null ? this : mutex;
        }

        public int size() {
            synchronized (mutex()) {
                return m.size();
            }
        }

        public boolean isEmpty() {
            synchronized (mutex()) {
                return m.isEmpty();
            }
        }

        public boolean containsKey(Object key) {
            synchronized (mutex()) {
                return m.containsKey(key);
            }
        }

        public boolean containsValue(Object value) {
            synchronized (mutex()) {
                return m.containsValue(value);
            }
        }

        public V get(Object key) {
            synchronized (mutex()) {
                return m.get(key);
            }
        }

        public V put(K key, V value) {
            synchronized (mutex()) {
                return m.put(key, value);
            }
        }

        public V remove(Object key) {
            synchronized (mutex()) {
                return m.remove(key);
            }
        }

        public void putAll(Map<? extends K, ? extends V> map) {
            synchronized (mutex()) {
                m.putAll(map);
            }
        }

        public void clear() {
            synchronized (mutex()) {
                m.clear();
            }
        }

        public Set<K> keySet() {
            synchronized (mutex()) {
                return new SynchronizedSet<>(m.keySet(), mutex());
            }
        }

        public Set<Map.Entry<K, V>> entrySet() {
            synchronized (mutex()) {
                return new SynchronizedSet<>(m.entrySet(), mutex());
            }
        }

        public Collection<V> values() {
            synchronized (mutex()) {
                return new SynchronizedCollection<>(m.values(), mutex());
            }
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            synchronized (mutex()) {
                return m.equals(o);
            }
        }

        public int hashCode() {
            synchronized (mutex()) {
                return m.hashCode();
            }
        }

        public String toString() {
            synchronized (mutex()) {
                return m.toString();
            }
        }

        public V getOrDefault(Object k, V defaultValue) {
            synchronized (mutex()) {
                return m.getOrDefault(k, defaultValue);
            }
        }

        public void forEach(BiConsumer<? super K, ? super V> action) {
            synchronized (mutex()) {
                m.forEach(action);
            }
        }

        public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
            synchronized (mutex()) {
                m.replaceAll(function);
            }
        }

        public V putIfAbsent(K key, V value) {
            synchronized (mutex()) {
                return m.putIfAbsent(key, value);
            }
        }

        public boolean remove(Object key, Object value) {
            synchronized (mutex()) {
                return m.remove(key, value);
            }
        }

        public boolean replace(K key, V oldValue, V newValue) {
            synchronized (mutex()) {
                return m.replace(key, oldValue, newValue);
            }
        }

        public V replace(K key, V value) {
            synchronized (mutex()) {
                return m.replace(key, value);
            }
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
            synchronized (mutex()) {
                return m.computeIfAbsent(key, mappingFunction);
            }
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            synchronized (mutex()) {
                return m.computeIfPresent(key, remappingFunction);
            }
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            synchronized (mutex()) {
                return m.compute(key, remappingFunction);
            }
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
            synchronized (mutex()) {
                return m.merge(key, value, remappingFunction);
            }
        }
    }

    static class SynchronizedSortedMap<K, V> extends SynchronizedMap<K, V> implements SortedMap<K, V> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final SortedMap<K, V> sm;

        SynchronizedSortedMap(SortedMap<K, V> m) {
            super(m);
            sm = m;
        }

        SynchronizedSortedMap(SortedMap<K, V> m, Object mutex) {
            super(m, mutex);
            sm = m;
        }

        public Comparator<? super K> comparator() {
            synchronized (mutex()) {
                return sm.comparator();
            }
        }

        public SortedMap<K, V> subMap(K fromKey, K toKey) {
            synchronized (mutex()) {
                return new SynchronizedSortedMap<>(sm.subMap(fromKey, toKey), mutex());
            }
        }

        public SortedMap<K, V> headMap(K toKey) {
            synchronized (mutex()) {
                return new SynchronizedSortedMap<>(sm.headMap(toKey), mutex());
            }
        }

        public SortedMap<K, V> tailMap(K fromKey) {
            synchronized (mutex()) {
                return new SynchronizedSortedMap<>(sm.tailMap(fromKey), mutex());
            }
        }

        public K firstKey() {
            synchronized (mutex()) {
                return sm.firstKey();
            }
        }

        public K lastKey() {
            synchronized (mutex()) {
                return sm.lastKey();
            }
        }
    }

    static class SynchronizedNavigableMap<K, V> extends SynchronizedSortedMap<K, V> implements NavigableMap<K, V> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final NavigableMap<K, V> nm;

        SynchronizedNavigableMap(NavigableMap<K, V> m) {
            super(m);
            nm = m;
        }

        SynchronizedNavigableMap(NavigableMap<K, V> m, Object mutex) {
            super(m, mutex);
            nm = m;
        }

        public Map.Entry<K, V> lowerEntry(K key) {
            synchronized (mutex()) {
                return nm.lowerEntry(key);
            }
        }

        public K lowerKey(K key) {
            synchronized (mutex()) {
                return nm.lowerKey(key);
            }
        }

        public Map.Entry<K, V> floorEntry(K key) {
            synchronized (mutex()) {
                return nm.floorEntry(key);
            }
        }

        public K floorKey(K key) {
            synchronized (mutex()) {
                return nm.floorKey(key);
            }
        }

        public Map.Entry<K, V> ceilingEntry(K key) {
            synchronized (mutex()) {
                return nm.ceilingEntry(key);
            }
        }

        public K ceilingKey(K key) {
            synchronized (mutex()) {
                return nm.ceilingKey(key);
            }
        }

        public Map.Entry<K, V> higherEntry(K key) {
            synchronized (mutex()) {
                return nm.higherEntry(key);
            }
        }

        public K higherKey(K key) {
            synchronized (mutex()) {
                return nm.higherKey(key);
            }
        }

        public Map.Entry<K, V> firstEntry() {
            synchronized (mutex()) {
                return nm.firstEntry();
            }
        }

        public Map.Entry<K, V> lastEntry() {
            synchronized (mutex()) {
                return nm.lastEntry();
            }
        }

        public Map.Entry<K, V> pollFirstEntry() {
            synchronized (mutex()) {
                return nm.pollFirstEntry();
            }
        }

        public Map.Entry<K, V> pollLastEntry() {
            synchronized (mutex()) {
                return nm.pollLastEntry();
            }
        }

        public NavigableMap<K, V> descendingMap() {
            synchronized (mutex()) {
                return new SynchronizedNavigableMap<>(nm.descendingMap(), mutex());
            }
        }

        public NavigableSet<K> keySet() {
            return navigableKeySet();
        }

        public NavigableSet<K> navigableKeySet() {
            synchronized (mutex()) {
                return new SynchronizedNavigableSet<>(nm.navigableKeySet(), mutex());
            }
        }

        public NavigableSet<K> descendingKeySet() {
            synchronized (mutex()) {
                return new SynchronizedNavigableSet<>(nm.descendingKeySet(), mutex());
            }
        }

        public SortedMap<K, V> subMap(K fromKey, K toKey) {
            return subMap(fromKey, true, toKey, false);
        }

        public SortedMap<K, V> headMap(K toKey) {
            return headMap(toKey, false);
        }

        public SortedMap<K, V> tailMap(K fromKey) {
            return tailMap(fromKey, true);
        }

        public NavigableMap<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
            synchronized (mutex()) {
                return new SynchronizedNavigableMap<>(nm.subMap(fromKey, fromInclusive, toKey, toInclusive), mutex());
            }
        }

        public NavigableMap<K, V> headMap(K toKey, boolean inclusive) {
            synchronized (mutex()) {
                return new SynchronizedNavigableMap<>(nm.headMap(toKey, inclusive), mutex());
            }
        }

        public NavigableMap<K, V> tailMap(K fromKey, boolean inclusive) {
            synchronized (mutex()) {
                return new SynchronizedNavigableMap<>(nm.tailMap(fromKey, inclusive), mutex());
            }
        }
    }

    public static <E> Collection<E> checkedCollection(Collection<E> c, Class<E> type) {
        return new CheckedCollection<>(c, type);
    }

    public static <E> Queue<E> checkedQueue(Queue<E> queue, Class<E> type) {
        return new CheckedQueue<>(queue, type);
    }

    public static <E> Set<E> checkedSet(Set<E> s, Class<E> type) {
        return new CheckedSet<>(s, type);
    }

    public static <E> SortedSet<E> checkedSortedSet(SortedSet<E> s, Class<E> type) {
        return new CheckedSortedSet<>(s, type);
    }

    public static <E> NavigableSet<E> checkedNavigableSet(NavigableSet<E> s, Class<E> type) {
        return new CheckedNavigableSet<>(s, type);
    }

    public static <E> List<E> checkedList(List<E> list, Class<E> type) {
        return list instanceof RandomAccess ? new CheckedRandomAccessList<>(list, type) : new CheckedList<>(list, type);
    }

    public static <K, V> Map<K, V> checkedMap(Map<K, V> m, Class<K> keyType, Class<V> valueType) {
        return new CheckedMap<>(m, keyType, valueType);
    }

    public static <K, V> SortedMap<K, V> checkedSortedMap(SortedMap<K, V> m, Class<K> keyType, Class<V> valueType) {
        return new CheckedSortedMap<>(m, keyType, valueType);
    }

    public static <K, V> NavigableMap<K, V> checkedNavigableMap(NavigableMap<K, V> m, Class<K> keyType, Class<V> valueType) {
        return new CheckedNavigableMap<>(m, keyType, valueType);
    }

    static class CheckedCollection<E> implements Collection<E>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        final Collection<E> c;
        final Class<E> type;
        /** There is one after the first copy, and a stream has it. */
        @SuppressWarnings("serial")
        private E[] zeroLengthElementArray;

        CheckedCollection(Collection<E> c, Class<E> type) {
            this.c = Objects.requireNonNull(c, "c");
            this.type = Objects.requireNonNull(type, "type");
        }

        final E typeCheck(Object o) {
            if (o != null && !type.isInstance(o)) throw new ClassCastException("Attempt to insert " + o.getClass() + " element into collection with element type " + type);
            return (E) o;
        }

        /** What is in the other one now, so that it cannot change after the check. */
        final Collection<E> checkedCopy(Collection<? extends E> coll) {
            if (zeroLengthElementArray == null) zeroLengthElementArray = (E[]) Array.newInstance(type, 0);
            Object[] all = coll.toArray().clone();
            for (Object o : all) typeCheck(o);
            return (Collection<E>) Arrays.asList(all);
        }

        public int size() {
            return c.size();
        }

        public boolean isEmpty() {
            return c.isEmpty();
        }

        public boolean contains(Object o) {
            return c.contains(o);
        }

        public Object[] toArray() {
            return c.toArray();
        }

        public <T> T[] toArray(T[] a) {
            return c.toArray(a);
        }

        public String toString() {
            return c.toString();
        }

        public boolean remove(Object o) {
            return c.remove(o);
        }

        public void clear() {
            c.clear();
        }

        public boolean containsAll(Collection<?> coll) {
            return c.containsAll(coll);
        }

        public boolean removeAll(Collection<?> coll) {
            return c.removeAll(coll);
        }

        public boolean retainAll(Collection<?> coll) {
            return c.retainAll(coll);
        }

        public Iterator<E> iterator() {
            Iterator<E> it = c.iterator();
            return new Iterator<>() {
                public boolean hasNext() {
                    return it.hasNext();
                }

                public E next() {
                    return it.next();
                }

                public void remove() {
                    it.remove();
                }

                public void forEachRemaining(Consumer<? super E> action) {
                    it.forEachRemaining(action);
                }
            };
        }

        public boolean add(E e) {
            return c.add(typeCheck(e));
        }

        public boolean addAll(Collection<? extends E> coll) {
            return c.addAll(checkedCopy(coll));
        }

        public void forEach(Consumer<? super E> action) {
            c.forEach(action);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            return c.removeIf(filter);
        }

        public Spliterator<E> spliterator() {
            return c.spliterator();
        }

        public Stream<E> stream() {
            return c.stream();
        }

        public Stream<E> parallelStream() {
            return c.parallelStream();
        }
    }

    static class CheckedQueue<E> extends CheckedCollection<E> implements Queue<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final Queue<E> queue;

        CheckedQueue(Queue<E> queue, Class<E> elementType) {
            super(queue, elementType);
            this.queue = queue;
        }

        public E element() {
            return queue.element();
        }

        public boolean equals(Object o) {
            return o == this || c.equals(o);
        }

        public int hashCode() {
            return c.hashCode();
        }

        public E peek() {
            return queue.peek();
        }

        public E poll() {
            return queue.poll();
        }

        public E remove() {
            return queue.remove();
        }

        public boolean offer(E e) {
            return queue.offer(typeCheck(e));
        }
    }

    static class CheckedSet<E> extends CheckedCollection<E> implements Set<E> {
        private static final long serialVersionUID = 1;

        CheckedSet(Set<E> s, Class<E> elementType) {
            super(s, elementType);
        }

        public boolean equals(Object o) {
            return o == this || c.equals(o);
        }

        public int hashCode() {
            return c.hashCode();
        }
    }

    static class CheckedSortedSet<E> extends CheckedSet<E> implements SortedSet<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final SortedSet<E> ss;

        CheckedSortedSet(SortedSet<E> s, Class<E> type) {
            super(s, type);
            ss = s;
        }

        public Comparator<? super E> comparator() {
            return ss.comparator();
        }

        public E first() {
            return ss.first();
        }

        public E last() {
            return ss.last();
        }

        public SortedSet<E> subSet(E fromElement, E toElement) {
            return new CheckedSortedSet<>(ss.subSet(fromElement, toElement), type);
        }

        public SortedSet<E> headSet(E toElement) {
            return new CheckedSortedSet<>(ss.headSet(toElement), type);
        }

        public SortedSet<E> tailSet(E fromElement) {
            return new CheckedSortedSet<>(ss.tailSet(fromElement), type);
        }
    }

    static class CheckedNavigableSet<E> extends CheckedSortedSet<E> implements NavigableSet<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final NavigableSet<E> ns;

        CheckedNavigableSet(NavigableSet<E> s, Class<E> type) {
            super(s, type);
            ns = s;
        }

        public E lower(E e) {
            return ns.lower(e);
        }

        public E floor(E e) {
            return ns.floor(e);
        }

        public E ceiling(E e) {
            return ns.ceiling(e);
        }

        public E higher(E e) {
            return ns.higher(e);
        }

        public E pollFirst() {
            return ns.pollFirst();
        }

        public E pollLast() {
            return ns.pollLast();
        }

        public NavigableSet<E> descendingSet() {
            return new CheckedNavigableSet<>(ns.descendingSet(), type);
        }

        public Iterator<E> descendingIterator() {
            return descendingSet().iterator();
        }

        public NavigableSet<E> subSet(E fromElement, E toElement) {
            return subSet(fromElement, true, toElement, false);
        }

        public NavigableSet<E> headSet(E toElement) {
            return headSet(toElement, false);
        }

        public NavigableSet<E> tailSet(E fromElement) {
            return tailSet(fromElement, true);
        }

        public NavigableSet<E> subSet(E fromElement, boolean fromInclusive, E toElement, boolean toInclusive) {
            return new CheckedNavigableSet<>(ns.subSet(fromElement, fromInclusive, toElement, toInclusive), type);
        }

        public NavigableSet<E> headSet(E toElement, boolean inclusive) {
            return new CheckedNavigableSet<>(ns.headSet(toElement, inclusive), type);
        }

        public NavigableSet<E> tailSet(E fromElement, boolean inclusive) {
            return new CheckedNavigableSet<>(ns.tailSet(fromElement, inclusive), type);
        }
    }

    static class CheckedList<E> extends CheckedCollection<E> implements List<E> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        final List<E> list;

        CheckedList(List<E> list, Class<E> type) {
            super(list, type);
            this.list = list;
        }

        public boolean equals(Object o) {
            return o == this || list.equals(o);
        }

        public int hashCode() {
            return list.hashCode();
        }

        public E get(int index) {
            return list.get(index);
        }

        public E remove(int index) {
            return list.remove(index);
        }

        public int indexOf(Object o) {
            return list.indexOf(o);
        }

        public int lastIndexOf(Object o) {
            return list.lastIndexOf(o);
        }

        public E set(int index, E element) {
            return list.set(index, typeCheck(element));
        }

        public void add(int index, E element) {
            list.add(index, typeCheck(element));
        }

        public boolean addAll(int index, Collection<? extends E> c) {
            return list.addAll(index, checkedCopy(c));
        }

        public ListIterator<E> listIterator() {
            return listIterator(0);
        }

        public ListIterator<E> listIterator(int index) {
            return new CheckedListIterator<>(this, list.listIterator(index));
        }

        public List<E> subList(int fromIndex, int toIndex) {
            return new CheckedList<>(list.subList(fromIndex, toIndex), type);
        }

        public void replaceAll(UnaryOperator<E> operator) {
            Objects.requireNonNull(operator);
            list.replaceAll(e -> typeCheck(operator.apply(e)));
        }

        public void sort(Comparator<? super E> c) {
            list.sort(c);
        }
    }

    private static final class CheckedListIterator<E> implements ListIterator<E> {
        private final CheckedList<E> list;
        private final ListIterator<E> i;

        CheckedListIterator(CheckedList<E> list, ListIterator<E> i) {
            this.list = list;
            this.i = i;
        }

        public boolean hasNext() {
            return i.hasNext();
        }

        public E next() {
            return i.next();
        }

        public boolean hasPrevious() {
            return i.hasPrevious();
        }

        public E previous() {
            return i.previous();
        }

        public int nextIndex() {
            return i.nextIndex();
        }

        public int previousIndex() {
            return i.previousIndex();
        }

        public void remove() {
            i.remove();
        }

        public void set(E e) {
            i.set(list.typeCheck(e));
        }

        public void add(E e) {
            i.add(list.typeCheck(e));
        }

        public void forEachRemaining(Consumer<? super E> action) {
            i.forEachRemaining(action);
        }
    }

    static class CheckedRandomAccessList<E> extends CheckedList<E> implements RandomAccess {
        private static final long serialVersionUID = 1;

        CheckedRandomAccessList(List<E> list, Class<E> type) {
            super(list, type);
        }

        public List<E> subList(int fromIndex, int toIndex) {
            return new CheckedRandomAccessList<>(list.subList(fromIndex, toIndex), type);
        }
    }

    private static class CheckedMap<K, V> implements Map<K, V>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final Map<K, V> m;
        final Class<K> keyType;
        final Class<V> valueType;

        CheckedMap(Map<K, V> m, Class<K> keyType, Class<V> valueType) {
            this.m = Objects.requireNonNull(m);
            this.keyType = Objects.requireNonNull(keyType);
            this.valueType = Objects.requireNonNull(valueType);
        }

        private void typeCheck(Object key, Object value) {
            if (key != null && !keyType.isInstance(key)) throw new ClassCastException("Attempt to insert " + key.getClass() + " key into map with key type " + keyType);
            checkValue(valueType, value);
        }

        static void checkValue(Class<?> valueType, Object value) {
            if (value != null && !valueType.isInstance(value)) throw new ClassCastException("Attempt to insert " + value.getClass() + " value into map with value type " + valueType);
        }

        private BiFunction<? super K, ? super V, ? extends V> typeCheck(BiFunction<? super K, ? super V, ? extends V> func) {
            Objects.requireNonNull(func);
            return (k, v) -> {
                V newValue = func.apply(k, v);
                typeCheck(k, newValue);
                return newValue;
            };
        }

        public int size() {
            return m.size();
        }

        public boolean isEmpty() {
            return m.isEmpty();
        }

        public boolean containsKey(Object key) {
            return m.containsKey(key);
        }

        public boolean containsValue(Object v) {
            return m.containsValue(v);
        }

        public V get(Object key) {
            return m.get(key);
        }

        public V remove(Object key) {
            return m.remove(key);
        }

        public void clear() {
            m.clear();
        }

        public Set<K> keySet() {
            return m.keySet();
        }

        public Collection<V> values() {
            return m.values();
        }

        public boolean equals(Object o) {
            return o == this || m.equals(o);
        }

        public int hashCode() {
            return m.hashCode();
        }

        public String toString() {
            return m.toString();
        }

        public V put(K key, V value) {
            typeCheck(key, value);
            return m.put(key, value);
        }

        public void putAll(Map<? extends K, ? extends V> t) {
            // All are checked before the first one goes in.
            Object[] entries = t.entrySet().toArray();
            List<Map.Entry<K, V>> checked = new ArrayList<>(entries.length);
            for (Object o : entries) {
                Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
                Object k = e.getKey();
                Object v = e.getValue();
                typeCheck(k, v);
                checked.add(new AbstractMap.SimpleImmutableEntry<>((K) k, (V) v));
            }
            for (Map.Entry<K, V> e : checked) m.put(e.getKey(), e.getValue());
        }

        public Set<Map.Entry<K, V>> entrySet() {
            return new CheckedEntrySet<>(m.entrySet(), valueType);
        }

        public V getOrDefault(Object key, V defaultValue) {
            return m.getOrDefault(key, defaultValue);
        }

        public void forEach(BiConsumer<? super K, ? super V> action) {
            m.forEach(action);
        }

        public boolean remove(Object key, Object value) {
            return m.remove(key, value);
        }

        public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
            m.replaceAll(typeCheck(function));
        }

        public V putIfAbsent(K key, V value) {
            typeCheck(key, value);
            return m.putIfAbsent(key, value);
        }

        public boolean replace(K key, V oldValue, V newValue) {
            typeCheck(key, newValue);
            return m.replace(key, oldValue, newValue);
        }

        public V replace(K key, V value) {
            typeCheck(key, value);
            return m.replace(key, value);
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
            Objects.requireNonNull(mappingFunction);
            return m.computeIfAbsent(key, k -> {
                V value = mappingFunction.apply(k);
                typeCheck(k, value);
                return value;
            });
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            return m.computeIfPresent(key, typeCheck(remappingFunction));
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            return m.compute(key, typeCheck(remappingFunction));
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
            Objects.requireNonNull(remappingFunction);
            return m.merge(key, value, (v1, v2) -> {
                V newValue = remappingFunction.apply(v1, v2);
                typeCheck(null, newValue);
                return newValue;
            });
        }
    }

    /** Its entries check what `setValue` gets. */
    private static final class CheckedEntrySet<K, V> implements Set<Map.Entry<K, V>> {
        private final Set<Map.Entry<K, V>> s;
        private final Class<V> valueType;

        CheckedEntrySet(Set<Map.Entry<K, V>> s, Class<V> valueType) {
            this.s = s;
            this.valueType = valueType;
        }

        private Map.Entry<K, V> checked(Map.Entry<K, V> e) {
            return new CheckedEntry<>(e, valueType);
        }

        public int size() {
            return s.size();
        }

        public boolean isEmpty() {
            return s.isEmpty();
        }

        public String toString() {
            return s.toString();
        }

        public int hashCode() {
            return s.hashCode();
        }

        public void clear() {
            s.clear();
        }

        public boolean add(Map.Entry<K, V> e) {
            throw refused();
        }

        public boolean addAll(Collection<? extends Map.Entry<K, V>> coll) {
            throw refused();
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            Iterator<Map.Entry<K, V>> i = s.iterator();
            return new Iterator<>() {
                public boolean hasNext() {
                    return i.hasNext();
                }

                public Map.Entry<K, V> next() {
                    return checked(i.next());
                }

                public void remove() {
                    i.remove();
                }

                public void forEachRemaining(Consumer<? super Map.Entry<K, V>> action) {
                    i.forEachRemaining(e -> action.accept(checked(e)));
                }
            };
        }

        public Object[] toArray() {
            Object[] all = s.toArray();
            for (int i = 0; i < all.length; i++) all[i] = checked((Map.Entry<K, V>) all[i]);
            return all;
        }

        public <T> T[] toArray(T[] a) {
            // Nobody else sees the entries before they are the checked ones.
            T[] all = s.toArray(a.length == 0 ? a : Arrays.copyOf(a, 0));
            for (int i = 0; i < all.length; i++) all[i] = (T) checked((Map.Entry<K, V>) all[i]);
            if (all.length > a.length) return all;
            System.arraycopy(all, 0, a, 0, all.length);
            if (a.length > all.length) a[all.length] = null;
            return a;
        }

        public boolean contains(Object o) {
            return o instanceof Map.Entry && s.contains(o instanceof CheckedEntry ? o : checked((Map.Entry<K, V>) o));
        }

        public boolean containsAll(Collection<?> c) {
            for (Object o : c) if (!contains(o)) return false;
            return true;
        }

        public boolean remove(Object o) {
            return o instanceof Map.Entry && s.remove(new AbstractMap.SimpleImmutableEntry<>((Map.Entry<?, ?>) o));
        }

        public boolean removeAll(Collection<?> c) {
            return batchRemove(c, false);
        }

        public boolean retainAll(Collection<?> c) {
            return batchRemove(c, true);
        }

        private boolean batchRemove(Collection<?> c, boolean complement) {
            Objects.requireNonNull(c);
            boolean modified = false;
            Iterator<Map.Entry<K, V>> it = iterator();
            while (it.hasNext()) {
                if (c.contains(it.next()) != complement) {
                    it.remove();
                    modified = true;
                }
            }
            return modified;
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            return o instanceof Set && ((Set<?>) o).size() == s.size() && containsAll((Set<?>) o);
        }
    }

    private static final class CheckedEntry<K, V> implements Map.Entry<K, V> {
        private final Map.Entry<K, V> e;
        private final Class<V> valueType;

        CheckedEntry(Map.Entry<K, V> e, Class<V> valueType) {
            this.e = Objects.requireNonNull(e);
            this.valueType = valueType;
        }

        public K getKey() {
            return e.getKey();
        }

        public V getValue() {
            return e.getValue();
        }

        public int hashCode() {
            return e.hashCode();
        }

        public String toString() {
            return e.toString();
        }

        public V setValue(V value) {
            CheckedMap.checkValue(valueType, value);
            return e.setValue(value);
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            return o instanceof Map.Entry && e.equals(new AbstractMap.SimpleImmutableEntry<>((Map.Entry<?, ?>) o));
        }
    }

    static class CheckedSortedMap<K, V> extends CheckedMap<K, V> implements SortedMap<K, V> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final SortedMap<K, V> sm;

        CheckedSortedMap(SortedMap<K, V> m, Class<K> keyType, Class<V> valueType) {
            super(m, keyType, valueType);
            sm = m;
        }

        public Comparator<? super K> comparator() {
            return sm.comparator();
        }

        public K firstKey() {
            return sm.firstKey();
        }

        public K lastKey() {
            return sm.lastKey();
        }

        public SortedMap<K, V> subMap(K fromKey, K toKey) {
            return new CheckedSortedMap<>(sm.subMap(fromKey, toKey), keyType, valueType);
        }

        public SortedMap<K, V> headMap(K toKey) {
            return new CheckedSortedMap<>(sm.headMap(toKey), keyType, valueType);
        }

        public SortedMap<K, V> tailMap(K fromKey) {
            return new CheckedSortedMap<>(sm.tailMap(fromKey), keyType, valueType);
        }
    }

    static class CheckedNavigableMap<K, V> extends CheckedSortedMap<K, V> implements NavigableMap<K, V> {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final NavigableMap<K, V> nm;

        CheckedNavigableMap(NavigableMap<K, V> m, Class<K> keyType, Class<V> valueType) {
            super(m, keyType, valueType);
            nm = m;
        }

        private Map.Entry<K, V> checked(Map.Entry<K, V> e) {
            return e == null ? null : new CheckedEntry<>(e, valueType);
        }

        public Map.Entry<K, V> lowerEntry(K key) {
            return checked(nm.lowerEntry(key));
        }

        public Map.Entry<K, V> floorEntry(K key) {
            return checked(nm.floorEntry(key));
        }

        public Map.Entry<K, V> ceilingEntry(K key) {
            return checked(nm.ceilingEntry(key));
        }

        public Map.Entry<K, V> higherEntry(K key) {
            return checked(nm.higherEntry(key));
        }

        public Map.Entry<K, V> firstEntry() {
            return checked(nm.firstEntry());
        }

        public Map.Entry<K, V> lastEntry() {
            return checked(nm.lastEntry());
        }

        public Map.Entry<K, V> pollFirstEntry() {
            return checked(nm.pollFirstEntry());
        }

        public Map.Entry<K, V> pollLastEntry() {
            return checked(nm.pollLastEntry());
        }

        public K lowerKey(K key) {
            return nm.lowerKey(key);
        }

        public K floorKey(K key) {
            return nm.floorKey(key);
        }

        public K ceilingKey(K key) {
            return nm.ceilingKey(key);
        }

        public K higherKey(K key) {
            return nm.higherKey(key);
        }

        public NavigableMap<K, V> descendingMap() {
            return new CheckedNavigableMap<>(nm.descendingMap(), keyType, valueType);
        }

        public NavigableSet<K> keySet() {
            return navigableKeySet();
        }

        public NavigableSet<K> navigableKeySet() {
            return new CheckedNavigableSet<>(nm.navigableKeySet(), keyType);
        }

        public NavigableSet<K> descendingKeySet() {
            return new CheckedNavigableSet<>(nm.descendingKeySet(), keyType);
        }

        public NavigableMap<K, V> subMap(K fromKey, K toKey) {
            return subMap(fromKey, true, toKey, false);
        }

        public NavigableMap<K, V> headMap(K toKey) {
            return headMap(toKey, false);
        }

        public NavigableMap<K, V> tailMap(K fromKey) {
            return tailMap(fromKey, true);
        }

        public NavigableMap<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
            return new CheckedNavigableMap<>(nm.subMap(fromKey, fromInclusive, toKey, toInclusive), keyType, valueType);
        }

        public NavigableMap<K, V> headMap(K toKey, boolean inclusive) {
            return new CheckedNavigableMap<>(nm.headMap(toKey, inclusive), keyType, valueType);
        }

        public NavigableMap<K, V> tailMap(K fromKey, boolean inclusive) {
            return new CheckedNavigableMap<>(nm.tailMap(fromKey, inclusive), keyType, valueType);
        }
    }

    public static <T> Iterator<T> emptyIterator() {
        return (Iterator<T>) emptyListIterator();
    }

    public static <T> ListIterator<T> emptyListIterator() {
        return new EmptyIterator<>();
    }

    public static <T> Enumeration<T> emptyEnumeration() {
        return enumeration(emptyList());
    }

    public static final <T> Set<T> emptySet() {
        return (Set<T>) EMPTY_SET;
    }

    public static <E> SortedSet<E> emptySortedSet() {
        return emptyNavigableSet();
    }

    public static <E> NavigableSet<E> emptyNavigableSet() {
        return (NavigableSet<E>) UnmodifiableNavigableSet.EMPTY;
    }

    public static final <T> List<T> emptyList() {
        return (List<T>) EMPTY_LIST;
    }

    public static final <K, V> Map<K, V> emptyMap() {
        return (Map<K, V>) EMPTY_MAP;
    }

    public static final <K, V> SortedMap<K, V> emptySortedMap() {
        return emptyNavigableMap();
    }

    public static final <K, V> NavigableMap<K, V> emptyNavigableMap() {
        return (NavigableMap<K, V>) UnmodifiableNavigableMap.EMPTY;
    }

    private static final class EmptyIterator<E> implements ListIterator<E> {
        public boolean hasNext() {
            return false;
        }

        public E next() {
            throw new NoSuchElementException();
        }

        public boolean hasPrevious() {
            return false;
        }

        public E previous() {
            throw new NoSuchElementException();
        }

        public int nextIndex() {
            return 0;
        }

        public int previousIndex() {
            return -1;
        }

        public void remove() {
            throw new IllegalStateException();
        }

        public void set(E e) {
            throw new IllegalStateException();
        }

        public void add(E e) {
            throw refused();
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
        }
    }

    private static final class EmptySet<E> extends AbstractSet<E> implements Serializable {
        private static final long serialVersionUID = 1;

        private Object readResolve() {
            return EMPTY_SET;
        }

        public Iterator<E> iterator() {
            return emptyIterator();
        }

        public Spliterator<E> spliterator() {
            return Spliterators.emptySpliterator();
        }

        public int size() {
            return 0;
        }

        public void clear() {}

        public boolean contains(Object obj) {
            return false;
        }

        public boolean containsAll(Collection<?> c) {
            return c.isEmpty();
        }

        public void forEach(Consumer<? super E> action) {
            Objects.requireNonNull(action);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            Objects.requireNonNull(filter);
            return false;
        }
    }

    private static final class EmptyList<E> extends AbstractList<E> implements RandomAccess, Serializable {
        private static final long serialVersionUID = 1;

        private Object readResolve() {
            return EMPTY_LIST;
        }

        public Iterator<E> iterator() {
            return emptyIterator();
        }

        public ListIterator<E> listIterator() {
            return emptyListIterator();
        }

        public Spliterator<E> spliterator() {
            return Spliterators.emptySpliterator();
        }

        public int size() {
            return 0;
        }

        public void clear() {}

        public boolean contains(Object obj) {
            return false;
        }

        public boolean containsAll(Collection<?> c) {
            return c.isEmpty();
        }

        public E get(int index) {
            throw new IndexOutOfBoundsException("Index: " + index);
        }

        public boolean equals(Object o) {
            return o instanceof List && ((List<?>) o).isEmpty();
        }

        public int hashCode() {
            return 1;
        }

        public boolean removeIf(Predicate<? super E> filter) {
            Objects.requireNonNull(filter);
            return false;
        }

        public void replaceAll(UnaryOperator<E> operator) {
            Objects.requireNonNull(operator);
        }

        public void sort(Comparator<? super E> c) {}

        public void forEach(Consumer<? super E> action) {
            Objects.requireNonNull(action);
        }
    }

    private static final class EmptyMap<K, V> extends AbstractMap<K, V> implements Serializable {
        private static final long serialVersionUID = 1;

        private Object readResolve() {
            return EMPTY_MAP;
        }

        public int size() {
            return 0;
        }

        public void clear() {}

        public Set<K> keySet() {
            return emptySet();
        }

        public Collection<V> values() {
            return emptySet();
        }

        public Set<Map.Entry<K, V>> entrySet() {
            return emptySet();
        }

        public void forEach(BiConsumer<? super K, ? super V> action) {
            Objects.requireNonNull(action);
        }

        public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
            Objects.requireNonNull(function);
        }

        public V putIfAbsent(K key, V value) {
            throw refused();
        }

        public boolean remove(Object key, Object value) {
            throw refused();
        }

        public boolean replace(K key, V oldValue, V newValue) {
            throw refused();
        }

        public V replace(K key, V value) {
            throw refused();
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
            throw refused();
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }
    }

    public static <T> Set<T> singleton(T o) {
        return new SingletonSet<>(o);
    }

    public static <T> List<T> singletonList(T o) {
        return new SingletonList<>(o);
    }

    public static <K, V> Map<K, V> singletonMap(K key, V value) {
        return new SingletonMap<>(key, value);
    }

    private static final class SingletonIterator<E> implements Iterator<E> {
        private final E e;
        private boolean taken;

        SingletonIterator(E e) {
            this.e = e;
        }

        public boolean hasNext() {
            return !taken;
        }

        public E next() {
            if (taken) throw new NoSuchElementException();
            taken = true;
            return e;
        }

        public void remove() {
            throw refused();
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            if (taken) return;
            taken = true;
            action.accept(e);
        }
    }

    private static <T> Spliterator<T> singletonSpliterator(T element) {
        int known = Spliterator.SIZED | Spliterator.SUBSIZED | Spliterator.IMMUTABLE | Spliterator.DISTINCT | Spliterator.ORDERED;
        return Spliterators.spliterator(new Object[] {element}, element == null ? known : known | Spliterator.NONNULL);
    }

    private static final class SingletonSet<E> extends AbstractSet<E> implements Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final E element;

        SingletonSet(E e) {
            element = e;
        }

        public Iterator<E> iterator() {
            return new SingletonIterator<>(element);
        }

        public Spliterator<E> spliterator() {
            return singletonSpliterator(element);
        }

        public int size() {
            return 1;
        }

        public boolean contains(Object o) {
            return AbstractMap.same(o, element);
        }

        public void forEach(Consumer<? super E> action) {
            action.accept(element);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            throw refused();
        }

        public int hashCode() {
            return Objects.hashCode(element);
        }
    }

    private static final class SingletonList<E> extends AbstractList<E> implements RandomAccess, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final E element;

        SingletonList(E obj) {
            element = obj;
        }

        public Iterator<E> iterator() {
            return new SingletonIterator<>(element);
        }

        public Spliterator<E> spliterator() {
            return singletonSpliterator(element);
        }

        public int size() {
            return 1;
        }

        public boolean contains(Object obj) {
            return AbstractMap.same(obj, element);
        }

        public E get(int index) {
            if (index != 0) throw new IndexOutOfBoundsException("Index: " + index + ", Size: 1");
            return element;
        }

        public void forEach(Consumer<? super E> action) {
            action.accept(element);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            throw refused();
        }

        public void replaceAll(UnaryOperator<E> operator) {
            throw refused();
        }

        public void sort(Comparator<? super E> c) {}

        public int hashCode() {
            return 31 + Objects.hashCode(element);
        }
    }

    private static final class SingletonMap<K, V> extends AbstractMap<K, V> implements Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final K k;
        @SuppressWarnings("serial")
        private final V v;

        SingletonMap(K key, V value) {
            k = key;
            v = value;
        }

        public int size() {
            return 1;
        }

        public boolean isEmpty() {
            return false;
        }

        public boolean containsKey(Object key) {
            return AbstractMap.same(key, k);
        }

        public boolean containsValue(Object value) {
            return AbstractMap.same(value, v);
        }

        public V get(Object key) {
            return AbstractMap.same(key, k) ? v : null;
        }

        public Set<K> keySet() {
            return singleton(k);
        }

        public Collection<V> values() {
            return singleton(v);
        }

        public Set<Map.Entry<K, V>> entrySet() {
            return singleton(new SimpleImmutableEntry<>(k, v));
        }

        public V getOrDefault(Object key, V defaultValue) {
            return AbstractMap.same(key, k) ? v : defaultValue;
        }

        public void forEach(BiConsumer<? super K, ? super V> action) {
            action.accept(k, v);
        }

        public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
            throw refused();
        }

        public V putIfAbsent(K key, V value) {
            throw refused();
        }

        public boolean remove(Object key, Object value) {
            throw refused();
        }

        public boolean replace(K key, V oldValue, V newValue) {
            throw refused();
        }

        public V replace(K key, V value) {
            throw refused();
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
            throw refused();
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
            throw refused();
        }

        public int hashCode() {
            return Objects.hashCode(k) ^ Objects.hashCode(v);
        }
    }

    public static <T> List<T> nCopies(int n, T o) {
        if (n < 0) throw new IllegalArgumentException("List length = " + n);
        return new CopiesList<>(n, o);
    }

    private static final class CopiesList<E> extends AbstractList<E> implements RandomAccess, Serializable {
        private static final long serialVersionUID = 1;
        private final int n;
        @SuppressWarnings("serial")
        private final E element;

        CopiesList(int n, E e) {
            this.n = n;
            element = e;
        }

        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            s.defaultReadObject();
        }

        public Stream<E> stream() {
            return IntStream.range(0, n).mapToObj(i -> element);
        }

        public Stream<E> parallelStream() {
            return IntStream.range(0, n).parallel().mapToObj(i -> element);
        }

        public Spliterator<E> spliterator() {
            return stream().spliterator();
        }

        public int size() {
            return n;
        }

        public boolean contains(Object obj) {
            return n != 0 && AbstractMap.same(obj, element);
        }

        public int indexOf(Object o) {
            return contains(o) ? 0 : -1;
        }

        public int lastIndexOf(Object o) {
            return contains(o) ? n - 1 : -1;
        }

        public E get(int index) {
            if (index < 0 || index >= n) throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + n);
            return element;
        }

        public List<E> subList(int fromIndex, int toIndex) {
            if (fromIndex < 0) throw new IndexOutOfBoundsException("fromIndex = " + fromIndex);
            if (toIndex > n) throw new IndexOutOfBoundsException("toIndex = " + toIndex);
            if (fromIndex > toIndex) throw new IllegalArgumentException("fromIndex(" + fromIndex + ") > toIndex(" + toIndex + ")");
            return new CopiesList<>(toIndex - fromIndex, element);
        }
    }

    public static <T> Comparator<T> reverseOrder() {
        return (Comparator<T>) ReverseComparator.INSTANCE;
    }

    public static <T> Comparator<T> reverseOrder(Comparator<T> cmp) {
        if (cmp == null || cmp == Comparator.<Comparable>naturalOrder()) return reverseOrder();
        if (cmp == ReverseComparator.INSTANCE) return (Comparator<T>) Comparator.<Comparable>naturalOrder();
        return cmp instanceof ReverseComparator2 ? ((ReverseComparator2<T>) cmp).cmp : new ReverseComparator2<>(cmp);
    }

    private static final class ReverseComparator implements Comparator<Comparable<Object>>, Serializable {
        private static final long serialVersionUID = 1;
        /** src/functions.zig reads it too. */
        static final Comparator INSTANCE = new ReverseComparator();

        private Object readResolve() {
            return INSTANCE;
        }

        public int compare(Comparable<Object> c1, Comparable<Object> c2) {
            return c2.compareTo(c1);
        }

        public Comparator<Comparable<Object>> reversed() {
            return (Comparator) Comparator.naturalOrder();
        }
    }

    private static final class ReverseComparator2<T> implements Comparator<T>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        final Comparator<T> cmp;

        ReverseComparator2(Comparator<T> cmp) {
            this.cmp = cmp;
        }

        public int compare(T t1, T t2) {
            return cmp.compare(t2, t1);
        }

        public boolean equals(Object o) {
            return o == this || o instanceof ReverseComparator2 && cmp.equals(((ReverseComparator2<?>) o).cmp);
        }

        public int hashCode() {
            return cmp.hashCode() ^ Integer.MIN_VALUE;
        }

        public Comparator<T> reversed() {
            return cmp;
        }
    }

    public static <T> Enumeration<T> enumeration(Collection<T> c) {
        Iterator<T> i = c.iterator();
        return new Enumeration<>() {
            public boolean hasMoreElements() {
                return i.hasNext();
            }

            public T nextElement() {
                return i.next();
            }
        };
    }

    public static <T> ArrayList<T> list(Enumeration<T> e) {
        ArrayList<T> all = new ArrayList<>();
        while (e.hasMoreElements()) all.add(e.nextElement());
        return all;
    }

    public static int frequency(Collection<?> c, Object o) {
        int count = 0;
        for (Object e : c) if (AbstractMap.same(o, e)) count++;
        return count;
    }

    /** Asks the one that should answer faster: a set, or else the longer one. */
    public static boolean disjoint(Collection<?> c1, Collection<?> c2) {
        boolean first = c1 instanceof Set || !(c2 instanceof Set) && c1.size() > c2.size();
        Collection<?> asked = first ? c1 : c2;
        for (Object e : first ? c2 : c1) if (asked.contains(e)) return false;
        return true;
    }

    public static <T> Queue<T> asLifoQueue(Deque<T> deque) {
        return new AsLIFOQueue<>(Objects.requireNonNull(deque));
    }

    private static final class AsLIFOQueue<E> extends AbstractQueue<E> implements Queue<E>, Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final Deque<E> q;

        AsLIFOQueue(Deque<E> q) {
            this.q = q;
        }

        public boolean add(E e) {
            q.addFirst(e);
            return true;
        }

        public boolean offer(E e) {
            return q.offerFirst(e);
        }

        public E poll() {
            return q.pollFirst();
        }

        public E remove() {
            return q.removeFirst();
        }

        public E peek() {
            return q.peekFirst();
        }

        public E element() {
            return q.getFirst();
        }

        public void clear() {
            q.clear();
        }

        public Spliterator<E> spliterator() {
            return q.spliterator();
        }

        public Stream<E> stream() {
            return q.stream();
        }

        public Stream<E> parallelStream() {
            return q.parallelStream();
        }

        public int size() {
            return q.size();
        }

        public boolean isEmpty() {
            return q.isEmpty();
        }

        public boolean contains(Object o) {
            return q.contains(o);
        }

        public boolean remove(Object o) {
            return q.remove(o);
        }

        public Iterator<E> iterator() {
            return q.iterator();
        }

        public Object[] toArray() {
            return q.toArray();
        }

        public <T> T[] toArray(T[] a) {
            return q.toArray(a);
        }

        public String toString() {
            return q.toString();
        }

        public boolean containsAll(Collection<?> c) {
            return q.containsAll(c);
        }

        public boolean removeAll(Collection<?> c) {
            return q.removeAll(c);
        }

        public boolean retainAll(Collection<?> c) {
            return q.retainAll(c);
        }

        public void forEach(Consumer<? super E> action) {
            q.forEach(action);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            return q.removeIf(filter);
        }
    }

    @SafeVarargs
    public static <T> boolean addAll(Collection<? super T> c, T... elements) {
        boolean changed = false;
        for (T element : elements) changed |= c.add(element);
        return changed;
    }

    public static <E> Set<E> newSetFromMap(Map<E, Boolean> map) {
        if (!map.isEmpty()) throw new IllegalArgumentException("Map is non-empty");
        return new SetFromMap<>(map);
    }

    private static final class SetFromMap<E> extends AbstractSet<E> implements Serializable {
        private static final long serialVersionUID = 1;
        @SuppressWarnings("serial")
        private final Map<E, Boolean> m;

        SetFromMap(Map<E, Boolean> map) {
            m = map;
        }

        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            s.defaultReadObject();
        }

        public void clear() {
            m.clear();
        }

        public Spliterator<E> spliterator() {
            return m.keySet().spliterator();
        }

        public Stream<E> stream() {
            return m.keySet().stream();
        }

        public Stream<E> parallelStream() {
            return m.keySet().parallelStream();
        }

        public int size() {
            return m.size();
        }

        public boolean isEmpty() {
            return m.isEmpty();
        }

        public boolean contains(Object o) {
            return m.containsKey(o);
        }

        public boolean remove(Object o) {
            return m.remove(o) != null;
        }

        public boolean add(E e) {
            return m.put(e, Boolean.TRUE) == null;
        }

        public Iterator<E> iterator() {
            return m.keySet().iterator();
        }

        public Object[] toArray() {
            return m.keySet().toArray();
        }

        public <T> T[] toArray(T[] a) {
            return m.keySet().toArray(a);
        }

        public String toString() {
            return m.keySet().toString();
        }

        public int hashCode() {
            return m.keySet().hashCode();
        }

        public boolean equals(Object o) {
            return o == this || m.keySet().equals(o);
        }

        public boolean containsAll(Collection<?> c) {
            return m.keySet().containsAll(c);
        }

        public boolean removeAll(Collection<?> c) {
            return m.keySet().removeAll(c);
        }

        public boolean retainAll(Collection<?> c) {
            return m.keySet().retainAll(c);
        }

        public void forEach(Consumer<? super E> action) {
            m.keySet().forEach(action);
        }

        public boolean removeIf(Predicate<? super E> filter) {
            return m.keySet().removeIf(filter);
        }
    }
}
