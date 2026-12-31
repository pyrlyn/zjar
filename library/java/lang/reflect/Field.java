package java.lang.reflect;

import java.lang.annotation.Annotation;

public final class Field extends AccessibleObject implements Member {
    private final Class<?> declaring;
    private final String name;
    private final Class<?> type;
    private final int modifiers;
    private final int number;

    @SuppressWarnings("deprecation")
    Field(Class<?> declaring, String name, Class<?> type, int modifiers, int number) {
        this.declaring = declaring;
        this.name = name;
        this.type = type;
        this.modifiers = modifiers;
        this.number = number;
    }

    @Override
    public void setAccessible(boolean flag) {
        if (flag) Members.checkModule(Members.caller(), declaring);
        open = flag;
    }

    @Override
    public Class<?> getDeclaringClass() {
        return declaring;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int getModifiers() {
        return modifiers;
    }

    public boolean isEnumConstant() {
        return (modifiers & Members.ENUM) != 0;
    }

    @Override
    public boolean isSynthetic() {
        return (modifiers & Members.SYNTHETIC) != 0;
    }

    public Class<?> getType() {
        return type;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Field other && declaring == other.declaring && name.equals(other.name) && type == other.type;
    }

    @Override
    public int hashCode() {
        return declaring.getName().hashCode() ^ name.hashCode();
    }

    @Override
    public String toString() {
        return Members.modifiers(modifiers & Modifier.fieldModifiers(), false) + type.getTypeName() + " " + declaring.getTypeName() + "." + name;
    }

    /** As the texts of the exceptions have it. */
    private String wrong(String value) {
        String before = Modifier.isStatic(modifiers) ? "static " : "";
        if (Modifier.isFinal(modifiers)) before += "final ";
        return "Can not set " + before + type.getName() + " field " + declaring.getName() + "." + name + " to " + value;
    }

    private void checkObject(Class<?> caller, Object obj) throws IllegalAccessException {
        boolean isStatic = Modifier.isStatic(modifiers);
        if (!open) Members.check(caller, declaring, isStatic ? null : obj.getClass(), modifiers);
        if (!isStatic && !declaring.isAssignableFrom(obj.getClass())) throw new IllegalArgumentException(wrong(obj.getClass().getName()));
        if (isStatic) Members.initialize(declaring);
    }

    private Object read(Class<?> caller, Object obj) throws IllegalAccessException {
        checkObject(caller, obj);
        return call(obj, null);
    }

    private Object call(Object obj, Object[] value) {
        try {
            return Members.call(declaring, number, obj, value);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new InternalError(e);
        }
    }

    /** What {@code read} gives as another primitive type. */
    private Object readAs(Class<?> caller, Object obj, Class<?> wanted) throws IllegalAccessException {
        Object value = read(caller, obj);
        Object result = type.isPrimitive() ? Members.widen(wanted, value) : null;
        if (result != null) return result;
        throw new IllegalArgumentException("Attempt to get " + type.getName() + " field \"" + declaring.getName() + "." + name + "\" with illegal data type conversion to " + wanted.getName());
    }

    private void write(Class<?> caller, Object obj, Object value, Class<?> primitive) throws IllegalAccessException {
        checkObject(caller, obj);
        String text = primitive != null ? "(" + primitive.getName() + ")" + value : value == null ? "null value" : value.getClass().getName();
        if (Modifier.isFinal(modifiers) && (!open || Modifier.isStatic(modifiers) || declaring.isRecord())) throw new IllegalAccessException(wrong(text));
        Object fits = value;
        if (type.isPrimitive()) fits = value == null ? null : Members.widen(type, value);
        else if (primitive != null || value != null && !type.isInstance(value)) throw new IllegalArgumentException(wrong(text));
        if (fits == null && type.isPrimitive()) throw new IllegalArgumentException(wrong(text));
        call(obj, new Object[] {fits});
    }

    public Object get(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return read(Members.caller(), obj);
    }

    public void set(Object obj, Object value) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, value, null);
    }

    public boolean getBoolean(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Boolean) readAs(Members.caller(), obj, boolean.class);
    }

    public byte getByte(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Byte) readAs(Members.caller(), obj, byte.class);
    }

    public char getChar(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Character) readAs(Members.caller(), obj, char.class);
    }

    public short getShort(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Short) readAs(Members.caller(), obj, short.class);
    }

    public int getInt(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Integer) readAs(Members.caller(), obj, int.class);
    }

    public long getLong(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Long) readAs(Members.caller(), obj, long.class);
    }

    public float getFloat(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Float) readAs(Members.caller(), obj, float.class);
    }

    public double getDouble(Object obj) throws IllegalArgumentException, IllegalAccessException {
        return (Double) readAs(Members.caller(), obj, double.class);
    }

    public void setBoolean(Object obj, boolean z) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, z, boolean.class);
    }

    public void setByte(Object obj, byte b) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, b, byte.class);
    }

    public void setChar(Object obj, char c) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, c, char.class);
    }

    public void setShort(Object obj, short s) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, s, short.class);
    }

    public void setInt(Object obj, int i) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, i, int.class);
    }

    public void setLong(Object obj, long l) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, l, long.class);
    }

    public void setFloat(Object obj, float f) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, f, float.class);
    }

    public void setDouble(Object obj, double d) throws IllegalArgumentException, IllegalAccessException {
        write(Members.caller(), obj, d, double.class);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
        return (T) Annotations.declared(declaring, number, annotationClass);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T[] getAnnotationsByType(Class<T> annotationClass) {
        return (T[]) Annotations.byType(declaring, number, annotationClass);
    }

    @Override
    public Annotation[] getDeclaredAnnotations() {
        return Annotations.declared(declaring, number);
    }

    public Type getGenericType() {
        return GenericTypes.field(this, number);
    }

    public String toGenericString() {
        return Members.modifiers(modifiers & Modifier.fieldModifiers(), false) + getGenericType().getTypeName() + " " + declaring.getTypeName() + "." + name;
    }

    /** Of the component of a record. */
    int component() {
        return Annotations.OF_COMPONENT - 2 - number;
    }
}
