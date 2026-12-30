package java.io;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class ObjectOutputStream extends OutputStream implements ObjectOutput, ObjectStreamConstants {
    /** The longest block of data. */
    private static final int LONGEST = 1024;

    private final OutputStream out;
    private final byte[] bytes = new byte[LONGEST];
    private int length;
    /** Whether the bytes go into blocks, as those that a class writes itself. */
    private boolean inBlock;

    private final Map<Object, Integer> handles = new IdentityHashMap<>();
    /** With those that nothing can name again. */
    private int handled;
    /** What stands for an object in this stream. */
    private final Map<Object, Object> replaced = new IdentityHashMap<>();
    /** The lists of suppressed exceptions, which Java has in the exceptions. */
    private Suppressed suppressed;
    private int depth;
    private int protocol = PROTOCOL_VERSION_2;
    private final boolean isOther;
    private boolean replaces;

    /** The object whose `writeObject` runs, and the class with that method. */
    private Object current;
    private ObjectStreamClass currentClass;
    private Values put;

    /** Not in a map: the cycle check would take it for one with all objects of the stream. */
    private static final class Suppressed {
        final Throwable of;
        final List<Throwable> all = new ArrayList<>();
        final Suppressed next;

        Suppressed(Throwable of, Suppressed next) {
            this.of = of;
            this.next = next;
        }
    }

    public abstract static class PutField {
        public PutField() {
        }

        public abstract void put(String name, boolean val);

        public abstract void put(String name, byte val);

        public abstract void put(String name, char val);

        public abstract void put(String name, short val);

        public abstract void put(String name, int val);

        public abstract void put(String name, long val);

        public abstract void put(String name, float val);

        public abstract void put(String name, double val);

        public abstract void put(String name, Object val);

        @Deprecated
        public abstract void write(ObjectOutput out) throws IOException;
    }

    private static final class Values extends PutField {
        private final ObjectStreamClass of;
        final Object[] values;

        Values(ObjectStreamClass of) {
            this.of = of;
            values = new Object[of.fields().length];
        }

        private void put(String name, Class<?> type, Object value) {
            int at = of.find(name, type);
            if (at < 0) throw new IllegalArgumentException("no such field " + name + " with type " + type);
            values[at] = value;
        }

        public void put(String name, boolean val) {
            put(name, boolean.class, val);
        }

        public void put(String name, byte val) {
            put(name, byte.class, val);
        }

        public void put(String name, char val) {
            put(name, char.class, val);
        }

        public void put(String name, short val) {
            put(name, short.class, val);
        }

        public void put(String name, int val) {
            put(name, int.class, val);
        }

        public void put(String name, long val) {
            put(name, long.class, val);
        }

        public void put(String name, float val) {
            put(name, float.class, val);
        }

        public void put(String name, double val) {
            put(name, double.class, val);
        }

        public void put(String name, Object val) {
            put(name, Object.class, val);
        }

        @Deprecated
        public void write(ObjectOutput out) throws IOException {
            if (!(out instanceof ObjectOutputStream stream) || stream.put != this) throw new IllegalArgumentException("wrong stream");
            int primitives = of.primitives();
            stream.writePrimitives(of, values);
            for (int i = primitives; i < values.length; i++) {
                if (of.fields()[i].isUnshared()) throw new IOException("cannot write unshared object");
                stream.writeObject(values[i]);
            }
        }
    }

    public ObjectOutputStream(OutputStream out) throws IOException {
        this.out = out;
        isOther = false;
        writeStreamHeader();
        block(true);
    }

    protected ObjectOutputStream() throws IOException, SecurityException {
        out = null;
        isOther = true;
    }

    public void useProtocolVersion(int version) throws IOException {
        if (handled != 0) throw new IllegalStateException("stream non-empty");
        if (version != PROTOCOL_VERSION_1 && version != PROTOCOL_VERSION_2) throw new IllegalArgumentException("unknown version: " + version);
        protocol = version;
    }

    public final void writeObject(Object obj) throws IOException {
        if (isOther) {
            writeObjectOverride(obj);
            return;
        }
        write(obj);
    }

    private void write(Object obj) throws IOException {
        try {
            write(obj, false);
        } catch (IOException e) {
            if (depth == 0) writeAbort(e);
            throw e;
        }
    }

    protected void writeObjectOverride(Object obj) throws IOException {
        if (!isOther) throw new IOException();
    }

    public void writeUnshared(Object obj) throws IOException {
        try {
            write(obj, true);
        } catch (IOException e) {
            if (depth == 0) writeAbort(e);
            throw e;
        }
    }

    /** Says in the stream why it ends in the middle of an object. */
    private void writeAbort(IOException e) throws IOException {
        clear();
        boolean before = block(false);
        writeByte(TC_EXCEPTION);
        write(e, false);
        clear();
        block(before);
    }

    public void defaultWriteObject() throws IOException {
        if (current == null) throw new NotActiveException("not in call to writeObject");
        Object of = current;
        ObjectStreamClass in = currentClass;
        block(false);
        writeFields(of, in);
        block(true);
    }

    public PutField putFields() throws IOException {
        if (put == null) {
            if (current == null) throw new NotActiveException("not in call to writeObject");
            put = new Values(currentClass);
        }
        return put;
    }

    public void writeFields() throws IOException {
        if (put == null) throw new NotActiveException("no current PutField object");
        block(false);
        writeValues(put.of, put.values);
        block(true);
    }

    public void reset() throws IOException {
        if (depth != 0) throw new IOException("stream active");
        block(false);
        writeByte(TC_RESET);
        clear();
        block(true);
    }

    private void clear() {
        replaced.clear();
        suppressed = null;
        handles.clear();
        handled = 0;
    }

    /** The same one each time, as for Java. */
    final List<Throwable> listOf(Throwable of, Throwable[] now) {
        Suppressed known = suppressed;
        while (known != null && known.of != of) known = known.next;
        if (known == null) suppressed = known = new Suppressed(of, suppressed);
        for (int i = known.all.size(); i < now.length; i++) known.all.add(now[i]);
        return known.all;
    }

    protected void annotateClass(Class<?> cl) throws IOException {
    }

    protected void annotateProxyClass(Class<?> cl) throws IOException {
    }

    protected Object replaceObject(Object obj) throws IOException {
        return obj;
    }

    protected boolean enableReplaceObject(boolean enable) throws SecurityException {
        boolean before = replaces;
        replaces = enable;
        return before;
    }

    protected void writeStreamHeader() throws IOException {
        writeShort(STREAM_MAGIC);
        writeShort(STREAM_VERSION);
    }

    protected void writeClassDescriptor(ObjectStreamClass desc) throws IOException {
        writeDescription(desc);
    }

    private void writeDescription(ObjectStreamClass desc) throws IOException {
        writeUTF(desc.getName());
        writeLong(desc.getSerialVersionUID());
        writeByte(protocol == PROTOCOL_VERSION_1 ? desc.flags & ~SC_BLOCK_DATA : desc.flags);
        ObjectStreamField[] fields = desc.fields();
        writeShort(fields.length);
        for (ObjectStreamField field : fields) {
            writeByte(field.getTypeCode());
            writeUTF(field.getName());
            if (!field.isPrimitive()) writeText(field.getTypeString());
        }
    }

    // The bytes.

    /** Returns what it was. */
    private boolean block(boolean on) throws IOException {
        boolean before = inBlock;
        if (before != on) {
            drain();
            inBlock = on;
        }
        return before;
    }

    protected void drain() throws IOException {
        if (length == 0) return;
        if (inBlock) writeHeader(length);
        out.write(bytes, 0, length);
        length = 0;
    }

    private void writeHeader(int size) throws IOException {
        if (size <= 0xFF) out.write(new byte[] {TC_BLOCKDATA, (byte) size}, 0, 2);
        else out.write(new byte[] {TC_BLOCKDATALONG, (byte) (size >>> 24), (byte) (size >>> 16), (byte) (size >>> 8), (byte) size}, 0, 5);
    }

    public void write(int val) throws IOException {
        if (length == LONGEST) drain();
        bytes[length++] = (byte) val;
    }

    public void write(byte[] buf) throws IOException {
        write(buf, 0, buf.length);
    }

    public void write(byte[] buf, int off, int len) throws IOException {
        if (buf == null) throw new NullPointerException();
        if ((off | len | off + len | buf.length - (off + len)) < 0) throw new IndexOutOfBoundsException();
        writeAll(buf, off, len);
    }

    private void writeAll(byte[] from, int start, int count) throws IOException {
        while (count > 0) {
            if (length == LONGEST) drain();
            int some = Math.min(count, LONGEST - length);
            System.arraycopy(from, start, bytes, length, some);
            length += some;
            start += some;
            count -= some;
        }
    }

    public void flush() throws IOException {
        drain();
        out.flush();
    }

    public void close() throws IOException {
        flush();
        clear();
        out.close();
    }

    public void writeBoolean(boolean val) throws IOException {
        write(val ? 1 : 0);
    }

    public void writeByte(int val) throws IOException {
        write(val);
    }

    public void writeShort(int val) throws IOException {
        write(val >>> 8);
        write(val);
    }

    public void writeChar(int val) throws IOException {
        writeShort(val);
    }

    public void writeInt(int val) throws IOException {
        writeShort(val >>> 16);
        writeShort(val);
    }

    public void writeLong(long val) throws IOException {
        writeInt((int) (val >>> 32));
        writeInt((int) val);
    }

    public void writeFloat(float val) throws IOException {
        writeInt(Float.floatToIntBits(val));
    }

    public void writeDouble(double val) throws IOException {
        writeLong(Double.doubleToLongBits(val));
    }

    public void writeBytes(String str) throws IOException {
        int count = str.length();
        for (int i = 0; i < count; i++) write(str.charAt(i));
    }

    public void writeChars(String str) throws IOException {
        int count = str.length();
        for (int i = 0; i < count; i++) writeShort(str.charAt(i));
    }

    public void writeUTF(String str) throws IOException {
        long size = ModifiedUtf.size(str);
        if (size > 0xFFFF) throw new UTFDataFormatException();
        writeShort((int) size);
        writeChars(str, size);
    }

    /** As `writeUTF` without the size. */
    private void writeChars(String text, long size) throws IOException {
        int count = text.length();
        for (int i = 0; i < count; i++) {
            char c = text.charAt(i);
            if (c != 0 && c < 0x80) {
                write(c);
            } else if (c < 0x800) {
                write(0xC0 | c >> 6);
                write(0x80 | c & 0x3F);
            } else {
                write(0xE0 | c >> 12);
                write(0x80 | c >> 6 & 0x3F);
                write(0x80 | c & 0x3F);
            }
        }
    }

    // The objects.

    /** Gives the object the next number. One that is not shared cannot be named by it. */
    private void handle(Object of, boolean unshared) {
        if (!unshared) handles.put(of, handled);
        handled++;
    }

    /** Writes what needs no more than its number, if it is that. */
    private boolean writeKnown(Object obj, boolean unshared) throws IOException {
        if (obj == null) {
            writeByte(TC_NULL);
            return true;
        }
        Integer number = unshared ? null : handles.get(obj);
        if (number == null) return false;
        writeByte(TC_REFERENCE);
        writeInt(baseWireHandle + number);
        return true;
    }

    private boolean writeSimple(Object obj, boolean unshared) throws IOException {
        if (writeKnown(obj, unshared)) return true;
        if (obj instanceof Class<?> cl) {
            writeByte(TC_CLASS);
            writeClass(ObjectStreamClass.lookupAny(cl), false);
            handle(cl, unshared);
        } else if (obj instanceof ObjectStreamClass of) {
            writeClass(of, unshared);
        } else {
            return false;
        }
        return true;
    }

    private void write(Object obj, boolean unshared) throws IOException {
        boolean before = block(false);
        depth++;
        try {
            if (obj != null && replaced.containsKey(obj)) obj = replaced.get(obj);
            if (writeSimple(obj, unshared)) return;
            Object first = obj;
            Class<?> type = obj.getClass();
            ObjectStreamClass of;
            while (true) {
                of = ObjectStreamClass.lookupAny(type);
                if (of.form == null || !of.form.is(Form.REPLACES)) break;
                obj = replace(of.form, obj);
                if (obj == null || obj.getClass() == type) break;
                type = obj.getClass();
            }
            if (replaces) {
                Object other = replaceObject(obj);
                if (other != obj && other != null) of = ObjectStreamClass.lookupAny(other.getClass());
                obj = other;
            }
            if (obj != first) {
                replaced.put(first, obj);
                if (writeSimple(obj, unshared)) return;
            }
            if (obj instanceof String text) writeText(text, unshared);
            else if (obj.getClass().isArray()) writeArray(obj, of, unshared);
            else if (obj instanceof Enum<?> constant) writeEnum(constant, of, unshared);
            else if (obj instanceof Serializable) writeObject(obj, of, unshared);
            else throw new NotSerializableException(obj.getClass().getName());
        } finally {
            depth--;
            block(before);
        }
    }

    private static Object replace(Form form, Object of) throws IOException {
        try {
            return form.replace(of);
        } catch (ObjectStreamException | RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw unexpected(e);
        }
    }

    static IOException unexpected(Throwable e) {
        return e instanceof IOException it ? it : new IOException("unexpected exception type", e);
    }

    private void writeClass(ObjectStreamClass of, boolean unshared) throws IOException {
        if (writeKnown(of, unshared)) return;
        writeByte(TC_CLASSDESC);
        handle(of, unshared);
        // Java does not ask an overridden method in the old protocol.
        if (protocol == PROTOCOL_VERSION_1) writeDescription(of);
        else writeClassDescriptor(of);
        block(true);
        annotateClass(of.forClass());
        block(false);
        writeByte(TC_ENDBLOCKDATA);
        writeClass(of.above(), false);
    }

    private void writeText(String text) throws IOException {
        if (!writeKnown(text, false)) writeText(text, false);
    }

    private void writeText(String text, boolean unshared) throws IOException {
        handle(text, unshared);
        long size = ModifiedUtf.size(text);
        if (size <= 0xFFFF) {
            writeByte(TC_STRING);
            writeShort((int) size);
        } else {
            writeByte(TC_LONGSTRING);
            writeLong(size);
        }
        writeChars(text, size);
    }

    private void writeEnum(Enum<?> constant, ObjectStreamClass of, boolean unshared) throws IOException {
        writeByte(TC_ENUM);
        ObjectStreamClass above = of.above();
        writeClass(above.forClass() == Enum.class ? of : above, false);
        handle(constant, unshared);
        writeText(constant.name());
    }

    private void writeArray(Object array, ObjectStreamClass of, boolean unshared) throws IOException {
        writeByte(TC_ARRAY);
        writeClass(of, false);
        handle(array, unshared);
        if (array instanceof Object[] all) {
            writeInt(all.length);
            for (Object one : all) write(one, false);
        } else if (array instanceof int[] all) {
            writeInt(all.length);
            for (int one : all) writeInt(one);
        } else if (array instanceof byte[] all) {
            writeInt(all.length);
            writeAll(all, 0, all.length);
        } else if (array instanceof long[] all) {
            writeInt(all.length);
            for (long one : all) writeLong(one);
        } else if (array instanceof float[] all) {
            writeInt(all.length);
            for (float one : all) writeFloat(one);
        } else if (array instanceof double[] all) {
            writeInt(all.length);
            for (double one : all) writeDouble(one);
        } else if (array instanceof short[] all) {
            writeInt(all.length);
            for (short one : all) writeShort(one);
        } else if (array instanceof char[] all) {
            writeInt(all.length);
            for (char one : all) writeShort(one);
        } else {
            boolean[] all = (boolean[]) array;
            writeInt(all.length);
            for (boolean one : all) writeBoolean(one);
        }
    }

    private void writeObject(Object obj, ObjectStreamClass of, boolean unshared) throws IOException {
        of.checkWrite();
        writeByte(TC_OBJECT);
        writeClass(of, false);
        handle(obj, unshared);
        if (of.form.is(Form.EXTERNALIZABLE)) {
            boolean blocks = protocol != PROTOCOL_VERSION_1;
            if (blocks) block(true);
            run(obj, null, of.form);
            if (blocks) {
                block(false);
                writeByte(TC_ENDBLOCKDATA);
            }
        } else {
            writeParts(obj, of);
        }
    }

    /** The class that is the highest comes first. */
    private void writeParts(Object obj, ObjectStreamClass of) throws IOException {
        if (of.above() != null) writeParts(obj, of.above());
        if (of.form.is(Form.WRITES)) {
            block(true);
            run(obj, of, of.form);
            block(false);
            writeByte(TC_ENDBLOCKDATA);
        } else {
            writeFields(obj, of);
        }
    }

    /** Calls the method with which the class writes what is in the object. */
    private void run(Object obj, ObjectStreamClass in, Form form) throws IOException {
        Object before = current;
        ObjectStreamClass beforeClass = currentClass;
        Values beforePut = put;
        try {
            put = null;
            current = in == null ? null : obj;
            currentClass = in;
            form.write(obj, this);
        } catch (IOException | RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw unexpected(e);
        } finally {
            current = before;
            currentClass = beforeClass;
            put = beforePut;
        }
    }

    private void writeFields(Object obj, ObjectStreamClass of) throws IOException {
        of.checkWrite();
        ObjectStreamField[] fields = of.fields();
        Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) if (fields[i].index >= 0) values[i] = of.form.get(obj, fields[i].index);
        writeValues(of, values);
    }

    private void writeValues(ObjectStreamClass of, Object[] values) throws IOException {
        writePrimitives(of, values);
        for (int i = of.primitives(); i < values.length; i++) write(values[i], of.fields()[i].isUnshared());
    }

    /** One without a value is zero. */
    private void writePrimitives(ObjectStreamClass of, Object[] values) throws IOException {
        int count = of.primitives();
        for (int i = 0; i < count; i++) {
            Object value = values[i];
            switch (of.fields()[i].getTypeCode()) {
                case 'Z' -> writeBoolean(value != null && (Boolean) value);
                case 'B' -> writeByte(value == null ? 0 : (Byte) value);
                case 'C' -> writeShort(value == null ? 0 : (Character) value);
                case 'S' -> writeShort(value == null ? 0 : (Short) value);
                case 'I' -> writeInt(value == null ? 0 : (Integer) value);
                case 'J' -> writeLong(value == null ? 0 : (Long) value);
                case 'F' -> writeFloat(value == null ? 0 : (Float) value);
                default -> writeDouble(value == null ? 0 : (Double) value);
            }
        }
    }
}
