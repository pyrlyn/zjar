package java.util.concurrent.locks;

import java.util.ArrayList;
import java.util.Collection;

/** A queue of threads. Only its owner refers to them, and none refers to the next one. */
final class Waiters {
    private Waiter[] all = new Waiter[4];
    private int start;
    private int count;

    int count() {
        return count;
    }

    Waiter first() {
        return count == 0 ? null : all[start];
    }

    private Waiter at(int i) {
        return all[start + i & all.length - 1];
    }

    void add(Waiter it) {
        if (count == all.length) {
            Waiter[] more = new Waiter[count * 2];
            for (int i = 0; i < count; i++) more[i] = at(i);
            all = more;
            start = 0;
        }
        all[start + count++ & all.length - 1] = it;
    }

    Waiter take() {
        Waiter it = first();
        if (it == null) return null;
        all[start] = null;
        start = start + 1 & all.length - 1;
        count--;
        return it;
    }

    void remove(Waiter it) {
        int i = 0;
        while (i < count && at(i) != it) i++;
        if (i == count) return;
        for (; i + 1 < count; i++) all[start + i & all.length - 1] = at(i + 1);
        all[start + --count & all.length - 1] = null;
    }

    boolean has(Thread thread) {
        for (int i = 0; i < count; i++) if (at(i).thread == thread) return true;
        return false;
    }

    /** The one that waits longest is the last one here, unless {@code forward}. */
    Collection<Thread> threads(boolean forward, boolean exclusive, boolean shared) {
        ArrayList<Thread> threads = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Waiter it = at(forward ? i : count - 1 - i);
            if (it.shared ? shared : exclusive) threads.add(it.thread);
        }
        return threads;
    }
}
