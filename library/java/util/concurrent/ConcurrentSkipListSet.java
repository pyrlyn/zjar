package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.NavigableSet;
import java.util.SortedSet;
import java.util.Spliterator;

public class ConcurrentSkipListSet<E> extends AbstractSet<E> implements NavigableSet<E>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;

    private final ConcurrentNavigableMap<E, Object> m;
    private transient NavigableSet<E> keys;

    private ConcurrentSkipListSet(ConcurrentNavigableMap<E, Object> m) {
        this.m = m;
        keys = m.navigableKeySet();
    }

    public ConcurrentSkipListSet() {
        this((Comparator<? super E>) null);
    }

    public ConcurrentSkipListSet(Comparator<? super E> comparator) {
        this(new ConcurrentSkipListMap<>(comparator));
    }

    public ConcurrentSkipListSet(Collection<? extends E> c) {
        this();
        addAll(c);
    }

    public ConcurrentSkipListSet(SortedSet<E> s) {
        this(s.comparator());
        addAll(s);
    }

    public ConcurrentSkipListSet<E> clone() {
        ConcurrentSkipListSet<E> copy = new ConcurrentSkipListSet<>(comparator());
        copy.addAll(this);
        return copy;
    }

    public boolean add(E e) {
        return m.putIfAbsent(e, Boolean.TRUE) == null;
    }

    public boolean equals(Object o) {
        return super.equals(o);
    }

    public boolean removeAll(Collection<?> c) {
        boolean modified = false;
        for (Object e : c) if (remove(e)) modified = true;
        return modified;
    }

    public int size() {
        return keys.size();
    }

    public boolean isEmpty() {
        return keys.isEmpty();
    }

    public boolean contains(Object o) {
        return keys.contains(o);
    }

    public boolean remove(Object o) {
        return keys.remove(o);
    }

    public void clear() {
        keys.clear();
    }

    public Iterator<E> iterator() {
        return keys.iterator();
    }

    public Iterator<E> descendingIterator() {
        return keys.descendingIterator();
    }

    public E lower(E e) {
        return keys.lower(e);
    }

    public E floor(E e) {
        return keys.floor(e);
    }

    public E ceiling(E e) {
        return keys.ceiling(e);
    }

    public E higher(E e) {
        return keys.higher(e);
    }

    public E pollFirst() {
        return keys.pollFirst();
    }

    public E pollLast() {
        return keys.pollLast();
    }

    public Comparator<? super E> comparator() {
        return keys.comparator();
    }

    public E first() {
        return keys.first();
    }

    public E last() {
        return keys.last();
    }

    public NavigableSet<E> subSet(E fromElement, boolean fromInclusive, E toElement, boolean toInclusive) {
        return new ConcurrentSkipListSet<>(m.subMap(fromElement, fromInclusive, toElement, toInclusive));
    }

    public NavigableSet<E> headSet(E toElement, boolean inclusive) {
        return new ConcurrentSkipListSet<>(m.headMap(toElement, inclusive));
    }

    public NavigableSet<E> tailSet(E fromElement, boolean inclusive) {
        return new ConcurrentSkipListSet<>(m.tailMap(fromElement, inclusive));
    }

    public NavigableSet<E> subSet(E fromElement, E toElement) {
        return new ConcurrentSkipListSet<>(m.subMap(fromElement, toElement));
    }

    public NavigableSet<E> headSet(E toElement) {
        return new ConcurrentSkipListSet<>(m.headMap(toElement));
    }

    public NavigableSet<E> tailSet(E fromElement) {
        return new ConcurrentSkipListSet<>(m.tailMap(fromElement));
    }

    public NavigableSet<E> descendingSet() {
        return new ConcurrentSkipListSet<>(m.descendingMap());
    }

    public Spliterator<E> spliterator() {
        return keys.spliterator();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        keys = m.navigableKeySet();
    }
}
