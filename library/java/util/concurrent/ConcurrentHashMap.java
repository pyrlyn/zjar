package java.util.concurrent;

import java.io.Serializable;
import java.util.AbstractCollection;
import java.util.AbstractMap;
import java.util.Arrays;
import java.util.Collection;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.LongBinaryOperator;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntBiFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongBiFunction;
import java.util.function.ToLongFunction;

/**
 * For the one thread that there is. The entries come in the order of Java, also while the map changes. They do not refer
 * to each other: a bucket is a list of places in {@code nodes}.
 */
public class ConcurrentHashMap<K, V> extends AbstractMap<K, V> implements ConcurrentMap<K, V>, Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 16;
    private static final int LAST_CAPACITY = 1 << 30;
    private static final int LONG_BUCKET = 8;
    private static final int ENOUGH_BUCKETS = 64;
    /** In {@code buckets}: a function computes the first value. */
    private static final int RESERVED = -1;

    /** There is none before the first entry. */
    private transient Table<K, V> table;
    private transient int free;
    /** The last place that was ever taken. */
    private transient int last;
    private transient int count;
    /** With so many entries the table grows. Without buckets: how many there will be, or 0. */
    private transient int threshold;

    /** Another one takes its place when it grows, so that whoever goes through a bucket finds the entries that follow. */
    private static final class Table<K, V> {
        /** The first place of each bucket. 0 is no place. */
        final int[] buckets;
        Node<K, V>[] nodes;
        /** The place after each one in its bucket, or after a free one the next free one. */
        int[] next;

        Table(int capacity, Node<K, V>[] nodes, int[] next) {
            buckets = new int[capacity];
            this.nodes = nodes;
            this.next = next;
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        Table(int capacity) {
            this(capacity, (Node<K, V>[]) new Node[FIRST_CAPACITY], new int[FIRST_CAPACITY]);
        }
    }

    private static final class Node<K, V> {
        final int hash;
        final K key;
        final int at;
        V value;
        boolean gone;

        Node(int hash, K key, V value, int at) {
            this.hash = hash;
            this.key = key;
            this.value = value;
            this.at = at;
        }

        boolean holds(int hash, Object key) {
            return this.hash == hash && (this.key == key || key.equals(this.key));
        }
    }

    public ConcurrentHashMap() {}

    public ConcurrentHashMap(int initialCapacity) {
        this(initialCapacity, 0.75f, 1);
    }

    public ConcurrentHashMap(Map<? extends K, ? extends V> m) {
        threshold = FIRST_CAPACITY;
        putAll(m);
    }

    public ConcurrentHashMap(int initialCapacity, float loadFactor) {
        this(initialCapacity, loadFactor, 1);
    }

    public ConcurrentHashMap(int initialCapacity, float loadFactor, int concurrencyLevel) {
        if (!(loadFactor > 0) || initialCapacity < 0 || concurrencyLevel <= 0) throw new IllegalArgumentException();
        long needed = (long) (1 + Math.max(initialCapacity, concurrencyLevel) / loadFactor);
        threshold = needed >= LAST_CAPACITY ? LAST_CAPACITY : powerOfTwo((int) needed);
    }

    /** The smallest one that is not less. */
    private static int powerOfTwo(int count) {
        if (count <= 1) return 1;
        return count >= LAST_CAPACITY ? LAST_CAPACITY : Integer.highestOneBit(count - 1) << 1;
    }

    private static int spread(int hash) {
        return (hash ^ hash >>> 16) & Integer.MAX_VALUE;
    }

    private static IllegalStateException recursive() {
        return new IllegalStateException("Recursive update");
    }

    private void put(Table<K, V> made) {
        table = made;
        int capacity = made.buckets.length;
        threshold = capacity - (capacity >>> 2);
    }

    private void makeFirst() {
        if (table == null) put(new Table<>(threshold > 0 ? threshold : FIRST_CAPACITY));
    }

    /** Makes the table ready for so many entries. */
    private void presize(int size) {
        int capacity = size >= LAST_CAPACITY >>> 1 ? LAST_CAPACITY : powerOfTwo(size + (size >>> 1) + 1);
        if (table == null) put(new Table<>(Math.max(threshold, capacity)));
        while (capacity > threshold && table.buckets.length < LAST_CAPACITY) grow();
    }

    private void grow() {
        int[] old = table.buckets;
        int size = old.length;
        for (int first : old) if (first == RESERVED) throw recursive();
        Node<K, V>[] nodes = Arrays.copyOf(table.nodes, table.nodes.length);
        int[] next = Arrays.copyOf(table.next, nodes.length);
        put(new Table<>(size * 2, nodes, next));
        int[] buckets = table.buckets;
        for (int i = 0; i < size; i++) {
            int first = old[i];
            if (first == 0) continue;
            // The entries at the end that stay together keep their order, and those before them get another one.
            int run = first;
            for (int at = next[first]; at != 0; at = next[at]) if (((nodes[at].hash ^ nodes[run].hash) & size) != 0) run = at;
            int low = 0;
            int high = 0;
            if ((nodes[run].hash & size) == 0) low = run;
            else high = run;
            for (int at = first; at != run; ) {
                int after = next[at];
                if ((nodes[at].hash & size) == 0) {
                    next[at] = low;
                    low = at;
                } else {
                    next[at] = high;
                    high = at;
                }
                at = after;
            }
            buckets[i] = low;
            buckets[i + size] = high;
        }
    }

    /** The place of the entry with the key, or 0. */
    private int find(Object key) {
        int hash = spread(key.hashCode());
        if (table == null) return 0;
        for (int at = table.buckets[hash & table.buckets.length - 1]; at > 0; at = table.next[at]) if (table.nodes[at].holds(hash, key)) return at;
        return 0;
    }

    private int place(int hash, K key, V value) {
        int at = free;
        if (at != 0) {
            free = table.next[at];
        } else {
            at = ++last;
            if (at == table.nodes.length) {
                table.nodes = Arrays.copyOf(table.nodes, at * 2);
                table.next = Arrays.copyOf(table.next, at * 2);
            }
        }
        table.nodes[at] = new Node<>(hash, key, value, at);
        table.next[at] = 0;
        return at;
    }

    private V put(K key, V value, boolean onlyIfAbsent) {
        if (key == null || value == null) throw new NullPointerException();
        int hash = spread(key.hashCode());
        makeFirst();
        int[] buckets = table.buckets;
        int i = hash & buckets.length - 1;
        if (buckets[i] == RESERVED) throw recursive();
        int length = 0;
        int end = 0;
        V old = null;
        for (int at = buckets[i]; at != 0 && old == null; at = table.next[at]) {
            Node<K, V> node = table.nodes[at];
            length++;
            end = at;
            if (!node.holds(hash, key)) continue;
            old = node.value;
            if (!onlyIfAbsent) node.value = value;
        }
        if (old == null) {
            int at = place(hash, key, value);
            if (end == 0) buckets[i] = at;
            else table.next[end] = at;
        }
        if (length >= LONG_BUCKET) longBucket();
        if (old != null) return old;
        count++;
        while (count >= threshold && table.buckets.length < LAST_CAPACITY) grow();
        return null;
    }

    private void longBucket() {
        if (table.buckets.length < ENOUGH_BUCKETS) presize(table.buckets.length * 2);
    }

    /** Puts {@code value} in place of the one of the entry with the key, or removes it. */
    private V replaceNode(Object key, V value, boolean match, Object expected) {
        int hash = spread(key.hashCode());
        if (table == null) return null;
        int[] buckets = table.buckets;
        int[] next = table.next;
        int i = hash & buckets.length - 1;
        if (buckets[i] == RESERVED) throw recursive();
        int before = 0;
        for (int at = buckets[i]; at != 0; at = next[at]) {
            Node<K, V> node = table.nodes[at];
            if (node.holds(hash, key)) {
                V old = node.value;
                if (match && expected != old && !expected.equals(old)) return null;
                if (value != null) {
                    node.value = value;
                    return old;
                }
                if (before == 0) buckets[i] = next[at];
                else next[before] = next[at];
                node.gone = true;
                table.nodes[at] = null;
                next[at] = free;
                free = at;
                count--;
                return old;
            }
            before = at;
        }
        return null;
    }

    public int size() {
        return count;
    }

    public boolean isEmpty() {
        return count == 0;
    }

    public V get(Object key) {
        int at = find(key);
        return at == 0 ? null : table.nodes[at].value;
    }

    public boolean containsKey(Object key) {
        return find(key) != 0;
    }

    public boolean containsValue(Object value) {
        if (value == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) if (each.take().value.equals(value)) return true;
        return false;
    }

    public V put(K key, V value) {
        return put(key, value, false);
    }

    public void putAll(Map<? extends K, ? extends V> m) {
        presize(m.size());
        for (Map.Entry<? extends K, ? extends V> entry : m.entrySet()) put(entry.getKey(), entry.getValue(), false);
    }

    public V remove(Object key) {
        return replaceNode(key, null, false, null);
    }

    public void clear() {
        if (table == null) return;
        table = new Table<>(table.buckets.length);
        count = 0;
        last = 0;
        free = 0;
    }

    public KeySetView<K, V> keySet() {
        return new KeySetView<>(this, null);
    }

    public Collection<V> values() {
        return new ValuesView<>(this);
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return new EntrySetView<>(this);
    }

    public int hashCode() {
        int hash = 0;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            hash += node.key.hashCode() ^ node.value.hashCode();
        }
        return hash;
    }

    public String toString() {
        StringBuilder text = new StringBuilder("{");
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            if (text.length() > 1) text.append(", ");
            text.append(node.key == this ? "(this Map)" : node.key).append('=').append(node.value == this ? "(this Map)" : node.value);
        }
        return text.append('}').toString();
    }

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof Map)) return false;
        Map<?, ?> map = (Map<?, ?>) o;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            Object value = map.get(node.key);
            if (value == null || value != node.value && !value.equals(node.value)) return false;
        }
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            Object key = entry.getKey();
            Object value = entry.getValue();
            if (key == null || value == null) return false;
            V own = get(key);
            if (own == null || value != own && !value.equals(own)) return false;
        }
        return true;
    }

    public V putIfAbsent(K key, V value) {
        return put(key, value, true);
    }

    public boolean remove(Object key, Object value) {
        if (key == null) throw new NullPointerException();
        return value != null && replaceNode(key, null, true, value) != null;
    }

    public boolean replace(K key, V oldValue, V newValue) {
        if (key == null || oldValue == null || newValue == null) throw new NullPointerException();
        return replaceNode(key, newValue, true, oldValue) != null;
    }

    public V replace(K key, V value) {
        if (key == null || value == null) throw new NullPointerException();
        return replaceNode(key, value, false, null);
    }

    public V getOrDefault(Object key, V defaultValue) {
        int at = find(key);
        return at == 0 ? defaultValue : table.nodes[at].value;
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        if (action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            action.accept(node.key, node.value);
        }
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        if (function == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            V old = node.value;
            for (;;) {
                V value = function.apply(node.key, old);
                if (value == null) throw new NullPointerException();
                if (replaceNode(node.key, value, true, old) != null) break;
                old = get(node.key);
                if (old == null) break;
            }
        }
    }

    /** Puts what a function computes for a key without an entry. */
    private V computeFirst(K key, int hash, BiFunction<? super K, ? super V, ? extends V> function) {
        Table<K, V> all = table;
        int i = hash & all.buckets.length - 1;
        if (all.buckets[i] == 0) {
            all.buckets[i] = RESERVED;
            V value;
            try {
                value = function.apply(key, null);
            } finally {
                if (all.buckets[i] == RESERVED) all.buckets[i] = 0;
            }
            if (value != null) put(key, value, true);
            return value;
        }
        int end = all.buckets[i];
        while (all.next[end] != 0) end = all.next[end];
        Node<K, V> node = all.nodes[end];
        V value = function.apply(key, null);
        if (value == null) return null;
        if (table == all && !node.gone && all.next[end] != 0) throw recursive();
        put(key, value, true);
        return value;
    }

    /** The place of the entry with the key, or 0. The bucket is not reserved. */
    private int findFree(Object key, int hash) {
        if (table == null) return 0;
        int at = table.buckets[hash & table.buckets.length - 1];
        if (at == RESERVED) throw recursive();
        while (at != 0 && !table.nodes[at].holds(hash, key)) at = table.next[at];
        return at;
    }

    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        if (key == null || mappingFunction == null) throw new NullPointerException();
        int hash = spread(key.hashCode());
        makeFirst();
        int at = findFree(key, hash);
        return at != 0 ? table.nodes[at].value : computeFirst(key, hash, (absent, none) -> mappingFunction.apply(absent));
    }

    /** What was computed gets into the entry, which is removed without. */
    private V computed(Node<K, V> node, V value) {
        if (value != null) node.value = value;
        else if (!node.gone) replaceNode(node.key, null, false, null);
        return value;
    }

    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (key == null || remappingFunction == null) throw new NullPointerException();
        int hash = spread(key.hashCode());
        makeFirst();
        int at = findFree(key, hash);
        if (at == 0) return null;
        Node<K, V> node = table.nodes[at];
        return computed(node, remappingFunction.apply(key, node.value));
    }

    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (key == null || remappingFunction == null) throw new NullPointerException();
        int hash = spread(key.hashCode());
        makeFirst();
        int at = findFree(key, hash);
        if (at == 0) return computeFirst(key, hash, remappingFunction);
        Node<K, V> node = table.nodes[at];
        return computed(node, remappingFunction.apply(key, node.value));
    }

    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        if (key == null || value == null || remappingFunction == null) throw new NullPointerException();
        int hash = spread(key.hashCode());
        makeFirst();
        int at = findFree(key, hash);
        if (at == 0) {
            put(key, value, true);
            return value;
        }
        Node<K, V> node = table.nodes[at];
        return computed(node, remappingFunction.apply(node.value, value));
    }

    public boolean contains(Object value) {
        return containsValue(value);
    }

    public Enumeration<K> keys() {
        return new KeyIterator<>(this);
    }

    public Enumeration<V> elements() {
        return new ValueIterator<>(this);
    }

    public long mappingCount() {
        return count;
    }

    public static <T> KeySetView<T, Boolean> newKeySet() {
        return new KeySetView<>(new ConcurrentHashMap<>(), Boolean.TRUE);
    }

    public static <T> KeySetView<T, Boolean> newKeySet(int initialCapacity) {
        return new KeySetView<>(new ConcurrentHashMap<>(initialCapacity), Boolean.TRUE);
    }

    public KeySetView<K, V> keySet(V mappedValue) {
        if (mappedValue == null) throw new NullPointerException();
        return new KeySetView<>(this, mappedValue);
    }

    /**
     * Goes through the entries. It has found the next one before it gives one, as in Java, and goes through each bucket
     * of the table that was there at first. When the table has grown, the entries of one are in several.
     */
    private static class Each<K, V> {
        final ConcurrentHashMap<K, V> map;
        private final int first;
        /** The entries whose hash is {@code bucket} modulo {@code size} come next. */
        private int bucket;
        private int size;
        /** Those of the bucket when it was reached. */
        private Node<K, V>[] rest;
        private int restAt;
        private int restCount;
        /** The last one of the bucket. More can come after it. */
        private Node<K, V> end;
        /** The one that the bucket is in. */
        private Table<K, V> table;
        private Node<K, V> following;

        Each(ConcurrentHashMap<K, V> map) {
            this.map = map;
            first = map.table == null ? 0 : map.table.buckets.length;
            size = first;
            advance();
        }

        private void advance() {
            for (;;) {
                while (restAt < restCount) {
                    following = rest[restAt];
                    rest[restAt++] = null;
                    if (!following.gone) return;
                }
                while (end != null && !end.gone && table.next[end.at] != 0) {
                    end = table.nodes[table.next[end.at]];
                    following = end;
                    if (!end.gone) return;
                }
                following = null;
                end = null;
                if (bucket >= size) return;
                table = map.table;
                size = table.buckets.length;
                enter(table.buckets[bucket]);
                while (size > first && bucket >= size / 2) {
                    size /= 2;
                    bucket -= size;
                }
                bucket += size > first ? size / 2 : 1;
            }
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private void enter(int start) {
            restAt = 0;
            restCount = 0;
            for (int at = start; at > 0; at = table.next[at]) {
                if (rest == null) rest = (Node<K, V>[]) new Node[4];
                else if (restCount == rest.length) rest = Arrays.copyOf(rest, restCount * 2);
                end = table.nodes[at];
                rest[restCount++] = end;
            }
        }

        final boolean more() {
            return following != null;
        }

        final Node<K, V> take() {
            Node<K, V> node = following;
            if (node == null) throw new NoSuchElementException();
            advance();
            return node;
        }
    }

    private static class BaseIterator<K, V> extends Each<K, V> {
        private Node<K, V> returned;

        BaseIterator(ConcurrentHashMap<K, V> map) {
            super(map);
        }

        public final boolean hasNext() {
            return more();
        }

        public final boolean hasMoreElements() {
            return more();
        }

        final Node<K, V> nextNode() {
            returned = take();
            return returned;
        }

        public final void remove() {
            if (returned == null) throw new IllegalStateException();
            Node<K, V> node = returned;
            returned = null;
            map.replaceNode(node.key, null, false, null);
        }
    }

    private static final class KeyIterator<K, V> extends BaseIterator<K, V> implements Iterator<K>, Enumeration<K> {
        KeyIterator(ConcurrentHashMap<K, V> map) {
            super(map);
        }

        public K next() {
            return nextNode().key;
        }

        public K nextElement() {
            return next();
        }
    }

    private static final class ValueIterator<K, V> extends BaseIterator<K, V> implements Iterator<V>, Enumeration<V> {
        ValueIterator(ConcurrentHashMap<K, V> map) {
            super(map);
        }

        public V next() {
            return nextNode().value;
        }

        public V nextElement() {
            return next();
        }
    }

    private static final class EntryIterator<K, V> extends BaseIterator<K, V> implements Iterator<Map.Entry<K, V>> {
        EntryIterator(ConcurrentHashMap<K, V> map) {
            super(map);
        }

        public Map.Entry<K, V> next() {
            Node<K, V> node = nextNode();
            return new MapEntry<>(node.key, node.value, map);
        }
    }

    /** What the map had when it was asked. */
    private static final class MapEntry<K, V> implements Map.Entry<K, V> {
        private final K key;
        private V value;
        private final ConcurrentHashMap<K, V> map;

        MapEntry(K key, V value, ConcurrentHashMap<K, V> map) {
            this.key = key;
            this.value = value;
            this.map = map;
        }

        public K getKey() {
            return key;
        }

        public V getValue() {
            return value;
        }

        public int hashCode() {
            return key.hashCode() ^ value.hashCode();
        }

        public String toString() {
            return key + "=" + value;
        }

        public boolean equals(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            Object other = entry.getKey();
            Object held = entry.getValue();
            return other != null && held != null && (other == key || other.equals(key)) && (held == value || held.equals(value));
        }

        public V setValue(V value) {
            if (value == null) throw new NullPointerException();
            V old = this.value;
            this.value = value;
            map.put(key, value);
            return old;
        }
    }

    abstract static class CollectionView<K, V, E> extends AbstractCollection<E> implements Serializable {
        private static final long serialVersionUID = 1;
        final ConcurrentHashMap<K, V> map;

        CollectionView(ConcurrentHashMap<K, V> map) {
            this.map = map;
        }

        public ConcurrentHashMap<K, V> getMap() {
            return map;
        }

        public final void clear() {
            map.clear();
        }

        public final int size() {
            return map.size();
        }

        public final boolean isEmpty() {
            return map.isEmpty();
        }

        final <T> Spliterator<T> split(Iterator<T> each, int characteristics) {
            return Spliterators.spliterator(each, map.count, characteristics | Spliterator.CONCURRENT | Spliterator.NONNULL);
        }
    }

    public static class KeySetView<K, V> extends CollectionView<K, V, K> implements Set<K>, Serializable {
        private static final long serialVersionUID = 1;
        private final V value;

        KeySetView(ConcurrentHashMap<K, V> map, V value) {
            super(map);
            this.value = value;
        }

        public V getMappedValue() {
            return value;
        }

        public boolean contains(Object o) {
            return map.containsKey(o);
        }

        public boolean remove(Object o) {
            return map.remove(o) != null;
        }

        public Iterator<K> iterator() {
            return new KeyIterator<>(map);
        }

        public boolean add(K e) {
            if (value == null) throw new UnsupportedOperationException();
            return map.put(e, value, true) == null;
        }

        public boolean addAll(Collection<? extends K> c) {
            if (value == null) throw new UnsupportedOperationException();
            boolean added = false;
            for (K e : c) if (map.put(e, value, true) == null) added = true;
            return added;
        }

        public int hashCode() {
            int hash = 0;
            for (K e : this) hash += e.hashCode();
            return hash;
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            if (!(o instanceof Set)) return false;
            Set<?> set = (Set<?>) o;
            return containsAll(set) && set.containsAll(this);
        }

        public Spliterator<K> spliterator() {
            return split(iterator(), Spliterator.DISTINCT);
        }

        public void forEach(Consumer<? super K> action) {
            if (action == null) throw new NullPointerException();
            Each<K, V> each = new Each<>(map);
            while (each.more()) action.accept(each.take().key);
        }
    }

    private static final class ValuesView<K, V> extends CollectionView<K, V, V> {
        private static final long serialVersionUID = 1;

        ValuesView(ConcurrentHashMap<K, V> map) {
            super(map);
        }

        public boolean contains(Object o) {
            return map.containsValue(o);
        }

        public Iterator<V> iterator() {
            return new ValueIterator<>(map);
        }

        public Spliterator<V> spliterator() {
            return split(iterator(), 0);
        }
    }

    private static final class EntrySetView<K, V> extends CollectionView<K, V, Map.Entry<K, V>> implements Set<Map.Entry<K, V>> {
        private static final long serialVersionUID = 1;

        EntrySetView(ConcurrentHashMap<K, V> map) {
            super(map);
        }

        public boolean contains(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            if (entry.getKey() == null || entry.getValue() == null) return false;
            V value = map.get(entry.getKey());
            return value != null && (value == entry.getValue() || entry.getValue().equals(value));
        }

        public boolean remove(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            return entry.getKey() != null && entry.getValue() != null && map.remove(entry.getKey(), entry.getValue());
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return new EntryIterator<>(map);
        }

        public boolean add(Map.Entry<K, V> e) {
            return map.put(e.getKey(), e.getValue(), false) == null;
        }

        public boolean addAll(Collection<? extends Map.Entry<K, V>> c) {
            boolean added = false;
            for (Map.Entry<K, V> e : c) if (add(e)) added = true;
            return added;
        }

        public int hashCode() {
            return map.hashCode();
        }

        public boolean equals(Object o) {
            if (o == this) return true;
            if (!(o instanceof Set)) return false;
            Set<?> set = (Set<?>) o;
            return containsAll(set) && set.containsAll(this);
        }

        public Spliterator<Map.Entry<K, V>> spliterator() {
            return split(iterator(), Spliterator.DISTINCT);
        }
    }

    // The methods below go through the map in one thread, whatever the threshold is.

    public void forEach(long parallelismThreshold, BiConsumer<? super K, ? super V> action) {
        forEach(action);
    }

    public <U> void forEach(long parallelismThreshold, BiFunction<? super K, ? super V, ? extends U> transformer, Consumer<? super U> action) {
        if (transformer == null || action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U made = transformer.apply(node.key, node.value);
            if (made != null) action.accept(made);
        }
    }

    public <U> U search(long parallelismThreshold, BiFunction<? super K, ? super V, ? extends U> searchFunction) {
        if (searchFunction == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U found = searchFunction.apply(node.key, node.value);
            if (found != null) return found;
        }
        return null;
    }

    public <U> U reduce(long parallelismThreshold, BiFunction<? super K, ? super V, ? extends U> transformer, BiFunction<? super U, ? super U, ? extends U> reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        U result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U part = transformer.apply(node.key, node.value);
            if (part != null) result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public double reduceToDouble(long parallelismThreshold, ToDoubleBiFunction<? super K, ? super V> transformer, double basis, DoubleBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        double result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsDouble(result, transformer.applyAsDouble(node.key, node.value));
        }
        return result;
    }

    public long reduceToLong(long parallelismThreshold, ToLongBiFunction<? super K, ? super V> transformer, long basis, LongBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        long result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsLong(result, transformer.applyAsLong(node.key, node.value));
        }
        return result;
    }

    public int reduceToInt(long parallelismThreshold, ToIntBiFunction<? super K, ? super V> transformer, int basis, IntBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        int result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsInt(result, transformer.applyAsInt(node.key, node.value));
        }
        return result;
    }

    public void forEachKey(long parallelismThreshold, Consumer<? super K> action) {
        if (action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            action.accept(node.key);
        }
    }

    public <U> void forEachKey(long parallelismThreshold, Function<? super K, ? extends U> transformer, Consumer<? super U> action) {
        if (transformer == null || action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U made = transformer.apply(node.key);
            if (made != null) action.accept(made);
        }
    }

    public <U> U searchKeys(long parallelismThreshold, Function<? super K, ? extends U> searchFunction) {
        if (searchFunction == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U found = searchFunction.apply(node.key);
            if (found != null) return found;
        }
        return null;
    }

    public K reduceKeys(long parallelismThreshold, BiFunction<? super K, ? super K, ? extends K> reducer) {
        if (reducer == null) throw new NullPointerException();
        K result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            K part = node.key;
            result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public <U> U reduceKeys(long parallelismThreshold, Function<? super K, ? extends U> transformer, BiFunction<? super U, ? super U, ? extends U> reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        U result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U part = transformer.apply(node.key);
            if (part != null) result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public double reduceKeysToDouble(long parallelismThreshold, ToDoubleFunction<? super K> transformer, double basis, DoubleBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        double result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsDouble(result, transformer.applyAsDouble(node.key));
        }
        return result;
    }

    public long reduceKeysToLong(long parallelismThreshold, ToLongFunction<? super K> transformer, long basis, LongBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        long result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsLong(result, transformer.applyAsLong(node.key));
        }
        return result;
    }

    public int reduceKeysToInt(long parallelismThreshold, ToIntFunction<? super K> transformer, int basis, IntBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        int result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsInt(result, transformer.applyAsInt(node.key));
        }
        return result;
    }

    public void forEachValue(long parallelismThreshold, Consumer<? super V> action) {
        if (action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            action.accept(node.value);
        }
    }

    public <U> void forEachValue(long parallelismThreshold, Function<? super V, ? extends U> transformer, Consumer<? super U> action) {
        if (transformer == null || action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U made = transformer.apply(node.value);
            if (made != null) action.accept(made);
        }
    }

    public <U> U searchValues(long parallelismThreshold, Function<? super V, ? extends U> searchFunction) {
        if (searchFunction == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U found = searchFunction.apply(node.value);
            if (found != null) return found;
        }
        return null;
    }

    public V reduceValues(long parallelismThreshold, BiFunction<? super V, ? super V, ? extends V> reducer) {
        if (reducer == null) throw new NullPointerException();
        V result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            V part = node.value;
            result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public <U> U reduceValues(long parallelismThreshold, Function<? super V, ? extends U> transformer, BiFunction<? super U, ? super U, ? extends U> reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        U result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U part = transformer.apply(node.value);
            if (part != null) result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public double reduceValuesToDouble(long parallelismThreshold, ToDoubleFunction<? super V> transformer, double basis, DoubleBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        double result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsDouble(result, transformer.applyAsDouble(node.value));
        }
        return result;
    }

    public long reduceValuesToLong(long parallelismThreshold, ToLongFunction<? super V> transformer, long basis, LongBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        long result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsLong(result, transformer.applyAsLong(node.value));
        }
        return result;
    }

    public int reduceValuesToInt(long parallelismThreshold, ToIntFunction<? super V> transformer, int basis, IntBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        int result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsInt(result, transformer.applyAsInt(node.value));
        }
        return result;
    }

    public void forEachEntry(long parallelismThreshold, Consumer<Map.Entry<K, V>> action) {
        if (action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            action.accept(new MapEntry<>(node.key, node.value, this));
        }
    }

    public <U> void forEachEntry(long parallelismThreshold, Function<Map.Entry<K, V>, ? extends U> transformer, Consumer<? super U> action) {
        if (transformer == null || action == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U made = transformer.apply(new MapEntry<>(node.key, node.value, this));
            if (made != null) action.accept(made);
        }
    }

    public <U> U searchEntries(long parallelismThreshold, Function<Map.Entry<K, V>, ? extends U> searchFunction) {
        if (searchFunction == null) throw new NullPointerException();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U found = searchFunction.apply(new MapEntry<>(node.key, node.value, this));
            if (found != null) return found;
        }
        return null;
    }

    public Map.Entry<K, V> reduceEntries(long parallelismThreshold, BiFunction<Map.Entry<K, V>, Map.Entry<K, V>, ? extends Map.Entry<K, V>> reducer) {
        if (reducer == null) throw new NullPointerException();
        Map.Entry<K, V> result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            Map.Entry<K, V> part = new MapEntry<>(node.key, node.value, this);
            result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public <U> U reduceEntries(long parallelismThreshold, Function<Map.Entry<K, V>, ? extends U> transformer, BiFunction<? super U, ? super U, ? extends U> reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        U result = null;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            U part = transformer.apply(new MapEntry<>(node.key, node.value, this));
            if (part != null) result = result == null ? part : reducer.apply(result, part);
        }
        return result;
    }

    public double reduceEntriesToDouble(long parallelismThreshold, ToDoubleFunction<Map.Entry<K, V>> transformer, double basis, DoubleBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        double result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsDouble(result, transformer.applyAsDouble(new MapEntry<>(node.key, node.value, this)));
        }
        return result;
    }

    public long reduceEntriesToLong(long parallelismThreshold, ToLongFunction<Map.Entry<K, V>> transformer, long basis, LongBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        long result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsLong(result, transformer.applyAsLong(new MapEntry<>(node.key, node.value, this)));
        }
        return result;
    }

    public int reduceEntriesToInt(long parallelismThreshold, ToIntFunction<Map.Entry<K, V>> transformer, int basis, IntBinaryOperator reducer) {
        if (transformer == null || reducer == null) throw new NullPointerException();
        int result = basis;
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            result = reducer.applyAsInt(result, transformer.applyAsInt(new MapEntry<>(node.key, node.value, this)));
        }
        return result;
    }
}
