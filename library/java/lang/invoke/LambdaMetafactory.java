package java.lang.invoke;

import java.io.Serializable;
import java.lang.reflect.Linked;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Objects;

/**
 * For a program that calls it itself. The compiler makes the classes of the
 * lambdas of `javac`; here an object is one of a proxy class.
 */
public final class LambdaMetafactory {
    public static final int FLAG_SERIALIZABLE = 1;
    public static final int FLAG_MARKERS = 2;
    public static final int FLAG_BRIDGES = 4;

    private static final int FULL = MethodHandles.Lookup.PRIVATE | MethodHandles.Lookup.MODULE;

    private LambdaMetafactory() {
    }

    public static CallSite metafactory(MethodHandles.Lookup caller, String interfaceMethodName, MethodType factoryType, MethodType interfaceMethodType, MethodHandle implementation, MethodType dynamicMethodType) throws LambdaConversionException {
        return make(caller, interfaceMethodName, factoryType, new MethodType[] {interfaceMethodType}, implementation, dynamicMethodType, new Class<?>[0]);
    }

    public static CallSite altMetafactory(MethodHandles.Lookup caller, String interfaceMethodName, MethodType factoryType, Object... args) throws LambdaConversionException {
        Objects.requireNonNull(caller);
        Objects.requireNonNull(interfaceMethodName);
        Objects.requireNonNull(factoryType);
        Arguments from = new Arguments(Objects.requireNonNull(args));
        MethodType type = from.next(MethodType.class);
        MethodHandle implementation = from.next(MethodHandle.class);
        MethodType dynamic = from.next(MethodType.class);
        int flags = from.next(Integer.class);
        Class<?>[] markers = new Class<?>[(flags & FLAG_MARKERS) == 0 ? 0 : from.count()];
        for (int i = 0; i < markers.length; i++) markers[i] = from.next(Class.class);
        MethodType[] types = new MethodType[1 + ((flags & FLAG_BRIDGES) == 0 ? 0 : from.count())];
        types[0] = type;
        for (int i = 1; i < types.length; i++) types[i] = from.next(MethodType.class);
        if (from.at < args.length) throw new IllegalArgumentException("too many arguments");
        boolean isSerializable = factoryType.returnType().isInterface() && Serializable.class.isAssignableFrom(factoryType.returnType());
        for (Class<?> one : markers) isSerializable |= Serializable.class.isAssignableFrom(one);
        if ((flags & FLAG_SERIALIZABLE) != 0 && !isSerializable) {
            markers = Arrays.copyOf(markers, markers.length + 1);
            markers[markers.length - 1] = Serializable.class;
        }
        return make(caller, interfaceMethodName, factoryType, types, implementation, dynamic, markers);
    }

    private static final class Arguments {
        private final Object[] args;
        int at;

        Arguments(Object[] args) {
            this.args = args;
        }

        <T> T next(Class<T> type) {
            if (at >= args.length) throw new IllegalArgumentException("missing argument");
            Object one = Objects.requireNonNull(args[at++]);
            if (!type.isInstance(one)) throw new IllegalArgumentException("argument has wrong type");
            return type.cast(one);
        }

        int count() {
            int count = next(Integer.class);
            if (count < 0) throw new IllegalArgumentException("negative argument count");
            return count;
        }
    }

    private static CallSite make(MethodHandles.Lookup caller, String name, MethodType factory, MethodType[] types, MethodHandle implementation, MethodType dynamicMethodType, Class<?>[] markers) throws LambdaConversionException {
        Objects.requireNonNull(caller);
        Objects.requireNonNull(name);
        Objects.requireNonNull(factory);
        for (MethodType one : types) Objects.requireNonNull(one);
        Objects.requireNonNull(implementation);
        Objects.requireNonNull(dynamicMethodType);
        if ((caller.lookupModes() & FULL) != FULL) throw new LambdaConversionException("Invalid caller: " + caller.lookupClass().getName());
        MethodHandleInfo info;
        try {
            info = caller.revealDirect(implementation);
        } catch (IllegalArgumentException e) {
            throw new LambdaConversionException(implementation + " is not direct or cannot be cracked");
        }
        if (info.getReferenceKind() < MethodHandleInfo.REF_invokeVirtual) throw new LambdaConversionException("Unsupported MethodHandle kind: " + info);
        if (!isLegal(name)) throw new LambdaConversionException("Method name '" + name + "' is not legal");
        Class<?> of = factory.returnType();
        if (!of.isInterface()) throw new LambdaConversionException(of.getName() + " is not an interface");
        for (Class<?> one : markers) if (!one.isInterface()) throw new LambdaConversionException(one.getName() + " is not an interface");
        // Another array or method with the same arguments does not run into this one.
        MethodHandle direct = implementation.asFixedArity();
        check(info, direct.type(), factory, types, dynamicMethodType);
        Class<?>[] interfaces = new Class<?>[1 + markers.length];
        interfaces[0] = of;
        System.arraycopy(markers, 0, interfaces, 1, markers.length);
        Lambda shape = new Lambda(name, types, direct, dynamicMethodType, new Object[0]);
        Object only = factory.parameterCount() == 0 ? Linked.proxy(interfaces, shape) : null;
        return new ConstantCallSite(new Adapter(factory, only != null ? args -> only : args -> Linked.proxy(interfaces, new Lambda(name, types, direct, dynamicMethodType, args.clone()))));
    }

    private static boolean isLegal(String name) {
        if (name.isEmpty()) return false;
        for (int i = 0; i < name.length(); i++) if (".;[/<>".indexOf(name.charAt(i)) >= 0) return false;
        return true;
    }

    private static void check(MethodHandleInfo info, MethodType method, MethodType factory, MethodType[] types, MethodType dynamic) throws LambdaConversionException {
        boolean isStatic = info.getReferenceKind() == MethodHandleInfo.REF_invokeStatic || info.getReferenceKind() == MethodHandleInfo.REF_newInvokeSpecial;
        int captured = factory.parameterCount();
        int count = types[0].parameterCount();
        String start = "Incorrect number of parameters for " + (isStatic ? "static" : "instance") + " method " + info + "; ";
        if (method.parameterCount() != captured + count) throw new LambdaConversionException(start + captured + " captured parameters, " + count + " functional interface method parameters, " + method.parameterCount() + " implementation parameters");
        if (dynamic.parameterCount() != count) throw new LambdaConversionException(start + dynamic.parameterCount() + " dynamic parameters, " + count + " functional interface method parameters");
        for (int i = 1; i < types.length; i++) if (types[i].parameterCount() != count) throw new LambdaConversionException("Incorrect number of parameters for bridge signature " + types[i] + "; incompatible with " + types[0]);
        if (!isStatic) {
            Class<?> of = info.getDeclaringClass();
            Class<?> receiver = captured > 0 ? factory.parameterType(0) : dynamic.parameterType(0);
            if (!of.isAssignableFrom(receiver)) throw new LambdaConversionException("Invalid receiver type " + receiver + "; not a subtype of implementation type " + of);
        }
        int first = isStatic ? 0 : 1;
        for (int i = first; i < captured; i++) {
            if (method.parameterType(i) != factory.parameterType(i)) throw new LambdaConversionException("Type mismatch in captured lambda parameter " + i + ": expecting " + factory.parameterType(i) + ", found " + method.parameterType(i));
        }
        for (int i = Math.max(first - captured, 0); i < count; i++) {
            Class<?> to = method.parameterType(captured + i);
            if (!becomes(dynamic.parameterType(i), to, true)) throw new LambdaConversionException("Type mismatch for lambda argument " + i + ": " + dynamic.parameterType(i) + " is not convertible to " + to);
        }
        Class<?> given = info.getReferenceKind() == MethodHandleInfo.REF_newInvokeSpecial ? info.getDeclaringClass() : method.returnType();
        if (!returns(given, dynamic.returnType(), false)) throw new LambdaConversionException("Type mismatch for lambda return: " + given + " is not convertible to " + dynamic.returnType());
        for (MethodType type : types) {
            for (int i = 0; i < count; i++) {
                Class<?> from = dynamic.parameterType(i);
                Class<?> to = type.parameterType(i);
                if (from != to && (from.isPrimitive() || to.isPrimitive() || !to.isAssignableFrom(from))) throw new LambdaConversionException("Type mismatch for dynamic parameter " + i + ": " + from + " is not a subtype of " + to);
            }
            if (!returns(dynamic.returnType(), type.returnType(), true)) throw new LambdaConversionException("Type mismatch for lambda expected return: " + dynamic.returnType() + " is not convertible to " + type.returnType());
        }
    }

    private static boolean returns(Class<?> from, Class<?> to, boolean isStrict) {
        return to == void.class ? !isStrict || from == void.class : from != void.class && becomes(from, to, isStrict);
    }

    /** The table of Java's description. What the method returns may need a cast. */
    private static boolean becomes(Class<?> from, Class<?> to, boolean isStrict) {
        if (from.isPrimitive()) return to.isPrimitive() ? Conversions.widens(from, to) : to.isAssignableFrom(Boxes.wrapper(from));
        if (!to.isPrimitive()) return !isStrict || to.isAssignableFrom(from);
        return Boxes.isWrapper(from) ? Conversions.widens(Boxes.primitive(from), to) : !isStrict;
    }

    private static final class Lambda implements Linked.Body {
        private final String name;
        private final MethodType[] types;
        private final MethodHandle implementation;
        private final MethodType dynamic;
        private final Object[] values;

        Lambda(String name, MethodType[] types, MethodHandle implementation, MethodType dynamic, Object[] values) {
            this.name = name;
            this.types = types;
            this.implementation = implementation;
            this.dynamic = dynamic;
            this.values = values;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (method.getName().equals(name)) {
                MethodType asked = MethodType.methodType(method.getReturnType(), method.getParameterTypes());
                for (MethodType type : types) if (type == asked) return run(args == null ? new Object[0] : args, type.returnType());
            }
            if (method.isDefault()) return Defaults.call(proxy, method, args);
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "equals":
                        return proxy == args[0];
                    case "hashCode":
                        return System.identityHashCode(proxy);
                    default:
                        return proxy.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(proxy));
                }
            }
            StringBuilder text = new StringBuilder("Receiver class ").append(proxy.getClass().getName()).append(" does not define or inherit an implementation of the resolved method '");
            text.append(Modifier.toString(method.getModifiers() & ~Modifier.PUBLIC)).append(' ').append(method.getReturnType().getTypeName()).append(' ').append(method.getName()).append('(');
            Class<?>[] parameters = method.getParameterTypes();
            for (int i = 0; i < parameters.length; i++) text.append(i == 0 ? "" : ", ").append(parameters[i].getTypeName());
            throw new AbstractMethodError(text.append(")' of interface ").append(method.getDeclaringClass().getName()).append('.').toString());
        }

        private Object run(Object[] args, Class<?> result) throws Throwable {
            MethodType type = implementation.type();
            int captured = values.length;
            Object[] all = new Object[captured + args.length];
            System.arraycopy(values, 0, all, 0, captured);
            for (int i = 0; i < args.length; i++) {
                Class<?> given = dynamic.parameterType(i);
                all[captured + i] = as(given.isPrimitive() ? args[i] : cast(args[i], given), type.parameterType(captured + i));
            }
            Object value = implementation.call(all);
            return result == void.class ? null : as(value, result);
        }

        /** As the instructions do it that `javac` would write. */
        private static Object as(Object value, Class<?> to) {
            if (!to.isPrimitive()) return cast(value, to);
            if (value == null) throw new NullPointerException();
            return Conversions.convert(Boxes.isWrapper(value.getClass()) && Conversions.widens(Boxes.primitive(value.getClass()), to) ? value : cast(value, to == boolean.class || to == char.class ? Boxes.wrapper(to) : Number.class), to);
        }

        private static Object cast(Object value, Class<?> to) {
            if (value != null && !to.isInstance(value)) throw new ClassCastException(MethodHandles.Lookup.cast(value.getClass(), to));
            return value;
        }
    }
}
