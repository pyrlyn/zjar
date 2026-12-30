package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

/** Has a place for the value of each constant of an enum. */
public class EnumMap<K extends Enum<K>, V> extends AbstractMap<K, V> implements Serializable, Cloneable {
    private static final long serialVersionUID = 1;
    private final Class<K> keyType;
    private transient K[] keyUniverse;
    /** The values. {@code NONE} is a key without a value, and null a value. */
    private transient Object[] vals;
    private transient int size;
    private static final Object NONE = new Object();

    public EnumMap(Class<K> keyType) {
        this.keyType = keyType;
        keyUniverse = EnumSet.constants(keyType);
        vals = new Object[keyUniverse.length];
        Arrays.fill(vals, NONE);
    }

    public EnumMap(EnumMap<K, ? extends V> m) {
        this(m.keyType);
        putAll(m);
    }

    public EnumMap(Map<K, ? extends V> m) {
        this(typeOf(m));
        putAll(m);
    }

    private static <K extends Enum<K>> Class<K> typeOf(Map<K, ?> m) {
        if (m instanceof EnumMap) return ((EnumMap<K, ?>) m).keyType;
        if (m.isEmpty()) throw new IllegalArgumentException("Specified map is empty");
        return m.keySet().iterator().next().getDeclaringClass();
    }

    /** The place of a key that has a value, or -1. */
    private int find(Object key) {
        if (key == null) return -1;
        Class<?> type = key.getClass();
        if (type != keyType && type.getSuperclass() != keyType) return -1;
        int at = ((Enum<?>) key).ordinal();
        return vals[at] == NONE ? -1 : at;
    }

    @SuppressWarnings("unchecked")
    private V value(int at) {
        return (V) vals[at];
    }

    private void delete(int at) {
        vals[at] = NONE;
        size--;
    }

    public int size() {
        return size;
    }

    public boolean containsValue(Object value) {
        for (Object each : vals) if (each != NONE && Objects.equals(value, each)) return true;
        return false;
    }

    public boolean containsKey(Object key) {
        return find(key) >= 0;
    }

    public V get(Object key) {
        int at = find(key);
        return at < 0 ? null : value(at);
    }

    public V put(K key, V value) {
        Class<?> type = key.getClass();
        if (type != keyType && type.getSuperclass() != keyType) throw new ClassCastException(type + " != " + keyType);
        int at = key.ordinal();
        V old = null;
        if (vals[at] == NONE) size++;
        else old = value(at);
        vals[at] = value;
        return old;
    }

    public V remove(Object key) {
        int at = find(key);
        if (at < 0) return null;
        V old = value(at);
        delete(at);
        return old;
    }

    public void putAll(Map<? extends K, ? extends V> m) {
        if (m instanceof EnumMap && ((EnumMap<?, ?>) m).keyType != keyType) {
            if (m.isEmpty()) return;
            throw new ClassCastException(((EnumMap<?, ?>) m).keyType + " != " + keyType);
        }
        super.putAll(m);
    }

    public void clear() {
        Arrays.fill(vals, NONE);
        size = 0;
    }

    public Set<K> keySet() {
        return new Keys<>(this);
    }

    public Collection<V> values() {
        return new Values<>(this);
    }

    public Set<Map.Entry<K, V>> entrySet() {
        return new Entries<>(this);
    }

    public boolean equals(Object o) {
        return super.equals(o);
    }

    public int hashCode() {
        return super.hashCode();
    }

    private static final class Keys<K extends Enum<K>> extends AbstractSet<K> {
        private final EnumMap<K, ?> map;

        Keys(EnumMap<K, ?> map) {
            this.map = map;
        }

        public Iterator<K> iterator() {
            return new KeyIterator<>(map);
        }

        public int size() {
            return map.size;
        }

        public boolean contains(Object o) {
            return map.containsKey(o);
        }

        public boolean remove(Object o) {
            int before = map.size;
            map.remove(o);
            return map.size != before;
        }

        public void clear() {
            map.clear();
        }
    }

    private static final class Values<K extends Enum<K>, V> extends AbstractCollection<V> {
        private final EnumMap<K, V> map;

        Values(EnumMap<K, V> map) {
            this.map = map;
        }

        public Iterator<V> iterator() {
            return new ValueIterator<>(map);
        }

        public int size() {
            return map.size;
        }

        public boolean contains(Object o) {
            return map.containsValue(o);
        }

        public void clear() {
            map.clear();
        }
    }

    private static final class Entries<K extends Enum<K>, V> extends AbstractSet<Map.Entry<K, V>> {
        private final EnumMap<K, V> map;

        Entries(EnumMap<K, V> map) {
            this.map = map;
        }

        public Iterator<Map.Entry<K, V>> iterator() {
            return new EntryIterator<>(map);
        }

        private int find(Object o) {
            if (!(o instanceof Map.Entry)) return -1;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            int at = map.find(entry.getKey());
            return at >= 0 && Objects.equals(entry.getValue(), map.vals[at]) ? at : -1;
        }

        public int size() {
            return map.size;
        }

        public boolean contains(Object o) {
            return find(o) >= 0;
        }

        public boolean remove(Object o) {
            int at = find(o);
            if (at < 0) return false;
            map.delete(at);
            return true;
        }

        public void clear() {
            map.clear();
        }
    }

    /** Goes through the places that have a value. It sees changes and does not mind them. */
    private abstract static class Places<K extends Enum<K>, V> {
        final EnumMap<K, V> map;
        private int next;
        int last = -1;

        Places(EnumMap<K, V> map) {
            this.map = map;
        }

        public boolean hasNext() {
            while (next < map.vals.length && map.vals[next] == NONE) next++;
            return next < map.vals.length;
        }

        final int step() {
            if (!hasNext()) throw new NoSuchElementException();
            last = next++;
            return last;
        }

        public void remove() {
            if (last < 0) throw new IllegalStateException();
            if (map.vals[last] != NONE) map.delete(last);
            last = -1;
        }
    }

    private static final class KeyIterator<K extends Enum<K>, V> extends Places<K, V> implements Iterator<K> {
        KeyIterator(EnumMap<K, V> map) {
            super(map);
        }

        public K next() {
            return map.keyUniverse[step()];
        }
    }

    private static final class ValueIterator<K extends Enum<K>, V> extends Places<K, V> implements Iterator<V> {
        ValueIterator(EnumMap<K, V> map) {
            super(map);
        }

        public V next() {
            return map.value(step());
        }
    }

    private static final class EntryIterator<K extends Enum<K>, V> extends Places<K, V> implements Iterator<Map.Entry<K, V>> {
        private Entry<K, V> entry;

        EntryIterator(EnumMap<K, V> map) {
            super(map);
        }

        public Map.Entry<K, V> next() {
            entry = new Entry<>(map, step());
            return entry;
        }

        public void remove() {
            int removed = last;
            super.remove();
            if (removed >= 0) entry.at = -1;
        }
    }

    /** The place of an entry, for as long as the iterator has not removed it. */
    private static final class Entry<K extends Enum<K>, V> implements Map.Entry<K, V> {
        private final EnumMap<K, V> map;
        int at;

        Entry(EnumMap<K, V> map, int at) {
            this.map = map;
            this.at = at;
        }

        private int used() {
            if (at < 0) throw new IllegalStateException("Entry was removed");
            return at;
        }

        /** Another method can have removed the value. Java shows null then. */
        private V current() {
            return map.vals[at] == NONE ? null : map.value(at);
        }

        public K getKey() {
            return map.keyUniverse[used()];
        }

        public V getValue() {
            used();
            return current();
        }

        public V setValue(V value) {
            used();
            V old = current();
            map.vals[at] = value;
            return old;
        }

        public boolean equals(Object o) {
            if (at < 0) return o == this;
            if (!(o instanceof Map.Entry)) return false;
            Map.Entry<?, ?> entry = (Map.Entry<?, ?>) o;
            return entry.getKey() == map.keyUniverse[at] && Objects.equals(current(), entry.getValue());
        }

        public int hashCode() {
            return at < 0 ? super.hashCode() : map.keyUniverse[at].hashCode() ^ Objects.hashCode(current());
        }

        public String toString() {
            return at < 0 ? super.toString() : map.keyUniverse[at] + "=" + current();
        }
    }

    @SuppressWarnings("unchecked")
    public EnumMap<K, V> clone() {
        try {
            EnumMap<K, V> copy = (EnumMap<K, V>) super.clone();
            copy.vals = vals.clone();
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeInt(size);
        for (int i = 0; i < vals.length; i++) {
            if (vals[i] == NONE) continue;
            s.writeObject(keyUniverse[i]);
            s.writeObject(vals[i]);
        }
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        keyUniverse = EnumSet.constants(keyType);
        vals = new Object[keyUniverse.length];
        Arrays.fill(vals, NONE);
        int count = s.readInt();
        for (int i = 0; i < count; i++) {
            K key = (K) s.readObject();
            put(key, (V) s.readObject());
        }
    }
}
