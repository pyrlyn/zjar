package java.util;

import java.io.IOException;
import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;

public class HashSet<E> extends AbstractSet<E> implements Set<E>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;

    /** Its keys are the elements. The values are null. */
    private transient HashMap<E, Object> map;

    public HashSet() {
        map = new HashMap<>();
    }

    public HashSet(Collection<? extends E> c) {
        map = new HashMap<>(Math.max((int) (c.size() / 0.75f) + 1, 16));
        addAll(c);
    }

    public HashSet(int initialCapacity, float loadFactor) {
        map = new HashMap<>(initialCapacity, loadFactor);
    }

    public HashSet(int initialCapacity) {
        map = new HashMap<>(initialCapacity);
    }

    /** Of a LinkedHashSet. */
    HashSet(int initialCapacity, float loadFactor, boolean linked) {
        map = new LinkedHashMap<>(initialCapacity, loadFactor);
    }

    public Iterator<E> iterator() {
        return map.keySet().iterator();
    }

    public int size() {
        return map.size();
    }

    public boolean isEmpty() {
        return map.isEmpty();
    }

    public boolean contains(Object o) {
        return map.containsKey(o);
    }

    public boolean add(E e) {
        int before = map.size();
        map.put(e, null);
        return map.size() != before;
    }

    public boolean remove(Object o) {
        int before = map.size();
        map.remove(o);
        return map.size() != before;
    }

    public void clear() {
        map.clear();
    }

    public Object[] toArray() {
        return map.keySet().toArray();
    }

    public <T> T[] toArray(T[] a) {
        return map.keySet().toArray(a);
    }

    public Spliterator<E> spliterator() {
        return map.keySet().spliterator();
    }

    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            HashSet<E> copy = (HashSet<E>) super.clone();
            copy.map = (HashMap<E, Object>) map.clone();
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeInt(map.capacity());
        s.writeFloat(map.loadFactor());
        s.writeInt(map.size());
        for (Iterator<E> keys = map.eachKey(); keys.hasNext(); ) s.writeObject(keys.next());
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        int capacity = s.readInt();
        if (capacity < 0) throw new InvalidObjectException("Illegal capacity: " + capacity);
        float loadFactor = s.readFloat();
        if (!(loadFactor > 0)) throw new InvalidObjectException("Illegal load factor: " + loadFactor);
        loadFactor = Math.min(Math.max(0.25f, loadFactor), 4);
        int count = s.readInt();
        if (count < 0) throw new InvalidObjectException("Illegal size: " + count);
        capacity = (int) Math.min(count * Math.min(1 / loadFactor, 4), 1 << 30);
        map = this instanceof LinkedHashSet ? new LinkedHashMap<>(capacity, loadFactor) : new HashMap<>(capacity, loadFactor);
        for (int i = 0; i < count; i++) map.put((E) s.readObject(), null);
    }
}
