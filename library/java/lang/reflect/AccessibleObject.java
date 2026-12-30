package java.lang.reflect;

public class AccessibleObject implements AnnotatedElement {
    boolean open;

    @Deprecated(since = "17")
    protected AccessibleObject() {
    }

    public static void setAccessible(AccessibleObject[] array, boolean flag) {
        for (AccessibleObject one : array.clone()) one.setAccessible(flag);
    }

    /** The members that zjar has of the classes of Java are public. */
    public void setAccessible(boolean flag) {
        if (flag && this instanceof Member member) Members.checkModule(Members.caller(), member.getDeclaringClass());
        open = flag;
    }

    public final boolean trySetAccessible() {
        if (!open) {
            if (this instanceof Member member) Members.checkModule(Members.caller(), member.getDeclaringClass());
            open = true;
        }
        return true;
    }

    @Deprecated(since = "9")
    public boolean isAccessible() {
        return open;
    }

    public final boolean canAccess(Object obj) {
        if (!(this instanceof Member member)) return open;
        Class<?> caller = Members.caller();
        Class<?> declaring = member.getDeclaringClass();
        if (!Modifier.isStatic(member.getModifiers()) && !(this instanceof Constructor)) {
            if (obj == null) throw new IllegalArgumentException("null object for " + this);
            if (!declaring.isInstance(obj)) throw new IllegalArgumentException("object is not an instance of " + declaring.getName());
        } else if (obj != null) {
            throw new IllegalArgumentException("non-null object for " + this);
        }
        return open || Members.canAccess(caller, declaring, this instanceof Constructor ? declaring : obj == null ? null : obj.getClass(), member.getModifiers());
    }
}
