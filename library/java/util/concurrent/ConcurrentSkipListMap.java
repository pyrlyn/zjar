package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.AbstractMap;
import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.NavigableSet;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import sun.util.resources.Texts;

/** A tree with a lock, as one thread at a time runs code of the program. */
public class ConcurrentSkipListMap<K, V> extends AbstractMap<K, V> implements ConcurrentNavigableMap<K, V>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;

    private final Comparator<? super K> comparator;
    private transient SortedRange<K, V> all;

    public ConcurrentSkipListMap() {
        this((Comparator<? super K>) null);
    }

    public ConcurrentSkipListMap(Comparator<? super K> comparator) {
        this.comparator = comparator;
        all = new SortedRange<>(new TreeMap<>(comparator));
    }

    public ConcurrentSkipListMap(Map<? extends K, ? extends V> m) {
        this((Comparator<? super K>) null);
        putAll(m);
    }

    public ConcurrentSkipListMap(SortedMap<K, ? extends V> m) {
        this(m.comparator());
        putAll(m);
    }

    public ConcurrentSkipListMap<K, V> clone() {
        ConcurrentSkipListMap<K, V> copy = new ConcurrentSkipListMap<>(comparator());
        copy.putAll(this);
        return copy;
    }

    private SubMap<K, V> whole() {
        return new SubMap<>(this, null, false, null, false, false);
    }

    public boolean containsKey(Object key) {
        return all.containsKey(key);
    }

    public V get(Object key) {
        return all.get(key);
    }

    public V getOrDefault(Object key, V defaultValue) {
        return all.getOrDefault(key, defaultValue);
    }

    public V put(K key, V value) {
        return all.put(key, value);
    }

    public V remove(Object key) {
        return all.remove(key);
    }

    public boolean containsValue(Object value) {
        return all.containsValue(value);
    }

    public int size() {
        return all.size();
    }

    public boolean isEmpty() {
        return all.isEmpty();
    }

    public void clear() {
        all.clear();
    }

    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        return all.computeIfAbsent(key, mappingFunction);
    }

    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        return all.computeIfPresent(key, remappingFunction);
    }

    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        return all.compute(key, remappingFunction);
    }

    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        return all.merge(key, value, remappingFunction);
    }

    public NavigableSet<K> keySet() {
        return all.keySet();
    }

    public NavigableSet<K> navigableKeySet() {
        return all.navigableKeySet();
    }

    public Collection<V> values() {
        return all.values();
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return all.entrySet();
    }

    public ConcurrentNavigableMap<K, V> descendingMap() {
        return new SubMap<>(this, null, false, null, false, true);
    }

    public NavigableSet<K> descendingKeySet() {
        return all.descendingKeySet();
    }

    public boolean equals(Object o) {
        return all.equals(o);
    }

    public V putIfAbsent(K key, V value) {
        return all.putIfAbsent(key, value);
    }

    public boolean remove(Object key, Object value) {
        return all.remove(key, value);
    }

    public boolean replace(K key, V oldValue, V newValue) {
        return all.replace(key, oldValue, newValue);
    }

    public V replace(K key, V value) {
        return all.replace(key, value);
    }

    public Comparator<? super K> comparator() {
        return comparator;
    }

    public K firstKey() {
        return all.firstKey();
    }

    public K lastKey() {
        return all.lastKey();
    }

    public ConcurrentNavigableMap<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
        return whole().subMap(fromKey, fromInclusive, toKey, toInclusive);
    }

    public ConcurrentNavigableMap<K, V> headMap(K toKey, boolean inclusive) {
        return whole().headMap(toKey, inclusive);
    }

    public ConcurrentNavigableMap<K, V> tailMap(K fromKey, boolean inclusive) {
        return whole().tailMap(fromKey, inclusive);
    }

    public ConcurrentNavigableMap<K, V> subMap(K fromKey, K toKey) {
        return whole().subMap(fromKey, toKey);
    }

    public ConcurrentNavigableMap<K, V> headMap(K toKey) {
        return whole().headMap(toKey);
    }

    public ConcurrentNavigableMap<K, V> tailMap(K fromKey) {
        return whole().tailMap(fromKey);
    }

    public Map.Entry<K, V> lowerEntry(K key) {
        return all.lowerEntry(key);
    }

    public K lowerKey(K key) {
        return all.lowerKey(key);
    }

    public Map.Entry<K, V> floorEntry(K key) {
        return all.floorEntry(key);
    }

    public K floorKey(K key) {
        return all.floorKey(key);
    }

    public Map.Entry<K, V> ceilingEntry(K key) {
        return all.ceilingEntry(key);
    }

    public K ceilingKey(K key) {
        return all.ceilingKey(key);
    }

    public Map.Entry<K, V> higherEntry(K key) {
        return all.higherEntry(key);
    }

    public K higherKey(K key) {
        return all.higherKey(key);
    }

    public Map.Entry<K, V> firstEntry() {
        return all.firstEntry();
    }

    public Map.Entry<K, V> lastEntry() {
        return all.lastEntry();
    }

    public Map.Entry<K, V> pollFirstEntry() {
        return all.pollFirstEntry();
    }

    public Map.Entry<K, V> pollLastEntry() {
        return all.pollLastEntry();
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        all.forEach(action);
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        all.replaceAll(function);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        for (Map.Entry<K, V> entry : all.entrySet()) {
            s.writeObject(entry.getKey());
            s.writeObject(entry.getValue());
        }
        s.writeObject(null);
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        TreeMap<K, V> tree = new TreeMap<>(comparator);
        K last = null;
        for (K key; (key = (K) s.readObject()) != null; last = key) {
            V value = (V) s.readObject();
            if (value == null) throw new NullPointerException();
            if (last != null) {
                int order = comparator == null ? ((Comparable<Object>) last).compareTo(key) : comparator.compare(last, key);
                if (order > 0) throw new IllegalStateException("out of order");
                // Java has it twice then.
                if (order == 0) Texts.stop("a ConcurrentSkipListMap with a key twice");
            }
            tree.put(key, value);
        }
        all = new SortedRange<>(tree);
    }

    /** The names of its own fields are those in a stream. */
    static final class SubMap<K, V> extends SortedRange<K, V> implements Serializable {
        private static final long serialVersionUID = 1;

        final ConcurrentSkipListMap<K, V> m;
        private final K lo;
        private final K hi;
        private final boolean loInclusive;
        private final boolean hiInclusive;
        private final boolean isDescending;

        SubMap(ConcurrentSkipListMap<K, V> m, K low, boolean withLow, K high, boolean withHigh, boolean down) {
            super(m.all.tree, low, withLow, high, withHigh, down);
            this.m = m;
            lo = low;
            hi = high;
            loInclusive = withLow;
            hiInclusive = withHigh;
            isDescending = down;
        }

        SortedRange<K, V> range(K low, boolean withLow, K high, boolean withHigh, boolean down) {
            return new SubMap<>(m, low, withLow, high, withHigh, down);
        }

        private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
            s.defaultReadObject();
            tree = m.all.tree;
            low = lo;
            withLow = loInclusive;
            high = hi;
            withHigh = hiInclusive;
            down = isDescending;
        }
    }
}
