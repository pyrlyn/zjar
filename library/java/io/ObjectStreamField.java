package java.io;

public class ObjectStreamField implements Comparable<Object> {
    private final String name;
    /** The descriptor of the type. */
    private final String signature;
    private final boolean unshared;
    /** Null in a class from a stream if this computer has another field there. */
    private final Class<?> type;
    /** The number in the Form, or below zero if the class has no such field. */
    final int index;
    /** Whether the field has no count for what it refers to. */
    final boolean isWeak;
    private int offset;

    public ObjectStreamField(String name, Class<?> type) {
        this(name, type, false);
    }

    public ObjectStreamField(String name, Class<?> type, boolean unshared) {
        this(name, signatureOf(name, type), type, unshared, -1, false);
    }

    ObjectStreamField(String name, String signature, Class<?> type, boolean unshared, int index, boolean isWeak) {
        this.name = name;
        // The stream writes the same text once.
        this.signature = signature.intern();
        this.type = type;
        this.unshared = unshared;
        this.index = index;
        this.isWeak = isWeak;
    }

    private static String signatureOf(String name, Class<?> type) {
        if (name == null) throw new NullPointerException();
        return ObjectStreamClass.descriptorOf(type);
    }

    public String getName() {
        return name;
    }

    public Class<?> getType() {
        return type == null ? Object.class : type;
    }

    public char getTypeCode() {
        return signature.charAt(0);
    }

    public String getTypeString() {
        return isPrimitive() ? null : signature;
    }

    final String signature() {
        return signature;
    }

    public int getOffset() {
        return offset;
    }

    protected void setOffset(int offset) {
        this.offset = offset;
    }

    public boolean isPrimitive() {
        char code = getTypeCode();
        return code != 'L' && code != '[';
    }

    public boolean isUnshared() {
        return unshared;
    }

    public int compareTo(Object obj) {
        ObjectStreamField other = (ObjectStreamField) obj;
        if (isPrimitive() != other.isPrimitive()) return isPrimitive() ? -1 : 1;
        return name.compareTo(other.name);
    }

    public String toString() {
        return signature + ' ' + name;
    }
}
