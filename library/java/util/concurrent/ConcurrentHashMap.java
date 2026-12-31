package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.util.AbstractCollection;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Enumeration;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.concurrent.locks.ReentrantLock;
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
 * The entries come in the order of Java, also while the map changes. They do not refer to each other: a bucket is a list
 * of places in {@code nodes}. Another thread can have its turn only where a method here calls the program, or waits for
 * a lock (`isAtomic` in library.zig). Who does so while it changes a bucket has locked the first node of the bucket.
 */
public class ConcurrentHashMap<K, V> extends AbstractMap<K, V> implements ConcurrentMap<K, V>, Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 16;
    private static final int LAST_CAPACITY = 1 << 30;
    private static final int LONG_BUCKET = 8;
    private static final int ENOUGH_BUCKETS = 64;
    // The form is that of Java 7, which had a lock for each segment.
    private static final int SEGMENTS = 16;
    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("segments", Segment[].class),
        new ObjectStreamField("segmentMask", int.class),
        new ObjectStreamField("segmentShift", int.class),
    };

    static class Segment<K, V> extends ReentrantLock implements Serializable {
        private static final long serialVersionUID = 1;
        final float loadFactor = 0.75f;
    }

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
        /** The first place of each bucket. 0 is no place. Below 0, a function computes the first value. */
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
        /** The first one of a bucket that a thread is changing. That thread has locked this. */
        boolean held;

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
        threshold = capacity(Math.max(initialCapacity, concurrencyLevel), loadFactor);
    }

    private static int capacity(int size, float loadFactor) {
        long needed = (long) (1 + size / loadFactor);
        return needed >= LAST_CAPACITY ? LAST_CAPACITY : powerOfTwo((int) needed);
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

    /** The first node of the bucket or null. That of a reserved one has no key. */
    private static <K, V> Node<K, V> firstOf(Table<K, V> table, int i) {
        return table.buckets[i] == 0 ? null : table.nodes[Math.abs(table.buckets[i])];
    }

    /** Whether no other thread is changing a bucket. If one was, this has waited for it, and the table can be another. */
    private boolean isFree(boolean reservable) {
        Table<K, V> all = table;
        for (int i = 0; i < all.buckets.length; i++) {
            Node<K, V> first = firstOf(all, i);
            if (first == null || !first.held) continue;
            synchronized (first) {
                if (!first.held) return false;
            }
            if (!reservable && all.buckets[i] < 0) throw recursive();
        }
        return true;
    }

    private void grow() {
        if (!isFree(false)) return;
        int[] old = table.buckets;
        int size = old.length;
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

    /** The entry with the key or null. */
    private Node<K, V> find(Object key) {
        int hash = spread(key.hashCode());
        for (;;) {
            Table<K, V> all = table;
            if (all == null) return null;
            int at = all.buckets[hash & all.buckets.length - 1];
            while (at > 0) {
                Node<K, V> node = all.nodes[at];
                if (node.holds(hash, key)) return node;
                // `equals` of the program has let another thread change the bucket.
                if (node.gone || table != all) break;
                at = all.next[at];
            }
            if (at <= 0) return null;
        }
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

    private void free(int at) {
        table.nodes[at] = null;
        table.next[at] = free;
        free = at;
    }

    /** Adds an entry behind {@code end}, or as the first one if that is null. The bucket has no other thread. */
    private void add(int i, Node<K, V> end, int hash, K key, V value) {
        int at = place(hash, key, value);
        if (end == null) table.buckets[i] = at;
        else table.next[end.at] = at;
        count++;
    }

    /** Takes the entry out if it is still there. */
    private void unlink(Node<K, V> node) {
        if (node.gone || table.nodes.length <= node.at || table.nodes[node.at] != node) return;
        int i = node.hash & table.buckets.length - 1;
        int before = 0;
        for (int at = table.buckets[i]; at != node.at; at = table.next[at]) before = at;
        if (before == 0) table.buckets[i] = table.next[node.at];
        else table.next[before] = table.next[node.at];
        node.gone = true;
        free(node.at);
        count--;
    }

    /** After an entry was added or found behind so many others. The thread has locked nothing for this change. */
    private void settle(int length) {
        if (length >= LONG_BUCKET) longBucket();
        while (count >= threshold && table.buckets.length < LAST_CAPACITY) grow();
    }

    private V put(K key, V value, boolean onlyIfAbsent) {
        if (key == null || value == null) throw new NullPointerException();
        return put(spread(key.hashCode()), key, value, onlyIfAbsent);
    }

    private V put(int hash, K key, V value, boolean onlyIfAbsent) {
        for (;;) {
            makeFirst();
            Table<K, V> all = table;
            int i = hash & all.buckets.length - 1;
            Node<K, V> first = firstOf(all, i);
            if (first == null) {
                add(i, null, hash, key, value);
                settle(0);
                return null;
            }
            int length = 0;
            V old = null;
            synchronized (first) {
                if (table != all || firstOf(all, i) != first) continue;
                if (all.buckets[i] < 0) throw recursive();
                boolean held = first.held;
                first.held = true;
                try {
                    Node<K, V> end = null;
                    for (int at = all.buckets[i]; at != 0 && old == null; at = all.next[at]) {
                        end = all.nodes[at];
                        length++;
                        if (!end.holds(hash, key)) continue;
                        old = end.value;
                        if (!onlyIfAbsent) end.value = value;
                    }
                    if (old == null) add(i, end, hash, key, value);
                } finally {
                    first.held = held;
                }
            }
            settle(length);
            return old;
        }
    }

    private void longBucket() {
        if (table.buckets.length < ENOUGH_BUCKETS) presize(table.buckets.length * 2);
    }

    /** Puts {@code value} in place of the one of the entry with the key, or removes it. */
    private V replaceNode(Object key, V value, boolean match, Object expected) {
        int hash = spread(key.hashCode());
        for (;;) {
            Table<K, V> all = table;
            if (all == null) return null;
            int i = hash & all.buckets.length - 1;
            Node<K, V> first = firstOf(all, i);
            if (first == null) return null;
            synchronized (first) {
                if (table != all || firstOf(all, i) != first) continue;
                if (all.buckets[i] < 0) throw recursive();
                boolean held = first.held;
                first.held = true;
                try {
                    for (int at = all.buckets[i]; at != 0; at = all.next[at]) {
                        Node<K, V> node = all.nodes[at];
                        if (!node.holds(hash, key)) continue;
                        V old = node.value;
                        if (match && expected != old && !expected.equals(old)) return null;
                        if (value != null) node.value = value;
                        else unlink(node);
                        return old;
                    }
                    return null;
                } finally {
                    first.held = held;
                }
            }
        }
    }

    public int size() {
        return count;
    }

    public boolean isEmpty() {
        return count == 0;
    }

    public V get(Object key) {
        Node<K, V> node = find(key);
        return node == null ? null : node.value;
    }

    public boolean containsKey(Object key) {
        return find(key) != null;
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
        while (!isFree(true)) {}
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
        Node<K, V> node = find(key);
        return node == null ? defaultValue : node.value;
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

    /** What {@code compute} does for a key that has an entry, or that has none. */
    private static final int ONLY_ABSENT = 1, ONLY_PRESENT = 2, MERGE = 3, ALWAYS = 4;

    private V compute(int what, K key, V given, BiFunction<? super K, ? super V, ? extends V> function) {
        int hash = spread(key.hashCode());
        for (;;) {
            makeFirst();
            Table<K, V> all = table;
            int i = hash & all.buckets.length - 1;
            Node<K, V> first = firstOf(all, i);
            if (first == null) {
                if (what == ONLY_PRESENT) return null;
                V value = given;
                if (what == MERGE) add(i, null, hash, key, given);
                else value = computeFirst(all, i, hash, key, function);
                settle(0);
                return value;
            }
            int length = 0;
            V value;
            synchronized (first) {
                if (table != all || firstOf(all, i) != first) continue;
                if (all.buckets[i] < 0) throw recursive();
                boolean held = first.held;
                first.held = true;
                try {
                    Node<K, V> found = null, end = null;
                    for (int at = all.buckets[i]; at != 0 && found == null; at = all.next[at]) {
                        end = all.nodes[at];
                        length++;
                        if (end.holds(hash, key)) found = end;
                    }
                    if (found != null) {
                        if (what == ONLY_ABSENT) {
                            value = found.value;
                        } else {
                            value = function.apply(key, found.value);
                            if (value != null) found.value = value;
                            else unlink(found);
                        }
                    } else if (what == ONLY_PRESENT) {
                        value = null;
                    } else {
                        value = what == MERGE ? given : function.apply(key, null);
                        boolean same = table == all && !end.gone;
                        if (value != null) {
                            if (same && all.next[end.at] != 0) throw recursive();
                            if (same) add(i, end, hash, key, value);
                            else put(hash, key, value, true);
                        }
                    }
                } finally {
                    first.held = held;
                }
            }
            settle(length);
            return value;
        }
    }

    /** Reserves the bucket, which has no entries, while the function runs. */
    private V computeFirst(Table<K, V> all, int i, int hash, K key, BiFunction<? super K, ? super V, ? extends V> function) {
        int at = place(hash, null, null);
        Node<K, V> first = all.nodes[at];
        all.buckets[i] = -at;
        synchronized (first) {
            first.held = true;
            V value;
            try {
                value = function.apply(key, null);
            } finally {
                first.held = false;
                if (table == all) {
                    all.buckets[i] = 0;
                    free(at);
                }
            }
            // Only `clear` in the function gives another table.
            if (value != null && table == all) add(i, null, hash, key, value);
            else if (value != null) put(hash, key, value, true);
            return value;
        }
    }

    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        if (key == null || mappingFunction == null) throw new NullPointerException();
        return compute(ONLY_ABSENT, key, null, (absent, none) -> mappingFunction.apply(absent));
    }

    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (key == null || remappingFunction == null) throw new NullPointerException();
        return compute(ONLY_PRESENT, key, null, remappingFunction);
    }

    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (key == null || remappingFunction == null) throw new NullPointerException();
        return compute(ALWAYS, key, null, remappingFunction);
    }

    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        if (key == null || value == null || remappingFunction == null) throw new NullPointerException();
        return compute(MERGE, key, value, (same, old) -> remappingFunction.apply(old, value));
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

    public static <K> KeySetView<K, Boolean> newKeySet() {
        return new KeySetView<>(new ConcurrentHashMap<>(), Boolean.TRUE);
    }

    public static <K> KeySetView<K, Boolean> newKeySet(int initialCapacity) {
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

    public void forEachEntry(long parallelismThreshold, Consumer<? super Map.Entry<K, V>> action) {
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

    private void writeObject(ObjectOutputStream s) throws IOException {
        Segment<?, ?>[] segments = new Segment<?, ?>[SEGMENTS];
        for (int i = 0; i < SEGMENTS; i++) segments[i] = new Segment<>();
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("segments", segments);
        fields.put("segmentMask", SEGMENTS - 1);
        fields.put("segmentShift", 28);
        s.writeFields();
        Each<K, V> each = new Each<>(this);
        while (each.more()) {
            Node<K, V> node = each.take();
            s.writeObject(node.key);
            s.writeObject(node.value);
        }
        s.writeObject(null);
        s.writeObject(null);
    }

    /** The entries of a bucket keep their order, and of those with the same key the last one counts. */
    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        ArrayList<Object> all = new ArrayList<>();
        for (;;) {
            Object key = s.readObject();
            Object value = s.readObject();
            if (key == null || value == null) break;
            all.add(key);
            all.add(value);
        }
        int size = all.size() >> 1;
        if (size == 0) return;
        put(new Table<>(capacity(size, 0.75f)));
        for (int i = size; i-- > 0; ) {
            K key = (K) all.get(2 * i);
            if (find(key) != null) continue;
            int hash = spread(key.hashCode());
            int at = place(hash, key, (V) all.get(2 * i + 1));
            int bucket = hash & table.buckets.length - 1;
            table.next[at] = table.buckets[bucket];
            table.buckets[bucket] = at;
            count++;
        }
    }
}
