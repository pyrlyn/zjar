package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/** The order of the entries is another one in each run of Java. Here it is the one in which they came. */
public class IdentityHashMap<K, V> extends AbstractMap<K, V> implements Map<K, V>, Serializable, Cloneable {
    private static final long serialVersionUID = 1;

    private transient LinkedHashMap<Same<K>, V> map;
    /** Only for a stream, which has it twice. */
    private int size;

    /** A key that equals only itself. */
    private static final class Same<K> {
        final K key;

        Same(K key) {
            this.key = key;
        }

        public boolean equals(Object o) {
            return o instanceof Same && ((Same<?>) o).key == key;
        }

        public int hashCode() {
            return System.identityHashCode(key);
        }
    }

    public IdentityHashMap() {
        map = new LinkedHashMap<>();
    }

    public IdentityHashMap(int expectedMaxSize) {
        if (expectedMaxSize < 0) throw new IllegalArgumentException("expectedMaxSize is negative: " + expectedMaxSize);
        map = new LinkedHashMap<>(expectedMaxSize);
    }

    public IdentityHashMap(Map<? extends K, ? extends V> m) {
        map = new LinkedHashMap<>((int) ((1 + m.size()) * 1.1));
        putAll(m);
    }

    public int size() {
        return map.size();
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public V get(Object key) {
        return map.get(new Same<>(key));
    }

    public boolean containsKey(Object key) {
        return map.containsKey(new Same<>(key));
    }

    public boolean containsValue(Object value) {
        for (V held : map.values()) if (held == value) return true;
        return false;
    }

    public V put(K key, V value) {
        return map.put(new Same<>(key), value);
    }

    public void putAll(Map<? extends K, ? extends V> m) {
        for (Map.Entry<? extends K, ? extends V> entry : m.entrySet()) put(entry.getKey(), entry.getValue());
    }

    public V remove(Object key) {
        return map.remove(new Same<>(key));
    }

    /** Removes the entry if it has this value. */
    private boolean take(Object key, Object value) {
        if (!holds(key, value)) return false;
        remove(key);
        return true;
    }

    private boolean holds(Object key, Object value) {
        return containsKey(key) && get(key) == value;
    }

    public void clear() {
        map.clear();
    }

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof IdentityHashMap)) return o instanceof Map && entrySet().equals(((Map<?, ?>) o).entrySet());
        IdentityHashMap<?, ?> other = (IdentityHashMap<?, ?>) o;
        if (other.size() != size()) return false;
        for (Map.Entry<Same<K>, V> entry : map.entrySet()) if (!other.holds(entry.getKey().key, entry.getValue())) return false;
        return true;
    }

    public int hashCode() {
        int hash = 0;
        for (Map.Entry<Same<K>, V> entry : map.entrySet()) hash += entry.getKey().hashCode() ^ System.identityHashCode(entry.getValue());
        return hash;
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

    public void forEach(BiConsumer<? super K, ? super V> action) {
        Objects.requireNonNull(action);
        for (Map.Entry<Same<K>, V> entry : map.entrySet()) action.accept(entry.getKey().key, entry.getValue());
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        Objects.requireNonNull(function);
        for (Map.Entry<Same<K>, V> entry : map.entrySet()) entry.setValue(function.apply(entry.getKey().key, entry.getValue()));
    }

    private abstract class Each<T> implements Iterator<T> {
        private final Iterator<Map.Entry<Same<K>, V>> all = map.entrySet().iterator();

        public final boolean hasNext() {
            return all.hasNext();
        }

        final Map.Entry<Same<K>, V> nextEntry() {
            return all.next();
        }

        public final void remove() {
            all.remove();
        }
    }

    private final class KeyIterator extends Each<K> {
        public K next() {
            return nextEntry().getKey().key;
        }
    }

    private final class ValueIterator extends Each<V> {
        public V next() {
            return nextEntry().getValue();
        }
    }

    private final class EntryIterator extends Each<Map.Entry<K, V>> {
        public Map.Entry<K, V> next() {
            return new Entry<>(nextEntry());
        }
    }

    /** Its key and its value are compared as references. */
    private static final class Entry<K, V> implements Map.Entry<K, V> {
        private final Map.Entry<Same<K>, V> entry;

        Entry(Map.Entry<Same<K>, V> entry) {
            this.entry = entry;
        }

        public K getKey() {
            return entry.getKey().key;
        }

        public V getValue() {
            return entry.getValue();
        }

        public V setValue(V value) {
            return entry.setValue(value);
        }

        public boolean equals(Object o) {
            return o instanceof Map.Entry && ((Map.Entry<?, ?>) o).getKey() == getKey() && ((Map.Entry<?, ?>) o).getValue() == getValue();
        }

        public int hashCode() {
            return System.identityHashCode(getKey()) ^ System.identityHashCode(getValue());
        }

        public String toString() {
            return getKey() + "=" + getValue();
        }
    }

    private final class KeySet extends AbstractSet<K> {
        public int size() {
            return map.size();
        }

        public void clear() {
            map.clear();
        }

        public Iterator<K> iterator() {
            return new KeyIterator();
        }

        public boolean contains(Object o) {
            return containsKey(o);
        }

        public boolean remove(Object o) {
            int before = map.size();
            IdentityHashMap.this.remove(o);
            return map.size() != before;
        }

        /** Whether the other one has a key is for it to say, but never for this one. */
        public boolean removeAll(Collection<?> c) {
            Objects.requireNonNull(c);
            boolean removed = false;
            for (Iterator<K> each = iterator(); each.hasNext(); ) {
                if (!c.contains(each.next())) continue;
                each.remove();
                removed = true;
            }
            return removed;
        }

        public int hashCode() {
            int hash = 0;
            for (K key : this) hash += System.identityHashCode(key);
            return hash;
        }

        public Spliterator<K> spliterator() {
            return Spliterators.spliterator(iterator(), map.size(), Spliterator.DISTINCT);
        }
    }

    private final class Values extends AbstractCollection<V> {
        public int size() {
            return map.size();
        }

        public void clear() {
            map.clear();
        }

        public Iterator<V> iterator() {
            return new ValueIterator();
        }

        public boolean contains(Object o) {
            return containsValue(o);
        }

        public boolean remove(Object o) {
            for (Iterator<V> each = iterator(); each.hasNext(); ) {
                if (each.next() != o) continue;
                each.remove();
                return true;
            }
            return false;
        }
    }

    private final class EntrySet extends AbstractSet<Map.Entry<K, V>> {
        public int size() {
            return map.size();
        }

        public void clear() {
            map.clear();
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return new EntryIterator();
        }

        public boolean contains(Object o) {
            return o instanceof Map.Entry && holds(((Map.Entry<?, ?>) o).getKey(), ((Map.Entry<?, ?>) o).getValue());
        }

        public boolean remove(Object o) {
            return o instanceof Map.Entry && take(((Map.Entry<?, ?>) o).getKey(), ((Map.Entry<?, ?>) o).getValue());
        }

        public boolean removeAll(Collection<?> c) {
            Objects.requireNonNull(c);
            boolean removed = false;
            for (Iterator<Map.Entry<K, V>> each = iterator(); each.hasNext(); ) {
                if (!c.contains(each.next())) continue;
                each.remove();
                removed = true;
            }
            return removed;
        }
    }

    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            IdentityHashMap<K, V> copy = (IdentityHashMap<K, V>) super.clone();
            copy.map = (LinkedHashMap<Same<K>, V>) map.clone();
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        size = map.size();
        s.defaultWriteObject();
        s.writeInt(size);
        for (Map.Entry<Same<K>, V> entry : map.entrySet()) {
            s.writeObject(entry.getKey().key);
            s.writeObject(entry.getValue());
        }
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        int count = s.readInt();
        if (count < 0) throw new StreamCorruptedException("Illegal mappings count: " + count);
        map = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            Same<K> key = new Same<>((K) s.readObject());
            V value = (V) s.readObject();
            if (map.containsKey(key)) throw new StreamCorruptedException();
            map.put(key, value);
        }
    }
}
