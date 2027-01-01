package java.lang.invoke;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.io.Serializable;
import java.lang.constant.Constable;
import java.lang.constant.MethodTypeDesc;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import sun.util.resources.Texts;

public final class MethodType implements Constable, TypeDescriptor.OfMethod<Class<?>, MethodType>, Serializable {
    private static final long serialVersionUID = 292L;
    private static final ObjectStreamField[] serialPersistentFields = {};
    /** There is one object for all equal types. */
    private static final ConcurrentHashMap<MethodType, MethodType> KNOWN = new ConcurrentHashMap<>();
    private static final Class<?>[] NONE = {};
    private static final int MOST = 255;

    // Only readObject writes them after the object is made.
    private transient Class<?> rtype;
    private transient Class<?>[] ptypes;

    private MethodType(Class<?> rtype, Class<?>[] ptypes) {
        this.rtype = rtype;
        this.ptypes = ptypes;
    }

    /** Nobody else may have the array. */
    private static MethodType of(Class<?> rtype, Class<?>[] ptypes) {
        MethodType wanted = new MethodType(rtype, ptypes);
        MethodType known = KNOWN.get(wanted);
        if (known != null) return known;
        for (Class<?> ptype : ptypes) checkParameter(ptype);
        checkCount(slots(ptypes));
        known = KNOWN.putIfAbsent(wanted, wanted);
        return known != null ? known : wanted;
    }

    private static void checkParameter(Class<?> ptype) {
        if (Objects.requireNonNull(ptype) == void.class) throw new IllegalArgumentException("parameter type cannot be void");
    }

    private static void checkCount(int count) {
        if (count < 0 || count > MOST) throw new IllegalArgumentException("bad parameter count " + count);
    }

    /** A long or a double counts for two. */
    private static int slots(Class<?>[] types) {
        int slots = types.length;
        for (Class<?> type : types) if (type == long.class || type == double.class) slots++;
        return slots;
    }

    /** What the message says about a null array has no name. */
    private static void checkMore(Class<?>[] types) {
        int count = 0;
        for (Class<?> type : types) {
            checkParameter(type);
            count++;
        }
        checkCount(count);
    }

    private static Class<?>[] array(List<Class<?>> ptypes) {
        return ptypes.toArray(new Class<?>[ptypes.size()]);
    }

    public static MethodType methodType(Class<?> rtype, Class<?>[] ptypes) {
        Class<?>[] own = new Class<?>[ptypes.length];
        System.arraycopy(ptypes, 0, own, 0, own.length);
        return of(rtype, own);
    }

    public static MethodType methodType(Class<?> rtype, List<Class<?>> ptypes) {
        return of(rtype, array(ptypes));
    }

    public static MethodType methodType(Class<?> rtype, Class<?> ptype0, Class<?>... ptypes) {
        Class<?>[] all = new Class<?>[1 + ptypes.length];
        all[0] = ptype0;
        System.arraycopy(ptypes, 0, all, 1, ptypes.length);
        return of(rtype, all);
    }

    public static MethodType methodType(Class<?> rtype) {
        return of(rtype, NONE);
    }

    public static MethodType methodType(Class<?> rtype, Class<?> ptype0) {
        return of(rtype, new Class<?>[] {ptype0});
    }

    public static MethodType methodType(Class<?> rtype, MethodType ptypes) {
        return of(rtype, ptypes.ptypes);
    }

    public static MethodType genericMethodType(int objectArgCount, boolean finalArray) {
        checkCount(objectArgCount);
        int count = finalArray ? objectArgCount + 1 : objectArgCount;
        checkCount(count);
        Class<?>[] types = new Class<?>[count];
        Arrays.fill(types, Object.class);
        if (finalArray) types[objectArgCount] = Object[].class;
        return of(Object.class, types);
    }

    public static MethodType genericMethodType(int objectArgCount) {
        return genericMethodType(objectArgCount, false);
    }

    @Override
    public MethodType changeParameterType(int num, Class<?> nptype) {
        if (parameterType(num) == nptype) return this;
        Class<?>[] types = ptypes.clone();
        types[num] = nptype;
        return of(rtype, types);
    }

    @Override
    public MethodType insertParameterTypes(int num, Class<?>... ptypesToInsert) {
        int count = ptypes.length;
        if (num < 0 || num > count) throw new IndexOutOfBoundsException("bad index: " + num);
        checkMore(ptypesToInsert);
        int more = ptypesToInsert.length;
        if (more == 0) return this;
        Class<?>[] types = new Class<?>[count + more];
        System.arraycopy(ptypes, 0, types, 0, num);
        System.arraycopy(ptypesToInsert, 0, types, num, more);
        System.arraycopy(ptypes, num, types, num + more, count - num);
        return of(rtype, types);
    }

    public MethodType appendParameterTypes(Class<?>... ptypesToInsert) {
        return insertParameterTypes(parameterCount(), ptypesToInsert);
    }

    public MethodType insertParameterTypes(int num, List<Class<?>> ptypesToInsert) {
        return insertParameterTypes(num, array(ptypesToInsert));
    }

    public MethodType appendParameterTypes(List<Class<?>> ptypesToInsert) {
        return insertParameterTypes(parameterCount(), ptypesToInsert);
    }

    @Override
    public MethodType dropParameterTypes(int start, int end) {
        int count = ptypes.length;
        if (start < 0 || end > count || start > end) throw new IndexOutOfBoundsException("start=" + start + " end=" + end);
        if (start == end) return this;
        Class<?>[] types = new Class<?>[count - (end - start)];
        System.arraycopy(ptypes, 0, types, 0, start);
        System.arraycopy(ptypes, end, types, start, count - end);
        return of(rtype, types);
    }

    @Override
    public MethodType changeReturnType(Class<?> nrtype) {
        return nrtype == rtype ? this : of(nrtype, ptypes);
    }

    public boolean hasPrimitives() {
        for (Class<?> type : ptypes) if (type.isPrimitive()) return true;
        return rtype.isPrimitive();
    }

    public boolean hasWrappers() {
        return unwrap() != this;
    }

    public MethodType erase() {
        Class<?>[] types = ptypes.clone();
        for (int i = 0; i < types.length; i++) types[i] = erased(types[i]);
        return of(erased(rtype), types);
    }

    private static Class<?> erased(Class<?> type) {
        return type.isPrimitive() ? type : Object.class;
    }

    public MethodType generic() {
        return genericMethodType(parameterCount());
    }

    public MethodType wrap() {
        Class<?>[] types = ptypes.clone();
        for (int i = 0; i < types.length; i++) types[i] = Boxes.wrapper(types[i]);
        return of(Boxes.wrapper(rtype), types);
    }

    public MethodType unwrap() {
        Class<?>[] types = ptypes.clone();
        for (int i = 0; i < types.length; i++) {
            // A parameter cannot be void.
            if (types[i] != Void.class) types[i] = Boxes.primitive(types[i]);
        }
        return of(Boxes.primitive(rtype), types);
    }

    @Override
    public Class<?> parameterType(int num) {
        return ptypes[num];
    }

    @Override
    public int parameterCount() {
        return ptypes.length;
    }

    @Override
    public Class<?> returnType() {
        return rtype;
    }

    @Override
    public List<Class<?>> parameterList() {
        return Collections.unmodifiableList(Arrays.asList(parameterArray()));
    }

    // Java's messages about a type that is null name these methods.
    MethodType form() {
        return basicType();
    }

    MethodType basicType() {
        return this;
    }

    MethodType invokers() {
        return this;
    }

    public Class<?> lastParameterType() {
        return ptypes.length == 0 ? void.class : ptypes[ptypes.length - 1];
    }

    @Override
    public Class<?>[] parameterArray() {
        return ptypes.clone();
    }

    @Override
    public boolean equals(Object x) {
        return this == x || x instanceof MethodType other && rtype == other.rtype && Arrays.equals(ptypes, other.ptypes);
    }

    @Override
    public int hashCode() {
        int hash = 31 + rtype.hashCode();
        for (Class<?> ptype : ptypes) hash = 31 * hash + ptype.hashCode();
        return hash;
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("(");
        for (int i = 0; i < ptypes.length; i++) {
            if (i > 0) text.append(',');
            text.append(ptypes[i].getSimpleName());
        }
        return text.append(')').append(rtype.getSimpleName()).toString();
    }

    public static MethodType fromMethodDescriptorString(String descriptor, ClassLoader loader) throws IllegalArgumentException, TypeNotPresentException {
        if (!descriptor.startsWith("(") || descriptor.indexOf(')') < 0 || descriptor.indexOf('.') >= 0) throw new IllegalArgumentException("not a method descriptor: " + descriptor);
        ClassLoader from = loader != null ? loader : ClassLoader.getSystemClassLoader();
        Class<?>[] types = new Class<?>[descriptor.length()];
        int count = 0;
        int at = 1;
        while (at < descriptor.length() && descriptor.charAt(at) != ')') {
            int end = end(descriptor, at);
            if (end < 0 || descriptor.charAt(at) == 'V') throw new IllegalArgumentException("bad signature: " + descriptor + ": bad argument type");
            types[count++] = type(descriptor, at, end, from);
            at = end;
        }
        at++;
        if (at >= descriptor.length() || end(descriptor, at) != descriptor.length()) throw new IllegalArgumentException("bad signature: " + descriptor + ": bad return type");
        return of(type(descriptor, at, descriptor.length(), from), Arrays.copyOf(types, count));
    }

    /** Where the type that begins here ends, or a negative number. */
    private static int end(String descriptor, int start) {
        int at = start;
        while (at < descriptor.length() && descriptor.charAt(at) == '[') at++;
        if (at == descriptor.length()) return -1;
        if (descriptor.charAt(at) != 'L') return at + 1;
        int last = descriptor.indexOf(';', at);
        return last < 0 ? -1 : last + 1;
    }

    private static Class<?> type(String descriptor, int start, int end, ClassLoader loader) {
        char first = descriptor.charAt(start);
        if (first == '[') return type(descriptor, start + 1, end, loader).arrayType();
        if (first == 'L') {
            String name = descriptor.substring(start + 1, end - 1).replace('/', '.');
            try {
                return Class.forName(name, false, loader);
            } catch (ClassNotFoundException e) {
                throw new TypeNotPresentException(name, e);
            }
        }
        return switch (first) {
            case 'B' -> byte.class;
            case 'C' -> char.class;
            case 'D' -> double.class;
            case 'F' -> float.class;
            case 'I' -> int.class;
            case 'J' -> long.class;
            case 'S' -> short.class;
            case 'V' -> void.class;
            case 'Z' -> boolean.class;
            default -> throw new IllegalArgumentException("not basic type char: " + first);
        };
    }

    public String toMethodDescriptorString() {
        StringBuilder text = new StringBuilder("(");
        for (Class<?> ptype : ptypes) text.append(ptype.descriptorString());
        return text.append(')').append(rtype.descriptorString()).toString();
    }

    @Override
    public String descriptorString() {
        return toMethodDescriptorString();
    }

    @Override
    public Optional<MethodTypeDesc> describeConstable() {
        Texts.stop("MethodType.describeConstable");
        return Optional.empty();
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        s.defaultWriteObject();
        s.writeObject(returnType());
        s.writeObject(parameterArray());
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        rtype = (Class<?>) s.readObject();
        ptypes = ((Class<?>[]) s.readObject()).clone();
    }

    private Object readResolve() {
        return of(rtype, ptypes);
    }
}
