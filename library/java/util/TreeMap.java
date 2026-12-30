package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A red-black tree as in Cormen, Leiserson, Rivest and Stein, "Introduction to Algorithms". It has the shape of
 * Java's, so a comparator is asked for the same keys in the same order.
 *
 * The entries are linked by their places in {@code nodes} and not by references. So only a key or a value can lead
 * from a map back to itself. Many methods have a {@code side}: 0 is where the keys are less, and 1 where they are
 * greater.
 */
public class TreeMap<K, V> extends AbstractMap<K, V> implements NavigableMap<K, V>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;
    private static final int FIRST_CAPACITY = 8;

    @SuppressWarnings("serial")
    private final Comparator<? super K> comparator;
    /** Place 0 has none. */
    private transient Node<K, V>[] nodes;
    /** Two for each place: that of the lesser keys, and then that of the greater. The first of place 0 is the root. */
    private transient int[] children;
    /** Of a free place: the next free one. */
    private transient int[] parent;
    private transient boolean[] red;
    private transient int free;
    /** The last place that was ever taken. */
    private transient int last;
    private transient int size;
    private transient int modCount;

    static final class Node<K, V> implements Map.Entry<K, V> {
        final K key;
        V value;

        Node(K key, V value) {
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
            V old = this.value;
            this.value = value;
            return old;
        }

        public boolean equals(Object o) {
            return AbstractMap.equalEntries(this, o);
        }

        public int hashCode() {
            return Objects.hashCode(key) ^ Objects.hashCode(value);
        }

        public String toString() {
            return key + "=" + value;
        }
    }

    public TreeMap() {
        this((Comparator<? super K>) null);
    }

    public TreeMap(Comparator<? super K> comparator) {
        this.comparator = comparator;
        reserve(FIRST_CAPACITY);
    }

    public TreeMap(Map<? extends K, ? extends V> m) {
        this((Comparator<? super K>) null);
        putAll(m);
    }

    public TreeMap(SortedMap<K, ? extends V> m) {
        this(m.comparator());
        build(m.size(), m.entrySet().iterator(), null, null);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void reserve(int capacity) {
        nodes = (Node<K, V>[]) new Node[capacity];
        children = new int[capacity * 2];
        parent = new int[capacity];
        red = new boolean[capacity];
    }

    @SuppressWarnings("unchecked")
    final int compare(Object k1, Object k2) {
        return comparator == null ? ((Comparable<? super K>) k1).compareTo((K) k2) : comparator.compare((K) k1, (K) k2);
    }

    private int sideOf(int at) {
        return children[2 * parent[at] + 1] == at ? 1 : 0;
    }

    /** The last place in a subtree, on one side of it. */
    private int end(int at, int side) {
        while (children[2 * at + side] != 0) at = children[2 * at + side];
        return at;
    }

    /** The place of the first or the last entry, or 0. */
    private int end(int side) {
        int root = children[0];
        return root == 0 ? 0 : end(root, side);
    }

    /** The place of the entry next to one, or 0. */
    private int step(int at, int side) {
        int to = children[2 * at + side];
        if (to != 0) return end(to, 1 - side);
        while (at != 0 && sideOf(at) == side) at = parent[at];
        return at == 0 ? 0 : parent[at];
    }

    /** The place of the entry with the key, or 0. */
    private int find(Object key) {
        if (comparator == null) {
            Objects.requireNonNull(key);
            // An empty map refuses it too.
            Comparable<?> k = (Comparable<?>) key;
        }
        for (int at = children[0]; at != 0; ) {
            int order = compare(key, nodes[at].key);
            if (order == 0) return at;
            at = children[2 * at + (order < 0 ? 0 : 1)];
        }
        return 0;
    }

    /** The place of the entry with the key. If there is none: {@code ~i} for the index in {@code children} where it belongs. */
    private int seek(K key) {
        int at = children[0];
        if (at == 0) return ~0;
        if (comparator == null) Objects.requireNonNull(key);
        while (true) {
            int order = compare(key, nodes[at].key);
            if (order == 0) return at;
            int i = 2 * at + (order < 0 ? 0 : 1);
            if (children[i] == 0) return ~i;
            at = children[i];
        }
    }

    /** The place of the nearest entry on one side of the key, or 0. */
    private int near(Object key, int side, boolean inclusive) {
        int found = 0;
        for (int at = children[0]; at != 0; ) {
            int order = compare(key, nodes[at].key);
            if (order == 0 && inclusive) return at;
            boolean beyond = side == 1 ? order < 0 : order > 0;
            if (beyond) found = at;
            at = children[2 * at + (beyond ? 1 - side : side)];
        }
        return found;
    }

    private void replace(int at, int with) {
        children[2 * parent[at] + sideOf(at)] = with;
        parent[with] = parent[at];
    }

    /** The place goes down to the side, and its child from the other one goes up. */
    private void rotate(int at, int side) {
        int up = children[2 * at + 1 - side];
        int inner = children[2 * up + side];
        replace(at, up);
        children[2 * at + 1 - side] = inner;
        if (inner != 0) parent[inner] = at;
        children[2 * up + side] = at;
        parent[at] = up;
    }

    private int place(K key, V value) {
        int at = free;
        if (at != 0) {
            free = parent[at];
        } else {
            at = ++last;
            if (at == nodes.length) {
                nodes = Arrays.copyOf(nodes, at * 2);
                children = Arrays.copyOf(children, at * 4);
                parent = Arrays.copyOf(parent, at * 2);
                red = Arrays.copyOf(red, at * 2);
            }
        }
        nodes[at] = new Node<>(key, value);
        return at;
    }

    /** A new entry for an index that {@code seek} found. */
    private void insert(int i, K key, V value) {
        // Java finds a key here that cannot be compared.
        if (size == 0) compare(key, key);
        int at = place(key, value);
        children[i] = at;
        parent[at] = i / 2;
        red[at] = true;
        while (red[parent[at]]) {
            int above = parent[at];
            int top = parent[above];
            int side = sideOf(above);
            int other = children[2 * top + 1 - side];
            if (red[other]) {
                red[above] = false;
                red[other] = false;
                red[top] = true;
                at = top;
            } else {
                if (sideOf(at) != side) {
                    at = above;
                    rotate(at, side);
                    above = parent[at];
                }
                red[above] = false;
                red[top] = true;
                rotate(top, 1 - side);
            }
        }
        red[children[0]] = false;
        size++;
        modCount++;
    }

    /** With a child on both sides, the place gets the next entry, and the place of that one gets free. */
    private void delete(int at) {
        modCount++;
        size--;
        if (children[2 * at] != 0 && children[2 * at + 1] != 0) {
            int next = step(at, 1);
            nodes[at] = nodes[next];
            at = next;
        }
        int child = children[2 * at] + children[2 * at + 1];
        replace(at, child);
        if (!red[at]) restore(child);
        nodes[at] = null;
        children[2 * at] = 0;
        children[2 * at + 1] = 0;
        red[at] = false;
        parent[at] = free;
        free = at;
    }

    /** The paths through the place have one black entry too few. It can be 0, with the parent of what was there. */
    private void restore(int at) {
        while (at != children[0] && !red[at]) {
            int above = parent[at];
            int side = children[2 * above + 1] == at ? 1 : 0;
            int other = children[2 * above + 1 - side];
            if (red[other]) {
                red[other] = false;
                red[above] = true;
                rotate(above, side);
                other = children[2 * above + 1 - side];
            }
            if (!red[children[2 * other]] && !red[children[2 * other + 1]]) {
                red[other] = true;
                at = above;
            } else {
                if (!red[children[2 * other + 1 - side]]) {
                    red[children[2 * other + side]] = false;
                    red[other] = true;
                    rotate(other, 1 - side);
                    other = children[2 * above + 1 - side];
                }
                red[other] = red[above];
                red[above] = false;
                red[children[2 * other + 1 - side]] = false;
                rotate(above, side);
                at = children[0];
            }
        }
        red[at] = false;
    }

    /** Fills an empty map without a comparison, from entries or from keys that all get the same value. */
    private void build(int count, Iterator<? extends Map.Entry<? extends K, ? extends V>> entries, Iterator<? extends K> keys, V value) {
        reserve(count + 1);
        // Only the deepest level is red, unless it is full.
        children[0] = build(0, count, 31 - Integer.numberOfLeadingZeros(count + 1), entries, keys, value);
        size = count;
    }

    private int build(int level, int count, int redLevel, Iterator<? extends Map.Entry<? extends K, ? extends V>> entries, Iterator<? extends K> keys, V value) {
        if (count == 0) return 0;
        int less = (count - 1) / 2;
        int left = build(level + 1, less, redLevel, entries, keys, value);
        int at;
        if (entries == null) {
            at = place(keys.next(), value);
        } else {
            Map.Entry<? extends K, ? extends V> entry = entries.next();
            at = place(entry.getKey(), entry.getValue());
        }
        red[at] = level == redLevel;
        int right = build(level + 1, count - 1 - less, redLevel, entries, keys, value);
        children[2 * at] = left;
        children[2 * at + 1] = right;
        if (left != 0) parent[left] = at;
        if (right != 0) parent[right] = at;
        return at;
    }

    /** For an empty TreeSet. */
    final void addSorted(SortedSet<? extends K> keys, V value) {
        modCount++;
        build(keys.size(), null, keys.iterator(), value);
    }

    private void same(int expected) {
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    private K key(int at) {
        if (at == 0) throw new NoSuchElementException();
        return nodes[at].key;
    }

    private K keyOrNull(int at) {
        return at == 0 ? null : nodes[at].key;
    }

    /** One that does not change. */
    private Map.Entry<K, V> export(int at) {
        return at == 0 ? null : new SimpleImmutableEntry<>(nodes[at]);
    }

    private Map.Entry<K, V> poll(int at) {
        Map.Entry<K, V> entry = export(at);
        if (at != 0) delete(at);
        return entry;
    }

    public int size() {
        return size;
    }

    public boolean containsKey(Object key) {
        return find(key) != 0;
    }

    public boolean containsValue(Object value) {
        for (int at = end(0); at != 0; at = step(at, 1)) if (AbstractMap.same(value, nodes[at].value)) return true;
        return false;
    }

    public V get(Object key) {
        int at = find(key);
        return at == 0 ? null : nodes[at].value;
    }

    public Comparator<? super K> comparator() {
        return comparator;
    }

    public K firstKey() {
        return key(end(0));
    }

    public K lastKey() {
        return key(end(1));
    }

    public void putAll(Map<? extends K, ? extends V> map) {
        int count = map.size();
        if (size == 0 && count != 0 && map instanceof SortedMap && Objects.equals(comparator, ((SortedMap<?, ?>) map).comparator())) {
            modCount++;
            build(count, map.entrySet().iterator(), null, null);
        } else {
            super.putAll(map);
        }
    }

    private V put(K key, V value, boolean onlyIfAbsent) {
        int at = seek(key);
        if (at < 0) {
            insert(~at, key, value);
            return null;
        }
        V old = nodes[at].value;
        if (!onlyIfAbsent || old == null) nodes[at].value = value;
        return old;
    }

    public V put(K key, V value) {
        return put(key, value, false);
    }

    public V putIfAbsent(K key, V value) {
        return put(key, value, true);
    }

    public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
        Objects.requireNonNull(mappingFunction);
        int at = seek(key);
        if (at > 0 && nodes[at].value != null) return nodes[at].value;
        int expected = modCount;
        V value = mappingFunction.apply(key);
        same(expected);
        if (at > 0) nodes[at].value = value;
        else if (value != null) insert(~at, key, value);
        return value;
    }

    /** The entry gets the value, or is removed for null. */
    private V computed(int at, K key, V value) {
        if (at > 0) {
            if (value == null) delete(at);
            else nodes[at].value = value;
        } else if (value != null) {
            insert(~at, key, value);
        }
        return value;
    }

    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        int at = find(key);
        if (at == 0 || nodes[at].value == null) return null;
        int expected = modCount;
        V value = remappingFunction.apply(key, nodes[at].value);
        same(expected);
        return computed(at, key, value);
    }

    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        int at = seek(key);
        int expected = modCount;
        V value = remappingFunction.apply(key, at > 0 ? nodes[at].value : null);
        same(expected);
        return computed(at, key, value);
    }

    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
        Objects.requireNonNull(remappingFunction);
        Objects.requireNonNull(value);
        int at = seek(key);
        if (at > 0 && nodes[at].value != null) {
            int expected = modCount;
            value = remappingFunction.apply(nodes[at].value, value);
            same(expected);
        }
        return computed(at, key, value);
    }

    public V remove(Object key) {
        int at = find(key);
        if (at == 0) return null;
        V old = nodes[at].value;
        delete(at);
        return old;
    }

    public void clear() {
        modCount++;
        size = 0;
        last = 0;
        free = 0;
        Arrays.fill(nodes, null);
        Arrays.fill(children, 0);
        Arrays.fill(red, false);
    }

    public Map.Entry<K, V> firstEntry() {
        return export(end(0));
    }

    public Map.Entry<K, V> lastEntry() {
        return export(end(1));
    }

    public Map.Entry<K, V> pollFirstEntry() {
        return poll(end(0));
    }

    public Map.Entry<K, V> pollLastEntry() {
        return poll(end(1));
    }

    public Map.Entry<K, V> lowerEntry(K key) {
        return export(near(key, 0, false));
    }

    public K lowerKey(K key) {
        return keyOrNull(near(key, 0, false));
    }

    public Map.Entry<K, V> floorEntry(K key) {
        return export(near(key, 0, true));
    }

    public K floorKey(K key) {
        return keyOrNull(near(key, 0, true));
    }

    public Map.Entry<K, V> ceilingEntry(K key) {
        return export(near(key, 1, true));
    }

    public K ceilingKey(K key) {
        return keyOrNull(near(key, 1, true));
    }

    public Map.Entry<K, V> higherEntry(K key) {
        return export(near(key, 1, false));
    }

    public K higherKey(K key) {
        return keyOrNull(near(key, 1, false));
    }

    private SubMap<K, V> all(boolean descending) {
        return new SubMap<>(this, true, null, true, true, null, true, descending);
    }

    public Set<K> keySet() {
        return navigableKeySet();
    }

    public NavigableSet<K> navigableKeySet() {
        return new KeySet<>(this);
    }

    public NavigableSet<K> descendingKeySet() {
        return descendingMap().navigableKeySet();
    }

    public Collection<V> values() {
        return new Values<>(this);
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return all(false).entrySet();
    }

    public NavigableMap<K, V> descendingMap() {
        return all(true);
    }

    public NavigableMap<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
        return new SubMap<>(this, false, fromKey, fromInclusive, false, toKey, toInclusive, false);
    }

    public NavigableMap<K, V> headMap(K toKey, boolean inclusive) {
        return new SubMap<>(this, true, null, true, false, toKey, inclusive, false);
    }

    public NavigableMap<K, V> tailMap(K fromKey, boolean inclusive) {
        return new SubMap<>(this, false, fromKey, inclusive, true, null, true, false);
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

    public boolean replace(K key, V oldValue, V newValue) {
        int at = find(key);
        if (at == 0 || !Objects.equals(oldValue, nodes[at].value)) return false;
        nodes[at].value = newValue;
        return true;
    }

    public V replace(K key, V value) {
        int at = find(key);
        if (at == 0) return null;
        V old = nodes[at].value;
        nodes[at].value = value;
        return old;
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        Objects.requireNonNull(action);
        int expected = modCount;
        for (int at = end(0); at != 0; at = step(at, 1)) {
            action.accept(nodes[at].key, nodes[at].value);
            same(expected);
        }
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        Objects.requireNonNull(function);
        int expected = modCount;
        for (int at = end(0); at != 0; at = step(at, 1)) {
            Node<K, V> node = nodes[at];
            node.value = function.apply(node.key, node.value);
            same(expected);
        }
    }

    /** Goes to one side, up to an entry that does not belong to it, or to the end for null. */
    private static final class Entries<K, V> implements Iterator<Map.Entry<K, V>> {
        private final TreeMap<K, V> map;
        private final int side;
        private final Node<K, V> fence;
        private int next;
        private int returned;
        private int expected;

        Entries(TreeMap<K, V> map, int side, int first, int fence) {
            this.map = map;
            this.side = side;
            this.fence = map.nodes[fence];
            next = first;
            expected = map.modCount;
        }

        public boolean hasNext() {
            return next != 0 && (fence == null || map.nodes[next] != fence);
        }

        public Node<K, V> next() {
            if (!hasNext()) throw new NoSuchElementException();
            map.same(expected);
            returned = next;
            next = map.step(next, side);
            return map.nodes[returned];
        }

        public void remove() {
            if (returned == 0) throw new IllegalStateException();
            map.same(expected);
            // The next entry comes to this place.
            if (side == 1 && map.children[2 * returned] != 0 && map.children[2 * returned + 1] != 0) next = returned;
            map.delete(returned);
            returned = 0;
            expected = map.modCount;
        }
    }

    private static final class Keys<K> implements Iterator<K> {
        private final Entries<K, ?> entries;

        Keys(Entries<K, ?> entries) {
            this.entries = entries;
        }

        public boolean hasNext() {
            return entries.hasNext();
        }

        public K next() {
            return entries.next().key;
        }

        public void remove() {
            entries.remove();
        }
    }

    /** The entries from one key to another, or in the other direction. */
    private static final class SubMap<K, V> extends AbstractMap<K, V> implements NavigableMap<K, V>, Serializable {
        private static final long serialVersionUID = 1;
        private final TreeMap<K, V> m;
        private final boolean fromStart;
        @SuppressWarnings("serial")
        private final K lo;
        private final boolean loInclusive;
        private final boolean toEnd;
        @SuppressWarnings("serial")
        private final K hi;
        private final boolean hiInclusive;
        private final boolean descending;
        /** The size, counted when the map had sizeModCount changes. */
        private transient int size = -1;
        private transient int sizeModCount;

        SubMap(TreeMap<K, V> m, boolean fromStart, K lo, boolean loInclusive, boolean toEnd, K hi, boolean hiInclusive, boolean descending) {
            if (!fromStart && !toEnd) {
                if (m.compare(lo, hi) > 0) throw new IllegalArgumentException("fromKey > toKey");
            } else {
                // Refuses a key that cannot be compared.
                if (!fromStart) m.compare(lo, lo);
                if (!toEnd) m.compare(hi, hi);
            }
            this.m = m;
            this.fromStart = fromStart;
            this.lo = lo;
            this.loInclusive = loInclusive;
            this.toEnd = toEnd;
            this.hi = hi;
            this.hiInclusive = hiInclusive;
            this.descending = descending;
        }

        private boolean tooLow(Object key) {
            if (fromStart) return false;
            int order = m.compare(key, lo);
            return order < 0 || order == 0 && !loInclusive;
        }

        private boolean tooHigh(Object key) {
            if (toEnd) return false;
            int order = m.compare(key, hi);
            return order > 0 || order == 0 && !hiInclusive;
        }

        private boolean inRange(Object key) {
            return !tooLow(key) && !tooHigh(key);
        }

        /** As the end of a part of this one, which can leave it out as this one does. */
        private void checkEnd(Object key, boolean inclusive, String name) {
            boolean fits = inclusive ? inRange(key) : (fromStart || m.compare(key, lo) >= 0) && (toEnd || m.compare(hi, key) >= 0);
            if (!fits) throw new IllegalArgumentException(name + " out of range");
        }

        /** In the order of the tree, as the next two. The place of the first or the last entry, or 0. */
        private int end(int side) {
            int at;
            if (side == 0) at = fromStart ? m.end(0) : m.near(lo, 1, loInclusive);
            else at = toEnd ? m.end(1) : m.near(hi, 0, hiInclusive);
            return within(at, 1 - side);
        }

        /** Checks one side only. */
        private int within(int at, int side) {
            return at == 0 || (side == 1 ? tooHigh(m.nodes[at].key) : tooLow(m.nodes[at].key)) ? 0 : at;
        }

        private int near(Object key, int side, boolean inclusive) {
            if (side == 1 ? tooLow(key) : tooHigh(key)) return end(1 - side);
            return within(m.near(key, side, inclusive), side);
        }

        private int first() {
            return end(descending ? 1 : 0);
        }

        private int last() {
            return end(descending ? 0 : 1);
        }

        private int before(K key, boolean inclusive) {
            return near(key, descending ? 1 : 0, inclusive);
        }

        private int after(K key, boolean inclusive) {
            return near(key, descending ? 0 : 1, inclusive);
        }

        private Entries<K, V> entries(boolean backwards) {
            int side = descending == backwards ? 1 : 0;
            int first = end(1 - side);
            int fence;
            if (side == 1) fence = toEnd ? 0 : m.near(hi, 1, !hiInclusive);
            else fence = fromStart ? 0 : m.near(lo, 0, !loInclusive);
            return new Entries<>(m, side, first, fence);
        }

        public boolean isEmpty() {
            if (fromStart && toEnd) return m.isEmpty();
            // Java asks about the upper limit twice.
            return within(end(0), 1) == 0;
        }

        public int size() {
            if (fromStart && toEnd) return m.size();
            if (size == -1 || sizeModCount != m.modCount) {
                sizeModCount = m.modCount;
                size = 0;
                for (Entries<K, V> it = entries(false); it.hasNext(); it.next()) size++;
            }
            return size;
        }

        public boolean containsKey(Object key) {
            return inRange(key) && m.containsKey(key);
        }

        private void check(Object key) {
            if (!inRange(key)) throw new IllegalArgumentException("key out of range");
        }

        public V put(K key, V value) {
            check(key);
            return m.put(key, value);
        }

        public V putIfAbsent(K key, V value) {
            check(key);
            return m.putIfAbsent(key, value);
        }

        public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> remappingFunction) {
            check(key);
            return m.merge(key, value, remappingFunction);
        }

        public V computeIfAbsent(K key, Function<? super K, ? extends V> mappingFunction) {
            if (inRange(key)) return m.computeIfAbsent(key, mappingFunction);
            if (mappingFunction.apply(key) == null) return null;
            throw new IllegalArgumentException("key out of range");
        }

        public V compute(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            if (inRange(key)) return m.compute(key, remappingFunction);
            if (remappingFunction.apply(key, null) == null) return null;
            throw new IllegalArgumentException("key out of range");
        }

        public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> remappingFunction) {
            return inRange(key) ? m.computeIfPresent(key, remappingFunction) : null;
        }

        public V get(Object key) {
            return inRange(key) ? m.get(key) : null;
        }

        public V remove(Object key) {
            return inRange(key) ? m.remove(key) : null;
        }

        public Map.Entry<K, V> ceilingEntry(K key) {
            return m.export(after(key, true));
        }

        public K ceilingKey(K key) {
            return m.keyOrNull(after(key, true));
        }

        public Map.Entry<K, V> higherEntry(K key) {
            return m.export(after(key, false));
        }

        public K higherKey(K key) {
            return m.keyOrNull(after(key, false));
        }

        public Map.Entry<K, V> floorEntry(K key) {
            return m.export(before(key, true));
        }

        public K floorKey(K key) {
            return m.keyOrNull(before(key, true));
        }

        public Map.Entry<K, V> lowerEntry(K key) {
            return m.export(before(key, false));
        }

        public K lowerKey(K key) {
            return m.keyOrNull(before(key, false));
        }

        public K firstKey() {
            return m.key(first());
        }

        public K lastKey() {
            return m.key(last());
        }

        public Map.Entry<K, V> firstEntry() {
            return m.export(first());
        }

        public Map.Entry<K, V> lastEntry() {
            return m.export(last());
        }

        public Map.Entry<K, V> pollFirstEntry() {
            return m.poll(first());
        }

        public Map.Entry<K, V> pollLastEntry() {
            return m.poll(last());
        }

        public Comparator<? super K> comparator() {
            return descending ? Collections.reverseOrder(m.comparator) : m.comparator;
        }

        public Set<K> keySet() {
            return navigableKeySet();
        }

        public NavigableSet<K> navigableKeySet() {
            return new KeySet<>(this);
        }

        public NavigableSet<K> descendingKeySet() {
            return descendingMap().navigableKeySet();
        }

        public NavigableMap<K, V> descendingMap() {
            return new SubMap<>(m, fromStart, lo, loInclusive, toEnd, hi, hiInclusive, !descending);
        }

        public NavigableMap<K, V> subMap(K fromKey, boolean fromInclusive, K toKey, boolean toInclusive) {
            checkEnd(fromKey, fromInclusive, "fromKey");
            checkEnd(toKey, toInclusive, "toKey");
            if (descending) return new SubMap<>(m, false, toKey, toInclusive, false, fromKey, fromInclusive, true);
            return new SubMap<>(m, false, fromKey, fromInclusive, false, toKey, toInclusive, false);
        }

        public NavigableMap<K, V> headMap(K toKey, boolean inclusive) {
            checkEnd(toKey, inclusive, "toKey");
            if (descending) return new SubMap<>(m, false, toKey, inclusive, toEnd, hi, hiInclusive, true);
            return new SubMap<>(m, fromStart, lo, loInclusive, false, toKey, inclusive, false);
        }

        public NavigableMap<K, V> tailMap(K fromKey, boolean inclusive) {
            checkEnd(fromKey, inclusive, "fromKey");
            if (descending) return new SubMap<>(m, fromStart, lo, loInclusive, false, fromKey, inclusive, true);
            return new SubMap<>(m, false, fromKey, inclusive, toEnd, hi, hiInclusive, false);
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

        public Set<Map.Entry<K, V>> entrySet() {
            return new EntrySet<>(this);
        }
    }

    private static final class EntrySet<K, V> extends AbstractSet<Map.Entry<K, V>> {
        private final SubMap<K, V> map;

        EntrySet(SubMap<K, V> map) {
            this.map = map;
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return map.entries(false);
        }

        public Spliterator<Map.Entry<K, V>> spliterator() {
            if (map.descending || !map.fromStart || !map.toEnd) return super.spliterator();
            int known = Spliterator.SIZED | Spliterator.DISTINCT | Spliterator.SORTED | Spliterator.ORDERED;
            return map.m.each(known, true, node -> node, (a, b) -> map.m.compare(a.getKey(), b.getKey()));
        }

        public int size() {
            return map.size();
        }

        public boolean isEmpty() {
            return map.isEmpty();
        }

        /** The place of the same entry, or 0. */
        private int find(Object o) {
            if (!(o instanceof Map.Entry)) return 0;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            if (!map.inRange(entry.getKey())) return 0;
            int at = map.m.find(entry.getKey());
            return at != 0 && Objects.equals(map.m.nodes[at].value, entry.getValue()) ? at : 0;
        }

        public boolean contains(Object o) {
            return find(o) != 0;
        }

        public boolean remove(Object o) {
            int at = find(o);
            if (at == 0) return false;
            map.m.delete(at);
            return true;
        }

        public void clear() {
            if (map.fromStart && map.toEnd) map.m.clear();
            else super.clear();
        }
    }

    private static final class Values<V> extends AbstractCollection<V> {
        private final TreeMap<?, V> m;

        Values(TreeMap<?, V> m) {
            this.m = m;
        }

        public Iterator<V> iterator() {
            Entries<?, V> entries = m.all(false).entries(false);
            return new Iterator<>() {
                public boolean hasNext() {
                    return entries.hasNext();
                }

                public V next() {
                    return entries.next().value;
                }

                public void remove() {
                    entries.remove();
                }
            };
        }

        public int size() {
            return m.size;
        }

        public boolean contains(Object o) {
            return m.containsValue(o);
        }

        public void clear() {
            m.clear();
        }

        public Spliterator<V> spliterator() {
            return m.each(Spliterator.SIZED | Spliterator.ORDERED, true, node -> node.value, null);
        }
    }

    /** Goes through all entries, in one direction or the other. It has no parts. */
    private <T> Spliterator<T> each(int characteristics, boolean up, Function<Node<K, V>, T> part, Comparator<? super T> order) {
        return new Each<>(this, characteristics, up, part, order);
    }

    private static final class Each<K, V, T> extends Spliterators.Walk<T> {
        private final TreeMap<K, V> map;
        private final boolean up;
        private final Function<Node<K, V>, T> part;
        private final Comparator<? super T> order;
        private int next;
        /** In Java it does not go down. */
        private int count;

        Each(TreeMap<K, V> map, int characteristics, boolean up, Function<Node<K, V>, T> part, Comparator<? super T> order) {
            super(characteristics);
            this.map = map;
            this.up = up;
            this.part = part;
            this.order = order;
        }

        void start() {
            next = map.end(up ? 0 : 1);
            count = map.size;
        }

        boolean more() {
            return next != 0 && map.nodes[next] != null;
        }

        T take() {
            Node<K, V> node = map.nodes[next];
            next = map.step(next, up ? 1 : 0);
            return part.apply(node);
        }

        long left() {
            return count;
        }

        int changes() {
            return map.modCount;
        }

        public Comparator<? super T> getComparator() {
            if (!hasCharacteristics(SORTED)) throw new IllegalStateException();
            return order;
        }
    }

    /** The keys of a part of a map. Java does not count them before. */
    private static final class SomeKeys<K> implements Spliterator<K> {
        private final Iterator<K> keys;
        private final NavigableMap<K, ?> map;
        private final boolean sorted;

        SomeKeys(Iterator<K> keys, NavigableMap<K, ?> map, boolean sorted) {
            this.keys = keys;
            this.map = map;
            this.sorted = sorted;
        }

        public Spliterator<K> trySplit() {
            return null;
        }

        public boolean tryAdvance(Consumer<? super K> action) {
            if (!keys.hasNext()) return false;
            action.accept(keys.next());
            return true;
        }

        public void forEachRemaining(Consumer<? super K> action) {
            while (keys.hasNext()) action.accept(keys.next());
        }

        public long estimateSize() {
            return Long.MAX_VALUE;
        }

        public int characteristics() {
            return DISTINCT | ORDERED | (sorted ? SORTED : 0);
        }

        public Comparator<? super K> getComparator() {
            if (!sorted) throw new IllegalStateException();
            return map.comparator();
        }
    }

    private static final class KeySet<E> extends AbstractSet<E> implements NavigableSet<E> {
        private final NavigableMap<E, ?> m;

        KeySet(NavigableMap<E, ?> map) {
            m = map;
        }

        private Iterator<E> keys(boolean backwards) {
            SubMap<E, ?> map = m instanceof TreeMap ? ((TreeMap<E, ?>) m).all(false) : (SubMap<E, ?>) m;
            return new Keys<>(map.entries(backwards));
        }

        public Iterator<E> iterator() {
            return keys(false);
        }

        public Spliterator<E> spliterator() {
            return split(m);
        }

        private static <E, V> Spliterator<E> split(NavigableMap<E, V> m) {
            SubMap<E, V> map = m instanceof TreeMap ? ((TreeMap<E, V>) m).all(false) : (SubMap<E, V>) m;
            if (!map.fromStart || !map.toEnd) return new SomeKeys<>(new Keys<>(map.entries(false)), m, !map.descending);
            int known = Spliterator.SIZED | Spliterator.DISTINCT | Spliterator.ORDERED;
            if (map.descending) return map.m.each(known, false, node -> node.key, null);
            return map.m.each(known | Spliterator.SORTED, true, node -> node.key, map.m.comparator);
        }

        public Iterator<E> descendingIterator() {
            return keys(true);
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

        public void clear() {
            m.clear();
        }

        public E lower(E e) {
            return m.lowerKey(e);
        }

        public E floor(E e) {
            return m.floorKey(e);
        }

        public E ceiling(E e) {
            return m.ceilingKey(e);
        }

        public E higher(E e) {
            return m.higherKey(e);
        }

        public E first() {
            return m.firstKey();
        }

        public E last() {
            return m.lastKey();
        }

        public Comparator<? super E> comparator() {
            return m.comparator();
        }

        public E pollFirst() {
            Map.Entry<E, ?> entry = m.pollFirstEntry();
            return entry == null ? null : entry.getKey();
        }

        public E pollLast() {
            Map.Entry<E, ?> entry = m.pollLastEntry();
            return entry == null ? null : entry.getKey();
        }

        public boolean remove(Object o) {
            int before = size();
            m.remove(o);
            return size() != before;
        }

        public NavigableSet<E> subSet(E fromElement, boolean fromInclusive, E toElement, boolean toInclusive) {
            return new KeySet<>(m.subMap(fromElement, fromInclusive, toElement, toInclusive));
        }

        public NavigableSet<E> headSet(E toElement, boolean inclusive) {
            return new KeySet<>(m.headMap(toElement, inclusive));
        }

        public NavigableSet<E> tailSet(E fromElement, boolean inclusive) {
            return new KeySet<>(m.tailMap(fromElement, inclusive));
        }

        public SortedSet<E> subSet(E fromElement, E toElement) {
            return subSet(fromElement, true, toElement, false);
        }

        public SortedSet<E> headSet(E toElement) {
            return headSet(toElement, false);
        }

        public SortedSet<E> tailSet(E fromElement) {
            return tailSet(fromElement, true);
        }

        public NavigableSet<E> descendingSet() {
            return new KeySet<>(m.descendingMap());
        }
    }

    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            TreeMap<K, V> copy = (TreeMap<K, V>) super.clone();
            copy.restart();
            copy.build(size, entrySet().iterator(), null, null);
            copy.modCount = 0;
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void restart() {
        reserve(FIRST_CAPACITY);
        free = 0;
        last = 0;
        size = 0;
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeInt(size);
        for (int at = end(0); at != 0; at = step(at, 1)) {
            s.writeObject(nodes[at].key);
            s.writeObject(nodes[at].value);
        }
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        restart();
        int count = s.readInt();
        List<Map.Entry<K, V>> entries = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            K key = (K) s.readObject();
            entries.add(new Node<>(key, (V) s.readObject()));
        }
        if (count > 0) build(count, entries.iterator(), null, null);
    }

    /** The keys of a TreeSet from a stream. */
    @SuppressWarnings("unchecked")
    final void readKeys(int count, ObjectInputStream s) throws IOException, ClassNotFoundException {
        List<K> keys = new ArrayList<>();
        for (int i = 0; i < count; i++) keys.add((K) s.readObject());
        if (count > 0) build(count, null, keys.iterator(), null);
    }
}
