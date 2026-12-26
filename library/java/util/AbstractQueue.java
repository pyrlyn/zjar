package java.util;

public abstract class AbstractQueue<E> extends AbstractCollection<E> implements Queue<E> {
    protected AbstractQueue() {}

    public boolean add(E e) {
        if (!offer(e)) throw new IllegalStateException("Queue full");
        return true;
    }

    public E remove() {
        E first = poll();
        if (first == null) throw new NoSuchElementException();
        return first;
    }

    public E element() {
        E first = peek();
        if (first == null) throw new NoSuchElementException();
        return first;
    }

    public void clear() {
        while (poll() != null) {}
    }

    public boolean addAll(Collection<? extends E> c) {
        if (c == null) throw new NullPointerException();
        if (c == this) throw new IllegalArgumentException();
        boolean changed = false;
        for (E e : c) changed |= add(e);
        return changed;
    }
}
