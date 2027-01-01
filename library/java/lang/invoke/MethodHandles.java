package java.lang.invoke;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Linked;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;

public class MethodHandles {
    private MethodHandles() {
    }

    public static Lookup lookup() {
        return new Lookup(Linked.caller(), null, Lookup.FULL | Lookup.ORIGINAL);
    }

    public static Lookup publicLookup() {
        return Lookup.PUBLIC_LOOKUP;
    }

    public static Lookup privateLookupIn(Class<?> targetClass, Lookup caller) throws IllegalAccessException {
        boolean isAllowed = (caller.allowedModes & (Lookup.PRIVATE | Lookup.MODULE)) == (Lookup.PRIVATE | Lookup.MODULE);
        if (targetClass.isPrimitive()) throw new IllegalArgumentException(targetClass + " is a primitive class");
        if (targetClass.isArray()) throw new IllegalArgumentException(targetClass + " is an array class");
        if (!isAllowed) throw new IllegalAccessException("caller does not have PRIVATE and MODULE lookup mode");
        Class<?> from = caller.lookupClass();
        if (!Linked.isModule(from, targetClass)) {
            if (targetClass.getClassLoader() != null) Linked.checkModule(from, targetClass);
            throw new IllegalAccessException("module " + Linked.module(targetClass) + " does not open " + targetClass.getPackageName() + " to " + Lookup.module(from));
        }
        return new Lookup(targetClass, null, Lookup.FULL);
    }

    public static <T extends Member> T reflectAs(Class<T> expected, MethodHandle target) {
        return expected.cast(Lookup.direct(target).member.member());
    }

    // Handles of variables

    public static VarHandle arrayElementVarHandle(Class<?> arrayClass) throws IllegalArgumentException {
        Class<?> element = element(arrayClass, "not an array: ");
        return new Variable(element, new Class<?>[] {arrayClass, int.class}, new ArrayPlace(element), VarHandle.abilities(element), false);
    }

    private static VarHandle view(Class<?> viewArrayClass, ByteOrder byteOrder, Class<?> of) {
        Class<?> element = element(viewArrayClass, "not an array: ");
        Objects.requireNonNull(byteOrder);
        if (!element.isPrimitive() || element == byte.class || element == boolean.class) throw new UnsupportedOperationException();
        int abilities = element == short.class || element == char.class ? VarHandle.WRITES : VarHandle.abilities(element) & ~(element == float.class || element == double.class ? VarHandle.ADDS : 0);
        return new Variable(element, new Class<?>[] {of, int.class}, new ViewPlace(element, byteOrder, of == ByteBuffer.class), abilities, false);
    }

    public static VarHandle byteArrayViewVarHandle(Class<?> viewArrayClass, ByteOrder byteOrder) throws IllegalArgumentException {
        return view(viewArrayClass, byteOrder, byte[].class);
    }

    public static VarHandle byteBufferViewVarHandle(Class<?> viewArrayClass, ByteOrder byteOrder) throws IllegalArgumentException {
        return view(viewArrayClass, byteOrder, ByteBuffer.class);
    }

    public static MethodHandle varHandleExactInvoker(VarHandle.AccessMode accessMode, MethodType type) {
        MethodType own = type.invokers().insertParameterTypes(0, VarHandle.class);
        int mode = accessMode.ordinal();
        return new Adapter(own, args -> {
            VarHandle handle = (VarHandle) present(args[0]);
            MethodType has = handle.accessModeType(accessMode);
            if (has != type) throw new WrongMethodTypeException("expected " + own + " but found " + has.insertParameterTypes(0, VarHandle.class));
            return handle.access(type, mode, without(args, 0, 1));
        });
    }

    public static MethodHandle varHandleInvoker(VarHandle.AccessMode accessMode, MethodType type) {
        int mode = accessMode.ordinal();
        return new Adapter(type.invokers().insertParameterTypes(0, VarHandle.class), args -> ((VarHandle) present(args[0])).withInvokeBehavior().access(type, mode, without(args, 0, 1)));
    }

    private static Object present(Object value) {
        if (value == null) throw new NullPointerException();
        return value;
    }

    // Arrays

    private static Class<?> element(Class<?> arrayClass, String what) {
        if (!arrayClass.isArray()) throw new IllegalArgumentException(what + arrayClass);
        return arrayClass.getComponentType();
    }

    static String kind(Class<?> element) {
        return !element.isPrimitive() ? "object" : element == byte.class || element == boolean.class ? "byte/boolean" : element.getName();
    }

    static void checkIndex(Object a, int index) {
        int length = Array.getLength(a);
        if (index < 0 || index >= length) throw new ArrayIndexOutOfBoundsException("Index " + index + " out of bounds for length " + length);
    }

    /** What an instruction does that reads an element. */
    static Object load(Class<?> element, Object a, int index) {
        if (a == null) throw new NullPointerException("Cannot load from " + kind(element) + " array because \"a\" is null");
        checkIndex(a, index);
        return Array.get(a, index);
    }

    static void store(Class<?> element, Object a, int index, Object value) {
        if (a == null) throw new NullPointerException("Cannot store to " + kind(element) + " array because \"a\" is null");
        checkIndex(a, index);
        Linked.store(a, index, value);
    }

    public static MethodHandle arrayConstructor(Class<?> arrayClass) throws IllegalArgumentException {
        Class<?> element = element(arrayClass, "not an array class: ");
        return new Adapter(MethodType.methodType(arrayClass, int.class), args -> Array.newInstance(element, (int) args[0]));
    }

    public static MethodHandle arrayLength(Class<?> arrayClass) throws IllegalArgumentException {
        element(arrayClass, "not an array: ");
        return new Adapter(MethodType.methodType(int.class, arrayClass), args -> {
            if (args[0] == null) throw new NullPointerException("Cannot read the array length because \"a\" is null");
            return Array.getLength(args[0]);
        });
    }

    public static MethodHandle arrayElementGetter(Class<?> arrayClass) throws IllegalArgumentException {
        Class<?> element = element(arrayClass, "not an array: ");
        return new Adapter(MethodType.methodType(element, arrayClass, int.class), args -> load(element, args[0], (int) args[1]));
    }

    public static MethodHandle arrayElementSetter(Class<?> arrayClass) throws IllegalArgumentException {
        Class<?> element = element(arrayClass, "not an array: ");
        return new Adapter(MethodType.methodType(void.class, arrayClass, int.class, element), args -> {
            store(element, args[0], (int) args[1], args[2]);
            return null;
        });
    }

    // Calls of handles

    private static Object[] without(Object[] args, int start, int count) {
        Object[] all = new Object[args.length - count];
        System.arraycopy(args, 0, all, 0, start);
        System.arraycopy(args, start + count, all, start, all.length - start);
        return all;
    }

    private static Object[] copy(Object[] args, int start, int end) {
        return Arrays.copyOfRange(args, start, end);
    }

    public static MethodHandle spreadInvoker(MethodType type, int leadingArgCount) {
        int count = type.parameterCount();
        if (leadingArgCount < 0 || leadingArgCount > count) throw new IllegalArgumentException("bad argument count: " + leadingArgCount);
        return invoker(type).asSpreader(Object[].class, count - leadingArgCount);
    }

    public static MethodHandle exactInvoker(MethodType type) {
        return new Adapter(type.invokers().insertParameterTypes(0, MethodHandle.class), args -> {
            MethodHandle mh = (MethodHandle) args[0];
            if (mh.type() != type) throw new WrongMethodTypeException("expected " + mh.type() + " but found " + type);
            return mh.call(without(args, 0, 1));
        });
    }

    public static MethodHandle invoker(MethodType type) {
        return new Adapter(type.invokers().insertParameterTypes(0, MethodHandle.class), args -> {
            MethodHandle mh = (MethodHandle) args[0];
            return mh.asType(type).call(without(args, 0, 1));
        });
    }

    // Types and the order of arguments

    public static MethodHandle explicitCastArguments(MethodHandle target, MethodType newType) {
        MethodType oldType = target.type();
        if (oldType == newType) return target;
        if (newType.parameterCount() != oldType.parameterCount()) throw new WrongMethodTypeException("cannot explicitly cast " + target + " to " + newType);
        return new Adapter(newType, args -> {
            Object[] all = new Object[args.length];
            for (int i = 0; i < all.length; i++) all[i] = Conversions.explicit(args[i], newType.parameterType(i), oldType.parameterType(i));
            return Conversions.explicit(target.call(all), oldType.returnType(), newType.returnType());
        });
    }

    public static MethodHandle permuteArguments(MethodHandle target, MethodType newType, int... reorder) {
        int[] from = reorder.clone();
        checkOrder(from, newType, target.type());
        return new Adapter(newType, args -> {
            Object[] all = new Object[from.length];
            for (int i = 0; i < all.length; i++) all[i] = args[from[i]];
            return target.call(all);
        });
    }

    private static Object[] boxed(int[] all) {
        Object[] boxed = new Object[all.length];
        for (int i = 0; i < all.length; i++) boxed[i] = all[i];
        return boxed;
    }

    private static void checkOrder(int[] reorder, MethodType newType, MethodType oldType) {
        if (newType.returnType() != oldType.returnType()) throw new IllegalArgumentException("return types do not match: " + oldType + ", " + newType);
        if (reorder.length != oldType.parameterCount()) throw new IllegalArgumentException("old type parameter count and reorder array length do not match: " + oldType + ", " + List.of(boxed(reorder)));
        for (int i = 0; i < reorder.length; i++) {
            if (reorder[i] < 0 || reorder[i] >= newType.parameterCount()) throw new IllegalArgumentException("index is out of bounds for new type: " + reorder[i] + ", " + newType);
            if (newType.parameterType(reorder[i]) != oldType.parameterType(i)) throw new IllegalArgumentException("parameter types do not match after reorder: " + oldType + ", " + newType);
        }
    }

    // Values

    public static MethodHandle constant(Class<?> type, Object value) {
        if (type.isPrimitive() && type == void.class) throw new IllegalArgumentException("void type");
        Object result = Conversions.constant(type, value);
        if (Objects.equals(result, Boxes.zero(type))) return zero(type);
        return new Adapter(MethodType.methodType(type), args -> result);
    }

    // One for each primitive type and one for Object.
    private static final MethodHandle[] identities = new MethodHandle[10], zeros = new MethodHandle[10];

    public static MethodHandle identity(Class<?> type) {
        if (type.isPrimitive() && type == void.class) throw new IllegalArgumentException("parameter type cannot be void");
        int at = Conversions.place(type);
        if (at >= 0 && identities[at] != null) return identities[at];
        MethodHandle made = new Adapter(MethodType.methodType(type, type), args -> args[0]);
        if (at >= 0) identities[at] = made;
        return made;
    }

    public static MethodHandle zero(Class<?> type) {
        Object result = Boxes.zero(Objects.requireNonNull(type));
        int at = Conversions.place(type);
        if (at >= 0 && zeros[at] != null) return zeros[at];
        MethodHandle made = new Adapter(MethodType.methodType(type), args -> result);
        if (at >= 0) zeros[at] = made;
        return made;
    }

    public static MethodHandle empty(MethodType type) {
        Objects.requireNonNull(type);
        if (type.parameterCount() == 0) return zero(type.returnType());
        Object result = Boxes.zero(type.returnType());
        return new Adapter(type, args -> result);
    }

    public static MethodHandle insertArguments(MethodHandle target, int pos, Object... values) {
        MethodType type = target.type();
        int count = values.length;
        int left = type.parameterCount() - count;
        if (left < 0) throw new IllegalArgumentException("too many values to insert");
        if (pos < 0 || pos > left) throw new IllegalArgumentException("no argument type to append");
        if (count == 0) return target;
        Object[] known = new Object[count];
        for (int i = 0; i < count; i++) known[i] = Conversions.constant(type.parameterType(pos + i), values[i]);
        return new Adapter(type.dropParameterTypes(pos, pos + count), args -> {
            Object[] all = new Object[args.length + count];
            System.arraycopy(args, 0, all, 0, pos);
            System.arraycopy(known, 0, all, pos, count);
            System.arraycopy(args, pos, all, pos + count, args.length - pos);
            return target.call(all);
        });
    }

    public static MethodHandle dropArguments(MethodHandle target, int pos, List<Class<?>> valueTypes) {
        return drop(target, pos, copy(valueTypes.toArray()));
    }

    public static MethodHandle dropArguments(MethodHandle target, int pos, Class<?>... valueTypes) {
        return drop(target, pos, copy(valueTypes));
    }

    private static Class<?>[] copy(Object[] array) {
        Class<?>[] all = new Class<?>[array.length];
        for (int i = 0; i < all.length; i++) all[i] = (Class<?>) Objects.requireNonNull(array[i]);
        return all;
    }

    private static MethodHandle drop(MethodHandle target, int pos, Class<?>[] types) {
        MethodType type = target.type();
        int count = type.parameterCount();
        if (pos < 0 || pos > count) throw new IllegalArgumentException("no argument type to remove" + Arrays.asList(type, pos, Arrays.asList(types), count + types.length, count));
        if (types.length == 0) return target;
        return new Adapter(type.insertParameterTypes(pos, types), args -> target.call(without(args, pos, types.length)));
    }

    public static MethodHandle dropArgumentsToMatch(MethodHandle target, int skip, List<Class<?>> newTypes, int pos) {
        Objects.requireNonNull(target);
        return match(target, skip, copy(Objects.requireNonNull(newTypes).toArray()), pos);
    }

    private static MethodHandle match(MethodHandle target, int skip, Class<?>[] newTypes, int pos) {
        Class<?>[] old = target.type().parameterArray();
        for (Class<?> type : newTypes) if (type == void.class) throw new IllegalArgumentException("parameter type cannot be void");
        if (skip < 0 || skip > old.length) throw new IllegalArgumentException("illegal skip: " + skip + ", " + target);
        old = Arrays.copyOfRange(old, skip, old.length);
        if (pos < 0 || pos > newTypes.length) throw new IllegalArgumentException("illegal pos: " + pos + ", " + Arrays.asList(newTypes));
        Class<?>[] after = Arrays.copyOfRange(newTypes, pos, newTypes.length);
        if (!isPrefix(old, after)) throw new IllegalArgumentException("argument lists do not match: " + Arrays.asList(old) + ", " + Arrays.asList(newTypes));
        MethodHandle dropped = drop(target, skip + old.length, Arrays.copyOfRange(after, old.length, after.length));
        return drop(dropped, skip, Arrays.copyOfRange(newTypes, 0, pos));
    }

    static boolean isPrefix(Class<?>[] of, Class<?>[] all) {
        if (of.length > all.length) return false;
        for (int i = 0; i < of.length; i++) if (of[i] != all[i]) return false;
        return true;
    }

    public static MethodHandle dropReturn(MethodHandle target) {
        MethodType type = Objects.requireNonNull(target).type();
        if (type.returnType() == void.class) return target;
        return new Adapter(type.changeReturnType(void.class), args -> {
            target.call(args);
            return null;
        });
    }

    // Handles around others

    private static IllegalArgumentException mismatch(String what, Object first, Object second) {
        return new IllegalArgumentException(what + first + ", " + second);
    }

    private static IllegalArgumentException unequal(String what, Object first, Object second) {
        return new IllegalArgumentException(what + " must match: " + first + " != " + second);
    }

    public static MethodHandle filterArguments(MethodHandle target, int pos, MethodHandle... filters) {
        MethodType type = target.type();
        int count = filters.length;
        if (pos + count > type.parameterCount()) throw new IllegalArgumentException("too many filters");
        if (count == 0) return target;
        MethodHandle[] all = new MethodHandle[count];
        MethodType newType = type;
        for (int i = 0; i < count; i++) {
            MethodHandle filter = filters[i];
            if (filter == null) continue;
            MethodType own = filter.type();
            if (own.parameterCount() != 1 || own.returnType() != type.parameterType(pos + i)) throw mismatch("target and filter types do not match: ", type, own);
            newType = newType.changeParameterType(pos + i, own.parameterType(0));
            all[i] = filter;
        }
        return new Adapter(newType, args -> {
            Object[] own = new Object[args.length];
            for (int i = 0; i < own.length; i++) {
                MethodHandle filter = i < pos || i >= pos + count ? null : all[i - pos];
                own[i] = filter == null ? args[i] : filter.call(new Object[] {args[i]});
            }
            return target.call(own);
        });
    }

    public static MethodHandle collectArguments(MethodHandle target, int pos, MethodHandle filter) {
        MethodType type = target.type();
        MethodType own = filter.type();
        boolean gives = own.returnType() != void.class;
        if (pos < 0 || pos > type.parameterCount() - (gives ? 1 : 0)) throw new IllegalArgumentException("position is out of range for target: " + target + ", " + pos);
        if (gives && own.returnType() != type.parameterType(pos)) throw mismatch("target and filter types do not match: ", type, own);
        int count = own.parameterCount();
        MethodType newType = (gives ? type.dropParameterTypes(pos, pos + 1) : type).insertParameterTypes(pos, own.parameterArray());
        return new Adapter(newType, args -> {
            Object result = filter.call(copy(args, pos, pos + count));
            Object[] all = new Object[args.length - count + (gives ? 1 : 0)];
            System.arraycopy(args, 0, all, 0, pos);
            if (gives) all[pos] = result;
            System.arraycopy(args, pos + count, all, all.length - (args.length - pos - count), args.length - pos - count);
            return target.call(all);
        });
    }

    public static MethodHandle filterReturnValue(MethodHandle target, MethodHandle filter) {
        MethodType type = target.type();
        MethodType own = filter.type();
        Class<?> result = type.returnType();
        boolean gives = result != void.class;
        if (own.parameterCount() != (gives ? 1 : 0) || gives && own.parameterType(0) != result) throw mismatch("target and filter types do not match: ", type, own);
        return new Adapter(type.changeReturnType(own.returnType()), args -> {
            Object value = target.call(args);
            return filter.call(gives ? new Object[] {value} : new Object[0]);
        });
    }

    public static MethodHandle foldArguments(MethodHandle target, MethodHandle combiner) {
        return foldArguments(target, 0, combiner);
    }

    public static MethodHandle foldArguments(MethodHandle target, int pos, MethodHandle combiner) {
        MethodType type = target.type();
        MethodType own = combiner.type();
        boolean gives = own.returnType() != void.class;
        int after = pos + (gives ? 1 : 0);
        int count = own.parameterCount();
        boolean ok = type.parameterCount() >= after + count && (!gives || type.parameterType(pos) == own.returnType());
        for (int i = 0; ok && i < count; i++) ok = type.parameterType(after + i) == own.parameterType(i);
        if (!ok) throw unequal("target and combiner types", type, own);
        return new Adapter(gives ? type.dropParameterTypes(pos, pos + 1) : type, args -> {
            Object result = combiner.call(count == 0 ? new Object[0] : copy(args, pos, pos + count));
            if (!gives) return target.call(args);
            Object[] all = new Object[args.length + 1];
            System.arraycopy(args, 0, all, 0, pos);
            all[pos] = result;
            System.arraycopy(args, pos, all, pos + 1, args.length - pos);
            return target.call(all);
        });
    }

    public static MethodHandle guardWithTest(MethodHandle test, MethodHandle target, MethodHandle fallback) {
        MethodType asked = test.type();
        MethodType type = target.type();
        MethodType other = fallback.type();
        if (type != other) throw unequal("target and fallback types", type, other);
        if (asked.returnType() != boolean.class) throw new IllegalArgumentException("guard type is not a predicate " + asked);
        if (!isPrefix(asked.parameterArray(), type.parameterArray())) throw unequal("target and test types", type, asked);
        int count = asked.parameterCount();
        return new Adapter(type, args -> ((boolean) test.call(copy(args, 0, count)) ? target : fallback).call(args));
    }

    private static void checkThrowable(Class<?> type) {
        if (!Throwable.class.isAssignableFrom(Objects.requireNonNull(type))) throw new ClassCastException(type.getName());
    }

    public static MethodHandle catchException(MethodHandle target, Class<? extends Throwable> exType, MethodHandle handler) {
        MethodType type = target.type();
        MethodType own = handler.type();
        checkThrowable(exType);
        if (own.parameterCount() < 1 || !own.parameterType(0).isAssignableFrom(exType)) throw new IllegalArgumentException("handler does not accept exception type " + exType);
        if (own.returnType() != type.returnType()) throw unequal("target and handler return types", type, own);
        int count = own.parameterCount() - 1;
        if (!isPrefix(own.dropParameterTypes(0, 1).parameterArray(), type.parameterArray())) throw unequal("target and handler types", type, own);
        return new Adapter(type, args -> {
            Object[] all = new Object[count + 1];
            System.arraycopy(args, 0, all, 1, count);
            try {
                return target.call(args);
            } catch (Throwable e) {
                if (!exType.isInstance(e)) throw e;
                all[0] = e;
            }
            return handler.call(all);
        });
    }

    public static MethodHandle throwException(Class<?> returnType, Class<? extends Throwable> exType) {
        checkThrowable(exType);
        return new Adapter(MethodType.methodType(returnType, exType), args -> {
            Throwable t = (Throwable) args[0];
            throw t;
        });
    }

    public static MethodHandle tryFinally(MethodHandle target, MethodHandle cleanup) {
        MethodType type = target.type();
        MethodType own = cleanup.type();
        Class<?> result = type.returnType();
        boolean gives = result != void.class;
        if (own.returnType() != result) throw unequal("target and return types", own.returnType(), result);
        Class<?> expected = own.parameterType(0);
        if (!Throwable.class.isAssignableFrom(expected)) throw unequal("cleanup first argument and Throwable", own, Throwable.class);
        if (gives && own.parameterType(1) != result) throw unequal("cleanup second argument and target return type", own, result);
        int first = gives ? 2 : 1;
        int count = own.parameterCount() - first;
        if (!isPrefix(own.dropParameterTypes(0, first).parameterArray(), type.parameterArray())) throw unequal("cleanup parameters after (Throwable,result) and target parameter list prefix", own, type);
        return new Adapter(type, args -> {
            Object[] all = new Object[first + count];
            System.arraycopy(args, 0, all, first, count);
            Throwable thrown = null;
            Object value = null;
            try {
                value = target.call(args);
            } catch (Throwable t) {
                thrown = t;
                value = Boxes.zero(result);
            }
            all[0] = expected.cast(thrown);
            if (gives) all[1] = value;
            value = cleanup.call(all);
            if (thrown != null) throw thrown;
            return value;
        });
    }

    public static MethodHandle tableSwitch(MethodHandle fallback, MethodHandle... targets) {
        Objects.requireNonNull(fallback);
        MethodHandle[] all = Objects.requireNonNull(targets).clone();
        for (MethodHandle one : all) Objects.requireNonNull(one);
        if (all.length == 0) throw new IllegalArgumentException("Not enough cases: " + Arrays.toString(all));
        MethodType type = fallback.type();
        if (type.parameterCount() == 0 || type.parameterType(0) != int.class) throw new IllegalArgumentException("Case actions must have int as leading parameter: " + Arrays.toString(all));
        for (MethodHandle one : all) if (one.type() != type) throw new IllegalArgumentException("Case actions must have the same type: " + Arrays.toString(all));
        return new Adapter(type, args -> {
            int index = (int) args[0];
            return (index >= 0 && index < all.length ? all[index] : fallback).call(args);
        });
    }

    // Loops

    public static MethodHandle loop(MethodHandle[]... clauses) {
        return Loops.loop(clauses);
    }

    private static MethodHandle[] clause(MethodHandle... parts) {
        return parts;
    }

    /** For each iteration a value of the type, unless that is void. */
    private static MethodType withValue(MethodType type, Class<?> value) {
        return value == void.class ? type : type.insertParameterTypes(0, value);
    }

    private static boolean hasValue(MethodType type, Class<?> value) {
        return value == void.class || type.parameterCount() != 0 && type.parameterType(0) == value;
    }

    private static void checkPart(String what, MethodHandle part, MethodType wanted) {
        MethodType type = part.type();
        if (type.returnType() != wanted.returnType() || !isPrefix(type.parameterArray(), wanted.parameterArray())) throw unequal(what, type, wanted);
    }

    private static void checkWhile(MethodHandle init, MethodHandle pred, MethodHandle body) {
        Objects.requireNonNull(pred);
        MethodType type = Objects.requireNonNull(body).type();
        Class<?> value = type.returnType();
        if (!hasValue(type, value)) throw unequal("body function", type, withValue(type, value));
        MethodType outer = value == void.class ? type : type.dropParameterTypes(0, 1);
        if (init != null) checkPart("loop initializer", init, outer);
        checkPart("loop predicate", pred, type.changeReturnType(boolean.class));
    }

    private static MethodHandle result(Class<?> value) {
        return value == void.class ? null : identity(value);
    }

    public static MethodHandle whileLoop(MethodHandle init, MethodHandle pred, MethodHandle body) {
        checkWhile(init, pred, body);
        return loop(clause(null, null, pred, result(body.type().returnType())), clause(init, body));
    }

    public static MethodHandle doWhileLoop(MethodHandle init, MethodHandle body, MethodHandle pred) {
        checkWhile(init, pred, body);
        return loop(clause(init, body, pred, result(body.type().returnType())));
    }

    public static MethodHandle countedLoop(MethodHandle iterations, MethodHandle init, MethodHandle body) {
        return countedLoop(empty(iterations.type()), iterations, init, body);
    }

    public static MethodHandle countedLoop(MethodHandle start, MethodHandle end, MethodHandle init, MethodHandle body) {
        Objects.requireNonNull(start);
        Objects.requireNonNull(end);
        MethodType type = Objects.requireNonNull(body).type();
        if (start.type().returnType() != int.class) throw unequal("start function", start.type(), start.type().changeReturnType(int.class));
        if (end.type().returnType() != int.class) throw unequal("end function", end.type(), end.type().changeReturnType(int.class));
        Class<?> value = type.returnType();
        if (!hasValue(type, value)) throw unequal("body function", type, withValue(type, value));
        int first = value == void.class ? 0 : 1;
        if (type.parameterCount() == first || type.parameterType(first) != int.class) throw unequal("body function", type, type.insertParameterTypes(first, int.class));
        MethodType outer = type.dropParameterTypes(0, first + 1);
        if (outer.parameterCount() == 0) outer = end.type().changeReturnType(value);
        if (init != null) checkPart("loop initializer", init, outer);
        MethodType counts = outer.changeReturnType(int.class);
        checkPart("start parameter types", start, counts);
        checkPart("end parameter types", end, counts);
        MethodHandle first0 = match(start, 0, outer.parameterArray(), 0);
        MethodHandle end0 = match(end, 0, outer.parameterArray(), 0);
        return new Adapter(outer, args -> {
            int i = (int) first0.call(args.clone());
            int last = (int) end0.call(args.clone());
            Object held = init == null ? Boxes.zero(value) : init.call(copy(args, 0, init.type().parameterCount()));
            int count = type.parameterCount();
            for (; i < last; i++) {
                Object[] all = new Object[count];
                if (first == 1) all[0] = held;
                all[first] = i;
                System.arraycopy(args, 0, all, first + 1, count - first - 1);
                held = body.call(all);
            }
            return held;
        });
    }

    public static MethodHandle iteratedLoop(MethodHandle iterator, MethodHandle init, MethodHandle body) {
        MethodType type = Objects.requireNonNull(body).type();
        if (iterator != null && !Iterator.class.isAssignableFrom(iterator.type().returnType())) throw new IllegalArgumentException("iteratedLoop first argument must have Iterator return type");
        Class<?> value = type.returnType();
        if (!hasValue(type, value)) throw unequal("body function", type, withValue(type, value));
        int first = value == void.class ? 0 : 1;
        if (type.parameterCount() == first) throw unequal("body function", type, type.insertParameterTypes(first, Object.class));
        Class<?> element = type.parameterType(first);
        MethodType outer = type.dropParameterTypes(0, first + 1);
        if (outer.parameterCount() == 0) outer = iterator != null ? iterator.type().changeReturnType(value) : MethodType.methodType(value, Iterable.class);
        if (iterator != null) checkPart("iterator parameters", iterator, outer.changeReturnType(iterator.type().returnType()));
        else if (!Iterable.class.isAssignableFrom(outer.parameterType(0))) throw new IllegalArgumentException("inferred first loop argument must inherit from Iterable: " + outer.parameterType(0));
        if (init != null) checkPart("loop initializer", init, outer);
        return new Adapter(outer, args -> {
            Iterator<?> all;
            if (iterator != null) {
                all = (Iterator<?>) iterator.call(copy(args, 0, iterator.type().parameterCount()));
            } else {
                Iterable<?> it = (Iterable<?>) args[0];
                all = it.iterator();
            }
            Object held = init == null ? Boxes.zero(value) : init.call(copy(args, 0, init.type().parameterCount()));
            int count = type.parameterCount();
            while (all.hasNext()) {
                Object[] own = new Object[count];
                own[first] = Conversions.as(all.next(), Object.class, element);
                if (first == 1) own[0] = held;
                System.arraycopy(args, 0, own, first + 1, count - first - 1);
                held = body.call(own);
            }
            return held;
        });
    }

    /** What a class can use. Everything here follows what Java answers. */
    public static final class Lookup {
        public static final int PUBLIC = Modifier.PUBLIC;
        public static final int PRIVATE = Modifier.PRIVATE;
        public static final int PROTECTED = Modifier.PROTECTED;
        public static final int PACKAGE = Modifier.STATIC;
        public static final int MODULE = PACKAGE << 1;
        public static final int UNCONDITIONAL = PACKAGE << 2;
        public static final int ORIGINAL = PACKAGE << 3;

        static final int FULL = PUBLIC | PRIVATE | PROTECTED | PACKAGE | MODULE;
        static final Lookup PUBLIC_LOOKUP = new Lookup(Object.class, null, UNCONDITIONAL);

        private final Class<?> lookupClass;
        private final Class<?> previous;
        private final int allowedModes;

        Lookup(Class<?> lookupClass, Class<?> previous, int allowedModes) {
            this.lookupClass = lookupClass;
            this.previous = previous;
            this.allowedModes = allowedModes;
        }

        public Class<?> lookupClass() {
            return lookupClass;
        }

        public Class<?> previousLookupClass() {
            return previous;
        }

        public int lookupModes() {
            return allowedModes;
        }

        public Lookup in(Class<?> requestedLookupClass) {
            Class<?> to = Objects.requireNonNull(requestedLookupClass);
            checkClass(to);
            if (to == lookupClass) return this;
            int modes = allowedModes & ~ORIGINAL;
            if ((modes & UNCONDITIONAL) != 0) return new Lookup(to, null, isPublic(to) ? UNCONDITIONAL : 0);
            Class<?> before = previous;
            if (!Linked.isModule(lookupClass, to)) {
                modes = before == null ? modes & PUBLIC : 0;
                before = lookupClass;
            } else if (!Linked.isPackage(lookupClass, to)) {
                modes &= ~(PACKAGE | PRIVATE | PROTECTED);
            } else if (!Linked.isNest(lookupClass, to)) {
                modes &= ~(PRIVATE | PROTECTED);
            }
            return new Lookup(to, before, isPublic(to) || (modes & PACKAGE) != 0 ? modes : 0);
        }

        public Lookup dropLookupMode(int modeToDrop) {
            int modes = allowedModes & ~(modeToDrop | PROTECTED | ORIGINAL);
            switch (modeToDrop) {
                case PUBLIC -> modes &= ~FULL;
                case MODULE -> modes &= ~(PACKAGE | PRIVATE);
                case PACKAGE -> modes &= ~PRIVATE;
                case PROTECTED, PRIVATE, ORIGINAL, UNCONDITIONAL -> {
                }
                default -> throw new IllegalArgumentException(modeToDrop + " is not a valid mode to drop");
            }
            return modes == allowedModes ? this : new Lookup(lookupClass, previous, modes);
        }

        public boolean hasPrivateAccess() {
            return hasFullPrivilegeAccess();
        }

        public boolean hasFullPrivilegeAccess() {
            return (allowedModes & (PRIVATE | MODULE)) == (PRIVATE | MODULE);
        }

        @Override
        public String toString() {
            String name = lookupClass.getName() + (previous == null ? "" : "/" + previous.getName());
            return switch (allowedModes) {
                case 0 -> name + "/noaccess";
                case UNCONDITIONAL -> name + "/publicLookup";
                case PUBLIC -> name + "/public";
                case PUBLIC | MODULE -> name + "/module";
                case PUBLIC | MODULE | PACKAGE -> name + "/package";
                case PUBLIC | MODULE | PACKAGE | PRIVATE -> name + "/private";
                case FULL, FULL | ORIGINAL -> name;
                default -> name + "/" + Integer.toHexString(allowedModes);
            };
        }

        // Classes

        private static void checkClass(Class<?> of) {
            if (of.isPrimitive()) throw new IllegalArgumentException(of + " is a primitive class");
            if (of.isArray()) throw new IllegalArgumentException(of + " is an array class");
        }

        static String module(Class<?> of) {
            String name = Linked.module(of);
            return name != null ? "module " + name : "unnamed module @" + Integer.toHexString(System.identityHashCode(of.getClassLoader()));
        }

        /** As a class file says: it has no protected classes. Java exports no others of its own to everyone. */
        private static boolean isPublic(Class<?> of) {
            if ((of.getModifiers() & (PUBLIC | PROTECTED)) == 0) return false;
            return of.getClassLoader() != null || !of.getName().startsWith("sun.") && !of.getName().startsWith("jdk.internal.");
        }

        private boolean isPackage(Class<?> of) {
            return (allowedModes & PACKAGE) != 0 && Linked.isPackage(lookupClass, of);
        }

        private boolean canUse(Class<?> type) {
            if (allowedModes == 0) return false;
            Class<?> of = type;
            while (of.isArray()) of = of.getComponentType();
            if (of.isPrimitive() || isPackage(of)) return true;
            if (!isPublic(of)) return false;
            if (of.getClassLoader() == null || (allowedModes & UNCONDITIONAL) != 0) return true;
            // The classes of Java do not read the modules of the program.
            if (lookupClass.getClassLoader() == null || previous != null) return false;
            Linked.checkModule(lookupClass, of);
            return true;
        }

        private String from() {
            if (this == PUBLIC_LOOKUP || lookupClass == Object.class && allowedModes == UNCONDITIONAL) return ", from public Lookup";
            return ", from class " + lookupClass.getName() + " (" + module(lookupClass) + ")" + (previous == null ? "" : ", previous lookup " + previous.getName() + " (" + module(previous) + ")");
        }

        public Class<?> ensureInitialized(Class<?> targetClass) throws IllegalAccessException {
            checkClass(targetClass);
            accessClass(targetClass);
            Linked.initialize(targetClass);
            return targetClass;
        }

        public Class<?> accessClass(Class<?> targetClass) throws IllegalAccessException {
            if (!canUse(Objects.requireNonNull(targetClass))) throw new IllegalAccessException("access violation: " + targetClass + from());
            return targetClass;
        }

        public Class<?> findClass(String targetName) throws ClassNotFoundException, IllegalAccessException {
            return accessClass(Linked.forName(Objects.requireNonNull(targetName), lookupClass));
        }

        private void checkSymbolic(Class<?> refc) throws IllegalAccessException {
            if (!canUse(refc)) throw new IllegalAccessException("symbolic reference class is not accessible: " + refc + from());
        }

        // What Java says of a member that it cannot link

        private static String name(int kind) {
            return "/" + MethodHandleInfo.referenceKindToString(kind);
        }

        private static String text(Class<?> of, String name, MethodType type, int kind) {
            return of.getName() + "." + name + type + name(kind);
        }

        private static String signature(Class<?> of, String name, Class<?> result, Class<?>[] parameters) {
            StringBuilder text = new StringBuilder("'").append(result.getTypeName()).append(' ').append(of.getName()).append('.').append(name).append('(');
            for (int i = 0; i < parameters.length; i++) text.append(i == 0 ? "" : ", ").append(parameters[i].getTypeName());
            return text.append(")'").toString();
        }

        private static String signature(Linked found) {
            return signature(found.declaring(), found.name(), found.result(), found.parameters());
        }

        private static <T extends ReflectiveOperationException> T because(T error, LinkageError cause) {
            error.initCause(cause);
            return error;
        }

        private static IllegalAccessException unlinked(Class<?> refc, String name, MethodType type, int kind, LinkageError cause) {
            return because(new IllegalAccessException((name.equals("<init>") ? "no such constructor: " : "no such method: ") + text(refc, name, type, kind)), cause);
        }

        /** The JVM looks for no signature that no class file has. */
        private static boolean isCommon(Class<?> type) {
            Class<?> of = type.isArray() ? type.getComponentType() : type;
            return !of.isArray() && of.getClassLoader() == null;
        }

        private static NoSuchMethodException missing(Class<?> refc, String name, MethodType type, int kind) {
            boolean isCommon = !refc.isPrimitive() && isCommon(type.returnType());
            for (int i = 0; i < type.parameterCount(); i++) isCommon &= isCommon(type.parameterType(i));
            String cause = !isCommon ? "method resolution failed"
                    : refc.isInterface() && name.equals("<init>") ? refc.getName() + ": method 'void <init>()' not found"
                    : signature(refc.isArray() ? Object.class : refc, name, type.returnType(), type.parameterArray());
            return because(new NoSuchMethodException((name.equals("<init>") ? "no such constructor: " : "no such method: ") + text(refc, name, type, kind)), new NoSuchMethodError(cause));
        }

        /** The JVM's text about an object that is not of the type. */
        static String cast(Class<?> from, Class<?> to) {
            boolean isSame = place(from).equals(place(to));
            return "class " + from.getName() + " cannot be cast to class " + to.getName() + " (" + from.getName() + (isSame ? " and " + to.getName() + " are in " : " is in " + place(from) + "; " + to.getName() + " is in ") + place(to) + ")";
        }

        private static String place(Class<?> of) {
            String name = Linked.module(of);
            return (name == null ? "unnamed module" : "module " + name) + " of loader '" + (of.getClassLoader() == null ? "bootstrap" : "app") + "'";
        }

        private static void checkNames(Class<?> refc, String name, MethodType type) throws NoSuchMethodException {
            Objects.requireNonNull(type);
            if (name.startsWith("<")) throw new NoSuchMethodException("illegal method name: " + name);
        }

        /** As the JVM does when it links a call (JVMS 5.4.3.3, 5.4.3.4 and 5.4.4). */
        private static Linked link(Class<?> caller, Class<?> refc, String name, MethodType type, int kind) throws NoSuchMethodException, IllegalAccessException {
            boolean isConstructor = kind == MethodHandleInfo.REF_newInvokeSpecial;
            Linked found = refc.isPrimitive() || isConstructor && (type.returnType() != void.class || refc.isInterface()) ? null
                    : isConstructor ? Linked.constructor(refc, type.parameterArray())
                    : Linked.method(refc.isArray() ? Object.class : refc, name, type.returnType(), type.parameterArray());
            if (found == null) throw missing(refc, name, type, kind);
            Class<?> declaring = found.declaring();
            int modifiers = found.modifiers();
            boolean isAllowed = Modifier.isPublic(modifiers) || caller == declaring
                    || (Modifier.isPrivate(modifiers) ? Linked.isNest(caller, declaring) : Linked.isPackage(caller, declaring) || Modifier.isProtected(modifiers) && declaring.isAssignableFrom(caller));
            if (!isAllowed) {
                String places = Linked.isModule(caller, declaring) ? caller.getName() + " and " + declaring.getName() + " are in " + place(caller)
                        : caller.getName() + " is in " + place(caller) + "; " + declaring.getName() + " is in " + place(declaring);
                String access = Modifier.isPrivate(modifiers) ? "private " : Modifier.isProtected(modifiers) ? "protected " : "";
                throw unlinked(refc, name, type, kind, new IllegalAccessError("class " + caller.getName() + " tried to access " + access + "method " + signature(found) + " (" + places + ")"));
            }
            if (isConstructor || found.isStatic() == (kind == MethodHandleInfo.REF_invokeStatic)) return found;
            String wrong = !found.isStatic() ? "Expected static method " : refc.isInterface() ? "Expected instance not static method " : "Expecting non-static method ";
            throw unlinked(refc, name, type, kind, new IncompatibleClassChangeError(wrong + signature(found)));
        }

        // Access

        /** {@code text} says which member this is. */
        private void checkAccess(Class<?> declaring, int modifiers, boolean isConstructor, String text) throws IllegalAccessException {
            if (allowedModes != 0) {
                if (Modifier.isPublic(modifiers) && canUse(declaring)) return;
                if (!Modifier.isPrivate(modifiers) && isPackage(declaring)) return;
                if (Modifier.isProtected(modifiers) && !isConstructor && (allowedModes & PROTECTED) != 0 && declaring.isAssignableFrom(lookupClass)) return;
                if (Modifier.isPrivate(modifiers) && (allowedModes & PRIVATE) != 0 && Linked.isNest(lookupClass, declaring)) return;
            }
            String why = !isPublic(declaring) && !isPackage(declaring) ? "class is not public" : Modifier.isPublic(modifiers) ? "access to public member failed"
                    : Modifier.isPrivate(modifiers) ? "member is private" : Modifier.isProtected(modifiers) ? "member is protected" : "member is private to package";
            throw new IllegalAccessException(why + ": " + text + from());
        }

        private static String text(Direct of, boolean isReflected) {
            Linked member = of.member;
            boolean isSpecial = of.kind == MethodHandleInfo.REF_newInvokeSpecial || Modifier.isPrivate(member.modifiers()) && of.kind != MethodHandleInfo.REF_invokeStatic;
            if (of.kind < MethodHandleInfo.REF_invokeVirtual) return text(member, of.kind);
            return of.declaring.getName() + "." + member.name() + (isReflected ? new Object[0] : Direct.type(of.kind, member)) + name(isSpecial ? MethodHandleInfo.REF_invokeSpecial : of.kind);
        }

        private static String text(Linked field, int kind) {
            return field.declaring().getName() + "." + field.name() + "/" + field.result().getName() + name(kind);
        }

        /** Java allows a protected member of another package only for objects of the class that uses it. */
        private Class<?> receiver(Linked member, Class<?> refc) {
            boolean isNarrow = Modifier.isProtected(member.modifiers()) && !Linked.isPackage(lookupClass, member.declaring()) && !lookupClass.isAssignableFrom(refc);
            return isNarrow ? lookupClass : refc;
        }

        private static MethodHandle handle(Direct direct) {
            boolean isMethod = direct.kind >= MethodHandleInfo.REF_invokeVirtual;
            return isMethod && Modifier.isTransient(direct.modifiers) ? new Collector(direct) : direct;
        }

        /** For a method or a constructor that is linked, in {@code refc}. */
        private Direct direct(Linked found, int kind, Class<?> refc, boolean isOpen, boolean isReflected) throws IllegalAccessException {
            MethodType type = Direct.type(kind, found);
            Class<?> declaring = found.declaring();
            int shown = kind;
            if (kind == MethodHandleInfo.REF_invokeInterface && !declaring.isInterface()) shown = MethodHandleInfo.REF_invokeVirtual;
            if (kind == MethodHandleInfo.REF_invokeVirtual && declaring.isInterface()) declaring = refc;
            if (kind == MethodHandleInfo.REF_newInvokeSpecial) type = type.changeReturnType(declaring);
            else if (kind != MethodHandleInfo.REF_invokeStatic) type = type.insertParameterTypes(0, isOpen ? refc : receiver(found, refc));
            Direct direct = new Direct(shown, declaring, found, type);
            if (!isOpen) checkAccess(declaring, found.modifiers(), kind == MethodHandleInfo.REF_newInvokeSpecial, text(direct, isReflected));
            return direct;
        }

        // Methods

        public MethodHandle findStatic(Class<?> refc, String name, MethodType type) throws NoSuchMethodException, IllegalAccessException {
            checkSymbolic(Objects.requireNonNull(refc));
            checkNames(refc, name, type);
            return handle(direct(link(lookupClass, refc, name, type, MethodHandleInfo.REF_invokeStatic), MethodHandleInfo.REF_invokeStatic, refc, false, false));
        }

        public MethodHandle findVirtual(Class<?> refc, String name, MethodType type) throws NoSuchMethodException, IllegalAccessException {
            int kind = refc.isInterface() ? MethodHandleInfo.REF_invokeInterface : MethodHandleInfo.REF_invokeVirtual;
            checkSymbolic(refc);
            checkNames(refc, name, type);
            if (refc == MethodHandle.class && name.equals("invoke")) return new Adapter(type.insertParameterTypes(0, MethodHandle.class), args -> ((MethodHandle) present(args[0])).plain(type, without(args, 0, 1)), "MethodHandle.invoke");
            if (refc == MethodHandle.class && name.equals("invokeExact")) return new Adapter(type.insertParameterTypes(0, MethodHandle.class), args -> ((MethodHandle) present(args[0])).exact(type, without(args, 0, 1)), "MethodHandle.invokeExact");
            if (refc == VarHandle.class) {
                for (VarHandle.AccessMode mode : VarHandle.AccessMode.values()) {
                    if (mode.methodName().equals(name)) return new Adapter(type.insertParameterTypes(0, VarHandle.class), args -> ((VarHandle) present(args[0])).access(type, mode.ordinal(), without(args, 0, 1)), "VarHandle." + name);
                }
            }
            if (refc.isArray() && name.equals("clone") && type.parameterCount() == 0 && type.returnType() == Object.class) {
                // For Java it is the protected method of Object, so the handle takes
                // an array only if the lookup class is in the package of Object.
                Class<?> receiver = lookupClass.getPackageName().equals("java.lang") ? refc : lookupClass;
                return new Adapter(MethodType.methodType(Object.class, receiver), args -> {
                    if (!present(args[0]).getClass().isArray()) throw Linked.stop("a handle of the method clone of Object");
                    return Linked.copy(args[0]);
                }, "the clone method of an array");
            }
            return handle(direct(link(lookupClass, refc, name, type, kind), kind, refc, false, false));
        }

        public MethodHandle findConstructor(Class<?> refc, MethodType type) throws NoSuchMethodException, IllegalAccessException {
            if (refc.isArray()) throw new NoSuchMethodException("no constructor for array class: " + refc.getName());
            checkSymbolic(refc);
            Objects.requireNonNull(type);
            return handle(direct(link(lookupClass, refc, "<init>", type, MethodHandleInfo.REF_newInvokeSpecial), MethodHandleInfo.REF_newInvokeSpecial, refc, false, false));
        }

        public MethodHandle bind(Object receiver, String name, MethodType type) throws NoSuchMethodException, IllegalAccessException {
            Class<?> refc = receiver.getClass();
            checkSymbolic(refc);
            checkNames(refc, name, type);
            Linked found = link(lookupClass, refc, name, type, MethodHandleInfo.REF_invokeSpecial);
            Direct direct = direct(found, MethodHandleInfo.REF_invokeVirtual, refc, false, false);
            Class<?> needed = direct.type().parameterType(0);
            if (!needed.isInstance(receiver)) throw new IllegalAccessException("The restricted defining class " + needed.getName() + " is not assignable from receiver class " + refc.getName());
            MethodHandle bound = direct.bindTo(receiver);
            return Modifier.isTransient(found.modifiers()) ? new Collector(bound) : bound;
        }

        // Calls that are not virtual

        private Lookup special(Class<?> specialCaller, Class<?> refc) throws IllegalAccessException {
            if (specialCaller == null) throw new NullPointerException("Cannot invoke \"java.lang.Class.getDeclaringClass()\" because \"type\" is null");
            if ((allowedModes & PRIVATE) == 0 || specialCaller != lookupClass && !(refc != null && refc.isInterface() && refc.isAssignableFrom(specialCaller)))
                throw new IllegalAccessException("no private access for invokespecial: " + specialCaller + from());
            return in(specialCaller);
        }

        /** With the caller as the lookup class. */
        private MethodHandle special(Linked found, Class<?> refc, String name, MethodType type, boolean isReflected) throws IllegalAccessException {
            Linked member = found;
            Class<?> declaring = member.declaring();
            if (!declaring.isAssignableFrom(lookupClass)) throw new IllegalAccessException("caller class must be a subclass below the method: " + text(declaring, name, type, MethodHandleInfo.REF_invokeSpecial) + from());
            Class<?> above = lookupClass.getSuperclass();
            if (refc != lookupClass && !refc.isInterface() && above != null) member = Linked.method(above, name, type.returnType(), type.parameterArray());
            if (Modifier.isAbstract(member.modifiers()) && member.declaring().isInterface() && !refc.isInterface()) declaring = above;
            else declaring = member.declaring();
            Direct direct = new Direct(MethodHandleInfo.REF_invokeSpecial, declaring, member, Direct.type(MethodHandleInfo.REF_invokeSpecial, member).insertParameterTypes(0, lookupClass));
            checkAccess(declaring, member.modifiers(), false, text(direct, isReflected));
            return handle(direct);
        }

        public MethodHandle findSpecial(Class<?> refc, String name, MethodType type, Class<?> specialCaller) throws NoSuchMethodException, IllegalAccessException {
            Lookup lookup = special(specialCaller, refc);
            lookup.checkSymbolic(Objects.requireNonNull(refc));
            checkNames(refc, name, type);
            int kind = MethodHandleInfo.REF_invokeSpecial;
            Linked found = link(specialCaller, refc, name, type, kind);
            if (refc.isInterface() && refc != specialCaller && !Arrays.asList(specialCaller.getInterfaces()).contains(refc))
                throw unlinked(refc, name, type, kind, new IncompatibleClassChangeError("Interface method reference: " + signature(found) + ", is in an indirect superinterface of " + specialCaller.getName()));
            if (Modifier.isAbstract(found.modifiers()) && (refc.isInterface() || !found.declaring().isInterface())) throw unlinked(refc, name, type, kind, new AbstractMethodError(signature(found)));
            return lookup.special(found, refc, name, type, false);
        }

        public MethodHandle unreflectSpecial(Method m, Class<?> specialCaller) throws IllegalAccessException {
            Class<?> refc = m.getDeclaringClass();
            Lookup lookup = special(specialCaller, refc);
            Linked found = Linked.of(m);
            int kind = found.isStatic() ? MethodHandleInfo.REF_invokeStatic : refc.isInterface() ? MethodHandleInfo.REF_invokeInterface : MethodHandleInfo.REF_invokeVirtual;
            String text = refc.getName() + "." + found.name() + new Object[0] + name(kind);
            if (found.isStatic()) throw new IllegalAccessException("expected a non-static method: " + text + lookup.from());
            if (Modifier.isAbstract(found.modifiers())) throw new AbstractMethodError(text);
            return lookup.special(found, refc, found.name(), Direct.type(kind, found), true);
        }

        // Members of reflection

        public MethodHandle unreflect(Method m) throws IllegalAccessException {
            Class<?> refc = m.getDeclaringClass();
            Linked found = Linked.of(m);
            int kind = found.isStatic() ? MethodHandleInfo.REF_invokeStatic : refc.isInterface() ? MethodHandleInfo.REF_invokeInterface : MethodHandleInfo.REF_invokeVirtual;
            return handle(direct(found, kind, refc, Linked.isOpen(m), true));
        }

        public MethodHandle unreflectConstructor(Constructor<?> c) throws IllegalAccessException {
            Linked found = Linked.of(Objects.requireNonNull(c));
            return handle(direct(found, MethodHandleInfo.REF_newInvokeSpecial, found.declaring(), Linked.isOpen(c), true));
        }

        public MethodHandle unreflectGetter(Field f) throws IllegalAccessException {
            Linked found = Linked.of(Objects.requireNonNull(f));
            return field(found, found.declaring(), false, Linked.isOpen(f));
        }

        public MethodHandle unreflectSetter(Field f) throws IllegalAccessException {
            Linked found = Linked.of(Objects.requireNonNull(f));
            boolean isOpen = Linked.isOpen(f);
            if (Modifier.isFinal(found.modifiers())) {
                String text = text(found, kind(found, true)) + from();
                if (found.isStatic()) throw new IllegalAccessException("static final field has no write access: " + text);
                if (!isOpen) throw new IllegalAccessException("unexpected set of a final field: " + text);
                if (found.declaring().isRecord()) throw new IllegalAccessException("final field has no write access: " + text);
            }
            return field(found, found.declaring(), true, isOpen);
        }

        // Fields

        private static int kind(Linked field, boolean writes) {
            return (writes ? MethodHandleInfo.REF_putField : MethodHandleInfo.REF_getField) + (field.isStatic() ? 1 : 0);
        }

        private MethodHandle field(Linked found, Class<?> refc, boolean writes, boolean isOpen) throws IllegalAccessException {
            int kind = kind(found, writes);
            if (!isOpen) checkAccess(found.declaring(), found.modifiers(), false, text(found, kind));
            MethodType type = Direct.type(kind, found);
            return new Direct(kind, found.declaring(), found, found.isStatic() ? type : type.insertParameterTypes(0, isOpen ? refc : receiver(found, refc)));
        }

        private Linked link(Class<?> refc, String name, Class<?> type, boolean isStatic, boolean writes) throws NoSuchFieldException, IllegalAccessException {
            checkSymbolic(Objects.requireNonNull(refc));
            Objects.requireNonNull(name);
            Objects.requireNonNull(type);
            Linked found = refc.isPrimitive() || refc.isArray() ? null : Linked.field(refc, name, type);
            if (found == null) {
                int kind = (writes ? MethodHandleInfo.REF_putField : MethodHandleInfo.REF_getField) + (isStatic ? 1 : 0);
                throw because(new NoSuchFieldException("no such field: " + refc.getName() + "." + name + "/" + type.getName() + name(kind)), new NoSuchFieldError(refc.isPrimitive() ? "field resolution failed" : name));
            }
            if (found.isStatic() != isStatic) throw new IllegalAccessException("expected a " + (isStatic ? "" : "non-") + "static field: " + text(found, kind(found, writes)) + from());
            if (writes && Modifier.isFinal(found.modifiers())) throw new IllegalAccessException("unexpected set of a final field: " + text(found, kind(found, true)) + from());
            return found;
        }

        public MethodHandle findGetter(Class<?> refc, String name, Class<?> type) throws NoSuchFieldException, IllegalAccessException {
            return field(link(refc, name, type, false, false), refc, false, false);
        }

        public MethodHandle findSetter(Class<?> refc, String name, Class<?> type) throws NoSuchFieldException, IllegalAccessException {
            return field(link(refc, name, type, false, true), refc, true, false);
        }

        public MethodHandle findStaticGetter(Class<?> refc, String name, Class<?> type) throws NoSuchFieldException, IllegalAccessException {
            return field(link(refc, name, type, true, false), refc, false, false);
        }

        public MethodHandle findStaticSetter(Class<?> refc, String name, Class<?> type) throws NoSuchFieldException, IllegalAccessException {
            return field(link(refc, name, type, true, true), refc, true, false);
        }

        private VarHandle variable(Linked found, Class<?> refc) throws IllegalAccessException {
            checkAccess(found.declaring(), found.modifiers(), false, text(found, kind(found, false)));
            if (found.isStatic()) found.initialize();
            Class<?>[] coordinates = found.isStatic() ? new Class<?>[0] : new Class<?>[] {receiver(found, refc)};
            return new Variable(found.result(), coordinates, new FieldPlace(found), Modifier.isFinal(found.modifiers()) ? 0 : VarHandle.abilities(found.result()), false);
        }

        public VarHandle findVarHandle(Class<?> recv, String name, Class<?> type) throws NoSuchFieldException, IllegalAccessException {
            return variable(link(recv, name, type, false, false), recv);
        }

        public VarHandle findStaticVarHandle(Class<?> decl, String name, Class<?> type) throws NoSuchFieldException, IllegalAccessException {
            return variable(link(decl, name, type, true, false), decl);
        }

        public VarHandle unreflectVarHandle(Field f) throws IllegalAccessException {
            Linked found = Linked.of(Objects.requireNonNull(f));
            return variable(found, found.declaring());
        }

        // What a handle is

        static Direct direct(MethodHandle target) {
            Direct direct = target.isCrackable();
            if (direct == null) throw new IllegalArgumentException("not a direct method handle");
            return direct;
        }

        private void checkInfo(Direct of, boolean isReflected) {
            try {
                checkAccess(of.declaring, of.modifiers, of.kind == MethodHandleInfo.REF_newInvokeSpecial, text(of, isReflected));
            } catch (IllegalAccessException e) {
                throw new IllegalArgumentException(e);
            }
        }

        public MethodHandleInfo revealDirect(MethodHandle target) {
            Direct direct = direct(target);
            checkInfo(direct, false);
            return new Info(direct);
        }

        private static final class Info implements MethodHandleInfo {
            private final Direct direct;

            Info(Direct direct) {
                this.direct = direct;
            }

            @Override
            public int getReferenceKind() {
                return direct.kind;
            }

            @Override
            public Class<?> getDeclaringClass() {
                return direct.declaring;
            }

            @Override
            public String getName() {
                return direct.member.name();
            }

            @Override
            public MethodType getMethodType() {
                return Direct.type(direct.kind, direct.member);
            }

            @Override
            public int getModifiers() {
                return direct.modifiers;
            }

            @Override
            public <T extends Member> T reflectAs(Class<T> expected, Lookup lookup) {
                if (lookup == null) throw new NullPointerException("Cannot invoke \"java.lang.invoke.MethodHandles$Lookup.checkAccess(byte, java.lang.Class, java.lang.invoke.MemberName)\" because \"lookup\" is null");
                lookup.checkInfo(direct, true);
                return expected.cast(direct.member.member());
            }

            @Override
            public String toString() {
                return MethodHandleInfo.toString(direct.kind, direct.declaring, getName(), getMethodType());
            }
        }
    }
}
