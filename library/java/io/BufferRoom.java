package java.io;

import java.nio.CharBuffer;
import java.nio.ReadOnlyBufferException;

/** What `read(CharBuffer)` of a reader does before and after it calls `read(char[], int, int)`. */
final class BufferRoom {
    private BufferRoom() {}

    /** Where the characters go: the array of the buffer or a new one. */
    static char[] array(CharBuffer target) {
        if (target.isReadOnly()) throw new ReadOnlyBufferException();
        return target.hasArray() ? target.array() : new char[target.remaining()];
    }

    static int offset(CharBuffer target) {
        return target.hasArray() ? target.arrayOffset() + target.position() : 0;
    }

    static int read(CharBuffer target, char[] array, int count) {
        if (count > 0) {
            if (target.hasArray()) target.position(target.position() + count);
            else target.put(array, 0, count);
        }
        return count;
    }
}
