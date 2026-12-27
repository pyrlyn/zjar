package java.nio;

public abstract class Buffer {
    private int mark;
    private int position;
    private int limit;
    private final int capacity;

    Buffer(int mark, int pos, int lim, int cap) {
        this.mark = mark;
        position = pos;
        limit = lim;
        capacity = cap;
    }

    /** The capacity of a new buffer, if it is one. */
    static int size(int capacity) {
        if (capacity < 0) throw new IllegalArgumentException("capacity < 0: (" + capacity + " < 0)");
        return capacity;
    }

    public final int capacity() {
        return capacity;
    }

    public final int position() {
        return position;
    }

    public Buffer position(int newPosition) {
        if (newPosition > limit) throw new IllegalArgumentException("newPosition > limit: (" + newPosition + " > " + limit + ")");
        if (newPosition < 0) throw new IllegalArgumentException("newPosition < 0: (" + newPosition + " < 0)");
        if (mark > newPosition) mark = -1;
        position = newPosition;
        return this;
    }

    public final int limit() {
        return limit;
    }

    public Buffer limit(int newLimit) {
        if (newLimit > capacity) throw new IllegalArgumentException("newLimit > capacity: (" + newLimit + " > " + capacity + ")");
        if (newLimit < 0) throw new IllegalArgumentException("newLimit < 0: (" + newLimit + " < 0)");
        limit = newLimit;
        if (position > newLimit) position = newLimit;
        if (mark > newLimit) mark = -1;
        return this;
    }

    public Buffer mark() {
        mark = position;
        return this;
    }

    public Buffer reset() {
        if (mark < 0) throw new InvalidMarkException();
        position = mark;
        return this;
    }

    public Buffer clear() {
        position = 0;
        limit = capacity;
        mark = -1;
        return this;
    }

    public Buffer flip() {
        limit = position;
        position = 0;
        mark = -1;
        return this;
    }

    public Buffer rewind() {
        position = 0;
        mark = -1;
        return this;
    }

    public final int remaining() {
        return limit - position;
    }

    public final boolean hasRemaining() {
        return position < limit;
    }

    public abstract boolean isReadOnly();

    public abstract boolean hasArray();

    public abstract Object array();

    public abstract int arrayOffset();

    public abstract boolean isDirect();

    public abstract Buffer slice();

    public abstract Buffer slice(int index, int length);

    public abstract Buffer duplicate();

    /** The place of the next `count` elements, which are read then. */
    final int nextGetIndex(int count) {
        int at = position;
        if (limit - at < count) throw new BufferUnderflowException();
        position = at + count;
        return at;
    }

    final int nextPutIndex(int count) {
        int at = position;
        if (limit - at < count) throw new BufferOverflowException();
        position = at + count;
        return at;
    }

    final int checkIndex(int index, int count) {
        if (index < 0 || count > limit - index) throw new IndexOutOfBoundsException();
        return index;
    }

    final int markValue() {
        return mark;
    }

    final void discardMark() {
        mark = -1;
    }
}
