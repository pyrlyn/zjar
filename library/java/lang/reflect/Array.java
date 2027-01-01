package java.lang.reflect;

/** The types of arrays that a program can make here are those that src/program.zig finds in it. */
public final class Array {
    private Array() {
    }

    public static Object newInstance(Class<?> componentType, int length) throws NegativeArraySizeException {
        if (componentType == null) throw new NullPointerException();
        if (componentType == void.class) throw new IllegalArgumentException();
        if (length < 0) throw new NegativeArraySizeException(Integer.toString(length));
        Object made = Members.array(componentType, length);
        if (made == null) throw stop(componentType);
        return made;
    }

    /** With these elements. Nothing else knows it before it has them. */
    static Object of(Class<?> componentType, Object[] values) {
        Object made = Members.array(componentType, values.length);
        if (made == null) throw stop(componentType);
        System.arraycopy(values, 0, made, 0, values.length);
        return made;
    }

    private static Error stop(Class<?> componentType) {
        return Members.stop("an array of " + componentType.getTypeName() + ", because the program does not have its type");
    }

    public static Object newInstance(Class<?> componentType, int... dimensions) throws IllegalArgumentException, NegativeArraySizeException {
        if (componentType == null) throw new NullPointerException();
        if (dimensions.length == 0) throw new IllegalArgumentException();
        int depth = dimensions.length;
        for (Class<?> of = componentType; of.isArray(); of = of.getComponentType()) depth++;
        if (depth > 255 || componentType == void.class) throw new IllegalArgumentException();
        for (int length : dimensions) if (length < 0) throw new NegativeArraySizeException(Integer.toString(length));
        Class<?>[] of = new Class<?>[dimensions.length];
        of[dimensions.length - 1] = componentType;
        for (int i = dimensions.length - 1; i > 0; i--) of[i - 1] = newInstance(of[i], 0).getClass();
        return fill(of, dimensions, 0);
    }

    private static Object fill(Class<?>[] of, int[] dimensions, int at) {
        // Not with newInstance: nothing else may know the array before it is full.
        Object made = Members.array(of[at], dimensions[at]);
        if (made == null) throw stop(of[at]);
        if (at + 1 < dimensions.length) {
            Object[] all = (Object[]) made;
            for (int i = 0; i < all.length; i++) all[i] = fill(of, dimensions, at + 1);
        }
        return made;
    }

    public static int getLength(Object array) throws IllegalArgumentException {
        if (array == null) throw new NullPointerException();
        if (array instanceof Object[] all) return all.length;
        if (array instanceof int[] all) return all.length;
        if (array instanceof long[] all) return all.length;
        if (array instanceof byte[] all) return all.length;
        if (array instanceof char[] all) return all.length;
        if (array instanceof short[] all) return all.length;
        if (array instanceof boolean[] all) return all.length;
        if (array instanceof float[] all) return all.length;
        if (array instanceof double[] all) return all.length;
        throw new IllegalArgumentException("Argument is not an array");
    }

    private static void check(Object array, int index) {
        int length = getLength(array);
        if (index < 0 || index >= length) throw new ArrayIndexOutOfBoundsException();
    }

    public static Object get(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        check(array, index);
        if (array instanceof Object[] all) return all[index];
        if (array instanceof int[] all) return all[index];
        if (array instanceof long[] all) return all[index];
        if (array instanceof byte[] all) return all[index];
        if (array instanceof char[] all) return all[index];
        if (array instanceof short[] all) return all[index];
        if (array instanceof boolean[] all) return all[index];
        if (array instanceof float[] all) return all[index];
        return ((double[]) array)[index];
    }

    /** As another primitive type. */
    private static Object getAs(Object array, int index, Class<?> wanted) {
        if (array instanceof Object[]) throw new IllegalArgumentException("Argument is not an array of primitive type");
        Object value = Members.widen(wanted, get(array, index));
        if (value == null) throw new IllegalArgumentException("argument type mismatch");
        return value;
    }

    public static boolean getBoolean(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Boolean) getAs(array, index, boolean.class);
    }

    public static byte getByte(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Byte) getAs(array, index, byte.class);
    }

    public static char getChar(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Character) getAs(array, index, char.class);
    }

    public static short getShort(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Short) getAs(array, index, short.class);
    }

    public static int getInt(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Integer) getAs(array, index, int.class);
    }

    public static long getLong(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Long) getAs(array, index, long.class);
    }

    public static float getFloat(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Float) getAs(array, index, float.class);
    }

    public static double getDouble(Object array, int index) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        return (Double) getAs(array, index, double.class);
    }

    public static void set(Object array, int index, Object value) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        if (array instanceof Object[] all) {
            check(array, index);
            if (value != null && !array.getClass().getComponentType().isInstance(value)) throw new IllegalArgumentException("array element type mismatch");
            put(all, index, value);
            return;
        }
        getLength(array);
        if (value == null) throw new IllegalArgumentException();
        check(array, index);
        Object fits = Members.widen(array.getClass().getComponentType(), value);
        if (fits == null) throw new IllegalArgumentException("argument type mismatch");
        setNumber(array, index, fits);
    }

    /** src/program.zig knows this one. */
    static void put(Object[] array, int index, Object value) {
        Members.follow();
        array[index] = value;
    }

    /** Or a char or a boolean. */
    static void setNumber(Object array, int index, Object fits) {
        if (array instanceof int[] all) all[index] = (Integer) fits;
        else if (array instanceof long[] all) all[index] = (Long) fits;
        else if (array instanceof byte[] all) all[index] = (Byte) fits;
        else if (array instanceof char[] all) all[index] = (Character) fits;
        else if (array instanceof short[] all) all[index] = (Short) fits;
        else if (array instanceof boolean[] all) all[index] = (Boolean) fits;
        else if (array instanceof float[] all) all[index] = (Float) fits;
        else ((double[]) array)[index] = (Double) fits;
    }

    private static void setPrimitive(Object array, int index, Object value) {
        if (array instanceof Object[]) throw new IllegalArgumentException("Argument is not an array of primitive type");
        set(array, index, value);
    }

    public static void setBoolean(Object array, int index, boolean z) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, z);
    }

    public static void setByte(Object array, int index, byte b) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, b);
    }

    public static void setChar(Object array, int index, char c) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, c);
    }

    public static void setShort(Object array, int index, short s) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, s);
    }

    public static void setInt(Object array, int index, int i) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, i);
    }

    public static void setLong(Object array, int index, long l) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, l);
    }

    public static void setFloat(Object array, int index, float f) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, f);
    }

    public static void setDouble(Object array, int index, double d) throws IllegalArgumentException, ArrayIndexOutOfBoundsException {
        setPrimitive(array, index, d);
    }
}
