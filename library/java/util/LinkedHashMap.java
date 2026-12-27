package java.util;

import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** Its order is a list of places like the buckets of a HashMap, so the entries do not refer to each other here either. */
public class LinkedHashMap<K, V> extends HashMap<K, V> implements Map<K, V> {
    private static final long serialVersionUID = 1;

    /** The places next to each one, or 0. Place 0 has the last and the first one: the list is a ring through it. */
    private transient int[] before = new int[16];
    private transient int[] after = new int[16];
    private final boolean accessOrder;

    public LinkedHashMap(int initialCapacity, float loadFactor) {
        this(initialCapacity, loadFactor, false);
    }

    public LinkedHashMap(int initialCapacity) {
        super(initialCapacity);
        accessOrder = false;
    }

    public LinkedHashMap() {
        accessOrder = false;
    }

    public LinkedHashMap(Map<? extends K, ? extends V> m) {
        accessOrder = false;
        putEach(m, false);
    }

    public LinkedHashMap(int initialCapacity, float loadFactor, boolean accessOrder) {
        super(initialCapacity, loadFactor);
        this.accessOrder = accessOrder;
    }

    void added(int at) {
        if (at >= before.length) {
            before = Arrays.copyOf(before, nodes.length);
            after = Arrays.copyOf(after, nodes.length);
        }
        before[at] = before[0];
        after[at] = 0;
        after[before[0]] = at;
        before[0] = at;
    }

    void removed(int at) {
        after[before[at]] = after[at];
        before[after[at]] = before[at];
        // Whoever is at this entry finds no other, as in Java.
        after[at] = 0;
    }

    void used(int at) {
        if (!accessOrder || before[0] == at) return;
        removed(at);
        added(at);
        modCount++;
    }

    void addedLast() {
        int first = after[0];
        if (first == 0) return;
        Node<K, V> eldest = nodes[first];
        if (removeEldestEntry(eldest)) take(eldest.hash, eldest.key, false, null);
    }

    protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
        return false;
    }

    public boolean containsValue(Object value) {
        for (int at = after[0]; at != 0; at = after[at]) if (AbstractMap.same(value, nodes[at].value)) return true;
        return false;
    }

    public V get(Object key) {
        return getOrDefault(key, null);
    }

    public V getOrDefault(Object key, V defaultValue) {
        int at = find(key);
        if (at == 0) return defaultValue;
        used(at);
        return nodes[at].value;
    }

    public void clear() {
        super.clear();
        before[0] = 0;
        after[0] = 0;
    }

    public Set<K> keySet() {
        return super.keySet();
    }

    public Collection<V> values() {
        return super.values();
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return super.entrySet();
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        super.forEach(action);
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        super.replaceAll(function);
    }

    void each(Consumer<Node<K, V>> action) {
        int expected = modCount;
        for (int at = after[0]; at != 0; at = after[at]) if (nodes[at] != null) action.accept(nodes[at]);
        same(expected);
    }

    Spliterator<K> splitKeys(Set<K> keys) {
        return Spliterators.spliterator(keys, Spliterator.SIZED | Spliterator.ORDERED | Spliterator.DISTINCT);
    }

    Spliterator<V> splitValues(Collection<V> values) {
        return Spliterators.spliterator(values, Spliterator.SIZED | Spliterator.ORDERED);
    }

    Spliterator<Map.Entry<K, V>> splitEntries(Set<Map.Entry<K, V>> entries) {
        return Spliterators.spliterator(entries, Spliterator.SIZED | Spliterator.ORDERED | Spliterator.DISTINCT);
    }

    Iterator<K> eachKey() {
        return new LinkedKeyIterator();
    }

    Iterator<V> eachValue() {
        return new LinkedValueIterator();
    }

    Iterator<Map.Entry<K, V>> eachEntry() {
        return new LinkedEntryIterator();
    }

    private abstract class LinkedHashIterator {
        private int following = after[0];
        private Node<K, V> current;
        private int expected = modCount;

        public final boolean hasNext() {
            return following != 0;
        }

        final Node<K, V> nextNode() {
            same(expected);
            if (following == 0) throw new NoSuchElementException();
            current = nodes[following];
            following = after[following];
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

    private final class LinkedKeyIterator extends LinkedHashIterator implements Iterator<K> {
        public K next() {
            return nextNode().key;
        }
    }

    private final class LinkedValueIterator extends LinkedHashIterator implements Iterator<V> {
        public V next() {
            return nextNode().value;
        }
    }

    private final class LinkedEntryIterator extends LinkedHashIterator implements Iterator<Map.Entry<K, V>> {
        public Map.Entry<K, V> next() {
            return nextNode();
        }
    }

    void restart() {
        super.restart();
        before = new int[16];
        after = new int[16];
    }
}
