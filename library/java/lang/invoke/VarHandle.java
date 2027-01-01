package java.lang.invoke;

import java.lang.constant.Constable;
import java.lang.constant.DynamicConstantDesc;
import java.lang.reflect.Linked;
import java.util.List;
import java.util.Optional;

/**
 * A variable to read and change. src/dynamic.zig makes {@link #access} of the calls
 * of the methods with an access mode. Only one thread runs at a time and another gets
 * its turn in a loop, so all modes do the same and none of them has a loop.
 */
public abstract class VarHandle implements Constable {
    /** What holds the value. The arguments begin with the coordinates, and none of these methods can lose the turn. */
    interface Place {
        /** Throws what Java throws before it uses the variable. */
        void check(Object[] args, boolean isPlain, boolean writes);

        Object read(Object[] args);

        void write(Object[] args, Object value);
    }

    static final int WRITES = 1;
    static final int COMPARES = 2;
    static final int ADDS = 4;
    static final int HAS_BITS = 8;

    private final Class<?> type;
    private final Class<?>[] coordinates;
    final Place place;
    /** What it can do besides reading. */
    final int abilities;
    private final boolean isExact;
    /** Of each {@link Kind} that was needed. */
    private final MethodType[] types = new MethodType[5];

    VarHandle(Class<?> type, Class<?>[] coordinates, Place place, int abilities, boolean isExact) {
        this.type = type;
        this.coordinates = coordinates;
        this.place = place;
        this.abilities = abilities;
        this.isExact = isExact;
    }

    /** Of a variable that can change and that no view makes of bytes. */
    static int abilities(Class<?> type) {
        if (!type.isPrimitive()) return WRITES | COMPARES;
        if (type == boolean.class) return WRITES | COMPARES | HAS_BITS;
        return type == float.class || type == double.class ? WRITES | COMPARES | ADDS : WRITES | COMPARES | ADDS | HAS_BITS;
    }

    final Class<?>[] coordinates() {
        return coordinates;
    }

    public boolean hasInvokeExactBehavior() {
        return isExact;
    }

    @MethodHandle.PolymorphicSignature
    public final native Object get(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native void set(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getVolatile(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native void setVolatile(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native void setRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getOpaque(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native void setOpaque(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native boolean compareAndSet(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object compareAndExchange(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object compareAndExchangeAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object compareAndExchangeRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native boolean weakCompareAndSetPlain(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native boolean weakCompareAndSet(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native boolean weakCompareAndSetAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native boolean weakCompareAndSetRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndSet(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndSetAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndSetRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndAdd(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndAddAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndAddRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseOr(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseOrRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseOrAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseAnd(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseAndRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseAndAcquire(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseXor(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseXorRelease(Object... args);

    @MethodHandle.PolymorphicSignature
    public final native Object getAndBitwiseXorAcquire(Object... args);

    public abstract VarHandle withInvokeExactBehavior();

    public abstract VarHandle withInvokeBehavior();

    @Override
    public final String toString() {
        return "VarHandle[varType=" + type.getName() + ", coord=" + coordinateTypes() + "]";
    }

    public Class<?> varType() {
        return type;
    }

    public List<Class<?>> coordinateTypes() {
        return List.of(coordinates);
    }

    /** What the methods with a mode have in common. */
    private static final class Kind {
        static final int GET = 0;
        static final int SET = 1;
        static final int COMPARE = 2;
        static final int EXCHANGE = 3;
        static final int UPDATE = 4;
    }

    private MethodType type(int kind) {
        MethodType known = types[kind];
        if (known != null) return known;
        int count = kind == Kind.GET ? 0 : kind == Kind.COMPARE || kind == Kind.EXCHANGE ? 2 : 1;
        Class<?>[] all = new Class<?>[coordinates.length + count];
        for (int i = 0; i < all.length; i++) all[i] = i < coordinates.length ? coordinates[i] : type;
        known = MethodType.methodType(kind == Kind.SET ? void.class : kind == Kind.COMPARE ? boolean.class : type, all);
        types[kind] = known;
        return known;
    }

    public final MethodType accessModeType(AccessMode accessMode) {
        return type(accessMode.at);
    }

    private boolean has(AccessMode mode) {
        if (mode.at == Kind.GET) return true;
        int at = mode.ordinal();
        int needed = at < AccessMode.COMPARE_AND_SET.ordinal() ? WRITES : at < AccessMode.GET_AND_ADD.ordinal() ? COMPARES : at < AccessMode.GET_AND_BITWISE_OR.ordinal() ? ADDS : HAS_BITS;
        return (abilities & needed) != 0;
    }

    public final boolean isAccessModeSupported(AccessMode accessMode) {
        accessMode.ordinal();
        return has(accessMode);
    }

    public MethodHandle toMethodHandle(AccessMode accessMode) {
        accessMode.ordinal();
        return new Adapter(accessModeType(accessMode), args -> use(accessMode, args));
    }

    private static final AccessMode[] modes = AccessMode.values();

    /** What a call in the program does, which has this type. */
    final Object access(MethodType site, int number, Object[] args) {
        AccessMode mode = modes[number];
        MethodType own = type(mode.at);
        if (isExact && site != own) throw new WrongMethodTypeException("expected " + own + " but found " + site);
        if (!has(mode)) throw new UnsupportedOperationException();
        if (site == own) return use(mode, args);
        if (!Conversions.fits(site, own)) throw new WrongMethodTypeException("cannot convert MethodHandle" + own.insertParameterTypes(0, VarHandle.class) + " to " + site.insertParameterTypes(0, VarHandle.class));
        return Conversions.as(use(mode, Conversions.all(args, site, own)), own.returnType(), site.returnType());
    }

    private Object use(AccessMode mode, Object[] args) {
        if (!has(mode)) throw new UnsupportedOperationException();
        int first = coordinates.length;
        place.check(args, mode.ordinal() <= AccessMode.SET.ordinal(), mode.at != Kind.GET);
        if (mode.at == Kind.SET) {
            place.write(args, args[first]);
            return null;
        }
        Object old = place.read(args);
        if (mode.at == Kind.GET) return old;
        if (mode.at == Kind.UPDATE) {
            place.write(args, changed(mode, old, args[first]));
            return old;
        }
        boolean isSame = isSame(old, args[first]);
        if (isSame) place.write(args, args[first + 1]);
        return mode.at == Kind.COMPARE ? (Object) isSame : old;
    }

    private boolean isSame(Object a, Object b) {
        if (type == float.class) return Float.floatToRawIntBits((Float) a) == Float.floatToRawIntBits((Float) b);
        if (type == double.class) return Double.doubleToRawLongBits((Double) a) == Double.doubleToRawLongBits((Double) b);
        return type.isPrimitive() ? a.equals(b) : a == b;
    }

    private static long number(Object value) {
        return value instanceof Boolean b ? b ? 1 : 0 : value instanceof Character c ? c : ((Number) value).longValue();
    }

    private Object changed(AccessMode mode, Object old, Object value) {
        if (mode.ordinal() < AccessMode.GET_AND_ADD.ordinal()) return value;
        boolean adds = mode.ordinal() < AccessMode.GET_AND_BITWISE_OR.ordinal();
        if (type == float.class) return (Float) old + (Float) value;
        if (type == double.class) return (Double) old + (Double) value;
        long a = number(old);
        long b = number(value);
        return Conversions.convert(adds ? a + b : mode.ordinal() < AccessMode.GET_AND_BITWISE_AND.ordinal() ? a | b : mode.ordinal() < AccessMode.GET_AND_BITWISE_XOR.ordinal() ? a & b : a ^ b, type);
    }

    @Override
    public Optional<VarHandleDesc> describeConstable() {
        throw Linked.stop("VarHandle.describeConstable");
    }

    public static void fullFence() {
    }

    public static void acquireFence() {
    }

    public static void releaseFence() {
    }

    public static void loadLoadFence() {
    }

    public static void storeStoreFence() {
    }

    /** The order is the one of {@code access_modes} in src/dynamic.zig. */
    public enum AccessMode {
        GET("get", Kind.GET),
        SET("set", Kind.SET),
        GET_VOLATILE("getVolatile", Kind.GET),
        SET_VOLATILE("setVolatile", Kind.SET),
        GET_ACQUIRE("getAcquire", Kind.GET),
        SET_RELEASE("setRelease", Kind.SET),
        GET_OPAQUE("getOpaque", Kind.GET),
        SET_OPAQUE("setOpaque", Kind.SET),
        COMPARE_AND_SET("compareAndSet", Kind.COMPARE),
        COMPARE_AND_EXCHANGE("compareAndExchange", Kind.EXCHANGE),
        COMPARE_AND_EXCHANGE_ACQUIRE("compareAndExchangeAcquire", Kind.EXCHANGE),
        COMPARE_AND_EXCHANGE_RELEASE("compareAndExchangeRelease", Kind.EXCHANGE),
        WEAK_COMPARE_AND_SET_PLAIN("weakCompareAndSetPlain", Kind.COMPARE),
        WEAK_COMPARE_AND_SET("weakCompareAndSet", Kind.COMPARE),
        WEAK_COMPARE_AND_SET_ACQUIRE("weakCompareAndSetAcquire", Kind.COMPARE),
        WEAK_COMPARE_AND_SET_RELEASE("weakCompareAndSetRelease", Kind.COMPARE),
        GET_AND_SET("getAndSet", Kind.UPDATE),
        GET_AND_SET_ACQUIRE("getAndSetAcquire", Kind.UPDATE),
        GET_AND_SET_RELEASE("getAndSetRelease", Kind.UPDATE),
        GET_AND_ADD("getAndAdd", Kind.UPDATE),
        GET_AND_ADD_ACQUIRE("getAndAddAcquire", Kind.UPDATE),
        GET_AND_ADD_RELEASE("getAndAddRelease", Kind.UPDATE),
        GET_AND_BITWISE_OR("getAndBitwiseOr", Kind.UPDATE),
        GET_AND_BITWISE_OR_RELEASE("getAndBitwiseOrRelease", Kind.UPDATE),
        GET_AND_BITWISE_OR_ACQUIRE("getAndBitwiseOrAcquire", Kind.UPDATE),
        GET_AND_BITWISE_AND("getAndBitwiseAnd", Kind.UPDATE),
        GET_AND_BITWISE_AND_RELEASE("getAndBitwiseAndRelease", Kind.UPDATE),
        GET_AND_BITWISE_AND_ACQUIRE("getAndBitwiseAndAcquire", Kind.UPDATE),
        GET_AND_BITWISE_XOR("getAndBitwiseXor", Kind.UPDATE),
        GET_AND_BITWISE_XOR_RELEASE("getAndBitwiseXorRelease", Kind.UPDATE),
        GET_AND_BITWISE_XOR_ACQUIRE("getAndBitwiseXorAcquire", Kind.UPDATE);

        private final String methodName;
        /** Its {@link Kind}. */
        final int at;

        AccessMode(String methodName, int at) {
            this.methodName = methodName;
            this.at = at;
        }

        public String methodName() {
            return methodName;
        }

        public static AccessMode valueFromMethodName(String methodName) {
            for (AccessMode mode : modes) if (mode.methodName.equals(methodName)) return mode;
            throw new IllegalArgumentException("No AccessMode value for method name " + methodName);
        }
    }

    /** Only for javac: the JAR does not have it. */
    public static final class VarHandleDesc extends DynamicConstantDesc<VarHandle> {
        private VarHandleDesc() {
            super(null, null, null);
        }
    }
}
