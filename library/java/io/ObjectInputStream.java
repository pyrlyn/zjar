package java.io;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * An object gets a field only when what goes there is done, so the objects here make no circle that
 * would keep them forever. The program stops where a stream has one, unless the field is weak or the
 * code of the class itself writes it.
 */
public class ObjectInputStream extends InputStream implements ObjectInput, ObjectStreamConstants {
    private static final int LONGEST = 1024;
    /** What a class cannot name again. */
    private static final Object UNSHARED = new Object();
    /** What the stream still says something about. */
    private static final Object UNFINISHED = new Object();
    private static final int NONE = -1;

    /** The classes that a stream can name, by the names that they have there. */
    private static Map<String, Class<?>> classes;

    private final InputStream in;
    private final boolean isOther;
    private boolean resolves;

    // The bytes.
    private boolean inBlock;
    /** The next byte of `in`, if that has been read, or below zero. */
    private int peeked = NONE;
    private final byte[] bytes = new byte[LONGEST];
    private int at;
    /** Below zero if the blocks have ended. */
    private int end;
    /** What the block has after those. */
    private int unread;
    /** The fields that the stream has without a method of the class are over, and so is all of it. */
    private boolean isOver;

    // The objects.
    private Handles handles = new Handles();
    /** The number of the object that has been read last. */
    private int last = NONE;
    private int depth;
    private boolean isClosed;
    /** The object whose `readObject` runs, and the class with that method. */
    private Object current;
    private ObjectStreamClass currentClass;
    private final List<Check> checks = new ArrayList<>();

    private record Check(ObjectInputValidation of, int priority) {
    }

    /** The objects of the stream by their numbers. */
    private static final class Handles {
        private Object[] all = new Object[16];
        private ClassNotFoundException[] failures = new ClassNotFoundException[16];
        /** Whether something is still missing in the object. */
        private boolean[] isOpen = new boolean[16];
        private int count;
        /** Pairs: the first one fails with the second one. */
        private int[] needs = new int[16];
        private int needed;

        int add(Object of) {
            if (count == all.length) {
                all = Arrays.copyOf(all, 2 * count);
                failures = Arrays.copyOf(failures, 2 * count);
                isOpen = Arrays.copyOf(isOpen, 2 * count);
            }
            all[count] = of;
            isOpen[count] = true;
            return count++;
        }

        void set(int number, Object of) {
            all[number] = of;
        }

        void close(int number) {
            isOpen[number] = false;
        }

        boolean isOpen(int number) {
            return number != NONE && isOpen[number];
        }

        void checkClosed(int number) {
            if (isOpen(number)) throw Forms.stop("a circle of objects");
        }

        int size() {
            return count;
        }

        Object get(int number) {
            return number == NONE || failures[number] != null || all[number] == UNFINISHED ? null : all[number];
        }

        boolean isUnfinished(int number) {
            return number != NONE && all[number] == UNFINISHED;
        }

        ClassNotFoundException failure(int number) {
            return number == NONE ? null : failures[number];
        }

        void fail(int number, ClassNotFoundException why) {
            if (failures[number] != null) return;
            failures[number] = why;
            for (int i = 0; i < needed; i += 2) if (needs[i + 1] == number) fail(needs[i], why);
        }

        void need(int number, int other) {
            if (number == NONE || other == NONE) return;
            if (failures[other] != null) {
                fail(number, failures[other]);
            } else if (isOpen[other]) {
                if (needed == needs.length) needs = Arrays.copyOf(needs, 2 * needed);
                needs[needed++] = number;
                needs[needed++] = other;
            }
        }
    }

    public abstract static class GetField {
        public GetField() {
        }

        public abstract ObjectStreamClass getObjectStreamClass();

        public abstract boolean defaulted(String name) throws IOException;

        public abstract boolean get(String name, boolean val) throws IOException;

        public abstract byte get(String name, byte val) throws IOException;

        public abstract char get(String name, char val) throws IOException;

        public abstract short get(String name, short val) throws IOException;

        public abstract int get(String name, int val) throws IOException;

        public abstract long get(String name, long val) throws IOException;

        public abstract float get(String name, float val) throws IOException;

        public abstract double get(String name, double val) throws IOException;

        public abstract Object get(String name, Object val) throws IOException;
    }

    private static final class Values extends GetField {
        private final ObjectStreamClass of;
        private final Handles handles;
        private final int owner;
        private final Object[] values;
        private final int[] numbers;

        Values(ObjectStreamClass of, Handles handles, int owner, Object[] values, int[] numbers) {
            this.of = of;
            this.handles = handles;
            this.owner = owner;
            this.values = values;
            this.numbers = numbers;
        }

        public ObjectStreamClass getObjectStreamClass() {
            return of;
        }

        private int find(String name, Class<?> type) {
            int found = of.find(name, type);
            if (found < 0 && of.here.find(name, type) < 0) throw new IllegalArgumentException("no such field " + name + " with type " + type);
            return found;
        }

        private Object value(String name, Class<?> type, Object other) {
            int found = find(name, type);
            return found < 0 ? other : values[found];
        }

        public boolean defaulted(String name) {
            return find(name, null) < 0;
        }

        public boolean get(String name, boolean val) {
            return (Boolean) value(name, boolean.class, val);
        }

        public byte get(String name, byte val) {
            return (Byte) value(name, byte.class, val);
        }

        public char get(String name, char val) {
            return (Character) value(name, char.class, val);
        }

        public short get(String name, short val) {
            return (Short) value(name, short.class, val);
        }

        public int get(String name, int val) {
            return (Integer) value(name, int.class, val);
        }

        public long get(String name, long val) {
            return (Long) value(name, long.class, val);
        }

        public float get(String name, float val) {
            return (Float) value(name, float.class, val);
        }

        public double get(String name, double val) {
            return (Double) value(name, double.class, val);
        }

        public Object get(String name, Object val) {
            int found = find(name, Object.class);
            if (found < 0) return val;
            handles.need(owner, numbers[found]);
            // A class of the library knows what to do with the object itself.
            if (of.form.is(Form.OF_LIBRARY) && numbers[found] != owner) handles.checkClosed(numbers[found]);
            return values[found];
        }
    }

    public ObjectInputStream(InputStream in) throws IOException {
        this.in = in;
        isOther = false;
        Forms.begin();
        readStreamHeader();
        block(true);
    }

    protected ObjectInputStream() throws IOException, SecurityException {
        in = null;
        isOther = true;
    }

    public final Object readObject() throws IOException, ClassNotFoundException {
        return isOther ? readObjectOverride() : readTop(false);
    }

    protected Object readObjectOverride() throws IOException, ClassNotFoundException {
        return null;
    }

    public Object readUnshared() throws IOException, ClassNotFoundException {
        return readTop(true);
    }

    private Object readTop(boolean unshared) throws IOException, ClassNotFoundException {
        int outer = last;
        try {
            Object read = read(unshared);
            handles.need(outer, last);
            ClassNotFoundException missing = handles.failure(last);
            if (missing != null) throw missing;
            // This gives it to what the library itself reads.
            if (current != null && currentClass.form.is(Form.OF_LIBRARY)) checkClosed(last);
            if (depth == 0) runChecks();
            return read;
        } finally {
            last = outer;
            if (isClosed && depth == 0) clear();
        }
    }

    /** For a class of the library that has read its fields: throws when one of them names a class that is missing. */
    final void checkFound() throws ClassNotFoundException {
        ClassNotFoundException missing = handles.failure(last);
        if (missing != null) throw missing;
    }

    private void checkClosed(int number) {
        handles.checkClosed(number);
    }

    public void defaultReadObject() throws IOException, ClassNotFoundException {
        if (current == null) throw new NotActiveException("not in call to readObject");
        ObjectStreamClass in = currentClass;
        block(false);
        readFields(current, in);
        block(true);
        if (!in.is(SC_WRITE_METHOD)) isOver = true;
        ClassNotFoundException missing = handles.failure(last);
        if (missing != null) throw missing;
    }

    public GetField readFields() throws IOException, ClassNotFoundException {
        if (current == null) throw new NotActiveException("not in call to readObject");
        ObjectStreamClass in = currentClass;
        block(false);
        int owner = last;
        int[] numbers = new int[in.fields().length];
        Object[] values = readValues(in, numbers);
        last = owner;
        block(true);
        if (!in.is(SC_WRITE_METHOD)) isOver = true;
        return new Values(in, handles, owner, values, numbers);
    }

    public void registerValidation(ObjectInputValidation obj, int prio) throws NotActiveException, InvalidObjectException {
        if (depth == 0) throw new NotActiveException("stream inactive");
        if (obj == null) throw new InvalidObjectException("null callback");
        int place = 0;
        while (place < checks.size() && prio < checks.get(place).priority) place++;
        checks.add(place, new Check(obj, prio));
    }

    private void runChecks() throws InvalidObjectException {
        try {
            while (!checks.isEmpty()) checks.remove(0).of.validateObject();
        } finally {
            checks.clear();
        }
    }

    private static Map<String, Class<?>> classes() {
        if (classes == null) {
            Map<String, Class<?>> all = new HashMap<>();
            for (Class<?> of : new Class<?>[] {boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class, void.class}) all.put(of.getName(), of);
            for (int i = 0; ; i++) {
                Class<?> of = Forms.known(i);
                if (of == null) break;
                all.put(of.getName(), of);
            }
            classes = all;
        }
        return classes;
    }

    protected Class<?> resolveClass(ObjectStreamClass desc) throws IOException, ClassNotFoundException {
        String name = desc.getName();
        Class<?> found = classes().get(name);
        if (found != null) return found;
        if (name.startsWith("[")) {
            // An array of what the stream could name alone.
            char type = name.length() == 1 ? 0 : name.charAt(1);
            Class<?> component = type != '[' && type != 'L' && name.length() != 2 ? null : switch (type) {
                case '[' -> classes().get(name.substring(1));
                case 'L' -> name.endsWith(";") ? classes().get(name.substring(2, name.length() - 1)) : null;
                case 'Z' -> boolean.class;
                case 'B' -> byte.class;
                case 'C' -> char.class;
                case 'S' -> short.class;
                case 'I' -> int.class;
                case 'J' -> long.class;
                case 'F' -> float.class;
                case 'D' -> double.class;
                default -> null;
            };
            if (component != null) return Filler.array(component, 0).getClass();
        }
        try {
            return Class.forName(name, false, ClassLoader.getSystemClassLoader());
        } catch (ClassNotFoundException e) {
            String of = name.substring(name.lastIndexOf('[') + 1);
            if (of.startsWith("L") && of.endsWith(";")) of = of.substring(1, of.length() - 1);
            for (String prefix : new String[] {"java.", "javax.", "jdk.", "sun."}) {
                if (of.startsWith(prefix)) throw Forms.stop("an object of " + of + ", which the program does not name,");
            }
            throw e;
        }
    }

    protected Class<?> resolveProxyClass(String[] interfaces) throws IOException, ClassNotFoundException {
        throw Forms.stop("a proxy");
    }

    protected Object resolveObject(Object obj) throws IOException {
        return obj;
    }

    protected boolean enableResolveObject(boolean enable) throws SecurityException {
        boolean before = resolves;
        resolves = enable;
        return before;
    }

    protected void readStreamHeader() throws IOException, StreamCorruptedException {
        if (in == null) throw new NullPointerException("Cannot invoke \"java.io.InputStream.read(byte[], int, int)\" because \"this.in\" is null");
        short magic = readShort();
        short version = readShort();
        if (magic != STREAM_MAGIC || version != STREAM_VERSION) throw new StreamCorruptedException("invalid stream header: " + hex(magic, 4) + hex(version, 4));
    }

    private static String hex(int value, int digits) {
        StringBuilder out = new StringBuilder();
        for (int i = digits - 1; i >= 0; i--) out.append(Character.toUpperCase(Character.forDigit(value >>> 4 * i & 0xF, 16)));
        return out.toString();
    }

    protected ObjectStreamClass readClassDescriptor() throws IOException, ClassNotFoundException {
        String name = readUTF();
        long version = readLong();
        int flags = readByte();
        if ((flags & SC_EXTERNALIZABLE) != 0 && (flags & SC_SERIALIZABLE) != 0) throw new InvalidClassException(name, "serializable and externalizable flags conflict");
        boolean isEnum = (flags & SC_ENUM) != 0;
        if (isEnum && version != 0) throw new InvalidClassException(name, "enum descriptor has non-zero serialVersionUID: " + version);
        int count = readShort();
        if (isEnum && count != 0) throw new InvalidClassException(name, "enum descriptor has non-zero field count: " + count);
        ObjectStreamField[] fields = count > 0 ? new ObjectStreamField[count] : ObjectStreamClass.NO_FIELDS;
        for (int i = 0; i < count; i++) {
            char type = (char) readByte();
            String field = readUTF();
            String signature = type == 'L' || type == '[' ? readTypeText() : String.valueOf(type);
            Class<?> of = signature == null || signature.isEmpty() ? null : switch (signature.charAt(0)) {
                case 'Z' -> boolean.class;
                case 'B' -> byte.class;
                case 'C' -> char.class;
                case 'S' -> short.class;
                case 'I' -> int.class;
                case 'J' -> long.class;
                case 'F' -> float.class;
                case 'D' -> double.class;
                case 'L', '[' -> Object.class;
                default -> null;
            };
            if (of == null) {
                Throwable why = signature == null ? new NullPointerException("Cannot invoke \"String.intern()\" because \"signature\" is null") : signature.isEmpty() ? new StringIndexOutOfBoundsException("String index out of range: 0") : new IllegalArgumentException("illegal signature");
                throw (IOException) new InvalidClassException(name, "invalid descriptor for field " + field).initCause(why);
            }
            fields[i] = new ObjectStreamField(field, signature, of == Object.class ? null : of, false, -1, false);
        }
        return ObjectStreamClass.from(name, version, flags, fields);
    }

    // The bytes.

    /** The next byte of the stream, or below zero at its end. */
    private int next() throws IOException {
        if (peeked >= 0) {
            int value = peeked;
            peeked = NONE;
            return value;
        }
        return in.read();
    }

    private int peek() throws IOException {
        if (peeked < 0) peeked = in.read();
        return peeked;
    }

    private int peekTag() throws IOException {
        int tag = peek();
        if (tag < 0) throw new EOFException();
        return tag;
    }

    /** Some of the next ones, or below zero at the end. */
    private int some(byte[] to, int start, int count) throws IOException {
        if (count == 0) return 0;
        if (peeked < 0) return in.read(to, start, count);
        to[start] = (byte) next();
        int more = in.read(to, start + 1, count - 1);
        return more < 0 ? 1 : more + 1;
    }

    /** Returns what it was. */
    private boolean block(boolean on) throws IOException {
        boolean before = inBlock;
        if (before == on) return before;
        if (on) {
            at = 0;
            end = 0;
            unread = 0;
        } else if (at < end) {
            throw new IllegalStateException("unread block data");
        }
        inBlock = on;
        return before;
    }

    /** The size of the block that starts here, below zero if there is none. */
    private int readBlockHeader() throws IOException {
        // What the class did not write itself has no block at its end.
        if (isOver) return -1;
        while (true) {
            int tag = peek();
            switch (tag) {
                case TC_BLOCKDATA -> {
                    next();
                    int size = next();
                    if (size < 0) throw new StreamCorruptedException("unexpected EOF while reading block data header");
                    return size;
                }
                case TC_BLOCKDATALONG -> {
                    next();
                    int size = 0;
                    for (int i = 0; i < 4; i++) {
                        int value = next();
                        if (value < 0) throw new StreamCorruptedException("unexpected EOF while reading block data header");
                        size = size << 8 | value;
                    }
                    if (size < 0) throw new StreamCorruptedException("illegal block data header length: " + size);
                    return size;
                }
                case TC_RESET -> {
                    next();
                    reset(depth);
                }
                default -> {
                    if (tag >= 0 && (tag < TC_BASE || tag > TC_MAX)) throw wrongTag(tag);
                    return -1;
                }
            }
        }
    }

    private void fill() throws IOException {
        do {
            at = 0;
            if (unread > 0) {
                int count = some(bytes, 0, Math.min(unread, LONGEST));
                if (count < 0) throw new StreamCorruptedException("unexpected EOF in middle of data block");
                end = count;
                unread -= count;
            } else {
                int size = readBlockHeader();
                end = size < 0 ? -1 : 0;
                unread = Math.max(size, 0);
            }
        } while (at == end);
    }

    /** What the blocks here still have, as far as the stream has said. */
    private int remaining() throws IOException {
        if (end < 0) return 0;
        if (at == end) fill();
        return end < 0 ? 0 : end - at + unread;
    }

    private void skipBlocks() throws IOException {
        while (end >= 0) fill();
    }

    public int read() throws IOException {
        if (!inBlock) return next();
        if (at == end) fill();
        return end < 0 ? -1 : bytes[at++] & 0xFF;
    }

    public int read(byte[] buf, int off, int len) throws IOException {
        if (buf == null) throw new NullPointerException();
        if ((off | len | off + len | buf.length - (off + len)) < 0) throw new IndexOutOfBoundsException();
        if (len == 0) return 0;
        if (!inBlock) return some(buf, off, len);
        if (at == end) fill();
        if (end < 0) return -1;
        int count = Math.min(len, end - at);
        System.arraycopy(bytes, at, buf, off, count);
        at += count;
        return count;
    }

    public int available() throws IOException {
        if (!inBlock) return in.available() + (peeked < 0 ? 0 : 1);
        if (at == end && unread == 0 && end >= 0) {
            // Only what is there without waiting.
            while (unread == 0) {
                int ready = in.available() + (peeked < 0 ? 0 : 1);
                if (ready == 0 && !isOver) break;
                int tag = isOver ? -1 : peek();
                if (tag == TC_BLOCKDATA && ready < 2 || tag == TC_BLOCKDATALONG && ready < 5) break;
                int size = readBlockHeader();
                at = 0;
                if (size < 0) {
                    end = -1;
                    break;
                }
                end = 0;
                unread = size;
            }
        }
        if (end < 0) return 0;
        return end - at + (unread > 0 ? Math.min(in.available() + (peeked < 0 ? 0 : 1), unread) : 0);
    }

    public void close() throws IOException {
        isClosed = true;
        if (depth == 0) clear();
        if (inBlock) {
            at = 0;
            end = -1;
            unread = 0;
        }
        in.close();
    }

    public void readFully(byte[] buf) throws IOException {
        readFully(buf, 0, buf.length);
    }

    public void readFully(byte[] buf, int off, int len) throws IOException {
        if ((off | len | off + len | buf.length - (off + len)) < 0) throw new IndexOutOfBoundsException();
        while (len > 0) {
            int count = read(buf, off, len);
            if (count < 0) throw new EOFException();
            off += count;
            len -= count;
        }
    }

    public int skipBytes(int len) throws IOException {
        byte[] none = new byte[Math.max(0, Math.min(len, LONGEST))];
        int done = 0;
        while (done < len) {
            int count = read(none, 0, Math.min(len - done, none.length));
            if (count < 0) break;
            done += count;
        }
        return done;
    }

    public int readUnsignedByte() throws IOException {
        int value = read();
        if (value < 0) throw new EOFException();
        return value;
    }

    public boolean readBoolean() throws IOException {
        return readUnsignedByte() != 0;
    }

    public byte readByte() throws IOException {
        return (byte) readUnsignedByte();
    }

    public int readUnsignedShort() throws IOException {
        int high = readUnsignedByte();
        return high << 8 | readUnsignedByte();
    }

    public short readShort() throws IOException {
        return (short) readUnsignedShort();
    }

    public char readChar() throws IOException {
        return (char) readUnsignedShort();
    }

    public int readInt() throws IOException {
        int high = readUnsignedShort();
        return high << 16 | readUnsignedShort();
    }

    public long readLong() throws IOException {
        long high = readInt();
        return high << 32 | readInt() & 0xFFFFFFFFL;
    }

    public float readFloat() throws IOException {
        return Float.intBitsToFloat(readInt());
    }

    public double readDouble() throws IOException {
        return Double.longBitsToDouble(readLong());
    }

    @Deprecated
    public String readLine() throws IOException {
        StringBuilder line = new StringBuilder();
        int value = read();
        if (value < 0) return null;
        while (value >= 0 && value != '\n') {
            if (value == '\r') {
                // Only a line feed after it belongs to the line.
                if (inBlock ? remaining() > 0 && bytes[at] == '\n' : peek() == '\n') read();
                break;
            }
            line.append((char) value);
            value = read();
        }
        return line.toString();
    }

    public String readUTF() throws IOException {
        return readChars(readUnsignedShort());
    }

    private String readChars(long size) throws IOException {
        StringBuilder text = new StringBuilder((int) Math.min(size, LONGEST));
        int here = 0;
        int have = 0;
        while (size > 0) {
            // Outside a block nobody looks at the bytes of a part before all of them are there.
            if (!inBlock && have - here < 3 && have - here < size) {
                System.arraycopy(bytes, here, bytes, 0, have - here);
                have -= here;
                here = 0;
                int wanted = (int) Math.min(size, LONGEST);
                readFully(bytes, have, wanted - have);
                have = wanted;
            }
            int first = inBlock ? readUnsignedByte() : bytes[here++] & 0xFF;
            int count = first < 0x80 ? 1 : first >> 5 == 6 ? 2 : first >> 4 == 14 ? 3 : 0;
            if (count == 0 || count > size) throw new UTFDataFormatException();
            int value = count == 1 ? first : count == 2 ? first & 0x1F : first & 0x0F;
            for (int i = 1; i < count; i++) {
                int more = inBlock ? readUnsignedByte() : bytes[here++] & 0xFF;
                if ((more & 0xC0) != 0x80) throw new UTFDataFormatException();
                value = value << 6 | more & 0x3F;
            }
            text.append((char) value);
            size -= count;
        }
        return text.toString();
    }

    // The objects.

    private static StreamCorruptedException wrongTag(int tag) {
        return new StreamCorruptedException("invalid type code: " + hex(tag, 2));
    }

    private void clear() {
        handles = new Handles();
        checks.clear();
    }

    private void reset(int depth) throws StreamCorruptedException {
        if (depth > 0) throw new StreamCorruptedException("unexpected reset; recursion depth: " + depth);
        clear();
    }

    private Object read(boolean unshared) throws IOException {
        boolean before = inBlock;
        if (before) {
            int remaining = remaining();
            if (remaining > 0) throw new OptionalDataException(remaining, false);
            if (isOver) throw new OptionalDataException(0, true);
            block(false);
        }
        int tag;
        while ((tag = peekTag()) == TC_RESET) {
            next();
            reset(depth);
        }
        depth++;
        try {
            switch (tag) {
                case TC_NULL -> {
                    next();
                    last = NONE;
                    return null;
                }
                case TC_REFERENCE -> {
                    return readHandle(unshared);
                }
                case TC_CLASS -> {
                    return readClassObject(unshared);
                }
                case TC_CLASSDESC, TC_PROXYCLASSDESC -> {
                    return readClass(unshared);
                }
                case TC_STRING, TC_LONGSTRING -> {
                    return resolve(readText(unshared));
                }
                case TC_ARRAY -> {
                    return resolve(readArray(unshared));
                }
                case TC_ENUM -> {
                    return resolve(readEnum(unshared));
                }
                case TC_OBJECT -> {
                    return resolve(readOrdinary(unshared));
                }
                case TC_EXCEPTION -> throw new WriteAbortedException("writing aborted", readAbort());
                case TC_BLOCKDATA, TC_BLOCKDATALONG -> {
                    if (!before) throw new StreamCorruptedException("unexpected block data");
                    block(true);
                    throw new OptionalDataException(remaining(), false);
                }
                case TC_ENDBLOCKDATA -> {
                    if (!before) throw new StreamCorruptedException("unexpected end of block data");
                    throw new OptionalDataException(0, true);
                }
                default -> throw wrongTag(tag);
            }
        } finally {
            depth--;
            // An exception can come from the middle of a block.
            if (inBlock != before) {
                at = 0;
                end = 0;
                unread = 0;
                inBlock = before;
            }
        }
    }

    private IOException readAbort() throws IOException {
        next();
        clear();
        return (IOException) read(false);
    }

    private Object resolve(Object obj) throws IOException {
        if (!resolves || handles.failure(last) != null) return obj;
        Object other = resolveObject(obj);
        if (other != obj) handles.set(last, other);
        return other;
    }

    private Object readHandle(boolean unshared) throws IOException {
        next();
        int number = readInt() - baseWireHandle;
        if (number < 0 || number >= handles.size()) throw new StreamCorruptedException("invalid handle value: " + hex(number + baseWireHandle, 8));
        last = number;
        if (unshared) throw new InvalidObjectException("cannot read back reference as unshared");
        Object of = handles.get(number);
        if (of == UNSHARED) throw new InvalidObjectException("cannot read back reference to unshared object");
        return of;
    }

    /** Gives the object its number and says that nothing is missing in it. */
    private void handle(Object of, boolean unshared, ClassNotFoundException missing) {
        last = handles.add(unshared ? UNSHARED : of);
        handles.close(last);
        if (missing != null) handles.fail(last, missing);
    }

    private Class<?> readClassObject(boolean unshared) throws IOException {
        next();
        ObjectStreamClass desc = readClass(false);
        Class<?> type = desc.forClass();
        handle(type, unshared, desc.missing);
        return type;
    }

    /** What the stream says about a class. */
    private ObjectStreamClass readClass(boolean unshared) throws IOException {
        int tag = peekTag();
        switch (tag) {
            case TC_NULL -> {
                next();
                last = NONE;
                return null;
            }
            case TC_REFERENCE -> {
                ObjectStreamClass of = (ObjectStreamClass) readHandle(unshared);
                if (handles.isUnfinished(last)) throw new InvalidClassException("Class descriptor should be initialized");
                return of;
            }
            case TC_PROXYCLASSDESC -> {
                next();
                return readProxyClass(handles.add(unshared ? UNSHARED : UNFINISHED));
            }
            case TC_CLASSDESC -> {
                next();
                int number = handles.add(unshared ? UNSHARED : UNFINISHED);
                last = NONE;
                ObjectStreamClass read;
                try {
                    read = readClassDescriptor();
                } catch (ClassNotFoundException e) {
                    throw (IOException) new InvalidClassException("failed to read class descriptor").initCause(e);
                }
                Class<?> found = null;
                ClassNotFoundException missing = null;
                block(true);
                try {
                    found = resolveClass(read);
                    if (found == null) missing = new ClassNotFoundException("null class");
                } catch (ClassNotFoundException e) {
                    missing = e;
                }
                skipRest();
                ObjectStreamClass of = read.bind(found, missing, readAbove());
                if (!unshared) handles.set(number, of);
                handles.close(number);
                last = number;
                return of;
            }
            default -> throw wrongTag(tag);
        }
    }

    private ObjectStreamClass readAbove() throws IOException {
        depth++;
        try {
            return readClass(false);
        } finally {
            depth--;
        }
    }

    /** One that this program cannot have. */
    private ObjectStreamClass readProxyClass(int number) throws IOException {
        int count = readInt();
        if (count > 0xFFFF) throw new InvalidObjectException("interface limit exceeded: " + count + ", limit: 65535");
        String[] interfaces = new String[count];
        for (int i = 0; i < count; i++) interfaces[i] = readUTF();
        ClassNotFoundException missing;
        block(true);
        try {
            if (resolveProxyClass(interfaces) != null) throw Forms.stop("a proxy");
            missing = new ClassNotFoundException("null class");
        } catch (ClassNotFoundException e) {
            missing = e;
        }
        skipRest();
        ObjectStreamClass of = ObjectStreamClass.from(null, 0, SC_SERIALIZABLE, ObjectStreamClass.NO_FIELDS).bind(null, missing, readAbove());
        handles.set(number, of);
        handles.close(number);
        last = number;
        return of;
    }

    /** What the class has written after what this program asks for. */
    private void skipRest() throws IOException {
        int before = last;
        while (true) {
            if (inBlock) {
                skipBlocks();
                block(false);
            }
            switch (peekTag()) {
                case TC_BLOCKDATA, TC_BLOCKDATALONG -> block(true);
                case TC_ENDBLOCKDATA -> {
                    next();
                    last = before;
                    return;
                }
                default -> read(false);
            }
        }
    }

    private String readTypeText() throws IOException {
        int before = last;
        int tag = peekTag();
        String text = switch (tag) {
            case TC_NULL -> {
                next();
                yield null;
            }
            case TC_REFERENCE -> (String) readHandle(false);
            case TC_STRING, TC_LONGSTRING -> readText(false);
            default -> throw wrongTag(tag);
        };
        last = before;
        return text;
    }

    private String readText(boolean unshared) throws IOException {
        int tag = peekTag();
        next();
        String text = switch (tag) {
            case TC_STRING -> readUTF();
            case TC_LONGSTRING -> readChars(readLong());
            default -> throw wrongTag(tag);
        };
        handle(text, unshared, null);
        return text;
    }

    private Object readArray(boolean unshared) throws IOException {
        next();
        ObjectStreamClass desc = readClass(false);
        int length = readInt();
        Class<?> type = desc.forClass();
        Class<?> component = type == null ? null : type.getComponentType();
        if (type != null && component == null) throw new NullPointerException();
        Object array = component == null ? null : Filler.array(component, length);
        int number = handles.add(unshared ? UNSHARED : array);
        if (desc.missing != null) handles.fail(number, desc.missing);
        if (component == null || array instanceof Object[]) {
            for (int i = 0; i < length; i++) {
                Object value = read(false);
                handles.need(number, last);
                if (component == null || value == null) continue;
                checkClosed(last);
                Filler.store((Object[]) array, i, value);
            }
        } else {
            readNumbers(array, length);
        }
        handles.close(number);
        last = number;
        return array;
    }

    private void readNumbers(Object array, int length) throws IOException {
        if (array instanceof byte[] all) readFully(all, 0, length);
        else if (array instanceof int[] all) for (int i = 0; i < length; i++) all[i] = readInt();
        else if (array instanceof long[] all) for (int i = 0; i < length; i++) all[i] = readLong();
        else if (array instanceof float[] all) for (int i = 0; i < length; i++) all[i] = readFloat();
        else if (array instanceof double[] all) for (int i = 0; i < length; i++) all[i] = readDouble();
        else if (array instanceof short[] all) for (int i = 0; i < length; i++) all[i] = readShort();
        else if (array instanceof char[] all) for (int i = 0; i < length; i++) all[i] = readChar();
        else for (int i = 0; i < length; i++) ((boolean[]) array)[i] = readBoolean();
    }

    private Enum<?> readEnum(boolean unshared) throws IOException {
        next();
        ObjectStreamClass desc = readClass(false);
        if (!desc.isEnum()) throw new InvalidClassException("non-enum class: " + desc);
        int number = handles.add(unshared ? UNSHARED : null);
        if (desc.missing != null) handles.fail(number, desc.missing);
        String name = readText(false);
        Enum<?> constant = null;
        Class<?> type = desc.forClass();
        if (type != null) {
            Object[] all = type.getEnumConstants();
            if (all != null) for (Object one : all) if (((Enum<?>) one).name().equals(name)) constant = (Enum<?>) one;
            if (constant == null) {
                Throwable why = new IllegalArgumentException(all == null ? type.getName() + " is not an enum class" : "No enum constant " + type.getCanonicalName() + "." + name);
                throw (IOException) new InvalidObjectException("enum constant " + name + " does not exist in " + type).initCause(why);
            }
            if (!unshared) handles.set(number, constant);
        }
        handles.close(number);
        last = number;
        return constant;
    }

    private Object readOrdinary(boolean unshared) throws IOException {
        next();
        ObjectStreamClass desc = readClass(false);
        desc.checkDeserialize();
        ObjectStreamClass of = desc;
        Class<?> type = of.forClass();
        if (type == String.class || type == Class.class || type == ObjectStreamClass.class) throw new InvalidClassException("invalid class descriptor");
        Form form = of.form;
        if (type != null && Modifier.isAbstract(type.getModifiers())) {
            Exception why = new InstantiationException();
            if (!form.is(Form.EXTERNALIZABLE)) why.initCause(new InstantiationError(type.getName()));
            throw (IOException) new InvalidClassException(of.getName(), "unable to create instance").initCause(why);
        }
        boolean isWhole = form != null && (form.is(Form.RECORD) || form.is(Form.WHOLE));
        Object obj = form == null || isWhole ? null : Filler.create(form);
        int number = handles.add(unshared ? UNSHARED : obj);
        last = number;
        if (of.missing != null) handles.fail(number, of.missing);
        if (isWhole) {
            obj = readWhole(of, number);
            if (!unshared) handles.set(number, obj);
        } else if (of.is(SC_EXTERNALIZABLE)) {
            readExternal(obj, of, number);
        } else {
            readParts(obj, of, number);
        }
        handles.close(number);
        last = number;
        if (obj == null || handles.failure(number) != null || !form.is(Form.RESOLVES)) return obj;
        Object other;
        try {
            other = Filler.resolve(form, obj);
        } catch (IOException | RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw ObjectOutputStream.unexpected(e);
        }
        if (other != obj) handles.set(number, other);
        return other;
    }

    /** One that its constructor makes from all fields. */
    private Object readWhole(ObjectStreamClass of, int number) throws IOException {
        Object[] values = new Object[of.form.types().length];
        for (int i = 0; i < values.length; i++) {
            for (ObjectStreamField field : of.here.fields()) if (field.index == i && field.isPrimitive()) values[i] = zero(field.getTypeCode());
        }
        readAll(of.form, of, values, number);
        if (handles.failure(number) != null) return null;
        try {
            return Filler.record(of.form, values);
        } catch (Exception e) {
            throw (IOException) new InvalidObjectException(e.getMessage()).initCause(e);
        }
    }

    private void readAll(Form form, ObjectStreamClass of, Object[] values, int number) throws IOException {
        if (of.above() != null) readAll(form, of.above(), null, number);
        int[] numbers = new int[of.fields().length];
        Object[] read = readValues(of, numbers);
        for (int i = 0; i < read.length; i++) {
            int index = of.fields()[i].index;
            if (values == null || index < 0) continue;
            handles.need(number, numbers[i]);
            checkClosed(numbers[i]);
            values[index] = read[i];
        }
        // Nobody looks for more in a record.
        if (of.is(SC_WRITE_METHOD) && !form.is(Form.RECORD)) skipRest();
    }

    private static Object zero(char type) {
        return switch (type) {
            case 'Z' -> (Object) false;
            case 'B' -> (Object) (byte) 0;
            case 'C' -> (Object) (char) 0;
            case 'S' -> (Object) (short) 0;
            case 'I' -> (Object) 0;
            case 'J' -> (Object) 0L;
            case 'F' -> (Object) 0F;
            default -> (Object) 0D;
        };
    }

    private void readExternal(Object obj, ObjectStreamClass of, int number) throws IOException {
        Object before = current;
        ObjectStreamClass beforeClass = currentClass;
        current = null;
        currentClass = null;
        try {
            boolean blocks = of.is(SC_BLOCK_DATA);
            if (blocks) block(true);
            if (obj != null) {
                try {
                    Filler.read(of.form, obj, this);
                } catch (ClassNotFoundException e) {
                    handles.fail(number, e);
                }
            }
            if (blocks) skipRest();
        } finally {
            current = before;
            currentClass = beforeClass;
        }
    }

    /** What the stream has for the class and those above it, and what this computer has there. */
    private void readParts(Object obj, ObjectStreamClass of, int number) throws IOException {
        List<ObjectStreamClass> parts = new ArrayList<>();
        List<Boolean> isThere = new ArrayList<>();
        Class<?> start = of.forClass();
        Class<?> stop = start;
        while (stop != null && Serializable.class.isAssignableFrom(stop)) stop = stop.getSuperclass();
        for (ObjectStreamClass part = of; part != null; part = part.above()) {
            String name = part.forClass() == null ? part.getName() : part.forClass().getName();
            Class<?> match = start;
            while (match != stop && !match.getName().equals(name)) match = match.getSuperclass();
            if (match == stop) match = null;
            if (match != null) {
                for (Class<?> between = start; between != match; between = between.getSuperclass()) {
                    parts.add(ObjectStreamClass.lookupAny(between));
                    isThere.add(false);
                }
                start = match.getSuperclass();
            }
            parts.add(match == part.forClass() ? part : part.bind(match, null, part.above()));
            isThere.add(true);
        }
        for (; start != stop; start = start.getSuperclass()) {
            parts.add(ObjectStreamClass.lookupAny(start));
            isThere.add(false);
        }
        for (int i = parts.size() - 1; i >= 0; i--) {
            ObjectStreamClass part = parts.get(i);
            boolean fills = obj != null && handles.failure(number) == null;
            last = number;
            if (!isThere.get(i)) {
                if (fills && part.form.is(Form.READS_NO_DATA)) Filler.readNoData(part.form, obj);
                continue;
            }
            if (!fills) {
                readFields(null, part);
            } else if (part.form != null && part.form.is(Form.READS)) {
                run(obj, part, number);
            } else {
                readFields(part.forClass() == null ? null : obj, part);
            }
            if (part.is(SC_WRITE_METHOD)) skipRest();
            else block(false);
        }
    }

    /** Calls the method with which the class reads what is in the object. */
    private void run(Object obj, ObjectStreamClass in, int number) throws IOException {
        Object before = current;
        ObjectStreamClass beforeClass = currentClass;
        try {
            current = obj;
            currentClass = in;
            block(true);
            Filler.read(in.form, obj, this);
        } catch (ClassNotFoundException e) {
            handles.fail(number, e);
        } catch (IOException | RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw ObjectOutputStream.unexpected(e);
        } finally {
            current = before;
            currentClass = beforeClass;
        }
        isOver = false;
    }

    private Object[] readValues(ObjectStreamClass of, int[] numbers) throws IOException {
        ObjectStreamField[] fields = of.fields();
        Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            numbers[i] = NONE;
            values[i] = switch (fields[i].getTypeCode()) {
                case 'Z' -> readBoolean();
                case 'B' -> readByte();
                case 'C' -> readChar();
                case 'S' -> readShort();
                case 'I' -> readInt();
                case 'J' -> readLong();
                case 'F' -> readFloat();
                case 'D' -> readDouble();
                default -> read(fields[i].isUnshared());
            };
            if (!fields[i].isPrimitive()) numbers[i] = last;
        }
        return values;
    }

    /** Fills the object, or only reads if it is null. */
    private void readFields(Object obj, ObjectStreamClass of) throws IOException {
        int number = last;
        ObjectStreamField[] fields = of.fields();
        int[] numbers = new int[fields.length];
        Object[] values = readValues(of, numbers);
        for (int i = 0; i < fields.length; i++) if (fields[i].index >= 0) handles.need(number, numbers[i]);
        last = number;
        if (obj == null || handles.failure(number) != null) return;
        for (int i = 0; i < fields.length; i++) {
            if (fields[i].index < 0) continue;
            if (!fields[i].isWeak && values[i] != null) checkClosed(numbers[i]);
            try {
                Filler.set(of.form, obj, fields[i].index, values[i]);
            } catch (ClassCastException e) {
                throw new ClassCastException("cannot assign instance of " + values[i].getClass().getName() + " to field " + of.getName() + "." + fields[i].getName() + " of type " + of.form.types()[fields[i].index].getName() + " in instance of " + obj.getClass().getName());
            }
        }
    }
}
