package java.lang.invoke;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ReadOnlyBufferException;

/** The values of a type that the bytes of an array or of a buffer are. */
final class ViewPlace implements VarHandle.Place {
    private final Class<?> type;
    private final int size;
    private final ByteOrder order;
    private final boolean ofBuffer;

    ViewPlace(Class<?> type, ByteOrder order, boolean ofBuffer) {
        this.type = type;
        this.size = type == long.class || type == double.class ? Long.BYTES : type == int.class || type == float.class ? Integer.BYTES : Short.BYTES;
        this.order = order;
        this.ofBuffer = ofBuffer;
    }

    @Override
    public void check(Object[] args, boolean isPlain, boolean writes) {
        int index = (int) args[1];
        int offset = index;
        if (ofBuffer) {
            if (args[0] == null) throw new NullPointerException();
            ByteBuffer buffer = (ByteBuffer) args[0];
            if (writes && buffer.isReadOnly()) throw new ReadOnlyBufferException();
            int length = buffer.limit() - size + 1;
            if (index < 0 || index >= length) throw new IndexOutOfBoundsException("Index " + index + " out of bounds for length " + length);
            if (!isPlain) offset = buffer.alignmentOffset(index, size);
        } else {
            byte[] ba = (byte[]) args[0];
            int length = ba.length - size + 1;
            if (index < 0 || index >= length) throw new ArrayIndexOutOfBoundsException("Index " + index + " out of bounds for length " + length);
        }
        if (!isPlain && (offset & size - 1) != 0) throw new IllegalStateException("Misaligned access at index: " + index);
    }

    /** The order of the buffer itself stays. */
    private ByteBuffer bytes(Object[] args) {
        return (ofBuffer ? ((ByteBuffer) args[0]).duplicate() : ByteBuffer.wrap((byte[]) args[0])).order(order);
    }

    @Override
    public Object read(Object[] args) {
        ByteBuffer bytes = bytes(args);
        int index = (int) args[1];
        if (type == short.class) return bytes.getShort(index);
        if (type == char.class) return bytes.getChar(index);
        if (type == int.class) return bytes.getInt(index);
        if (type == long.class) return bytes.getLong(index);
        if (type == float.class) return bytes.getFloat(index);
        return bytes.getDouble(index);
    }

    @Override
    public void write(Object[] args, Object value) {
        ByteBuffer bytes = bytes(args);
        int index = (int) args[1];
        if (type == short.class) bytes.putShort(index, (Short) value);
        else if (type == char.class) bytes.putChar(index, (Character) value);
        else if (type == int.class) bytes.putInt(index, (Integer) value);
        else if (type == long.class) bytes.putLong(index, (Long) value);
        else if (type == float.class) bytes.putFloat(index, (Float) value);
        else bytes.putDouble(index, (Double) value);
    }
}
