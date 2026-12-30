package java.util;

public abstract class AbstractSet<E> extends AbstractCollection<E> implements Set<E> {
    protected AbstractSet() {}

    public boolean equals(Object o) {
        if (o == this) return true;
        if (!(o instanceof Set)) return false;
        Collection<?> other = (Collection<?>) o;
        if (other.size() != size()) return false;
        try {
            return containsAll(other);
        } catch (ClassCastException | NullPointerException unlike) {
            return false;
        }
    }

    public int hashCode() {
        int hash = 0;
        for (E element : this) hash += Objects.hashCode(element);
        return hash;
    }

    public boolean removeAll(Collection<?> c) {
        Objects.requireNonNull(c);
        boolean changed = false;
        if (size() > c.size()) {
            for (Object o : c) changed |= remove(o);
            return changed;
        }
        for (Iterator<?> it = iterator(); it.hasNext(); ) {
            if (!c.contains(it.next())) continue;
            it.remove();
            changed = true;
        }
        return changed;
    }
}
