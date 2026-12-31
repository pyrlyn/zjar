package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.function.Consumer;

/**
 * The elements are linked by their places in {@code items} and not by references, so only an element can lead from a
 * list back to itself, and the end of a long list is not a deep recursion.
 */
public class LinkedList<E> extends AbstractSequentialList<E> implements List<E>, Deque<E>, Cloneable, Serializable {
    private static final long serialVersionUID = 1;

    private transient Object[] items = new Object[8];
    /** The places next to each one. Place 0 has no element: the list is a ring through it. */
    private transient int[] before = new int[8];
    /** Of a free place: the next free one. */
    private transient int[] after = new int[8];
    private transient int free;
    /** The last place that was ever taken. */
    private transient int last;
    private transient int size;

    public LinkedList() {}

    public LinkedList(Collection<? extends E> c) {
        addAll(c);
    }

    @SuppressWarnings("unchecked")
    private E item(int at) {
        return (E) items[at];
    }

    /** Before the element at the place, or at the end for 0. */
    private void link(int next, E e) {
        int at = free;
        if (at != 0) {
            free = after[at];
        } else {
            at = ++last;
            if (at == items.length) {
                items = Arrays.copyOf(items, at * 2);
                before = Arrays.copyOf(before, at * 2);
                after = Arrays.copyOf(after, at * 2);
            }
        }
        items[at] = e;
        before[at] = before[next];
        after[at] = next;
        after[before[at]] = at;
        before[next] = at;
        size++;
        modCount++;
    }

    private E unlink(int at) {
        E e = item(at);
        after[before[at]] = after[at];
        before[after[at]] = before[at];
        items[at] = null;
        after[at] = free;
        free = at;
        size--;
        modCount++;
        return e;
    }

    /** The place of the element with the index, or 0 for the size. */
    private int place(int index) {
        int at = 0;
        if (index < size / 2) for (int i = 0; i <= index; i++) at = after[at];
        else for (int i = size; i > index; i--) at = before[at];
        return at;
    }

    private int element(int index) {
        if (index < 0 || index >= size) throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
        return place(index);
    }

    private int position(int index) {
        if (index < 0 || index > size) throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
        return place(index);
    }

    private int taken(int at) {
        if (size == 0) throw new NoSuchElementException();
        return at;
    }

    public E getFirst() {
        return item(taken(after[0]));
    }

    public E getLast() {
        return item(taken(before[0]));
    }

    public E removeFirst() {
        return unlink(taken(after[0]));
    }

    public E removeLast() {
        return unlink(taken(before[0]));
    }

    public void addFirst(E e) {
        link(after[0], e);
    }

    public void addLast(E e) {
        link(0, e);
    }

    public boolean contains(Object o) {
        return indexOf(o) >= 0;
    }

    public int size() {
        return size;
    }

    public boolean add(E e) {
        link(0, e);
        return true;
    }

    public boolean remove(Object o) {
        for (int at = after[0]; at != 0; at = after[at]) {
            if (!AbstractMap.same(o, items[at])) continue;
            unlink(at);
            return true;
        }
        return false;
    }

    public boolean addAll(Collection<? extends E> c) {
        return addAll(size, c);
    }

    @SuppressWarnings("unchecked")
    public boolean addAll(int index, Collection<? extends E> c) {
        int next = position(index);
        Object[] all = c.toArray();
        for (Object e : all) link(next, (E) e);
        return all.length != 0;
    }

    public void clear() {
        Arrays.fill(items, null);
        before[0] = 0;
        after[0] = 0;
        free = 0;
        last = 0;
        size = 0;
        modCount++;
    }

    public E get(int index) {
        return item(element(index));
    }

    public E set(int index, E element) {
        int at = element(index);
        E old = item(at);
        items[at] = element;
        return old;
    }

    public void add(int index, E element) {
        link(position(index), element);
    }

    public E remove(int index) {
        return unlink(element(index));
    }

    public int indexOf(Object o) {
        int index = 0;
        for (int at = after[0]; at != 0; at = after[at]) {
            if (AbstractMap.same(o, items[at])) return index;
            index++;
        }
        return -1;
    }

    public int lastIndexOf(Object o) {
        int index = size;
        for (int at = before[0]; at != 0; at = before[at]) {
            index--;
            if (AbstractMap.same(o, items[at])) return index;
        }
        return -1;
    }

    public E peek() {
        return item(after[0]);
    }

    public E element() {
        return getFirst();
    }

    public E poll() {
        return size == 0 ? null : unlink(after[0]);
    }

    public E remove() {
        return removeFirst();
    }

    public boolean offer(E e) {
        return add(e);
    }

    public boolean offerFirst(E e) {
        addFirst(e);
        return true;
    }

    public boolean offerLast(E e) {
        addLast(e);
        return true;
    }

    public E peekFirst() {
        return item(after[0]);
    }

    public E peekLast() {
        return item(before[0]);
    }

    public E pollFirst() {
        return poll();
    }

    public E pollLast() {
        return size == 0 ? null : unlink(before[0]);
    }

    public void push(E e) {
        addFirst(e);
    }

    public E pop() {
        return removeFirst();
    }

    public boolean removeFirstOccurrence(Object o) {
        return remove(o);
    }

    public boolean removeLastOccurrence(Object o) {
        for (int at = before[0]; at != 0; at = before[at]) {
            if (!AbstractMap.same(o, items[at])) continue;
            unlink(at);
            return true;
        }
        return false;
    }

    public ListIterator<E> listIterator(int index) {
        return new ListItr(position(index), index);
    }

    private final class ListItr implements ListIterator<E> {
        private int next;
        private int nextIndex;
        private int returned;
        private int expected = modCount;

        ListItr(int next, int index) {
            this.next = next;
            nextIndex = index;
        }

        private void check() {
            if (modCount != expected) throw new ConcurrentModificationException();
        }

        public boolean hasNext() {
            return nextIndex < size;
        }

        public E next() {
            check();
            if (!hasNext()) throw new NoSuchElementException();
            returned = next;
            next = after[next];
            nextIndex++;
            return item(returned);
        }

        public boolean hasPrevious() {
            return nextIndex > 0;
        }

        public E previous() {
            check();
            if (!hasPrevious()) throw new NoSuchElementException();
            next = before[next];
            returned = next;
            nextIndex--;
            return item(returned);
        }

        public int nextIndex() {
            return nextIndex;
        }

        public int previousIndex() {
            return nextIndex - 1;
        }

        public void remove() {
            check();
            if (returned == 0) throw new IllegalStateException();
            int following = after[returned];
            unlink(returned);
            if (next == returned) next = following;
            else nextIndex--;
            returned = 0;
            expected = modCount;
        }

        public void set(E e) {
            if (returned == 0) throw new IllegalStateException();
            check();
            items[returned] = e;
        }

        public void add(E e) {
            check();
            returned = 0;
            link(next, e);
            nextIndex++;
            expected = modCount;
        }

        public void forEachRemaining(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            while (modCount == expected && nextIndex < size) {
                action.accept(item(next));
                returned = next;
                next = after[next];
                nextIndex++;
            }
            check();
        }
    }

    public Iterator<E> descendingIterator() {
        ListIterator<E> it = listIterator(size);
        return new Iterator<>() {
            public boolean hasNext() {
                return it.hasPrevious();
            }

            public E next() {
                return it.previous();
            }

            public void remove() {
                it.remove();
            }
        };
    }

    public Object[] toArray() {
        return toArray(new Object[size]);
    }

    @SuppressWarnings("unchecked")
    public <T> T[] toArray(T[] a) {
        if (a.length < size) a = Arrays.copyOf(a, size);
        else if (a.length > size) a[size] = null;
        int i = 0;
        for (int at = after[0]; at != 0; at = after[at]) a[i++] = (T) items[at];
        return a;
    }

    public Spliterator<E> spliterator() {
        return new Each();
    }

    private final class Each extends Spliterators.Walk<E> {
        private int next;
        private int left;
        private int batch;

        Each() {
            super(ORDERED | SIZED | SUBSIZED);
        }

        void start() {
            next = after[0];
            left = size;
        }

        boolean more() {
            return left > 0 && next != 0;
        }

        E take() {
            int at = next;
            next = after[at];
            left--;
            return item(at);
        }

        long left() {
            return left;
        }

        int changes() {
            return modCount;
        }

        public Spliterator<E> trySplit() {
            begin();
            if (left <= 1 || next == 0) return null;
            Object[] part = new Object[Math.min(left, Math.min(batch + Spliterators.MORE, Spliterators.MOST))];
            int count = 0;
            do part[count++] = take(); while (count < part.length && next != 0);
            batch = count;
            return Spliterators.spliterator(part, 0, count, ORDERED);
        }
    }

    @SuppressWarnings("unchecked")
    public Object clone() {
        try {
            LinkedList<E> copy = (LinkedList<E>) super.clone();
            copy.items = items.clone();
            copy.before = before.clone();
            copy.after = after.clone();
            copy.modCount = 0;
            return copy;
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeInt(size);
        for (int at = after[0]; at != 0; at = after[at]) s.writeObject(items[at]);
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        items = new Object[8];
        before = new int[8];
        after = new int[8];
        int count = s.readInt();
        for (int i = 0; i < count; i++) link(0, (E) s.readObject());
    }
}
