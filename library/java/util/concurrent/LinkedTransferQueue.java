package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.AbstractQueue;
import java.util.Collection;
import java.util.Iterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class LinkedTransferQueue<E> extends AbstractQueue<E> implements TransferQueue<E>, Serializable {
    private static final long serialVersionUID = -3223113410248163686L;

    private transient Blocking<E> line;

    public LinkedTransferQueue() {
        line = new Blocking<>(Integer.MAX_VALUE, false);
    }

    public LinkedTransferQueue(Collection<? extends E> c) {
        this();
        addAll(c);
    }

    public void put(E e) {
        line.give(e, false);
    }

    public boolean offer(E e, long timeout, TimeUnit unit) {
        return line.give(e, false);
    }

    public boolean offer(E e) {
        return line.give(e, false);
    }

    public boolean add(E e) {
        return line.give(e, false);
    }

    public boolean tryTransfer(E e) {
        Blocking.checked(e);
        return line.takers() != 0 && line.give(e, false);
    }

    public void transfer(E e) throws InterruptedException {
        line.transfer(e, -1);
    }

    public boolean tryTransfer(E e, long timeout, TimeUnit unit) throws InterruptedException {
        if (line.transfer(e, Blocking.nanos(timeout, unit))) return true;
        if (Thread.interrupted()) throw new InterruptedException();
        return false;
    }

    public boolean hasWaitingConsumer() {
        return line.takers() != 0;
    }

    public int getWaitingConsumerCount() {
        return line.takers();
    }

    public boolean isEmpty() {
        return line.size() == 0;
    }

    public E poll() {
        return line.take(true);
    }

    public E take() throws InterruptedException {
        return line.take(true, -1);
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        return line.take(true, Blocking.nanos(timeout, unit));
    }

    public E peek() {
        return line.peek(true);
    }

    public int size() {
        return line.size();
    }

    public int remainingCapacity() {
        return Integer.MAX_VALUE;
    }

    public boolean remove(Object o) {
        return line.remove(o, true);
    }

    public boolean contains(Object o) {
        return line.find(o, true) != Line.NONE;
    }

    public int drainTo(Collection<? super E> c) {
        return line.drainTo(c, Integer.MAX_VALUE, this);
    }

    public int drainTo(Collection<? super E> c, int maxElements) {
        return line.drainTo(c, maxElements, this);
    }

    public void clear() {
        line.clear();
    }

    public Object[] toArray() {
        return line.toArray();
    }

    public <T> T[] toArray(T[] a) {
        return line.toArray(a);
    }

    public String toString() {
        return super.toString();
    }

    public Iterator<E> iterator() {
        return line.iterator(true);
    }

    public Spliterator<E> spliterator() {
        return Spliterators.spliterator(this, Spliterator.ORDERED | Spliterator.NONNULL | Spliterator.CONCURRENT);
    }

    public void forEach(Consumer<? super E> action) {
        line.forEach(action);
    }

    public boolean removeIf(Predicate<? super E> filter) {
        return line.removeIf(filter, true);
    }

    public boolean removeAll(Collection<?> c) {
        return line.removeAll(c, true, true);
    }

    public boolean retainAll(Collection<?> c) {
        return line.removeAll(c, false, true);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        for (E e : this) s.writeObject(e);
        s.writeObject(null);
    }

    @SuppressWarnings("unchecked")
    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        line = new Blocking<>(Integer.MAX_VALUE, false);
        for (E e; (e = (E) s.readObject()) != null; ) line.addLast(e);
    }
}
