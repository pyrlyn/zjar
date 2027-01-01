package java.lang.invoke;

import java.lang.reflect.Modifier;
import java.util.Objects;

/** Bootstrap methods for constants that no instruction can name. */
public final class ConstantBootstraps {
    private ConstantBootstraps() {
    }

    private interface Access {
        void check() throws IllegalAccessException;
    }

    private interface Place {
        VarHandle find() throws ReflectiveOperationException;
    }

    public static Object nullConstant(MethodHandles.Lookup lookup, String name, Class<?> type) {
        if (Objects.requireNonNull(type).isPrimitive()) throw new IllegalArgumentException("not reference: " + type);
        return null;
    }

    public static Class<?> primitiveClass(MethodHandles.Lookup lookup, String name, Class<?> type) {
        Objects.requireNonNull(name);
        checkType(type, Class.class);
        return switch (name) {
            case "Z" -> boolean.class;
            case "B" -> byte.class;
            case "S" -> short.class;
            case "C" -> char.class;
            case "I" -> int.class;
            case "J" -> long.class;
            case "F" -> float.class;
            case "D" -> double.class;
            case "V" -> void.class;
            default -> throw new IllegalArgumentException("not primitive: " + name);
        };
    }

    private static void checkType(Class<?> type, Class<?> needed) {
        Objects.requireNonNull(type);
        if (type != needed) throw new IllegalArgumentException();
    }

    private static void access(Access access) {
        try {
            access.check();
        } catch (IllegalAccessException e) {
            throw LateConstant.error(e);
        }
    }

    public static <E extends Enum<E>> E enumConstant(MethodHandles.Lookup lookup, String name, Class<E> type) {
        Objects.requireNonNull(lookup);
        Objects.requireNonNull(name);
        Objects.requireNonNull(type);
        access(() -> lookup.accessClass(type));
        return Enum.valueOf(type, name);
    }

    public static Object getStaticFinal(MethodHandles.Lookup lookup, String name, Class<?> type, Class<?> declaringClass) {
        Objects.requireNonNull(lookup);
        Objects.requireNonNull(name);
        Objects.requireNonNull(type);
        Objects.requireNonNull(declaringClass);
        MethodHandle getter;
        try {
            getter = lookup.findStaticGetter(declaringClass, name, type);
        } catch (ReflectiveOperationException e) {
            throw LateConstant.error(e);
        }
        Direct field = (Direct) getter;
        if (!Modifier.isFinal(field.modifiers)) throw new IncompatibleClassChangeError("not a final field: " + name);
        try {
            return field.call(new Object[0]);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new LinkageError("Unexpected exception", e);
        }
    }

    public static Object getStaticFinal(MethodHandles.Lookup lookup, String name, Class<?> type) {
        Objects.requireNonNull(type);
        return getStaticFinal(lookup, name, type, type.isPrimitive() ? Boxes.wrapper(type) : type);
    }

    public static Object invoke(MethodHandles.Lookup lookup, String name, Class<?> type, MethodHandle handle, Object... args) throws Throwable {
        Objects.requireNonNull(type);
        Objects.requireNonNull(handle);
        Objects.requireNonNull(args);
        MethodHandle does = handle;
        if (type != handle.type().returnType()) does = handle.asType(handle.type().changeReturnType(type)).withVarargs(handle.isVarargsCollector());
        return does.invokeWithArguments(args);
    }

    private static VarHandle place(Place place) {
        try {
            return place.find();
        } catch (ReflectiveOperationException e) {
            throw LateConstant.error(e);
        }
    }

    private static void checkField(MethodHandles.Lookup lookup, String name, Class<VarHandle> type, Class<?> declaringClass, Class<?> fieldType) {
        Objects.requireNonNull(lookup);
        Objects.requireNonNull(name);
        Objects.requireNonNull(type);
        Objects.requireNonNull(declaringClass);
        Objects.requireNonNull(fieldType);
        checkType(type, VarHandle.class);
    }

    public static VarHandle fieldVarHandle(MethodHandles.Lookup lookup, String name, Class<VarHandle> type, Class<?> declaringClass, Class<?> fieldType) {
        checkField(lookup, name, type, declaringClass, fieldType);
        return place(() -> lookup.findVarHandle(declaringClass, name, fieldType));
    }

    public static VarHandle staticFieldVarHandle(MethodHandles.Lookup lookup, String name, Class<VarHandle> type, Class<?> declaringClass, Class<?> fieldType) {
        checkField(lookup, name, type, declaringClass, fieldType);
        return place(() -> lookup.findStaticVarHandle(declaringClass, name, fieldType));
    }

    public static VarHandle arrayVarHandle(MethodHandles.Lookup lookup, String name, Class<VarHandle> type, Class<?> arrayClass) {
        Objects.requireNonNull(lookup);
        Objects.requireNonNull(type);
        Objects.requireNonNull(arrayClass);
        checkType(type, VarHandle.class);
        access(() -> lookup.accessClass(arrayClass));
        return MethodHandles.arrayElementVarHandle(arrayClass);
    }

    public static Object explicitCast(MethodHandles.Lookup lookup, String name, Class<?> dstType, Object value) throws ClassCastException {
        if (dstType == void.class) throw new ClassCastException("Can not convert to void");
        return Conversions.explicit(value, Object.class, dstType);
    }
}
