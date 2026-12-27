import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Writes the sources of the seven buffers with their storage into a directory: library/java/nio has them.
 *
 * <p>java scripts/Buffers.java library/java/nio
 */
public final class Buffers {
    private static final String NOTE = "Made by scripts/Buffers.java. Do not edit.";

    /** The public class. X is its name without `Buffer`, and x the primitive type. */
    private static final String BUFFER = """
            package java.nio;

            import java.util.Objects;
            #char import java.util.stream.IntStream;
            #char import java.util.stream.StreamSupport;

            /** NOTE */
            #!char public abstract class XBuffer extends Buffer implements Comparable<XBuffer> {
            #char public abstract class XBuffer extends Buffer implements Comparable<XBuffer>, Appendable, CharSequence, Readable {
                /** Null if there is no array for the program. */
                final x[] hb;
                /** Where the buffer starts in its storage. */
                final int offset;
            #byte     boolean bigEndian = true;

                XBuffer(int mark, int pos, int lim, int cap, x[] hb, int offset) {
                    super(mark, pos, lim, cap);
                    this.hb = hb;
                    this.offset = offset;
                }

                final void writable() {
                    if (isReadOnly()) throw new ReadOnlyBufferException();
                }

                /** Without a check. */
                abstract x at(int index);

                abstract void at(int index, x value);

            #byte     public static ByteBuffer allocateDirect(int capacity) {
            #byte         return new ByteStore(new byte[size(capacity)], true, false, -1, 0, capacity, capacity, 0);
            #byte     }

                public static XBuffer allocate(int capacity) {
                    return XStore.of(new x[size(capacity)], 0, capacity);
                }

                public static XBuffer wrap(x[] array, int offset, int length) {
                    return XStore.of(array, offset, length);
                }

                public static XBuffer wrap(x[] array) {
                    return wrap(array, 0, array.length);
                }

            #char     public int read(CharBuffer target) throws java.io.IOException {
            #char         int size = target.remaining();
            #char         int left = remaining();
            #char         if (left == 0) return -1;
            #char         int count = Math.min(left, size);
            #char         int end = limit();
            #char         if (size < left) limit(position() + count);
            #char         try {
            #char             if (count > 0) target.put(this);
            #char         } finally {
            #char             limit(end);
            #char         }
            #char         return count;
            #char     }

            #char     public static CharBuffer wrap(CharSequence csq, int start, int end) {
            #char         return CharsOfText.of(csq, start, end);
            #char     }

            #char     public static CharBuffer wrap(CharSequence csq) {
            #char         return wrap(csq, 0, csq.length());
            #char     }

                public abstract XBuffer slice();

                public abstract XBuffer slice(int index, int length);

                public abstract XBuffer duplicate();

                public abstract XBuffer asReadOnlyBuffer();

                public abstract x get();

                public abstract XBuffer put(x value);

                public abstract x get(int index);

                public abstract XBuffer put(int index, x value);

                public XBuffer get(x[] dst, int offset, int length) {
                    Objects.checkFromIndexSize(offset, length, dst.length);
                    int pos = position();
                    if (length > limit() - pos) throw new BufferUnderflowException();
                    copyTo(pos, dst, offset, length);
                    position(pos + length);
                    return this;
                }

                public XBuffer get(x[] dst) {
                    return get(dst, 0, dst.length);
                }

                public XBuffer get(int index, x[] dst, int offset, int length) {
                    Objects.checkFromIndexSize(index, length, limit());
                    Objects.checkFromIndexSize(offset, length, dst.length);
                    copyTo(index, dst, offset, length);
                    return this;
                }

                public XBuffer get(int index, x[] dst) {
                    return get(index, dst, 0, dst.length);
                }

                private void copyTo(int index, x[] dst, int offset, int length) {
                    if (hb != null) {
                        System.arraycopy(hb, this.offset + index, dst, offset, length);
                    } else {
                        for (int i = 0; i < length; i++) dst[offset + i] = at(index + i);
                    }
                }

                private void copyFrom(int index, x[] src, int offset, int length) {
                    if (hb != null) {
                        System.arraycopy(src, offset, hb, this.offset + index, length);
                    } else {
                        for (int i = 0; i < length; i++) at(index + i, src[offset + i]);
                    }
                }

                /** Both can have the same storage. */
                private void copyFrom(int index, XBuffer src, int from, int length) {
                    if (src.hb != null) {
                        copyFrom(index, src.hb, src.offset + from, length);
                    } else {
                        x[] some = new x[length];
                        src.copyTo(from, some, 0, length);
                        copyFrom(index, some, 0, length);
                    }
                }

                public XBuffer put(XBuffer src) {
                    if (hb != null) writable();
                    if (src == this) throw new IllegalArgumentException("The source buffer is this buffer");
                    writable();
                    int from = src.position();
                    int length = src.limit() - from;
                    int pos = position();
                    if (length > limit() - pos) throw new BufferOverflowException();
                    copyFrom(pos, src, from, length);
                    position(pos + length);
                    src.position(from + length);
                    return this;
                }

                public XBuffer put(int index, XBuffer src, int offset, int length) {
                    if (hb != null) writable();
                    Objects.checkFromIndexSize(index, length, limit());
                    Objects.checkFromIndexSize(offset, length, src.limit());
                    writable();
                    copyFrom(index, src, offset, length);
                    return this;
                }

                public XBuffer put(x[] src, int offset, int length) {
                    writable();
                    Objects.checkFromIndexSize(offset, length, src.length);
                    int pos = position();
                    if (length > limit() - pos) throw new BufferOverflowException();
                    copyFrom(pos, src, offset, length);
                    position(pos + length);
                    return this;
                }

                public final XBuffer put(x[] src) {
                    return put(src, 0, src.length);
                }

                public XBuffer put(int index, x[] src, int offset, int length) {
                    writable();
                    Objects.checkFromIndexSize(index, length, limit());
                    Objects.checkFromIndexSize(offset, length, src.length);
                    copyFrom(index, src, offset, length);
                    return this;
                }

                public XBuffer put(int index, x[] src) {
                    return put(index, src, 0, src.length);
                }

            #char     public CharBuffer put(String src, int start, int end) {
            #char         if (hb != null) writable();
            #char         Objects.checkFromIndexSize(start, end - start, src.length());
            #char         writable();
            #char         int pos = position();
            #char         if (end - start > limit() - pos) throw new BufferOverflowException();
            #char         for (int i = start; i < end; i++) at(pos++, src.charAt(i));
            #char         position(pos);
            #char         return this;
            #char     }

            #char     public final CharBuffer put(String src) {
            #char         return put(src, 0, src.length());
            #char     }

                public final boolean hasArray() {
                    return hb != null && !isReadOnly();
                }

                public final x[] array() {
                    if (hb == null) throw new UnsupportedOperationException();
                    if (isReadOnly()) throw new ReadOnlyBufferException();
                    return hb;
                }

                public final int arrayOffset() {
                    if (hb == null) throw new UnsupportedOperationException();
                    if (isReadOnly()) throw new ReadOnlyBufferException();
                    return offset;
                }

                public FINAL XBuffer position(int newPosition) {
                    super.position(newPosition);
                    return this;
                }

                public FINAL XBuffer limit(int newLimit) {
                    super.limit(newLimit);
                    return this;
                }

                public FINAL XBuffer mark() {
                    super.mark();
                    return this;
                }

                public FINAL XBuffer reset() {
                    super.reset();
                    return this;
                }

                public FINAL XBuffer clear() {
                    super.clear();
                    return this;
                }

                public FINAL XBuffer flip() {
                    super.flip();
                    return this;
                }

                public FINAL XBuffer rewind() {
                    super.rewind();
                    return this;
                }

                public abstract XBuffer compact();

                public abstract boolean isDirect();

            #!char     /** The name that Java's class has. */
            #!char     abstract String kind();

            #!char     public String toString() {
            #!char         return "java.nio." + kind() + "[pos=" + position() + " lim=" + limit() + " cap=" + capacity() + "]";
            #!char     }

                public int hashCode() {
                    int hash = 1;
                    int pos = position();
            #int         for (int i = limit() - 1; i >= pos; i--) hash = 31 * hash + at(i);
            #!int         for (int i = limit() - 1; i >= pos; i--) hash = 31 * hash + (int) at(i);
                    return hash;
                }

                public boolean equals(Object ob) {
                    if (this == ob) return true;
                    if (!(ob instanceof XBuffer)) return false;
                    XBuffer that = (XBuffer) ob;
                    return remaining() == that.remaining() && mismatch(that) < 0;
                }

                public int compareTo(XBuffer that) {
                    int i = mismatch(that);
                    if (i < 0 || i >= remaining() || i >= that.remaining()) return remaining() - that.remaining();
                    x a = at(position() + i);
                    x b = that.at(that.position() + i);
            #!floating         return X.compare(a, b);
            #floating         return a < b ? -1 : a > b ? 1 : X.isNaN(a) ? 1 : -1;
                }

                public int mismatch(XBuffer that) {
                    int pos = position();
                    int other = that.position();
                    int length = Math.min(limit() - pos, that.limit() - other);
                    for (int i = 0; i < length; i++) {
                        x a = at(pos + i);
                        x b = that.at(other + i);
            #!floating             if (a != b) return i;
            #floating             if (a != b && !(X.isNaN(a) && X.isNaN(b))) return i;
                    }
                    return limit() - pos == that.limit() - other ? -1 : length;
                }

            #char     public String toString() {
            #char         return toString(position(), limit());
            #char     }

            #char     abstract String toString(int start, int end);

            #char     public final int length() {
            #char         return remaining();
            #char     }

            #char     public final boolean isEmpty() {
            #char         return remaining() == 0;
            #char     }

            #char     public final char charAt(int index) {
            #char         return get(position() + checkIndex(index, 1));
            #char     }

            #char     public abstract CharBuffer subSequence(int start, int end);

            #char     public CharBuffer append(CharSequence csq) {
            #char         return csq == null ? put("null") : put(csq.toString());
            #char     }

            #char     public CharBuffer append(CharSequence csq, int start, int end) {
            #char         CharSequence cs = csq == null ? "null" : csq;
            #char         return put(cs.subSequence(start, end).toString());
            #char     }

            #char     public CharBuffer append(char c) {
            #char         return put(c);
            #char     }

            #char     public IntStream chars() {
            #char         return StreamSupport.intStream(() -> IntStream.range(position(), limit()).map(this::at).spliterator(), 0, false);
            #char     }

            #!byte     public abstract ByteOrder order();
            #byte     public final ByteOrder order() {
            #byte         return bigEndian ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
            #byte     }

            #byte     public final ByteBuffer order(ByteOrder bo) {
            #byte         bigEndian = bo == ByteOrder.BIG_ENDIAN;
            #byte         return this;
            #byte     }

            #byte     public final int alignmentOffset(int index, int unitSize) {
            #byte         if (index < 0) throw new IllegalArgumentException("Index less than zero: " + index);
            #byte         if (unitSize < 1 || (unitSize & unitSize - 1) != 0) throw new IllegalArgumentException("Unit size not a power of two: " + unitSize);
            #byte         if (unitSize > 8 && !isDirect()) throw new UnsupportedOperationException("Unit size unsupported for non-direct buffers: " + unitSize);
            #byte         return offset + index & unitSize - 1;
            #byte     }

            #byte     public final ByteBuffer alignedSlice(int unitSize) {
            #byte         int pos = position();
            #byte         int lim = limit();
            #byte         int before = alignmentOffset(pos, unitSize);
            #byte         int from = before > 0 ? pos + (unitSize - before) : pos;
            #byte         int to = lim - alignmentOffset(lim, unitSize);
            #byte         return from > lim || to < pos ? slice(pos, 0) : slice(from, to - from);
            #byte     }
            NUMBERS}
            """;

    /** What is in ByteBuffer for each of the other types. */
    private static final String NUMBER = """

                public abstract x getX();

                public abstract ByteBuffer putX(x value);

                public abstract x getX(int index);

                public abstract ByteBuffer putX(int index, x value);

                public abstract XBuffer asXBuffer();
            """;

    /** The only class of buffers of this type, but for the one with a text. */
    private static final String STORE = """
            package java.nio;

            import java.util.Objects;

            /** NOTE */
            final class XStore extends XBuffer {
            #!byte     /** Null if the values are in an array of their own type. */
                private final byte[] bytes;
            #!byte     private final boolean big;
                private final boolean direct;
                private final boolean readOnly;

            #byte     ByteStore(byte[] bytes, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
            #byte         super(mark, pos, lim, cap, direct ? null : bytes, offset);
            #byte         this.bytes = bytes;
            #byte         this.direct = direct;
            #byte         this.readOnly = readOnly;
            #byte     }
            #!byte     XStore(x[] hb, byte[] bytes, boolean big, boolean direct, boolean readOnly, int mark, int pos, int lim, int cap, int offset) {
            #!byte         super(mark, pos, lim, cap, hb, offset);
            #!byte         this.bytes = bytes;
            #!byte         this.big = big;
            #!byte         this.direct = direct;
            #!byte         this.readOnly = readOnly;
            #!byte     }

                static XStore of(x[] buf, int off, int len) {
                    if (off < 0 || len < 0 || len > buf.length - off) throw new IndexOutOfBoundsException();
            #byte         return new ByteStore(buf, false, false, -1, off, off + len, buf.length, 0);
            #!byte         return new XStore(buf, null, false, false, false, -1, off, off + len, buf.length, 0);
                }

                private XStore with(int mark, int pos, int lim, int cap, int index, boolean readOnly) {
            #byte         return new ByteStore(bytes, direct, readOnly, mark, pos, lim, cap, offset + index);
            #!byte         return new XStore(hb, bytes, big, direct, readOnly, mark, pos, lim, cap, offset + (hb != null ? index : index * SIZE));
                }

                x at(int index) {
            #byte         return bytes[offset + index];
            #!byte         return hb != null ? hb[offset + index] : Numbers.getX(bytes, offset + index * SIZE, big);
                }

                void at(int index, x value) {
            #byte         bytes[offset + index] = value;
            #!byte         if (hb != null) hb[offset + index] = value;
            #!byte         else Numbers.putX(bytes, offset + index * SIZE, value, big);
                }

                public XBuffer slice() {
                    int length = remaining();
                    return with(-1, 0, length, length, position(), readOnly);
                }

                public XBuffer slice(int index, int length) {
                    Objects.checkFromIndexSize(index, length, limit());
                    return with(-1, 0, length, length, index, readOnly);
                }

                public XBuffer duplicate() {
                    return with(markValue(), position(), limit(), capacity(), 0, readOnly);
                }

                public XBuffer asReadOnlyBuffer() {
                    return with(markValue(), position(), limit(), capacity(), 0, true);
                }

            #char     public CharBuffer subSequence(int start, int end) {
            #char         int pos = position();
            #char         Objects.checkFromToIndex(start, end, limit() - pos);
            #char         return with(-1, pos + start, pos + end, capacity(), 0, readOnly);
            #char     }

            #char     String toString(int start, int end) {
            #char         if (hb != null) return new String(hb, offset + start, end - start);
            #char         char[] text = new char[end - start];
            #char         for (int i = start; i < end; i++) text[i - start] = at(i);
            #char         return new String(text);
            #char     }

                public x get() {
                    return at(nextGetIndex(1));
                }

                public x get(int index) {
                    return at(checkIndex(index, 1));
                }

                public XBuffer put(x value) {
                    writable();
                    at(nextPutIndex(1), value);
                    return this;
                }

                public XBuffer put(int index, x value) {
                    writable();
                    at(checkIndex(index, 1), value);
                    return this;
                }

                public XBuffer compact() {
                    writable();
                    int pos = position();
                    int left = remaining();
            #byte         System.arraycopy(bytes, offset + pos, bytes, offset, left);
            #!byte         if (hb != null) System.arraycopy(hb, offset + pos, hb, offset, left);
            #!byte         else System.arraycopy(bytes, offset + pos * SIZE, bytes, offset, left * SIZE);
                    position(left);
                    limit(capacity());
                    discardMark();
                    return this;
                }

                public boolean isDirect() {
                    return direct;
                }

                public boolean isReadOnly() {
                    return readOnly;
                }

            #byte     String kind() {
            #byte         return (direct ? "DirectByteBuffer" : "HeapByteBuffer") + (readOnly ? "R" : "");
            #byte     }
            #!byte     public ByteOrder order() {
            #!byte         return hb == null && big ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
            #!byte     }
            #!byte
            #!char #!byte     String kind() {
            #!char #!byte         String end = readOnly ? "R" : "";
            #!char #!byte         if (hb != null) return "HeapXBuffer" + end;
            #!char #!byte         return direct ? "DirectXBuffer" + end + (big ? "S" : "U") : "ByteBufferAsXBuffer" + end + (big ? "B" : "L");
            #!char #!byte     }
            NUMBERS}
            """;

    private static final String NUMBER_STORE = """

                public x getX() {
                    return Numbers.getX(bytes, offset + nextGetIndex(SIZE), bigEndian);
                }

                public x getX(int index) {
                    return Numbers.getX(bytes, offset + checkIndex(index, SIZE), bigEndian);
                }

                public ByteBuffer putX(x value) {
                    writable();
                    Numbers.putX(bytes, offset + nextPutIndex(SIZE), value, bigEndian);
                    return this;
                }

                public ByteBuffer putX(int index, x value) {
                    writable();
                    Numbers.putX(bytes, offset + checkIndex(index, SIZE), value, bigEndian);
                    return this;
                }

                public XBuffer asXBuffer() {
                    int count = remaining() / SIZE;
                    return new XStore(null, bytes, bigEndian, direct, readOnly, -1, 0, count, count, offset + position());
                }
            """;

    private static final String[][] TYPES = {
        {"Byte", "byte", "1"}, {"Char", "char", "2"}, {"Short", "short", "2"}, {"Int", "int", "4"}, {"Long", "long", "8"}, {"Float", "float", "4"}, {"Double", "double", "8"}
    };

    private static String fill(String template, String[] type, String numbers) {
        StringBuilder text = new StringBuilder();
        boolean blank = false;
        for (String line : template.split("\n", -1)) {
            boolean here = true;
            while (line.startsWith("#")) {
                int end = line.indexOf(' ');
                String word = line.substring(1, end < 0 ? line.length() : end);
                boolean not = word.startsWith("!");
                if (not) word = word.substring(1);
                boolean is = word.equals("floating") ? type[0].equals("Float") || type[0].equals("Double") : word.equals(type[1]);
                here &= is != not;
                line = end < 0 ? "" : line.substring(end + 1);
            }
            if (!here) continue;
            // What was left out can leave two blank lines.
            if (line.isEmpty() && blank) continue;
            blank = line.isEmpty();
            text.append(line).append('\n');
        }
        text.setLength(text.length() - 1);
        return text.toString()
                .replace("NUMBERS", numbers)
                .replace("NOTE", NOTE)
                .replace("public FINAL ", type[1].equals("byte") ? "public " : "public final ")
                .replaceAll("\\bX\\.", (type[1].equals("int") ? "Integer" : type[1].equals("char") ? "Character" : type[0]) + ".")
                .replaceAll("X(?=Buffer|Store|\\()", type[0])
                .replaceAll("\\bx\\b", type[1])
                .replaceAll("\\bSIZE\\b", type[2]);
    }

    public static void main(String[] args) throws IOException {
        Path directory = Path.of(args[0]);
        for (String[] type : TYPES) {
            StringBuilder abstracts = new StringBuilder();
            StringBuilder bodies = new StringBuilder();
            if (type == TYPES[0]) {
                for (int i = 1; i < TYPES.length; i++) {
                    abstracts.append(fill(NUMBER, TYPES[i], ""));
                    bodies.append(fill(NUMBER_STORE, TYPES[i], ""));
                }
            }
            Files.writeString(directory.resolve(type[0] + "Buffer.java"), fill(BUFFER, type, abstracts.toString()));
            Files.writeString(directory.resolve(type[0] + "Store.java"), fill(STORE, type, bodies.toString()));
        }
    }
}
