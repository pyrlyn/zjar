package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * The entries come in the order of Java. As in a {@link HashMap}, they do not refer to each other: a bucket is a list
 * of places in {@code nodes}.
 */
public class Hashtable<K, V> extends Dictionary<K, V> implements Map<K, V>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 11;
    private static final int LAST_CAPACITY = Integer.MAX_VALUE - 8;

    /** The first place of each bucket. 0 is no place. */
    private transient int[] buckets;
    private transient Node<K, V>[] nodes;
    /** The place after each one in its bucket, or after a free one the next free one. */
    private transient int[] next;
    private transient int free;
    /** The last place that was ever taken. */
    private transient int last;
    private transient int count;
    private transient int modCount;
    private int threshold;
    private float loadFactor;

    private static final class Node<K, V> implements Map.Entry<K, V> {
        final int hash;
        final K key;
        V value;

        Node(int hash, K key, V value) {
            this.hash = hash;
            this.key = key;
            this.value = value;
        }

        public K getKey() {
            return key;
        }

        public V getValue() {
            return value;
        }

        public V setValue(V value) {
            if (value == null) throw new NullPointerException();
            V old = this.value;
            this.value = value;
            return old;
        }

        public boolean equals(Object o) {
            return AbstractMap.equalEntries(this, o);
        }

        public int hashCode() {
            return hash ^ Objects.hashCode(value);
        }

        public String toString() {
            return key.toString() + "=" + value.toString();
        }
    }

    public Hashtable(int initialCapacity, float loadFactor) {
        if (initialCapacity < 0) throw new IllegalArgumentException("Illegal Capacity: " + initialCapacity);
        if (!(loadFactor > 0)) throw new IllegalArgumentException("Illegal Load: " + loadFactor);
        this.loadFactor = loadFactor;
        buckets = new int[initialCapacity == 0 ? 1 : initialCapacity];
        limit();
    }

    public Hashtable(int initialCapacity) {
        this(initialCapacity, 0.75f);
    }

    public Hashtable() {
        this(FIRST_CAPACITY, 0.75f);
    }

    public Hashtable(Map<? extends K, ? extends V> t) {
        this(Math.max(2 * t.size(), FIRST_CAPACITY), 0.75f);
        putAll(t);
    }

    /** For {@link Properties}, which keeps its entries elsewhere. */
    Hashtable(Void dummy) {
        loadFactor = 0.75f;
    }

    private void limit() {
        threshold = (int) Math.min(buckets.length * loadFactor, LAST_CAPACITY + 1);
    }

    private int bucketOf(int hash) {
        return (hash & Integer.MAX_VALUE) % buckets.length;
    }

    /** The place of the entry with the key, or 0. */
    private int find(Object key) {
        int hash = key.hashCode();
        for (int at = buckets[bucketOf(hash)]; at != 0; at = next[at]) if (nodes[at].hash == hash && nodes[at].key.equals(key)) return at;
        return 0;
    }

    public synchronized int size() {
        return count;
    }

    public synchronized boolean isEmpty() {
        return count == 0;
    }

    public synchronized Enumeration<K> keys() {
        return count == 0 ? Collections.emptyEnumeration() : new Keys(false);
    }

    public synchronized Enumeration<V> elements() {
        return count == 0 ? Collections.emptyEnumeration() : new Elements(false);
    }

    public synchronized boolean contains(Object value) {
        if (value == null) throw new NullPointerException();
        for (int i = buckets.length; i-- > 0; ) for (int at = buckets[i]; at != 0; at = next[at]) if (nodes[at].value.equals(value)) return true;
        return false;
    }

    public boolean containsValue(Object value) {
        return contains(value);
    }

    public synchronized boolean containsKey(Object key) {
        return find(key) != 0;
    }

    public synchronized V get(Object key) {
        int at = find(key);
        return at == 0 ? null : nodes[at].value;
    }

    protected void rehash() {
        int[] old = buckets;
        int capacity = old.length * 2 + 1;
        if (capacity < 0 || capacity > LAST_CAPACITY) {
            if (old.length == LAST_CAPACITY) return;
            capacity = LAST_CAPACITY;
        }
        modCount++;
        buckets = new int[capacity];
        limit();
        for (int i = old.length; i-- > 0; ) {
            for (int at = old[i]; at != 0; ) {
                int after = next[at];
                int to = bucketOf(nodes[at].hash);
                next[at] = buckets[to];
                buckets[to] = at;
                at = after;
            }
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void add(K key, V value) {
        int hash = key.hashCode();
        if (count >= threshold) rehash();
        int at = free;
        if (at != 0) {
            free = next[at];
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
        int i = bucketOf(hash);
        nodes[at] = new Node<>(hash, key, value);
        next[at] = buckets[i];
        buckets[i] = at;
        count++;
        modCount++;
    }

    /** Removes the entry with the key, and with {@code value} if {@code match}. */
    private Node<K, V> take(Object key, boolean match, Object value) {
        int hash = key.hashCode();
        int i = bucketOf(hash);
        int before = 0;
        for (int at = buckets[i]; at != 0; at = next[at]) {
            Node<K, V> node = nodes[at];
            if (node.hash == hash && node.key.equals(key)) {
                if (match && !node.value.equals(value)) return null;
                if (before == 0) buckets[i] = next[at];
                else next[before] = next[at];
                nodes[at] = null;
                next[at] = free;
                free = at;
                modCount++;
                count--;
                return node;
            }
            before = at;
        }
        return null;
    }

    public synchronized V put(K key, V value) {
        if (value == null) throw new NullPointerException();
        int at = find(key);
        if (at != 0) return nodes[at].setValue(value);
        add(key, value);
        return null;
    }

    public synchronized V remove(Object key) {
        Node<K, V> node = take(key, false, null);
        return node == null ? null : node.value;
    }

    public synchronized void putAll(Map<? extends K, ? extends V> t) {
        for (Map.Entry<? extends K, ? extends V> entry : t.entrySet()) put(entry.getKey(), entry.getValue());
    }

    public synchronized void clear() {
        Arrays.fill(buckets, 0);
        if (nodes != null) Arrays.fill(nodes, null);
        modCount++;
        count = 0;
        last = 0;
        free = 0;
    }

    public synchronized String toString() {
        StringBuilder text = new StringBuilder("{");
        for (Map.Entry<K, V> entry : entrySet()) {
            if (text.length() > 1) text.append(", ");
            K key = entry.getKey();
            V value = entry.getValue();
            text.append(key == this ? "(this Map)" : key.toString()).append('=').append(value == this ? "(this Map)" : value.toString());
        }
        return text.append('}').toString();
    }

    public Set<K> keySet() {
        return new KeySet();
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return new EntrySet();
    }

    public Collection<V> values() {
        return new Values();
    }

    public synchronized boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof Map)) return false;
        Map<?, ?> map = (Map<?, ?>) o;
        if (map.size() != size()) return false;
        try {
            for (Map.Entry<K, V> entry : entrySet()) if (!entry.getValue().equals(map.get(entry.getKey()))) return false;
        } catch (ClassCastException | NullPointerException e) {
            return false;
        }
        return true;
    }

    public synchronized int hashCode() {
        int hash = 0;
        for (int first : buckets) for (int at = first; at != 0; at = next[at]) hash += nodes[at].hashCode();
        return hash;
    }

    public synchronized V getOrDefault(Object key, V defaultValue) {
        V value = get(key);
        return value == null ? defaultValue : value;
    }

    private void same(int expected) {
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    public synchronized void forEach(BiConsumer<? super K, ? super V> action) {
        if (action == null) throw new NullPointerException();
        int expected = modCount;
        for (int first : buckets) {
            for (int at = first; at != 0; at = next[at]) {
                action.accept(nodes[at].key, nodes[at].value);
                same(expected);
            }
        }
    }

    public synchronized void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        if (function == null) throw new NullPointerException();
        int expected = modCount;
        for (int first : buckets) {
            for (int at = first; at != 0; at = next[at]) {
                V value = function.apply(nodes[at].key, nodes[at].value);
                if (value == null) throw new NullPointerException();
                nodes[at].value = value;
                same(expected);
            }
        }
    }

    public synchronized V putIfAbsent(K key, V value) {
        if (value == null) throw new NullPointerException();
        int at = find(key);
        if (at != 0) return nodes[at].value;
        add(key, value);
        return null;
    }

    public synchronized boolean remove(Object key, Object value) {
        if (value == null) throw new NullPointerException();
        return take(key, true, value) != null;
    }

    public synchronized boolean replace(K key, V oldValue, V newValue) {
        if (oldValue == null || newValue == null) throw new NullPointerException();
        int at = find(key);
        if (at == 0 || !nodes[at].value.equals(oldValue)) return false;
        nodes[at].value = newValue;
        return true;
    }

    public synchronized V replace(K key, V value) {
        if (value == null) throw new NullPointerException();
        int at = find(key);
        return at == 0 ? null : nodes[at].setValue(value);
    }

    /** What a method computed takes the place of the value, or null the entry with it. */
    private V computed(K key, int at, V value) {
        if (value == null) take(key, false, null);
        else nodes[at].value = value;
        return value;
    }

    public synchronized V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        if (mappingFunction == null) throw new NullPointerException();
        int at = find(key);
        if (at != 0) return nodes[at].value;
        int expected = modCount;
        V value = mappingFunction.apply(key);
        same(expected);
        if (value != null) add(key, value);
        return value;
    }

    public synchronized V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null) throw new NullPointerException();
        int at = find(key);
        if (at == 0) return null;
        int expected = modCount;
        V value = remappingFunction.apply(key, nodes[at].value);
        same(expected);
        return computed(key, at, value);
    }

    public synchronized V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null) throw new NullPointerException();
        int at = find(key);
        int expected = modCount;
        V value = remappingFunction.apply(key, at == 0 ? null : nodes[at].value);
        same(expected);
        if (at != 0) return computed(key, at, value);
        if (value != null) add(key, value);
        return value;
    }

    public synchronized V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        if (remappingFunction == null) throw new NullPointerException();
        int at = find(key);
        if (at == 0) {
            if (value != null) add(key, value);
            return value;
        }
        int expected = modCount;
        V merged = remappingFunction.apply(nodes[at].value, value);
        same(expected);
        return computed(key, at, merged);
    }

    /** Goes through the buckets from the last one. As an Enumeration it does not tell of changes. */
    private abstract class Each {
        private final boolean iterator;
        private int[] all = buckets;
        private int bucket = all.length;
        private int following;
        private Node<K, V> current;
        private int expected = modCount;

        Each(boolean iterator) {
            this.iterator = iterator;
        }

        public final boolean hasMoreElements() {
            while (following == 0 && bucket > 0) following = all[--bucket];
            return following != 0;
        }

        public final boolean hasNext() {
            return hasMoreElements();
        }

        final Node<K, V> nextNode() {
            if (!hasMoreElements() || nodes[following] == null) throw new NoSuchElementException("Hashtable Enumerator");
            current = nodes[following];
            following = next[following];
            return current;
        }

        final Node<K, V> nextChecked() {
            same(expected);
            return nextNode();
        }

        public final void remove() {
            if (!iterator) throw new UnsupportedOperationException();
            if (current == null) throw new IllegalStateException("Hashtable Enumerator");
            same(expected);
            take(current.key, false, null);
            expected = modCount;
            current = null;
        }
    }

    private final class Keys extends Each implements Enumeration<K>, Iterator<K> {
        Keys(boolean iterator) {
            super(iterator);
        }

        public K nextElement() {
            return nextNode().key;
        }

        public K next() {
            return nextChecked().key;
        }
    }

    private final class Elements extends Each implements Enumeration<V>, Iterator<V> {
        Elements(boolean iterator) {
            super(iterator);
        }

        public V nextElement() {
            return nextNode().value;
        }

        public V next() {
            return nextChecked().value;
        }
    }

    private final class Entries extends Each implements Iterator<Map.Entry<K, V>> {
        Entries() {
            super(true);
        }

        public Map.Entry<K, V> next() {
            return nextChecked();
        }
    }

    private final class KeySet extends AbstractSet<K> {
        public int size() {
            return count;
        }

        public void clear() {
            Hashtable.this.clear();
        }

        public Iterator<K> iterator() {
            return count == 0 ? Collections.emptyIterator() : new Keys(true);
        }

        public boolean contains(Object o) {
            return containsKey(o);
        }

        public boolean remove(Object o) {
            return Hashtable.this.remove(o) != null;
        }
    }

    private final class Values extends AbstractCollection<V> {
        public int size() {
            return count;
        }

        public void clear() {
            Hashtable.this.clear();
        }

        public Iterator<V> iterator() {
            return count == 0 ? Collections.emptyIterator() : new Elements(true);
        }

        public boolean contains(Object o) {
            return containsValue(o);
        }
    }

    private final class EntrySet extends AbstractSet<Map.Entry<K, V>> {
        public int size() {
            return count;
        }

        public void clear() {
            Hashtable.this.clear();
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return count == 0 ? Collections.emptyIterator() : new Entries();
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
            return take(entry.getKey(), true, entry.getValue()) != null;
        }
    }

    @SuppressWarnings("unchecked")
    public synchronized Object clone() {
        Hashtable<K, V> copy = (Hashtable<K, V>) copy();
        copy.buckets = buckets.clone();
        copy.modCount = 0;
        if (nodes == null) return copy;
        copy.next = next.clone();
        copy.nodes = nodes.clone();
        for (int i = 0; i < copy.nodes.length; i++) {
            Node<K, V> node = nodes[i];
            if (node != null) copy.nodes[i] = new Node<>(node.hash, node.key, node.value);
        }
        return copy;
    }

    /** With the same arrays. */
    final Object copy() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        writeTable(s);
    }

    /** With so many buckets a table is read, unless it had fewer. */
    static int room(int size, float loadFactor, int more) {
        int length = (int) (size / loadFactor) + 3 + more;
        return length > size && (length & 1) == 0 ? length - 1 : length;
    }

    /** For the one without buckets. */
    final void setTable(int size) {
        loadFactor = 0.75f;
        threshold = (int) (size * loadFactor);
    }

    /** The last entry comes first. */
    void writeTable(ObjectOutputStream s) throws IOException {
        int[] places = new int[count];
        synchronized (this) {
            s.defaultWriteObject();
            s.writeInt(buckets.length);
            s.writeInt(count);
            int all = 0;
            for (int first : buckets) for (int at = first; at != 0; at = next[at]) places[all++] = at;
        }
        for (int i = places.length; i-- > 0; ) {
            s.writeObject(nodes[places[i]].key);
            s.writeObject(nodes[places[i]].value);
        }
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        readTable(s);
    }

    @SuppressWarnings("unchecked")
    void readTable(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        if (!(loadFactor > 0)) throw new StreamCorruptedException("Illegal load factor: " + loadFactor);
        loadFactor = Math.min(Math.max(0.25f, loadFactor), 4);
        int capacity = s.readInt();
        int size = s.readInt();
        if (size < 0) throw new StreamCorruptedException("Illegal # of Elements: " + size);
        capacity = Math.max(capacity, (int) (size / loadFactor) + 1);
        buckets = new int[Math.min(room(size + size / 20, loadFactor, 0), capacity)];
        limit();
        int full = threshold;
        // There is room for all.
        threshold = Integer.MAX_VALUE;
        for (int i = 0; i < size; i++) {
            K key = (K) s.readObject();
            V value = (V) s.readObject();
            if (value == null || find(key) != 0) throw new StreamCorruptedException();
            add(key, value);
        }
        threshold = full;
        modCount = 0;
    }
}
