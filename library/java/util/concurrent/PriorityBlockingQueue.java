package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.PriorityQueue;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/** The comparisons of the program can lose the turn, so all is done under the lock. */
public class PriorityBlockingQueue<E> extends AbstractQueue<E> implements BlockingQueue<E>, Serializable {
    private static final long serialVersionUID = 5595510919245408276L;

    private final PriorityQueue<E> q;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notEmpty = lock.newCondition();

    public PriorityBlockingQueue() {
        q = new PriorityQueue<>();
    }

    public PriorityBlockingQueue(int initialCapacity) {
        q = new PriorityQueue<>(initialCapacity);
    }

    public PriorityBlockingQueue(int initialCapacity, Comparator<? super E> comparator) {
        q = new PriorityQueue<>(initialCapacity, comparator);
    }

    @SuppressWarnings("unchecked")
    public PriorityBlockingQueue(Collection<? extends E> c) {
        q = new PriorityQueue<>(c instanceof PriorityBlockingQueue ? ((PriorityBlockingQueue<E>) c).queue() : c);
    }

    private PriorityQueue<E> queue() {
        lock.lock();
        try {
            return new PriorityQueue<>(q);
        } finally {
            lock.unlock();
        }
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

    public boolean offer(E e) {
        lock.lock();
        try {
            q.offer(e);
            notEmpty.signal();
            return true;
        } finally {
            lock.unlock();
        }
    }

    public E poll() {
        lock.lock();
        try {
            return q.poll();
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

    public boolean remove(Object o) {
        lock.lock();
        try {
            return q.remove(o);
        } finally {
            lock.unlock();
        }
    }

    public boolean contains(Object o) {
        lock.lock();
        try {
            return q.contains(o);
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

    public boolean removeIf(Predicate<? super E> filter) {
        lock.lock();
        try {
            return q.removeIf(filter);
        } finally {
            lock.unlock();
        }
    }

    public boolean removeAll(Collection<?> c) {
        lock.lock();
        try {
            return q.removeAll(c);
        } finally {
            lock.unlock();
        }
    }

    public boolean retainAll(Collection<?> c) {
        lock.lock();
        try {
            return q.retainAll(c);
        } finally {
            lock.unlock();
        }
    }

    public void forEach(Consumer<? super E> action) {
        lock.lock();
        try {
            q.forEach(action);
        } finally {
            lock.unlock();
        }
    }

    public E take() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (q.isEmpty()) notEmpty.await();
            return q.poll();
        } finally {
            lock.unlock();
        }
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (q.isEmpty() && nanos > 0) nanos = notEmpty.awaitNanos(nanos);
            return q.poll();
        } finally {
            lock.unlock();
        }
    }

    public Comparator<? super E> comparator() {
        return q.comparator();
    }

    public int remainingCapacity() {
        return Integer.MAX_VALUE;
    }

    public String toString() {
        return super.toString();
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
            for (; count < maxElements && !q.isEmpty(); count++) {
                c.add(q.peek());
                q.poll();
            }
            return count;
        } finally {
            lock.unlock();
        }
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

    public Spliterator<E> spliterator() {
        return Spliterators.spliterator(toArray(), Spliterator.NONNULL);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        lock.lock();
        try {
            s.defaultWriteObject();
        } finally {
            lock.unlock();
        }
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
    }
}
