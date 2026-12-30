package java.util;

public abstract class AbstractCollection<E> implements Collection<E> {
    protected AbstractCollection() {
    }

    public abstract Iterator<E> iterator();

    public abstract int size();

    public boolean isEmpty() {
        return size() == 0;
    }

    public boolean contains(Object o) {
        for (Iterator<E> it = iterator(); it.hasNext(); ) if (Objects.equals(o, it.next())) return true;
        return false;
    }

    public Object[] toArray() {
        return collect(new Object[size()], null);
    }

    @SuppressWarnings("unchecked")
    public <T> T[] toArray(T[] a) {
        int size = size();
        return (T[]) collect(a.length < size ? Arrays.copyOf(a, size) : a, a);
    }

    /**
     * Fills the array, or a larger one of the same type. The iterator may give more or fewer
     * elements than size() said. {@code given} is what the caller wants back if they fit.
     */
    private Object[] collect(Object[] to, Object[] given) {
        int count = 0;
        for (Iterator<E> it = iterator(); it.hasNext(); ) {
            if (count == to.length) to = Arrays.copyOf(to, count + (count >> 1) + 1);
            to[count++] = it.next();
        }
        if (count == to.length) return to;
        if (given == null || count > given.length) return Arrays.copyOf(to, count);
        if (to != given) System.arraycopy(to, 0, given, 0, count);
        if (count < given.length) given[count] = null;
        return given;
    }

    public boolean add(E e) {
        throw new UnsupportedOperationException();
    }

    public boolean remove(Object o) {
        for (Iterator<E> it = iterator(); it.hasNext(); ) {
            if (!Objects.equals(o, it.next())) continue;
            it.remove();
            return true;
        }
        return false;
    }

    public boolean containsAll(Collection<?> c) {
        for (Object element : c) if (!contains(element)) return false;
        return true;
    }

    public boolean addAll(Collection<? extends E> c) {
        boolean changed = false;
        for (E element : c) if (add(element)) changed = true;
        return changed;
    }

    public boolean removeAll(Collection<?> c) {
        return removeThose(c, true);
    }

    public boolean retainAll(Collection<?> c) {
        return removeThose(c, false);
    }

    private boolean removeThose(Collection<?> c, boolean contained) {
        Objects.requireNonNull(c);
        boolean changed = false;
        for (Iterator<E> it = iterator(); it.hasNext(); ) {
            if (c.contains(it.next()) != contained) continue;
            it.remove();
            changed = true;
        }
        return changed;
    }

    public void clear() {
        for (Iterator<E> it = iterator(); it.hasNext(); ) {
            it.next();
            it.remove();
        }
    }

    public String toString() {
        StringBuilder text = new StringBuilder("[");
        for (Iterator<E> it = iterator(); it.hasNext(); ) {
            E element = it.next();
            if (element == this) text.append("(this Collection)");
            else text.append(element);
            if (it.hasNext()) text.append(", ");
        }
        return text.append(']').toString();
    }
}
