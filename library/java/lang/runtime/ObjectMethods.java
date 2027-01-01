package java.lang.runtime;

import java.lang.invoke.ConstantCallSite;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.Parts;
import java.lang.invoke.TypeDescriptor;
import java.util.List;
import java.util.Objects;

/** For a program that calls it itself. The compiler writes these methods of records. */
public class ObjectMethods {
    private ObjectMethods() {
    }

    private static Class<?> typeOf(MethodHandle getter) {
        Class<?> type = getter.type().returnType();
        // Java finds no method for it, and then asks the missing one for its type.
        if (type == void.class) throw new NullPointerException("Cannot invoke \"java.lang.invoke.MethodHandle.type()\" because \"target\" is null");
        return type;
    }

    private static String join(String start, String[] names, Object[] values) {
        StringBuilder text = new StringBuilder(start).append('[');
        for (int i = 0; i < names.length; i++) text.append(i == 0 ? "" : ", ").append(names[i]).append('=').append(values[i]);
        return text.append(']').toString();
    }

    private static MethodHandle equalTo(Class<?> of, List<MethodHandle> getters) {
        MethodType type = MethodType.methodType(boolean.class, of, Object.class);
        MethodHandle no = MethodHandles.empty(type);
        MethodHandle yes = MethodHandles.dropArguments(MethodHandles.constant(boolean.class, true), 0, type.parameterList());
        MethodType both = type.changeParameterType(1, of);
        MethodHandle found = yes.asType(both);
        MethodHandle equal = Parts.of(args -> Objects.equals(args[0], args[1]), boolean.class, Object.class, Object.class);
        // As in Java, the last one is compared first.
        for (MethodHandle getter : getters) {
            Class<?> one = typeOf(getter);
            MethodHandle test = MethodHandles.filterArguments(equal.asType(MethodType.methodType(boolean.class, one, one)), 0, getter, getter);
            found = MethodHandles.guardWithTest(test, found, no.asType(both));
        }
        MethodHandle isOne = Parts.of(args -> of.isInstance(args[0]), boolean.class, Object.class);
        MethodHandle other = MethodHandles.guardWithTest(MethodHandles.dropArguments(isOne, 0, of), found.asType(type), no);
        return MethodHandles.guardWithTest(Parts.of(args -> args[0] == args[1], boolean.class, Object.class, Object.class).asType(type), yes, other);
    }

    private static MethodHandle hashOf(Class<?> of, List<MethodHandle> getters) {
        MethodType type = MethodType.methodType(int.class, of);
        MethodHandle found = MethodHandles.empty(type);
        MethodHandle hash = Parts.of(args -> Objects.hashCode(args[0]), int.class, Object.class);
        MethodHandle add = Parts.of(args -> 31 * (int) args[0] + (int) args[1], int.class, int.class, int.class);
        for (MethodHandle getter : getters) {
            MethodHandle one = MethodHandles.filterArguments(hash.asType(MethodType.methodType(int.class, typeOf(getter))), 0, getter);
            found = MethodHandles.permuteArguments(MethodHandles.filterArguments(add, 0, found, one), type, 0, 0);
        }
        return found;
    }

    private static MethodHandle textOf(Class<?> of, List<MethodHandle> getters, String[] names) {
        MethodType type = MethodType.methodType(String.class, of);
        String start = of.getSimpleName();
        if (names.length == 0) return MethodHandles.dropArguments(MethodHandles.constant(String.class, start + "[]"), 0, of);
        Class<?>[] types = new Class<?>[names.length];
        for (int i = 0; i < types.length; i++) types[i] = typeOf(getters.get(i));
        MethodHandle join = Parts.of(args -> join(start, names, args), String.class, types);
        return MethodHandles.permuteArguments(MethodHandles.filterArguments(join, 0, getters.toArray(new MethodHandle[0])), type, new int[types.length]);
    }

    public static Object bootstrap(MethodHandles.Lookup lookup, String methodName, TypeDescriptor type, Class<?> recordClass, String names, MethodHandle... getters) throws Throwable {
        MethodType asked = null;
        if (type instanceof MethodType given) asked = given;
        else if (!MethodHandle.class.equals(type)) throw new IllegalArgumentException(type.toString());
        List<MethodHandle> all = List.of(getters);
        MethodHandle found = switch (methodName) {
            case "equals" -> {
                check(asked, MethodType.methodType(boolean.class, recordClass, Object.class));
                yield equalTo(recordClass, all);
            }
            case "hashCode" -> {
                check(asked, MethodType.methodType(int.class, recordClass));
                yield hashOf(recordClass, all);
            }
            case "toString" -> {
                check(asked, MethodType.methodType(String.class, recordClass));
                String[] each = names.split(";");
                if (names.isEmpty()) each = new String[0];
                if (each.length != getters.length) throw new IllegalArgumentException("Name list and accessor list do not match");
                yield textOf(recordClass, all, each);
            }
            default -> throw new IllegalArgumentException(methodName);
        };
        return asked == null ? found : new ConstantCallSite(found);
    }

    private static void check(MethodType asked, MethodType type) {
        if (asked != null && !asked.equals(type)) throw new IllegalArgumentException("Bad method type: " + asked);
    }
}
