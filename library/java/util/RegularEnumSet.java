package java.util;

/** The one kind of {@code EnumSet}. Java has another one for more than 64 constants. */
final class RegularEnumSet<E extends Enum<E>> extends EnumSet<E> {
    private static final long serialVersionUID = 1;
    private long[] elements;

    RegularEnumSet(Class<E> elementType, Enum<?>[] universe) {
        super(elementType, universe);
        elements = new long[(universe.length + 63) / 64];
    }

    void fill(int from, int to) {
        for (int i = from; i <= to; i++) elements[i / 64] |= 1L << i;
    }

    void complement() {
        for (int i = 0; i < universe.length; i++) elements[i / 64] ^= 1L << i;
    }

    private boolean fits(Object e) {
        if (e == null) return false;
        Class<?> type = e.getClass();
        return type == elementType || type.getSuperclass() == elementType;
    }

    public int size() {
        int size = 0;
        for (long word : elements) size += Long.bitCount(word);
        return size;
    }

    public boolean isEmpty() {
        for (long word : elements) if (word != 0) return false;
        return true;
    }

    public boolean contains(Object e) {
        if (!fits(e)) return false;
        int at = ((Enum<?>) e).ordinal();
        return (elements[at / 64] & 1L << at) != 0;
    }

    public boolean add(E e) {
        Class<?> type = e.getClass();
        if (!fits(e)) throw new ClassCastException(type + " != " + elementType);
        int at = e.ordinal();
        long before = elements[at / 64];
        elements[at / 64] |= 1L << at;
        return elements[at / 64] != before;
    }

    public boolean remove(Object e) {
        if (!contains(e)) return false;
        int at = ((Enum<?>) e).ordinal();
        elements[at / 64] &= ~(1L << at);
        return true;
    }

    public boolean containsAll(Collection<?> c) {
        if (!(c instanceof RegularEnumSet)) return super.containsAll(c);
        RegularEnumSet<?> other = (RegularEnumSet<?>) c;
        if (other.elementType != elementType) return other.isEmpty();
        for (int i = 0; i < elements.length; i++) if ((other.elements[i] & ~elements[i]) != 0) return false;
        return true;
    }

    public boolean addAll(Collection<? extends E> c) {
        if (!(c instanceof RegularEnumSet)) return super.addAll(c);
        RegularEnumSet<?> other = (RegularEnumSet<?>) c;
        if (other.elementType != elementType) {
            if (other.isEmpty()) return false;
            throw new ClassCastException(other.elementType + " != " + elementType);
        }
        boolean changed = false;
        for (int i = 0; i < elements.length; i++) {
            changed |= (other.elements[i] & ~elements[i]) != 0;
            elements[i] |= other.elements[i];
        }
        return changed;
    }

    public void clear() {
        for (int i = 0; i < elements.length; i++) elements[i] = 0;
    }

    public boolean equals(Object o) {
        if (!(o instanceof RegularEnumSet)) return super.equals(o);
        RegularEnumSet<?> other = (RegularEnumSet<?>) o;
        if (other.elementType != elementType) return isEmpty() && other.isEmpty();
        for (int i = 0; i < elements.length; i++) if (elements[i] != other.elements[i]) return false;
        return true;
    }

    public Iterator<E> iterator() {
        return new Constants<>(this);
    }

    /** Reads each word once, so it does not see all changes. */
    private static final class Constants<E extends Enum<E>> implements Iterator<E> {
        private final RegularEnumSet<E> set;
        private int word;
        private long unseen;
        private int last = -1;

        Constants(RegularEnumSet<E> set) {
            this.set = set;
            unseen = set.elements.length == 0 ? 0 : set.elements[0];
        }

        public boolean hasNext() {
            while (unseen == 0 && word < set.elements.length - 1) unseen = set.elements[++word];
            return unseen != 0;
        }

        @SuppressWarnings("unchecked")
        public E next() {
            if (!hasNext()) throw new NoSuchElementException();
            last = word * 64 + Long.numberOfTrailingZeros(unseen);
            unseen &= unseen - 1;
            return (E) set.universe[last];
        }

        public void remove() {
            if (last < 0) throw new IllegalStateException();
            set.elements[last / 64] &= ~(1L << last);
            last = -1;
        }
    }

    public EnumSet<E> clone() {
        RegularEnumSet<E> copy = (RegularEnumSet<E>) super.clone();
        copy.elements = elements.clone();
        return copy;
    }
}
