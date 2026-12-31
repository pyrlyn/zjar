package java.util.concurrent;

import java.util.AbstractCollection;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Map;
import java.util.NavigableSet;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.TreeMap;

/**
 * The entries of a sorted map that are between two keys, or all, in one of the two directions. A thread has the lock of
 * the tree while it works there, and an iterator only knows its key. So nobody sees a change half done, and an iterator
 * goes on from its key whatever has changed.
 */
class SortedRange<K, V> extends AbstractMap<K, V> implements ConcurrentNavigableMap<K, V> {
    TreeMap<K, V> tree;
    // Null without an end.
    K low;
    K high;
    boolean withLow;
    boolean withHigh;
    boolean down;

    SortedRange() {}

    SortedRange(TreeMap<K, V> tree) {
        this(tree, null, false, null, false, false);
    }

    /** Another part of the same tree. */
    SortedRange<K, V> range(K low, boolean withLow, K high, boolean withHigh, boolean down) {
        return new SortedRange<>(tree, low, withLow, high, withHigh, down);
    }

    SortedRange(TreeMap<K, V> tree, K low, boolean withLow, K high, boolean withHigh, boolean down) {
        this.tree = tree;
        this.low = low;
        this.withLow = withLow;
        this.high = high;
        this.withHigh = withHigh;
        this.down = down;
    }

    private static void check(Object it) {
        if (it == null) throw new NullPointerException();
    }

    @SuppressWarnings("unchecked")
    private int compare(Object one, Object other) {
        Comparator<? super K> order = tree.comparator();
        return order == null ? ((Comparable<Object>) one).compareTo(other) : order.compare((K) one, (K) other);
    }

    private boolean tooLow(Object key) {
        if (low == null) return false;
        int c = compare(key, low);
        return c < 0 || c == 0 && !withLow;
    }

    private boolean tooHigh(Object key) {
        if (high == null) return false;
        int c = compare(key, high);
        return c > 0 || c == 0 && !withHigh;
    }

    private boolean has(Object key) {
        check(key);
        return !tooLow(key) && !tooHigh(key);
    }

    private void checkRange(K key) {
        if (!has(key)) throw new IllegalArgumentException("key out of range");
    }

    /** The first one after the key as the tree has it, or before that. Null for the end. */
    private Map.Entry<K, V> next(K key, boolean inclusive, boolean down) {
        Map.Entry<K, V> found;
        synchronized (tree) {
            if (tree.isEmpty()) return null;
            if (down && tooHigh(key)) found = withHigh ? tree.floorEntry(high) : tree.lowerEntry(high);
            else if (!down && tooLow(key)) found = withLow ? tree.ceilingEntry(low) : tree.higherEntry(low);
            else if (down) found = inclusive ? tree.floorEntry(key) : tree.lowerEntry(key);
            else found = inclusive ? tree.ceilingEntry(key) : tree.higherEntry(key);
        }
        return found == null || (down ? tooLow(found.getKey()) : tooHigh(found.getKey())) ? null : found;
    }

    private Map.Entry<K, V> end(boolean down) {
        K from = down ? high : low;
        if (from != null) return next(from, down ? withHigh : withLow, down);
        Map.Entry<K, V> found;
        synchronized (tree) {
            found = down ? tree.lastEntry() : tree.firstEntry();
        }
        return found == null || (down ? tooLow(found.getKey()) : tooHigh(found.getKey())) ? null : found;
    }

    private Map.Entry<K, V> poll(boolean down) {
        for (;;) {
            Map.Entry<K, V> found = end(down);
            if (found == null) return null;
            synchronized (tree) {
                V value = tree.remove(found.getKey());
                if (value != null) return value == found.getValue() ? found : new SimpleImmutableEntry<>(found.getKey(), value);
            }
        }
    }

    private static <K, V> K key(Map.Entry<K, V> e) {
        return e == null ? null : e.getKey();
    }

    private static <K, V> K keyOf(Map.Entry<K, V> e) {
        if (e == null) throw new NoSuchElementException();
        return e.getKey();
    }

    public V get(Object key) {
        if (!has(key)) return null;
        synchronized (tree) {
            return tree.isEmpty() ? null : tree.get(key);
        }
    }

    public boolean containsKey(Object key) {
        return get(key) != null;
    }

    public V getOrDefault(Object key, V defaultValue) {
        V v = get(key);
        return v == null ? defaultValue : v;
    }

    public boolean containsValue(Object value) {
        check(value);
        for (Iterator<V> all = values().iterator(); all.hasNext();) if (value.equals(all.next())) return true;
        return false;
    }

    public V put(K key, V value) {
        check(value);
        checkRange(key);
        synchronized (tree) {
            return tree.put(key, value);
        }
    }

    public V putIfAbsent(K key, V value) {
        check(value);
        checkRange(key);
        synchronized (tree) {
            return tree.putIfAbsent(key, value);
        }
    }

    public V remove(Object key) {
        if (!has(key)) return null;
        synchronized (tree) {
            return tree.isEmpty() ? null : tree.remove(key);
        }
    }

    public boolean remove(Object key, Object value) {
        if (!has(key) || value == null) return false;
        for (;;) {
            V old = get(key);
            if (old == null || !value.equals(old)) return false;
            synchronized (tree) {
                if (tree.get(key) == old) {
                    tree.remove(key);
                    return true;
                }
            }
        }
    }

    public boolean replace(K key, V oldValue, V newValue) {
        check(oldValue);
        check(newValue);
        checkRange(key);
        for (;;) {
            V old = get(key);
            if (old == null || !oldValue.equals(old)) return false;
            synchronized (tree) {
                if (tree.get(key) == old) {
                    tree.put(key, newValue);
                    return true;
                }
            }
        }
    }

    public V replace(K key, V value) {
        check(value);
        checkRange(key);
        synchronized (tree) {
            return tree.isEmpty() || tree.get(key) == null ? null : tree.put(key, value);
        }
    }

    public int size() {
        if (low == null && high == null) return tree.size();
        int n = 0;
        for (Map.Entry<K, V> e = end(false); e != null; e = next(e.getKey(), false, false)) n++;
        return n;
    }

    public boolean isEmpty() {
        return end(false) == null;
    }

    public void clear() {
        if (low == null && high == null) {
            synchronized (tree) {
                tree.clear();
            }
        } else {
            for (Map.Entry<K, V> e = end(false); e != null; e = next(e.getKey(), false, false)) remove(e.getKey());
        }
    }

    public Comparator<? super K> comparator() {
        return down ? Collections.reverseOrder(tree.comparator()) : tree.comparator();
    }

    public K firstKey() {
        return keyOf(end(down));
    }

    public K lastKey() {
        return keyOf(end(!down));
    }

    public Map.Entry<K, V> firstEntry() {
        return end(down);
    }

    public Map.Entry<K, V> lastEntry() {
        return end(!down);
    }

    public Map.Entry<K, V> pollFirstEntry() {
        return poll(down);
    }

    public Map.Entry<K, V> pollLastEntry() {
        return poll(!down);
    }

    private Map.Entry<K, V> near(K key, boolean inclusive, boolean before) {
        check(key);
        return next(key, inclusive, before != down);
    }

    public Map.Entry<K, V> lowerEntry(K key) {
        return near(key, false, true);
    }

    public Map.Entry<K, V> floorEntry(K key) {
        return near(key, true, true);
    }

    public Map.Entry<K, V> ceilingEntry(K key) {
        return near(key, true, false);
    }

    public Map.Entry<K, V> higherEntry(K key) {
        return near(key, false, false);
    }

    public K lowerKey(K key) {
        return key(lowerEntry(key));
    }

    public K floorKey(K key) {
        return key(floorEntry(key));
    }

    public K ceilingKey(K key) {
        return key(ceilingEntry(key));
    }

    public K higherKey(K key) {
        return key(higherEntry(key));
    }

    /** Without a key it keeps its own end. */
    private SortedRange<K, V> part(K from, boolean withFrom, K to, boolean withTo) {
        K low = down ? to : from, high = down ? from : to;
        boolean withLow = down ? withTo : withFrom, withHigh = down ? withFrom : withTo;
        if (low == null) {
            low = this.low;
            withLow = this.withLow;
        } else if (this.low != null) {
            int c = compare(low, this.low);
            if (c < 0 || c == 0 && !this.withLow && withLow) throw new IllegalArgumentException("key out of range");
        }
        if (high == null) {
            high = this.high;
            withHigh = this.withHigh;
        } else if (this.high != null) {
            int c = compare(high, this.high);
            if (c > 0 || c == 0 && !this.withHigh && withHigh) throw new IllegalArgumentException("key out of range");
        }
        if (low != null && high != null && compare(low, high) > 0) throw new IllegalArgumentException("inconsistent range");
        return range(low, withLow, high, withHigh, down);
    }

    public SortedRange<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
        check(fromKey);
        check(toKey);
        return part(fromKey, fromInclusive, toKey, toInclusive);
    }

    public SortedRange<K, V> headMap(K toKey, boolean inclusive) {
        check(toKey);
        return part(null, false, toKey, inclusive);
    }

    public SortedRange<K, V> tailMap(K fromKey, boolean inclusive) {
        check(fromKey);
        return part(fromKey, inclusive, null, false);
    }

    public SortedRange<K, V> subMap(K fromKey, K toKey) {
        return subMap(fromKey, true, toKey, false);
    }

    public SortedRange<K, V> headMap(K toKey) {
        return headMap(toKey, false);
    }

    public SortedRange<K, V> tailMap(K fromKey) {
        return tailMap(fromKey, true);
    }

    public SortedRange<K, V> descendingMap() {
        return range(low, withLow, high, withHigh, !down);
    }

    public NavigableSet<K> navigableKeySet() {
        return new Keys<>(this);
    }

    public NavigableSet<K> keySet() {
        return new Keys<>(this);
    }

    public NavigableSet<K> descendingKeySet() {
        return new Keys<>(descendingMap());
    }

    public Collection<V> values() {
        return new Values<>(this);
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return new Entries<>(this);
    }

    private static final int KEYS = 0, VALUES = 1, ENTRIES = 2;

    /** It has the next entry already. */
    private static final class Each<K, V, T> implements Iterator<T> {
        private final SortedRange<K, V> of;
        private final int what;
        private Map.Entry<K, V> next;
        private Map.Entry<K, V> returned;

        Each(SortedRange<K, V> of, int what) {
            this.of = of;
            this.what = what;
            next = of.end(of.down);
        }

        public boolean hasNext() {
            return next != null;
        }

        @SuppressWarnings("unchecked")
        public T next() {
            Map.Entry<K, V> e = next;
            if (e == null) throw new NoSuchElementException();
            returned = e;
            next = of.next(e.getKey(), false, of.down);
            return (T) (what == KEYS ? e.getKey() : what == VALUES ? e.getValue() : e);
        }

        public void remove() {
            if (returned == null) throw new IllegalStateException();
            of.remove(returned.getKey());
            returned = null;
        }
    }

    private static final int KNOWN = Spliterator.ORDERED | Spliterator.CONCURRENT | Spliterator.NONNULL;

    private static final class Values<K, V> extends AbstractCollection<V> {
        private final SortedRange<K, V> of;

        Values(SortedRange<K, V> of) {
            this.of = of;
        }

        public Iterator<V> iterator() {
            return new Each<>(of, VALUES);
        }

        public int size() {
            return of.size();
        }

        public boolean isEmpty() {
            return of.isEmpty();
        }

        public boolean contains(Object o) {
            return of.containsValue(o);
        }

        public void clear() {
            of.clear();
        }

        public Spliterator<V> spliterator() {
            return Spliterators.spliteratorUnknownSize(iterator(), KNOWN);
        }
    }

    private static final class Entries<K, V> extends AbstractSet<Map.Entry<K, V>> {
        private final SortedRange<K, V> of;

        Entries(SortedRange<K, V> of) {
            this.of = of;
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return new Each<>(of, ENTRIES);
        }

        public int size() {
            return of.size();
        }

        public boolean isEmpty() {
            return of.isEmpty();
        }

        public boolean contains(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
            V v = of.get(e.getKey());
            return v != null && v.equals(e.getValue());
        }

        public boolean remove(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> e = (Map.Entry<?, ?>) o;
            return of.remove(e.getKey(), e.getValue());
        }

        public void clear() {
            of.clear();
        }

        public Spliterator<Map.Entry<K, V>> spliterator() {
            return Spliterators.spliteratorUnknownSize(iterator(), KNOWN | Spliterator.DISTINCT);
        }
    }

    static final class Keys<K> extends AbstractSet<K> implements NavigableSet<K> {
        private final SortedRange<K, ?> of;

        Keys(SortedRange<K, ?> of) {
            this.of = of;
        }

        public int size() {
            return of.size();
        }

        public boolean isEmpty() {
            return of.isEmpty();
        }

        public boolean contains(Object o) {
            return of.containsKey(o);
        }

        public boolean remove(Object o) {
            return of.remove(o) != null;
        }

        public void clear() {
            of.clear();
        }

        public K lower(K e) {
            return of.lowerKey(e);
        }

        public K floor(K e) {
            return of.floorKey(e);
        }

        public K ceiling(K e) {
            return of.ceilingKey(e);
        }

        public K higher(K e) {
            return of.higherKey(e);
        }

        public Comparator<? super K> comparator() {
            return of.comparator();
        }

        public K first() {
            return of.firstKey();
        }

        public K last() {
            return of.lastKey();
        }

        public K pollFirst() {
            return key(of.pollFirstEntry());
        }

        public K pollLast() {
            return key(of.pollLastEntry());
        }

        public Iterator<K> iterator() {
            return new Each<>(of, KEYS);
        }

        public Iterator<K> descendingIterator() {
            return new Each<>(of.descendingMap(), KEYS);
        }

        public NavigableSet<K> descendingSet() {
            return new Keys<>(of.descendingMap());
        }

        public NavigableSet<K> subSet(K fromElement, boolean fromInclusive, K toElement, boolean toInclusive) {
            return new Keys<>(of.subMap(fromElement, fromInclusive, toElement, toInclusive));
        }

        public NavigableSet<K> headSet(K toElement, boolean inclusive) {
            return new Keys<>(of.headMap(toElement, inclusive));
        }

        public NavigableSet<K> tailSet(K fromElement, boolean inclusive) {
            return new Keys<>(of.tailMap(fromElement, inclusive));
        }

        public NavigableSet<K> subSet(K fromElement, K toElement) {
            return subSet(fromElement, true, toElement, false);
        }

        public NavigableSet<K> headSet(K toElement) {
            return headSet(toElement, false);
        }

        public NavigableSet<K> tailSet(K fromElement) {
            return tailSet(fromElement, true);
        }

        public Spliterator<K> spliterator() {
            return Spliterators.spliteratorUnknownSize(iterator(), KNOWN | Spliterator.DISTINCT | (comparator() == null ? Spliterator.SORTED : 0));
        }
    }
}
