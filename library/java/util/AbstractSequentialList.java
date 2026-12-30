package java.util;

public abstract class AbstractSequentialList<E> extends AbstractList<E> {
    protected AbstractSequentialList() {}

    private static IndexOutOfBoundsException outside(int index) {
        return new IndexOutOfBoundsException("Index: " + index);
    }

    public E get(int index) {
        try {
            return listIterator(index).next();
        } catch (NoSuchElementException none) {
            throw outside(index);
        }
    }

    public E set(int index, E element) {
        try {
            ListIterator<E> e = listIterator(index);
            E old = e.next();
            e.set(element);
            return old;
        } catch (NoSuchElementException none) {
            throw outside(index);
        }
    }

    public void add(int index, E element) {
        try {
            listIterator(index).add(element);
        } catch (NoSuchElementException none) {
            throw outside(index);
        }
    }

    public E remove(int index) {
        try {
            ListIterator<E> e = listIterator(index);
            E old = e.next();
            e.remove();
            return old;
        } catch (NoSuchElementException none) {
            throw outside(index);
        }
    }

    public boolean addAll(int index, Collection<? extends E> c) {
        try {
            boolean changed = false;
            ListIterator<E> at = listIterator(index);
            for (E e : c) {
                at.add(e);
                changed = true;
            }
            return changed;
        } catch (NoSuchElementException none) {
            throw outside(index);
        }
    }

    public Iterator<E> iterator() {
        return listIterator();
    }

    public abstract ListIterator<E> listIterator(int index);
}
