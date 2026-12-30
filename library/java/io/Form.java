package java.io;

/**
 * What a class of a program is in a stream of objects. Java finds that out by reflection.
 * src/serial.zig writes a class below this one for each class that is Serializable.
 */
abstract class Form {
    static final int EXTERNALIZABLE = 1;
    static final int ENUM = 2;
    static final int RECORD = 4;
    static final int WRITES = 8;
    static final int READS = 16;
    static final int READS_NO_DATA = 32;
    static final int REPLACES = 64;
    static final int RESOLVES = 128;
    static final int PERSISTENT = 256;
    static final int CONSTRUCTS = 512;
    static final int OF_LIBRARY = 1024;
    /** `record` makes the object when all fields are there, though Java makes it before. */
    static final int WHOLE = 2048;

    private final int flags;
    private final String version;
    /**
     * A line for each field in the order of the stream: its type, its name, `kept` or
     * `transient`, and `weak` if it is that.
     */
    final String fields;

    Form(int flags, String version, String fields) {
        this.flags = flags;
        this.version = version;
        this.fields = fields;
    }

    final boolean is(int flag) {
        return (flags & flag) != 0;
    }

    public long uid() {
        return Long.parseLong(version);
    }

    /** Of the fields. */
    public Class<?>[] types() {
        return new Class<?>[0];
    }

    public Object get(Object of, int field) {
        return null;
    }

    /** Throws a ClassCastException if the value has another type. */
    public void set(Object of, int field, Object value) {
    }

    /** An object of the class, for which only the part above that is not Serializable has run a constructor. */
    public Object create() {
        return null;
    }

    public Object record(Object[] values) {
        return null;
    }

    public void write(Object of, ObjectOutputStream to) throws IOException {
    }

    public void read(Object of, ObjectInputStream from) throws IOException, ClassNotFoundException {
    }

    public void readNoData(Object of) throws ObjectStreamException {
    }

    public Object replace(Object of) throws ObjectStreamException {
        return of;
    }

    public Object resolve(Object of) throws ObjectStreamException {
        return of;
    }

    public ObjectStreamField[] persistent() {
        return null;
    }
}
