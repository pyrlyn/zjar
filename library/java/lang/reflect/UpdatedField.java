package java.lang.reflect;

/** The field that an updater of {@code java.util.concurrent.atomic} changes. Nothing here can lose the turn. */
public final class UpdatedField {
    private final Class<?> declaring;
    private final int number;
    private final Class<?> type;
    /** Null unless only objects of this class can be used, which has a protected field of another package. */
    private final Class<?> caller;

    private UpdatedField(Class<?> declaring, int number, Class<?> type, Class<?> caller) {
        this.declaring = declaring;
        this.number = number;
        this.type = type;
        this.caller = caller;
    }

    /** {@code kind} is int, long or the type that the program gives for a reference. */
    public static UpdatedField of(Class<?> declaring, Class<?> kind, boolean isReference, String name) {
        Class<?> caller = Members.caller();
        Field field;
        try {
            if (declaring == null) throw new NullPointerException("Cannot invoke \"java.lang.Class.getDeclaredField(String)\" because \"this.val$tclass\" is null");
            field = Members.getDeclaredField(declaring, name);
            Members.check(caller, declaring, null, field.getModifiers());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        int modifiers = field.getModifiers();
        if (isReference) {
            if (field.getType() != kind) throw new ClassCastException();
            if (kind.isPrimitive()) throw new IllegalArgumentException("Must be reference type");
        } else if (field.getType() != kind) {
            throw new IllegalArgumentException(kind == int.class ? "Must be integer type" : "Must be long type");
        }
        if (!Modifier.isVolatile(modifiers)) throw new IllegalArgumentException("Must be volatile type");
        if (Modifier.isStatic(modifiers)) throw new IllegalArgumentException();
        boolean isOwn = Modifier.isProtected(modifiers) && caller != declaring && !caller.getPackageName().equals(declaring.getPackageName());
        return new UpdatedField(declaring, field.number(), field.getType(), isOwn ? caller : null);
    }

    private void check(Object target) {
        if (caller == null) {
            if (!declaring.isInstance(target)) throw new ClassCastException();
        } else if (!caller.isInstance(target)) {
            if (target == null) throw new NullPointerException("Cannot invoke \"Object.getClass()\" because \"obj\" is null");
            throw new RuntimeException(new IllegalAccessException("Class " + caller.getName() + " can not access a protected member of class " + declaring.getName() + " using an instance of " + target.getClass().getName()));
        }
    }

    public Object get(Object target) {
        check(target);
        return Members.field(declaring, number, target, null);
    }

    public void set(Object target, Object value) {
        check(target);
        checkValue(value);
        Members.field(declaring, number, target, new Object[] {value});
    }

    public void checkValue(Object value) {
        if (!type.isPrimitive() && value != null && !type.isInstance(value)) throw new ClassCastException();
    }
}
