package java.util;

import java.io.Serializable;

public abstract class AbstractMap<K, V> implements Map<K, V> {
    protected AbstractMap() {}

    public int size() {
        return entrySet().size();
    }

    public boolean isEmpty() {
        return size() == 0;
    }

    public boolean containsValue(Object value) {
        for (Map.Entry<K, V> entry : entrySet()) if (same(value, entry.getValue())) return true;
        return false;
    }

    public boolean containsKey(Object key) {
        for (Map.Entry<K, V> entry : entrySet()) if (same(key, entry.getKey())) return true;
        return false;
    }

    public V get(Object key) {
        for (Map.Entry<K, V> entry : entrySet()) if (same(key, entry.getKey())) return entry.getValue();
        return null;
    }

    public V put(K key, V value) {
        throw new UnsupportedOperationException();
    }

    public V remove(Object key) {
        for (Iterator<Map.Entry<K, V>> it = entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<K, V> entry = it.next();
            if (!same(key, entry.getKey())) continue;
            V value = entry.getValue();
            it.remove();
            return value;
        }
        return null;
    }

    public void putAll(Map<? extends K, ? extends V> m) {
        for (Map.Entry<? extends K, ? extends V> entry : m.entrySet()) put(entry.getKey(), entry.getValue());
    }

    public void clear() {
        entrySet().clear();
    }

    /** The view is another object each time: a map that keeps it would refer to itself. */
    public Set<K> keySet() {
        return new Keys<>(this);
    }

    public Collection<V> values() {
        return new Values<>(this);
    }

    public abstract Set<Map.Entry<K, V>> entrySet();

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof Map)) return false;
        Map<?, ?> other = (Map<?, ?>) o;
        if (other.size() != size()) return false;
        try {
            for (Map.Entry<K, V> entry : entrySet()) {
                K key = entry.getKey();
                V value = entry.getValue();
                if (value == null ? other.get(key) != null || !other.containsKey(key) : !value.equals(other.get(key))) return false;
            }
        } catch (ClassCastException | NullPointerException unlike) {
            return false;
        }
        return true;
    }

    public int hashCode() {
        int hash = 0;
        for (Map.Entry<K, V> entry : entrySet()) hash += entry.hashCode();
        return hash;
    }

    public String toString() {
        Iterator<Map.Entry<K, V>> it = entrySet().iterator();
        if (!it.hasNext()) return "{}";
        StringBuilder text = new StringBuilder("{");
        while (true) {
            Map.Entry<K, V> entry = it.next();
            K key = entry.getKey();
            V value = entry.getValue();
            text.append(key == this ? "(this Map)" : key).append('=').append(value == this ? "(this Map)" : value);
            if (!it.hasNext()) return text.append('}').toString();
            text.append(", ");
        }
    }

    /** Asks the one that was looked for. */
    static boolean same(Object wanted, Object there) {
        return wanted == null ? there == null : wanted.equals(there);
    }

    private static final class Keys<K> extends AbstractSet<K> {
        private final Map<K, ?> map;

        Keys(Map<K, ?> map) {
            this.map = map;
        }

        public Iterator<K> iterator() {
            Iterator<? extends Map.Entry<K, ?>> it = map.entrySet().iterator();
            return new Iterator<>() {
                public boolean hasNext() {
                    return it.hasNext();
                }

                public K next() {
                    return it.next().getKey();
                }

                public void remove() {
                    it.remove();
                }
            };
        }

        public int size() {
            return map.size();
        }

        public boolean isEmpty() {
            return map.isEmpty();
        }

        public void clear() {
            map.clear();
        }

        public boolean contains(Object key) {
            return map.containsKey(key);
        }
    }

    private static final class Values<V> extends AbstractCollection<V> {
        private final Map<?, V> map;

        Values(Map<?, V> map) {
            this.map = map;
        }

        public Iterator<V> iterator() {
            Iterator<? extends Map.Entry<?, V>> it = map.entrySet().iterator();
            return new Iterator<>() {
                public boolean hasNext() {
                    return it.hasNext();
                }

                public V next() {
                    return it.next().getValue();
                }

                public void remove() {
                    it.remove();
                }
            };
        }

        public int size() {
            return map.size();
        }

        public boolean isEmpty() {
            return map.isEmpty();
        }

        public void clear() {
            map.clear();
        }

        public boolean contains(Object value) {
            return map.containsValue(value);
        }
    }

    /** What the entries of all maps have in common. */
    static boolean equalEntries(Map.Entry<?, ?> entry, Object o) {
        if (!(o instanceof Map.Entry)) return false;
        Map.Entry<?, ?> other = (Map.Entry<?, ?>) o;
        return Objects.equals(entry.getKey(), other.getKey()) && Objects.equals(entry.getValue(), other.getValue());
    }

    public static class SimpleEntry<K, V> implements Map.Entry<K, V>, Serializable {
        private static final long serialVersionUID = 1L;

        @SuppressWarnings("serial")
        private final K key;
        @SuppressWarnings("serial")
        private V value;

        public SimpleEntry(K key, V value) {
            this.key = key;
            this.value = value;
        }

        public SimpleEntry(Map.Entry<? extends K, ? extends V> entry) {
            key = entry.getKey();
            value = entry.getValue();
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
            return equalEntries(this, o);
        }

        public int hashCode() {
            return Objects.hashCode(key) ^ Objects.hashCode(value);
        }

        public String toString() {
            return key + "=" + value;
        }
    }

    public static class SimpleImmutableEntry<K, V> implements Map.Entry<K, V>, Serializable {
        private static final long serialVersionUID = 1L;

        @SuppressWarnings("serial")
        private final K key;
        @SuppressWarnings("serial")
        private final V value;

        public SimpleImmutableEntry(K key, V value) {
            this.key = key;
            this.value = value;
        }

        public SimpleImmutableEntry(Map.Entry<? extends K, ? extends V> entry) {
            key = entry.getKey();
            value = entry.getValue();
        }

        public K getKey() {
            return key;
        }

        public V getValue() {
            return value;
        }

        public V setValue(V value) {
            throw new UnsupportedOperationException();
        }

        public boolean equals(Object o) {
            return equalEntries(this, o);
        }

        public int hashCode() {
            return Objects.hashCode(key) ^ Objects.hashCode(value);
        }

        public String toString() {
            return key + "=" + value;
        }
    }

    protected Object clone() throws CloneNotSupportedException {
        return super.clone();
    }
}
