package java.util.concurrent;

import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

public class DelayQueue<E extends Delayed> extends AbstractQueue<E> implements BlockingQueue<E> {
    private final transient ReentrantLock lock = new ReentrantLock();
    private final PriorityQueue<E> q = new PriorityQueue<>();
    /** Another element is the first one now, or there can be one for the next thread. */
    private final Condition available = lock.newCondition();

    public DelayQueue() {}

    public DelayQueue(Collection<? extends E> c) {
        addAll(c);
    }

    public boolean add(E e) {
        return offer(e);
    }

    public void put(E e) {
        offer(e);
    }

    public boolean offer(E e, long timeout, TimeUnit unit) {
        return offer(e);
    }

    /** What the first element still has to wait, or a time that has no end here if there is none. */
    private long delay() {
        E first = q.peek();
        return first == null ? Long.MAX_VALUE : first.getDelay(TimeUnit.NANOSECONDS);
    }

    public boolean offer(E e) {
        lock.lock();
        try {
            q.offer(e);
            if (q.peek() == e) available.signal();
            return true;
        } finally {
            lock.unlock();
        }
    }

    public E poll() {
        lock.lock();
        try {
            return delay() > 0 ? null : q.poll();
        } finally {
            lock.unlock();
        }
    }

    public E peek() {
        lock.lock();
        try {
            return q.peek();
        } finally {
            lock.unlock();
        }
    }

    public int size() {
        lock.lock();
        try {
            return q.size();
        } finally {
            lock.unlock();
        }
    }

    public void clear() {
        lock.lock();
        try {
            q.clear();
        } finally {
            lock.unlock();
        }
    }

    public Object[] toArray() {
        lock.lock();
        try {
            return q.toArray();
        } finally {
            lock.unlock();
        }
    }

    public <T> T[] toArray(T[] a) {
        lock.lock();
        try {
            return q.toArray(a);
        } finally {
            lock.unlock();
        }
    }

    public boolean remove(Object o) {
        lock.lock();
        try {
            return q.remove(o);
        } finally {
            lock.unlock();
        }
    }

    public E take() throws InterruptedException {
        E e;
        do e = poll(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
        while (e == null);
        return e;
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        long end = System.nanoTime() + nanos;
        lock.lockInterruptibly();
        try {
            for (;;) {
                long delay = delay();
                if (delay <= 0) return q.poll();
                if (nanos <= 0) return null;
                available.awaitNanos(Math.min(delay, nanos));
                nanos = end - System.nanoTime();
            }
        } finally {
            // This thread may have had the signal that another one needs now.
            if (!q.isEmpty()) available.signal();
            lock.unlock();
        }
    }

    public int drainTo(Collection<? super E> c) {
        return drainTo(c, Integer.MAX_VALUE);
    }

    public int drainTo(Collection<? super E> c, int maxElements) {
        if (c == null) throw new NullPointerException();
        if (c == this) throw new IllegalArgumentException();
        lock.lock();
        try {
            int count = 0;
            for (; count < maxElements && delay() <= 0; count++) {
                c.add(q.peek());
                q.poll();
            }
            return count;
        } finally {
            lock.unlock();
        }
    }

    public int remainingCapacity() {
        return Integer.MAX_VALUE;
    }

    /** Takes out this very object. */
    private void removeSame(Object o) {
        lock.lock();
        try {
            for (Iterator<E> it = q.iterator(); it.hasNext();) {
                if (it.next() != o) continue;
                it.remove();
                break;
            }
        } finally {
            lock.unlock();
        }
    }

    /** Of the elements that there are now. */
    public Iterator<E> iterator() {
        return new Itr(toArray());
    }

    private final class Itr implements Iterator<E> {
        private final Object[] all;
        private int next;
        private int returned = -1;

        Itr(Object[] all) {
            this.all = all;
        }

        public boolean hasNext() {
            return next < all.length;
        }

        @SuppressWarnings("unchecked")
        public E next() {
            if (next >= all.length) throw new NoSuchElementException();
            returned = next++;
            return (E) all[returned];
        }

        public void remove() {
            if (returned < 0) throw new IllegalStateException();
            removeSame(all[returned]);
            returned = -1;
        }
    }
}
