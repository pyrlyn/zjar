package java.util;

/** The last element of a {@code Vector} is the top. */
public class Stack<E> extends Vector<E> {
    private static final long serialVersionUID = 1;

    public Stack() {
    }

    public E push(E item) {
        addElement(item);
        return item;
    }

    public synchronized E pop() {
        E top = peek();
        removeElementAt(size() - 1);
        return top;
    }

    public synchronized E peek() {
        int size = size();
        if (size == 0) throw new EmptyStackException();
        return elementAt(size - 1);
    }

    public boolean empty() {
        return size() == 0;
    }

    public synchronized int search(Object o) {
        int at = lastIndexOf(o);
        return at < 0 ? -1 : size() - at;
    }
}
