package java.util;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * The order of the entries is that of Java: the buckets have the same number, and each the same entries in the same
 * order. As in {@link HashMap}, a bucket is a list of places in {@code entries}.
 */
public class WeakHashMap<K, V> extends AbstractMap<K, V> implements Map<K, V> {
    private static final int FIRST_CAPACITY = 16;
    private static final int LAST_CAPACITY = 1 << 30;
    private static final float LOAD_FACTOR = 0.75f;
    private static final Object NULL_KEY = new Object();

    /** The first place of each bucket. 0 is no place. */
    private int[] buckets;
    private Entry<K, V>[] entries;
    /** The first {@code freeCount} are places of removed entries. */
    private int[] free;
    private int freeCount;
    /** The last place that was ever taken. */
    private int last;
    private int size;
    private int modCount;
    private int threshold;
    private final float loadFactor;
    /** The entries whose keys are gone. */
    private final ReferenceQueue<Object> gone = new ReferenceQueue<>();

    private static final class Entry<K, V> extends WeakReference<Object> implements Map.Entry<K, V> {
        final int hash;
        /** In the map, and that of the next one in the bucket. */
        final int place;
        int next;
        V value;

        Entry(Object key, int hash, int place, V value, ReferenceQueue<Object> gone) {
            super(key, gone);
            this.hash = hash;
            this.place = place;
            this.value = value;
        }

        public K getKey() {
            return WeakHashMap.unmasked(get());
        }

        public V getValue() {
            return value;
        }

        public V setValue(V newValue) {
            V old = value;
            value = newValue;
            return old;
        }

        public boolean equals(Object o) {
            return AbstractMap.equalEntries(this, o);
        }

        public int hashCode() {
            return Objects.hashCode(getKey()) ^ Objects.hashCode(value);
        }

        public String toString() {
            return getKey() + "=" + value;
        }
    }

    @SuppressWarnings("unchecked")
    private static <K> K unmasked(Object key) {
        return key == NULL_KEY ? null : (K) key;
    }

    private static Object masked(Object key) {
        return key == null ? NULL_KEY : key;
    }

    public WeakHashMap(int initialCapacity, float loadFactor) {
        if (initialCapacity < 0) throw new IllegalArgumentException("Illegal Initial Capacity: " + initialCapacity);
        if (!(loadFactor > 0)) throw new IllegalArgumentException("Illegal Load factor: " + loadFactor);
        int capacity = 1;
        while (capacity < initialCapacity && capacity < LAST_CAPACITY) capacity <<= 1;
        this.loadFactor = loadFactor;
        begin(capacity);
        threshold = (int) (capacity * loadFactor);
    }

    public WeakHashMap(int initialCapacity) {
        this(initialCapacity, LOAD_FACTOR);
    }

    public WeakHashMap() {
        this(FIRST_CAPACITY, LOAD_FACTOR);
    }

    public WeakHashMap(Map<? extends K, ? extends V> m) {
        this(Math.max((int) (m.size() / LOAD_FACTOR) + 1, FIRST_CAPACITY), LOAD_FACTOR);
        putAll(m);
    }

    @SuppressWarnings("unchecked")
    private void begin(int capacity) {
        buckets = new int[capacity];
        entries = (Entry<K, V>[]) new Entry<?, ?>[8];
        free = new int[4];
        freeCount = 0;
        last = 0;
        size = 0;
    }

    private static int hash(Object key) {
        int hash = key.hashCode();
        hash ^= hash >>> 20 ^ hash >>> 12;
        return hash ^ hash >>> 7 ^ hash >>> 4;
    }

    /** Takes out the entries whose keys are gone. */
    private void clean() {
        for (Reference<?> it; (it = gone.poll()) != null;) {
            Entry<?, ?> entry = (Entry<?, ?>) it;
            // It is not there any more if the program removed it.
            if (entry.place < entries.length && entries[entry.place] == entry) takeOut(entry);
        }
    }

    private void takeOut(Entry<?, ?> entry) {
        int bucket = entry.hash & buckets.length - 1, before = 0;
        for (int at = buckets[bucket]; at != entry.place; at = entries[at].next) before = at;
        if (before == 0) buckets[bucket] = entry.next;
        else entries[before].next = entry.next;
        if (freeCount == free.length) free = Arrays.copyOf(free, 2 * freeCount);
        free[freeCount++] = entry.place;
        entries[entry.place] = null;
        size--;
    }

    private Entry<K, V> find(Object key) {
        Object masked = masked(key);
        int hash = hash(masked);
        clean();
        for (int at = buckets[hash & buckets.length - 1]; at != 0;) {
            Entry<K, V> entry = entries[at];
            if (entry.hash == hash) {
                Object its = entry.get();
                if (its == masked || masked.equals(its)) return entry;
            }
            at = entry.next;
        }
        return null;
    }

    public int size() {
        if (size != 0) clean();
        return size;
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    public V get(Object key) {
        Entry<K, V> entry = find(key);
        return entry == null ? null : entry.value;
    }

    public boolean containsKey(Object key) {
        return find(key) != null;
    }

    public V put(K key, V value) {
        Entry<K, V> known = find(key);
        if (known != null) return known.setValue(value);
        modCount++;
        Object masked = masked(key);
        int hash = hash(masked), bucket = hash & buckets.length - 1;
        if (freeCount == 0 && last + 1 == entries.length) entries = Arrays.copyOf(entries, 2 * entries.length);
        int place = freeCount == 0 ? ++last : free[--freeCount];
        Entry<K, V> entry = new Entry<>(masked, hash, place, value, gone);
        entry.next = buckets[bucket];
        buckets[bucket] = place;
        entries[place] = entry;
        if (++size >= threshold) resize(2 * buckets.length);
        return null;
    }

    /** Each bucket gets its entries in the other order. */
    private void move(int[] to) {
        for (int first : buckets) {
            for (int at = first, next; at != 0; at = next) {
                Entry<K, V> entry = entries[at];
                next = entry.next;
                int bucket = entry.hash & to.length - 1;
                entry.next = to[bucket];
                to[bucket] = at;
            }
        }
        buckets = to;
    }

    private void resize(int capacity) {
        clean();
        int old = buckets.length;
        if (old == LAST_CAPACITY) {
            threshold = Integer.MAX_VALUE;
            return;
        }
        move(new int[capacity]);
        if (size >= threshold / 2) threshold = (int) (capacity * loadFactor);
        else move(new int[old]);
    }

    public void putAll(Map<? extends K, ? extends V> m) {
        int count = m.size();
        if (count == 0) return;
        if (count > threshold) {
            int wanted = (int) (count / loadFactor + 1);
            if (wanted > LAST_CAPACITY) wanted = LAST_CAPACITY;
            int capacity = buckets.length;
            while (capacity < wanted) capacity <<= 1;
            if (capacity > buckets.length) resize(capacity);
        }
        for (Map.Entry<? extends K, ? extends V> entry : m.entrySet()) put(entry.getKey(), entry.getValue());
    }

    private boolean drop(Entry<K, V> entry) {
        if (entry == null) return false;
        modCount++;
        takeOut(entry);
        return true;
    }

    public V remove(Object key) {
        Entry<K, V> entry = find(key);
        return drop(entry) ? entry.value : null;
    }

    public void clear() {
        while (gone.poll() != null) {}
        modCount++;
        begin(buckets.length);
    }

    public boolean containsValue(Object value) {
        clean();
        for (int bucket = buckets.length; bucket-- > 0;)
            for (int at = buckets[bucket]; at != 0; at = entries[at].next) if (value == null ? entries[at].value == null : value.equals(entries[at].value)) return true;
        return false;
    }

    /** Also over the entries whose keys go meanwhile, which it leaves out. */
    private abstract static class Each<K, V, T> implements Iterator<T> {
        private final WeakHashMap<K, V> map;
        private int modCount, bucket;
        private Entry<K, V> entry, returned;
        // They keep the keys.
        private Object next, current;

        Each(WeakHashMap<K, V> map) {
            this.map = map;
            modCount = map.modCount;
            bucket = map.isEmpty() ? 0 : map.buckets.length;
        }

        public boolean hasNext() {
            while (next == null) {
                int at = entry == null ? 0 : entry.next;
                while (at == 0 && bucket > 0) at = map.buckets[--bucket];
                entry = at == 0 ? null : map.entries[at];
                if (entry == null) {
                    current = null;
                    return false;
                }
                next = entry.get();
            }
            return true;
        }

        Entry<K, V> advance() {
            if (map.modCount != modCount) throw new ConcurrentModificationException();
            if (next == null && !hasNext()) throw new NoSuchElementException();
            returned = entry;
            current = next;
            next = null;
            return returned;
        }

        public void remove() {
            if (returned == null) throw new IllegalStateException();
            if (map.modCount != modCount) throw new ConcurrentModificationException();
            map.remove(current);
            modCount = map.modCount;
            returned = null;
            current = null;
        }
    }

    private static final class EachKey<K, V> extends Each<K, V, K> {
        EachKey(WeakHashMap<K, V> map) {
            super(map);
        }

        public K next() {
            return advance().getKey();
        }
    }

    private static final class EachValue<K, V> extends Each<K, V, V> {
        EachValue(WeakHashMap<K, V> map) {
            super(map);
        }

        public V next() {
            return advance().value;
        }
    }

    private static final class EachEntry<K, V> extends Each<K, V, Map.Entry<K, V>> {
        EachEntry(WeakHashMap<K, V> map) {
            super(map);
        }

        public Map.Entry<K, V> next() {
            return advance();
        }
    }

    /** As in Java it goes through the buckets in the other order, and tells of a change late. It has no parts. */
    private abstract static class Up<K, V, T> implements Spliterator<T> {
        private final WeakHashMap<K, V> map;
        private Entry<K, V> next;
        private int bucket = -1, modCount;

        Up(WeakHashMap<K, V> map) {
            this.map = map;
        }

        abstract T of(Entry<K, V> entry);

        public boolean tryAdvance(Consumer<? super T> action) {
            if (action == null) throw new NullPointerException();
            if (bucket < 0) {
                map.clean();
                bucket = 0;
                modCount = map.modCount;
            }
            for (;;) {
                while (next == null) {
                    if (bucket >= map.buckets.length) return false;
                    next = map.entries[map.buckets[bucket++]];
                }
                Entry<K, V> entry = next;
                next = map.entries[entry.next];
                Object key = entry.get();
                if (key == null) continue;
                action.accept(of(entry));
                Reference.reachabilityFence(key);
                if (map.modCount != modCount) throw new ConcurrentModificationException();
                return true;
            }
        }

        public Spliterator<T> trySplit() {
            return null;
        }

        public long estimateSize() {
            return map.size();
        }

        public int characteristics() {
            return DISTINCT;
        }
    }

    private static final class UpKeys<K, V> extends Up<K, V, K> {
        UpKeys(WeakHashMap<K, V> map) {
            super(map);
        }

        K of(Entry<K, V> entry) {
            return entry.getKey();
        }
    }

    private static final class UpValues<K, V> extends Up<K, V, V> {
        UpValues(WeakHashMap<K, V> map) {
            super(map);
        }

        V of(Entry<K, V> entry) {
            return entry.value;
        }

        public int characteristics() {
            return 0;
        }
    }

    private static final class UpEntries<K, V> extends Up<K, V, Map.Entry<K, V>> {
        UpEntries(WeakHashMap<K, V> map) {
            super(map);
        }

        Map.Entry<K, V> of(Entry<K, V> entry) {
            return entry;
        }
    }

    public Set<K> keySet() {
        return new Keys<>(this);
    }

    private static final class Keys<K> extends AbstractSet<K> {
        private final WeakHashMap<K, ?> map;

        Keys(WeakHashMap<K, ?> map) {
            this.map = map;
        }

        public Iterator<K> iterator() {
            return new EachKey<>(map);
        }

        public int size() {
            return map.size();
        }

        public boolean contains(Object o) {
            return map.containsKey(o);
        }

        public boolean remove(Object o) {
            if (!map.containsKey(o)) return false;
            map.remove(o);
            return true;
        }

        public void clear() {
            map.clear();
        }

        public Spliterator<K> spliterator() {
            return new UpKeys<>(map);
        }
    }

    public Collection<V> values() {
        return new Values<>(this);
    }

    private static final class Values<V> extends AbstractCollection<V> {
        private final WeakHashMap<?, V> map;

        Values(WeakHashMap<?, V> map) {
            this.map = map;
        }

        public Iterator<V> iterator() {
            return new EachValue<>(map);
        }

        public int size() {
            return map.size();
        }

        public boolean contains(Object o) {
            return map.containsValue(o);
        }

        public void clear() {
            map.clear();
        }

        public Spliterator<V> spliterator() {
            return new UpValues<>(map);
        }
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return new Entries<>(this);
    }

    private static final class Entries<K, V> extends AbstractSet<Map.Entry<K, V>> {
        private final WeakHashMap<K, V> map;

        Entries(WeakHashMap<K, V> map) {
            this.map = map;
        }

        private Entry<K, V> its(Object o) {
            if (!(o instanceof Map.Entry)) return null;
            Entry<K, V> found = map.find(((Map.Entry<?, ?>) o).getKey());
            return found != null && found.equals(o) ? found : null;
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return new EachEntry<>(map);
        }

        public boolean contains(Object o) {
            return its(o) != null;
        }

        public boolean remove(Object o) {
            return map.drop(its(o));
        }

        public int size() {
            return map.size();
        }

        public void clear() {
            map.clear();
        }

        /** They keep their keys. */
        private ArrayList<Map.Entry<K, V>> copies() {
            ArrayList<Map.Entry<K, V>> all = new ArrayList<>(size());
            for (Map.Entry<K, V> entry : this) all.add(new AbstractMap.SimpleEntry<>(entry));
            return all;
        }

        public Object[] toArray() {
            return copies().toArray();
        }

        public <T> T[] toArray(T[] a) {
            return copies().toArray(a);
        }

        public Spliterator<Map.Entry<K, V>> spliterator() {
            return new UpEntries<>(map);
        }
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        if (action == null) throw new NullPointerException();
        int expected = modCount;
        clean();
        for (int bucket = 0; bucket < buckets.length; bucket++) {
            for (Entry<K, V> entry = entries[buckets[bucket]]; entry != null; entry = entries[entry.next]) {
                Object key = entry.get();
                if (key != null) action.accept(unmasked(key), entry.value);
                if (expected != modCount) throw new ConcurrentModificationException();
            }
        }
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        if (function == null) throw new NullPointerException();
        int expected = modCount;
        clean();
        for (int bucket = 0; bucket < buckets.length; bucket++) {
            for (Entry<K, V> entry = entries[buckets[bucket]]; entry != null; entry = entries[entry.next]) {
                Object key = entry.get();
                if (key != null) entry.value = function.apply(unmasked(key), entry.value);
                if (expected != modCount) throw new ConcurrentModificationException();
            }
        }
    }
}
