package java.util;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The order of the entries is that of Java: the buckets have the same number and each the same entries in the same
 * order. Only a bucket with more than eight in a table of 64 or more can differ, where Java makes a tree.
 *
 * The entries do not refer to each other: a bucket is a list of places in {@code nodes}. So only a key or a value can
 * lead from a map back to itself.
 */
public class HashMap<K, V> extends AbstractMap<K, V> implements Map<K, V>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 16;
    private static final int LAST_CAPACITY = 1 << 30;
    private static final float LOAD_FACTOR = 0.75f;
    /** A bucket that would get longer makes the table grow while it has less than {@code ENOUGH_BUCKETS}. */
    private static final int LONG_BUCKET = 8;
    private static final int ENOUGH_BUCKETS = 64;

    /** The first place of each bucket. 0 is no place. There are no buckets before the first entry. */
    private transient int[] buckets;
    transient Node<K, V>[] nodes;
    /** The place after each one in its bucket. */
    private transient int[] next;
    /** The first {@code freeCount} are places of removed entries. */
    private transient int[] free;
    private transient int freeCount;
    /** The last place that was ever taken. */
    private transient int last;
    transient int size;
    transient int modCount;
    /** The table grows when there are more entries. Without buckets: how many there will be, or 0. */
    private int threshold;
    private float loadFactor;

    static class Node<K, V> implements Map.Entry<K, V> {
        final int hash;
        final K key;
        V value;

        Node(int hash, K key, V value) {
            this.hash = hash;
            this.key = key;
            this.value = value;
        }

        public final K getKey() {
            return key;
        }

        public final V getValue() {
            return value;
        }

        public final V setValue(V newValue) {
            V old = value;
            value = newValue;
            return old;
        }

        public final boolean equals(Object o) {
            return o == this || AbstractMap.equalEntries(this, o);
        }

        public final int hashCode() {
            return Objects.hashCode(key) ^ Objects.hashCode(value);
        }

        public final String toString() {
            return key + "=" + value;
        }
    }

    public HashMap() {
        loadFactor = LOAD_FACTOR;
    }

    public HashMap(int initialCapacity) {
        this(initialCapacity, LOAD_FACTOR);
    }

    public HashMap(int initialCapacity, float loadFactor) {
        if (initialCapacity < 0) throw new IllegalArgumentException("Illegal initial capacity: " + initialCapacity);
        if (!(loadFactor > 0)) throw new IllegalArgumentException("Illegal load factor: " + loadFactor);
        this.loadFactor = loadFactor;
        threshold = powerOfTwo(initialCapacity);
    }

    public HashMap(Map<? extends K, ? extends V> m) {
        loadFactor = LOAD_FACTOR;
        putEach(m, false);
    }

    /** A LinkedHashMap keeps the order of its entries with these. This one is told of each new entry. */
    void added(int at) {}

    /** After a new entry. A constructor does not call it. */
    void addedLast() {}

    /** Something read or wrote the entry. */
    void used(int at) {}

    void removed(int at) {}

    /** The smallest one that is not less. */
    private static int powerOfTwo(int count) {
        if (count <= 1) return 1;
        return count >= LAST_CAPACITY ? LAST_CAPACITY : Integer.highestOneBit(count - 1) << 1;
    }

    /** Few buckets only use the low bits. */
    private static int hash(Object key) {
        if (key == null) return 0;
        int hash = key.hashCode();
        return hash ^ hash >>> 16;
    }

    private static boolean holds(Node<?, ?> node, int hash, Object key) {
        return node.hash == hash && (node.key == key || key != null && key.equals(node.key));
    }

    /** The place of the entry with the key, or 0. */
    final int find(Object key) {
        int hash = hash(key);
        if (buckets == null) return 0;
        for (int at = buckets[hash & buckets.length - 1]; at != 0; at = next[at]) if (holds(nodes[at], hash, key)) return at;
        return 0;
    }

    private void grow() {
        int old = buckets == null ? 0 : buckets.length;
        if (old == LAST_CAPACITY) {
            threshold = Integer.MAX_VALUE;
            return;
        }
        int count = old != 0 ? old * 2 : threshold != 0 ? threshold : FIRST_CAPACITY;
        // A rounded threshold is doubled with its error, as in Java.
        int limit = old >= FIRST_CAPACITY && count < LAST_CAPACITY ? threshold * 2 : 0;
        if (limit == 0) limit = count < LAST_CAPACITY && count * loadFactor < LAST_CAPACITY ? (int) (count * loadFactor) : Integer.MAX_VALUE;
        threshold = limit;
        int[] grown = new int[count];
        for (int i = 0; i < old; i++) {
            // One more bit of the hash tells which entries stay.
            int low = 0;
            int high = 0;
            for (int at = buckets[i]; at != 0; ) {
                int after = next[at];
                next[at] = 0;
                if ((nodes[at].hash & old) == 0) {
                    if (low == 0) grown[i] = at;
                    else next[low] = at;
                    low = at;
                } else {
                    if (high == 0) grown[i + old] = at;
                    else next[high] = at;
                    high = at;
                }
                at = after;
            }
            // Whoever goes through the old table finds no more, as in Java.
            buckets[i] = 0;
        }
        buckets = grown;
    }

    /** Gives an entry a place that is in no bucket yet. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private int place(Node<K, V> node) {
        int at;
        if (freeCount != 0) {
            at = free[--freeCount];
        } else {
            at = ++last;
            if (nodes == null) {
                nodes = (Node<K, V>[]) new Node[FIRST_CAPACITY];
                next = new int[FIRST_CAPACITY];
            } else if (at == nodes.length) {
                nodes = Arrays.copyOf(nodes, at * 2);
                next = Arrays.copyOf(next, at * 2);
            }
        }
        nodes[at] = node;
        next[at] = 0;
        return at;
    }

    private V put(K key, V value, boolean onlyIfAbsent, boolean constructed) {
        int hash = hash(key);
        if (buckets == null) grow();
        int i = hash & buckets.length - 1;
        int length = 0;
        int end = 0;
        for (int at = buckets[i]; at != 0; at = next[at]) {
            Node<K, V> node = nodes[at];
            if (holds(node, hash, key)) {
                V old = node.value;
                if (!onlyIfAbsent || old == null) node.value = value;
                used(at);
                return old;
            }
            end = at;
            length++;
        }
        int at = place(new Node<>(hash, key, value));
        if (end == 0) buckets[i] = at;
        else next[end] = at;
        added(at);
        if (length >= LONG_BUCKET && buckets.length < ENOUGH_BUCKETS) grow();
        modCount++;
        if (++size > threshold) grow();
        if (constructed) addedLast();
        return null;
    }

    /** What the methods do that compute a value: the entry gets to the start of its bucket, and the table grows later. */
    private void putFirst(K key, V value) {
        int hash = hash(key);
        int i = hash & buckets.length - 1;
        int length = 0;
        for (int at = buckets[i]; at != 0; at = next[at]) length++;
        int at = place(new Node<>(hash, key, value));
        next[at] = buckets[i];
        buckets[i] = at;
        added(at);
        if (length >= LONG_BUCKET - 1 && buckets.length < ENOUGH_BUCKETS) grow();
        modCount++;
        size++;
        addedLast();
    }

    private void growLate() {
        if (buckets == null || size > threshold) grow();
    }

    /** Removes the entry with the key, and with {@code value} if {@code match}. */
    final Node<K, V> take(int hash, Object key, boolean match, Object value) {
        if (buckets == null) return null;
        int i = hash & buckets.length - 1;
        int before = 0;
        for (int at = buckets[i]; at != 0; at = next[at]) {
            Node<K, V> node = nodes[at];
            if (holds(node, hash, key)) {
                if (match && !AbstractMap.same(value, node.value)) return null;
                if (before == 0) buckets[i] = next[at];
                else next[before] = next[at];
                nodes[at] = null;
                // Whoever goes through the bucket can go on from here.
                release(at);
                modCount++;
                size--;
                removed(at);
                return node;
            }
            before = at;
        }
        return null;
    }

    private void release(int at) {
        if (free == null) free = new int[FIRST_CAPACITY];
        else if (freeCount == free.length) free = Arrays.copyOf(free, freeCount * 2);
        free[freeCount++] = at;
    }

    final void putEach(Map<? extends K, ? extends V> m, boolean constructed) {
        int count = m.size();
        if (count <= 0) return;
        if (buckets == null) {
            float needed = count / loadFactor + 1;
            int capacity = needed < LAST_CAPACITY ? (int) needed : LAST_CAPACITY;
            if (capacity > threshold) threshold = powerOfTwo(capacity);
        } else {
            while (count > threshold && buckets.length < LAST_CAPACITY) grow();
        }
        for (Map.Entry<? extends K, ? extends V> entry : m.entrySet()) put(entry.getKey(), entry.getValue(), false, constructed);
    }

    final void same(int expected) {
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public V get(Object key) {
        int at = find(key);
        return at == 0 ? null : nodes[at].value;
    }

    public boolean containsKey(Object key) {
        return find(key) != 0;
    }

    public V put(K key, V value) {
        return put(key, value, false, true);
    }

    public void putAll(Map<? extends K, ? extends V> m) {
        putEach(m, true);
    }

    public V remove(Object key) {
        Node<K, V> node = take(hash(key), key, false, null);
        return node == null ? null : node.value;
    }

    public void clear() {
        modCount++;
        if (size == 0) return;
        size = 0;
        last = 0;
        freeCount = 0;
        Arrays.fill(buckets, 0);
        Arrays.fill(nodes, null);
    }

    public boolean containsValue(Object value) {
        if (size == 0) return false;
        for (int first : buckets) for (int at = first; at != 0; at = next[at]) if (AbstractMap.same(value, nodes[at].value)) return true;
        return false;
    }

    public Set<K> keySet() {
        return new KeySet();
    }

    public Collection<V> values() {
        return new Values();
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return new EntrySet();
    }

    public V getOrDefault(Object key, V defaultValue) {
        int at = find(key);
        return at == 0 ? defaultValue : nodes[at].value;
    }

    public V putIfAbsent(K key, V value) {
        return put(key, value, true, true);
    }

    public boolean remove(Object key, Object value) {
        return take(hash(key), key, true, value) != null;
    }

    public boolean replace(K key, V oldValue, V newValue) {
        int at = find(key);
        if (at == 0 || !AbstractMap.same(nodes[at].value, oldValue)) return false;
        nodes[at].value = newValue;
        used(at);
        return true;
    }

    public V replace(K key, V value) {
        int at = find(key);
        if (at == 0) return null;
        V old = nodes[at].setValue(value);
        used(at);
        return old;
    }

    /** Where there is an entry already. */
    private void set(int at, K key, V value) {
        if (value == null) {
            remove(key);
            return;
        }
        nodes[at].value = value;
        used(at);
    }

    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        if (mappingFunction == null) throw new NullPointerException();
        growLate();
        int at = find(key);
        if (at != 0 && nodes[at].value != null) {
            used(at);
            return nodes[at].value;
        }
        int expected = modCount;
        V value = mappingFunction.apply(key);
        same(expected);
        if (value == null) return null;
        if (at != 0) set(at, key, value);
        else putFirst(key, value);
        return value;
    }

    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null) throw new NullPointerException();
        int at = find(key);
        if (at == 0 || nodes[at].value == null) return null;
        int expected = modCount;
        V value = remappingFunction.apply(key, nodes[at].value);
        same(expected);
        set(at, key, value);
        return value;
    }

    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null) throw new NullPointerException();
        growLate();
        int at = find(key);
        int expected = modCount;
        V value = remappingFunction.apply(key, at == 0 ? null : nodes[at].value);
        same(expected);
        if (at != 0) set(at, key, value);
        else if (value != null) putFirst(key, value);
        return value;
    }

    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        if (value == null || remappingFunction == null) throw new NullPointerException();
        growLate();
        int at = find(key);
        if (at == 0) {
            putFirst(key, value);
            return value;
        }
        if (nodes[at].value != null) {
            int expected = modCount;
            value = remappingFunction.apply(nodes[at].value, value);
            same(expected);
        }
        set(at, key, value);
        return value;
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        if (action == null) throw new NullPointerException();
        each(node -> action.accept(node.key, node.value));
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        if (function == null) throw new NullPointerException();
        each(node -> node.value = function.apply(node.key, node.value));
    }

    /** Tells of a change only after the last entry, as Java does. */
    void each(Consumer<Node<K, V>> action) {
        if (size == 0) return;
        int expected = modCount;
        int[] all = buckets;
        for (int first : all) for (int at = first; at != 0; at = next[at]) if (nodes[at] != null) action.accept(nodes[at]);
        same(expected);
    }

    /** What the three views go through. A LinkedHashMap has other ones. */
    Iterator<K> eachKey() {
        return new KeyIterator();
    }

    Iterator<V> eachValue() {
        return new ValueIterator();
    }

    Iterator<Map.Entry<K, V>> eachEntry() {
        return new EntryIterator();
    }

    private abstract class HashIterator {
        private int bucket;
        private int following;
        private Node<K, V> current;
        private int expected = modCount;

        HashIterator() {
            if (size != 0) advance();
        }

        private void advance() {
            while (following == 0 && bucket < buckets.length) following = buckets[bucket++];
        }

        public final boolean hasNext() {
            return following != 0;
        }

        final Node<K, V> nextNode() {
            same(expected);
            if (following == 0) throw new NoSuchElementException();
            current = nodes[following];
            following = next[following];
            advance();
            return current;
        }

        public final void remove() {
            Node<K, V> node = current;
            if (node == null) throw new IllegalStateException();
            same(expected);
            current = null;
            take(node.hash, node.key, false, null);
            expected = modCount;
        }
    }

    private final class KeyIterator extends HashIterator implements Iterator<K> {
        public K next() {
            return nextNode().key;
        }
    }

    private final class ValueIterator extends HashIterator implements Iterator<V> {
        public V next() {
            return nextNode().value;
        }
    }

    private final class EntryIterator extends HashIterator implements Iterator<Map.Entry<K, V>> {
        public Map.Entry<K, V> next() {
            return nextNode();
        }
    }

    /** What the spliterators of the three views are. They tell of a change as Java does, and have no parts. */
    Spliterator<K> splitKeys(Set<K> keys) {
        return new Each<>(Spliterator.SIZED | Spliterator.DISTINCT, node -> node.key);
    }

    Spliterator<V> splitValues(Collection<V> values) {
        return new Each<>(Spliterator.SIZED, node -> node.value);
    }

    Spliterator<Map.Entry<K, V>> splitEntries(Set<Map.Entry<K, V>> entries) {
        return new Each<>(Spliterator.SIZED | Spliterator.DISTINCT, node -> node);
    }

    private final class Each<T> extends Spliterators.Walk<T> {
        private final Function<Node<K, V>, T> part;
        private int[] all;
        private int bucket;
        private int following;
        /** In Java it does not go down. */
        private int count;

        Each(int characteristics, Function<Node<K, V>, T> part) {
            super(characteristics);
            this.part = part;
        }

        void start() {
            all = buckets;
            count = size;
        }

        boolean more() {
            while (following == 0 && bucket < all.length) following = all[bucket++];
            return following != 0 && nodes[following] != null;
        }

        T take() {
            Node<K, V> node = nodes[following];
            following = next[following];
            return part.apply(node);
        }

        long left() {
            return count;
        }

        int changes() {
            return modCount;
        }
    }

    private final class KeySet extends AbstractSet<K> {
        public int size() {
            return size;
        }

        public void clear() {
            HashMap.this.clear();
        }

        public Iterator<K> iterator() {
            return eachKey();
        }

        public Spliterator<K> spliterator() {
            return splitKeys(this);
        }

        public boolean contains(Object o) {
            return containsKey(o);
        }

        public boolean remove(Object key) {
            return take(hash(key), key, false, null) != null;
        }

        public void forEach(Consumer<? super K> action) {
            if (action == null) throw new NullPointerException();
            each(node -> action.accept(node.key));
        }
    }

    private final class Values extends AbstractCollection<V> {
        public int size() {
            return size;
        }

        public void clear() {
            HashMap.this.clear();
        }

        public Iterator<V> iterator() {
            return eachValue();
        }

        public Spliterator<V> spliterator() {
            return splitValues(this);
        }

        public boolean contains(Object o) {
            return containsValue(o);
        }

        public void forEach(Consumer<? super V> action) {
            if (action == null) throw new NullPointerException();
            each(node -> action.accept(node.value));
        }
    }

    private final class EntrySet extends AbstractSet<Map.Entry<K, V>> {
        public int size() {
            return size;
        }

        public void clear() {
            HashMap.this.clear();
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return eachEntry();
        }

        public Spliterator<Map.Entry<K, V>> spliterator() {
            return splitEntries(this);
        }

        public boolean contains(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            int at = find(entry.getKey());
            return at != 0 && nodes[at].equals(entry);
        }

        public boolean remove(Object o) {
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            Object key = entry.getKey();
            return take(hash(key), key, true, entry.getValue()) != null;
        }

        public void forEach(Consumer<? super Map.Entry<K, V>> action) {
            if (action == null) throw new NullPointerException();
            each(node -> action.accept(node));
        }
    }

    /** Forgets all entries and also how many there were. */
    void restart() {
        buckets = null;
        nodes = null;
        next = null;
        free = null;
        freeCount = 0;
        last = 0;
        size = 0;
        modCount = 0;
        threshold = 0;
    }

    /** The table of the copy has the size that one for these entries gets, as in Java. */
    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            HashMap<K, V> copy = (HashMap<K, V>) super.clone();
            copy.restart();
            copy.putEach(this, false);
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    final int capacity() {
        return buckets != null ? buckets.length : threshold > 0 ? threshold : FIRST_CAPACITY;
    }

    final float loadFactor() {
        return loadFactor;
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        int capacity = capacity();
        s.defaultWriteObject();
        s.writeInt(capacity);
        s.writeInt(size);
        for (Iterator<Map.Entry<K, V>> entries = eachEntry(); entries.hasNext(); ) {
            Map.Entry<K, V> entry = entries.next();
            s.writeObject(entry.getKey());
            s.writeObject(entry.getValue());
        }
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        loadFactor = s.readFields().get("loadFactor", 0.75f);
        if (!(loadFactor > 0)) throw new InvalidObjectException("Illegal load factor: " + loadFactor);
        loadFactor = Math.min(Math.max(0.25f, loadFactor), 4);
        restart();
        // The capacity follows from the number of the entries.
        s.readInt();
        int count = s.readInt();
        if (count < 0) throw new InvalidObjectException("Illegal mappings count: " + count);
        if (count == 0) return;
        float needed = count / loadFactor + 1;
        threshold = needed < FIRST_CAPACITY ? FIRST_CAPACITY : needed >= LAST_CAPACITY ? LAST_CAPACITY : powerOfTwo((int) needed);
        grow();
        for (int i = 0; i < count; i++) {
            K key = (K) s.readObject();
            V value = (V) s.readObject();
            put(key, value, false, false);
        }
    }
}
