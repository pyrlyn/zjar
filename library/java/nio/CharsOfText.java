package java.nio;

import java.util.Objects;

/** The chars of a text of the program, which can change them. */
final class CharsOfText extends CharBuffer {
    private final CharSequence str;

    private CharsOfText(CharSequence str, int mark, int pos, int lim, int cap, int offset) {
        super(mark, pos, lim, cap, null, offset);
        this.str = str;
    }

    static CharBuffer of(CharSequence s, int start, int end) {
        int length = s.length();
        if (start < 0 || start > length || end < start || end > length) throw new IndexOutOfBoundsException();
        return new CharsOfText(s, -1, start, end, length, 0);
    }

    char at(int index) {
        return str.charAt(index + offset);
    }

    void at(int index, char value) {
        throw new ReadOnlyBufferException();
    }

    public CharBuffer slice() {
        int length = remaining();
        return new CharsOfText(str, -1, 0, length, length, offset + position());
    }

    public CharBuffer slice(int index, int length) {
        Objects.checkFromIndexSize(index, length, limit());
        return new CharsOfText(str, -1, 0, length, length, offset + index);
    }

    public CharBuffer duplicate() {
        return new CharsOfText(str, markValue(), position(), limit(), capacity(), offset);
    }

    public CharBuffer asReadOnlyBuffer() {
        return duplicate();
    }

    public char get() {
        return at(nextGetIndex(1));
    }

    public char get(int index) {
        return at(checkIndex(index, 1));
    }

    public CharBuffer put(char c) {
        throw new ReadOnlyBufferException();
    }

    public CharBuffer put(int index, char c) {
        throw new ReadOnlyBufferException();
    }

    public CharBuffer compact() {
        throw new ReadOnlyBufferException();
    }

    public boolean isReadOnly() {
        return true;
    }

    public boolean isDirect() {
        return false;
    }

    String toString(int start, int end) {
        return str.subSequence(start + offset, end + offset).toString();
    }

    public CharBuffer subSequence(int start, int end) {
        int pos = position();
        if (start < 0 || start > end || end > limit() - pos) throw new IndexOutOfBoundsException();
        return new CharsOfText(str, -1, pos + start, pos + end, capacity(), offset);
    }

    public ByteOrder order() {
        return ByteOrder.nativeOrder();
    }
}
