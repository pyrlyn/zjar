package java.util.concurrent;

import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The elements of a queue. Each one has a number, which grows from the first to the last one and never changes. So who
 * knows a number can go on from there, whatever other threads or the program have done. No method here loses the turn
 * unless it calls the program (`isAtomic` in library.zig).
 */
class Line<E> {
    /** No element has this number. */
    static final long NONE = Long.MIN_VALUE;

    // These two are rings. Their length is a power of 2.
    private Object[] items = new Object[8];
    private long[] numbers = new long[8];
    private int start;
    private int size;
    private long low;
    private long high;

    /** Another thread that waits for this element to go can now go on. */
    void gone(long number) {}

    final int size() {
        return size;
    }

    private int place(int i) {
        return start + i & items.length - 1;
    }

    @SuppressWarnings("unchecked")
    private E at(int i) {
        return (E) items[place(i)];
    }

    private void set(int i, Object e, long number) {
        items[place(i)] = e;
        numbers[place(i)] = number;
    }

    private void makeRoom() {
        int length = items.length;
        if (size < length) return;
        Object[] more = new Object[length << 1];
        long[] all = new long[length << 1];
        for (int i = 0; i < length; i++) {
            more[i] = items[place(i)];
            all[i] = numbers[place(i)];
        }
        items = more;
        numbers = all;
        start = 0;
    }

    final long addFirst(E e) {
        makeRoom();
        start = place(-1);
        size++;
        set(0, e, --low);
        return low;
    }

    final long addLast(E e) {
        makeRoom();
        set(size++, e, high);
        return high++;
    }

    final long add(E e, boolean first) {
        return first ? addFirst(e) : addLast(e);
    }

    final E peek(boolean first) {
        return size == 0 ? null : at(first ? 0 : size - 1);
    }

    final E poll(boolean first) {
        if (size == 0) return null;
        int i = first ? 0 : size - 1;
        E e = at(i);
        cut(i);
        return e;
    }

    /** Takes the element out. The shorter side moves. */
    private void cut(int i) {
        long number = numbers[place(i)];
        if (i < size >> 1) {
            for (; i > 0; i--) set(i, at(i - 1), numbers[place(i - 1)]);
            set(0, null, 0);
            start = place(1);
            size--;
        } else {
            for (; i + 1 < size; i++) set(i, at(i + 1), numbers[place(i + 1)]);
            set(--size, null, 0);
        }
        gone(number);
    }

    /** Where the first element is whose number is not less. */
    private int placeOf(long number) {
        int from = 0, to = size;
        while (from < to) {
            int middle = from + to >>> 1;
            if (numbers[place(middle)] < number) from = middle + 1;
            else to = middle;
        }
        return from;
    }

    /** Whether the element was still there. */
    final boolean remove(long number) {
        int i = placeOf(number);
        if (i == size || numbers[place(i)] != number) return false;
        cut(i);
        return true;
    }

    /** Takes the element out if it is this one that has the number. */
    final boolean remove(long number, Object it) {
        int i = placeOf(number);
        if (i == size || numbers[place(i)] != number || at(i) != it) return false;
        cut(i);
        return true;
    }

    /** The number of the first or last element that is equal, or {@code NONE}. */
    final long find(Object o, boolean first) {
        if (o == null) return NONE;
        for (int i = first ? 0 : size - 1; i >= 0 && i < size;) {
            long number = numbers[place(i)];
            boolean equal = o.equals(at(i));
            i = placeOf(number);
            boolean there = i < size && numbers[place(i)] == number;
            if (equal && there) return number;
            if (!first) i--;
            else if (there) i++;
        }
        return NONE;
    }

    final boolean remove(Object o, boolean first) {
        long number = find(o, first);
        return number != NONE && remove(number);
    }

    final void clear() {
        for (int left = size; left > 0; left--) poll(true);
    }

    final Object[] toArray() {
        return toArray(new Object[size]);
    }

    @SuppressWarnings("unchecked")
    final <T> T[] toArray(T[] a) {
        if (a.length < size) a = Arrays.copyOf(a, size);
        else if (a.length > size) a[size] = null;
        for (int i = 0; i < size; i++) a[i] = (T) at(i);
        return a;
    }

    final void forEach(Consumer<? super E> action) {
        Objects.requireNonNull(action);
        for (Iterator<E> it = iterator(true); it.hasNext();) action.accept(it.next());
    }

    /** With {@code atOnce} each element goes before the test of the next one. */
    final boolean removeIf(Predicate<? super E> filter, boolean atOnce) {
        Objects.requireNonNull(filter);
        int count = size;
        long[] of = new long[count];
        Object[] all = toArray();
        for (int i = 0; i < count; i++) of[i] = numbers[place(i)];
        boolean changed = false;
        for (int i = 0; i < count; i++) {
            @SuppressWarnings("unchecked") E e = (E) all[i];
            if (!filter.test(e)) of[i] = NONE;
            else if (atOnce) changed |= remove(of[i]);
        }
        if (!atOnce) for (long number : of) if (number != NONE) changed |= remove(number);
        return changed;
    }

    final boolean removeAll(Collection<?> c, boolean contained, boolean atOnce) {
        Objects.requireNonNull(c);
        return removeIf(e -> c.contains(e) == contained, atOnce);
    }

    final Iterator<E> iterator(boolean forward) {
        return new Each(forward);
    }

    /** It has the next element already, so it gives that also when it has gone. */
    private final class Each implements Iterator<E> {
        private final boolean forward;
        private E next;
        private long number;
        private long returned = NONE;

        Each(boolean forward) {
            this.forward = forward;
            take(forward ? 0 : size - 1);
        }

        private void take(int i) {
            next = i >= 0 && i < size ? at(i) : null;
            if (next != null) number = numbers[place(i)];
        }

        public boolean hasNext() {
            return next != null;
        }

        public E next() {
            E e = next;
            if (e == null) throw new NoSuchElementException();
            returned = number;
            take(forward ? placeOf(number + 1) : placeOf(number) - 1);
            return e;
        }

        public void remove() {
            if (returned == NONE) throw new IllegalStateException();
            Line.this.remove(returned);
            returned = NONE;
        }
    }
}
