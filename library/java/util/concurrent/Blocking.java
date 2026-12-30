package java.util.concurrent;

import java.util.Collection;
import java.util.Iterator;

/**
 * The elements of a queue that has threads wait. An element goes straight to the thread that has waited longest, so
 * nobody waits for an element while there is one, or for room while there is some.
 */
class Blocking<E> extends Line<E> {
    private final int capacity;
    /** The last one that waits is the next one. */
    private final boolean lastFirst;
    private final Line<Want<E>> takers = new Line<>();
    private final Line<Want<E>> givers = new Line<>();
    /** Those that wait until a certain element has gone. */
    private Line<Want<E>> transfers;

    Blocking(int capacity, boolean lastFirst) {
        this.capacity = capacity;
        this.lastFirst = lastFirst;
    }

    static <E> E checked(E e) {
        if (e == null) throw new NullPointerException();
        return e;
    }

    final int room() {
        return Math.max(capacity - size(), 0);
    }

    final int takers() {
        return takers.size();
    }

    final boolean give(E e, boolean first) {
        checked(e);
        Want<E> taker = takers.poll(!lastFirst);
        if (taker != null) {
            taker.item = e;
            taker.finish();
            return true;
        }
        if (room() == 0) return false;
        add(e, first);
        return true;
    }

    final boolean give(E e, boolean first, long nanos) throws InterruptedException {
        checked(e);
        if (Thread.interrupted()) throw new InterruptedException();
        if (give(e, first)) return true;
        if (nanos == 0) return false;
        Want<E> giver = new Want<>(e, first);
        return giver.await(givers, givers.addLast(giver), this, nanos);
    }

    final E take(boolean first) {
        if (size() != 0) return poll(first);
        // Without any room it comes straight from the thread that has it.
        Want<E> giver = givers.poll(!lastFirst);
        if (giver == null) return null;
        E e = giver.item;
        giver.finish();
        return e;
    }

    final E take(boolean first, long nanos) throws InterruptedException {
        if (Thread.interrupted()) throw new InterruptedException();
        E e = take(first);
        if (e != null || nanos == 0) return e;
        Want<E> taker = new Want<>(null, first);
        taker.await(takers, takers.addLast(taker), this, nanos);
        return taker.item;
    }

    /** What {@code TimeUnit} makes of a time, without the numbers that mean something else here. */
    static long nanos(long time, TimeUnit unit) {
        return Math.max(unit.toNanos(time), 0);
    }

    /** For so long, or without an end if that is below 0. */
    final boolean transfer(E e, long nanos) throws InterruptedException {
        checked(e);
        if (takers.size() != 0) return give(e, false);
        if (nanos == 0) return false;
        if (transfers == null) transfers = new Line<>();
        Want<E> it = new Want<>(null, false);
        it.number = addLast(e);
        boolean done = false;
        try {
            done = it.await(transfers, transfers.addLast(it), this, nanos);
        } finally {
            if (!done) remove(it.number);
        }
        return done;
    }

    /** Now there is room for a thread that waits for it. */
    void gone(long number) {
        if (transfers != null) for (Iterator<Want<E>> all = transfers.iterator(true); all.hasNext();) {
            Want<E> it = all.next();
            if (it.number != number) continue;
            all.remove();
            it.finish();
            break;
        }
        while (givers.size() != 0 && room() != 0) {
            Want<E> giver = givers.poll(true);
            add(giver.item, giver.first);
            giver.finish();
        }
    }

    final int drainTo(Collection<? super E> c, int maxElements, Object queue) {
        if (c == null) throw new NullPointerException();
        if (c == queue) throw new IllegalArgumentException();
        int count = Math.min(size() != 0 ? size() : givers.size(), maxElements);
        int done = 0;
        for (; done < count; done++) {
            E e = take(true);
            if (e == null) break;
            boolean added = false;
            try {
                c.add(e);
                added = true;
            } finally {
                if (!added) addFirst(e);
            }
        }
        return done;
    }
}
