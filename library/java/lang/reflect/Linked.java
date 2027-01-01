package java.lang.reflect;

import java.util.ArrayList;
import java.util.List;

/** A member that java.lang.invoke has found as the JVM links a name (JVMS 5.4.3). */
public final class Linked {
    /** The numbers of the lists of {@link Members}. */
    private static final int FIELD = 0;
    private static final int METHOD = 1;
    private static final int CONSTRUCTOR = 2;

    /** What src/reflection.zig adds to the number of a method for a call that is not virtual. */
    private static final int SPECIAL = 1 << 16;

    private final Member member;
    private final int kind;
    private final int number;
    private final Class<?> result;
    private final Class<?>[] parameters;

    private Linked(Member member) {
        this.member = member;
        if (member instanceof Field field) {
            kind = FIELD;
            number = field.number();
            result = field.getType();
            parameters = new Class<?>[0];
        } else {
            Executable executable = (Executable) member;
            kind = member instanceof Method ? METHOD : CONSTRUCTOR;
            number = executable.number;
            result = member instanceof Method method ? method.getReturnType() : void.class;
            parameters = executable.parameters;
        }
    }

    /** Null if {@code member} is. */
    public static Linked of(Member member) {
        return member == null ? null : new Linked(member);
    }

    public static boolean isOpen(AccessibleObject member) {
        return member.open;
    }

    /** The class whose method has called the one that asks this first. */
    public static Class<?> caller() {
        return Members.caller();
    }

    public static Error stop(String what) {
        return Members.stop(what);
    }

    public static Class<?> forName(String name, Class<?> caller) throws ClassNotFoundException {
        return Members.forName(name, false, caller.getClassLoader());
    }

    // Finding

    private static boolean is(Member one, String name, Class<?> result, Class<?>[] parameters) {
        if (one instanceof Field field) return field.getType() == result && field.getName().equals(name);
        if (one instanceof Method method && (method.getReturnType() != result || !method.getName().equals(name))) return false;
        Class<?>[] have = ((Executable) one).parameters;
        if (have.length != parameters.length) return false;
        for (int i = 0; i < have.length; i++) if (have[i] != parameters[i]) return false;
        return true;
    }

    /** Looks for one member, and remembers a class that Java knows more of. */
    private static final class Search {
        private final int kind;
        private final String name;
        private final Class<?> result;
        private final Class<?>[] parameters;
        private Class<?> unknown;

        Search(int kind, String name, Class<?> result, Class<?>[] parameters) {
            this.kind = kind;
            this.name = name;
            this.result = result;
            this.parameters = parameters;
        }

        Member in(Class<?> of) {
            Member[] all = Members.declared(of, kind);
            if (all != null) for (Member one : all) if (one != null && is(one, name, result, parameters)) return one;
            boolean isKnown = all != null && (all.length == 0 || all[all.length - 1] != null);
            // The table of Object has its public methods.
            if (of == Object.class && kind == METHOD) isKnown = !name.equals("clone") && !name.equals("finalize");
            if (!isKnown && unknown == null) unknown = of;
            return null;
        }

        Linked end(Member found) {
            if (found == null && unknown != null) throw Members.stop("the member " + name + " of " + unknown.getName() + ", which zjar does not have or the program names in no string");
            return of(found);
        }
    }

    /** The methods that a proxy for the interface has to run, without those of Object. */
    public static List<Method> abstracts(Class<?> of) {
        return Members.abstracts(of);
    }

    /** A handler of an object that only looks like a proxy. All that it throws goes on as it is. */
    public interface Body extends InvocationHandler {
    }

    public static Object proxy(Class<?> of, InvocationHandler handler) {
        return Proxy.make(new Class<?>[] {of}, handler);
    }

    public static Object proxy(Class<?>[] of, Body handler) {
        return Proxy.make(of, handler);
    }

    public static Linked constructor(Class<?> of, Class<?>[] parameters) {
        Search search = new Search(CONSTRUCTOR, "<init>", void.class, parameters);
        return search.end(search.in(of));
    }

    public static Linked field(Class<?> of, String name, Class<?> type) {
        Search search = new Search(FIELD, name, type, null);
        return search.end(field(search, of));
    }

    private static Member field(Search search, Class<?> of) {
        if (of == null) return null;
        Member found = search.in(of);
        if (found != null) return found;
        for (Class<?> above : of.getInterfaces()) if ((found = field(search, above)) != null) return found;
        return field(search, of.getSuperclass());
    }

    public static Linked method(Class<?> of, String name, Class<?> result, Class<?>[] parameters) {
        Search search = new Search(METHOD, name, result, parameters);
        Member found = null;
        if (of.isInterface()) {
            found = search.in(of);
            if (found == null) {
                found = search.in(Object.class);
                if (found != null && ((found.getModifiers() & (Modifier.PUBLIC | Modifier.STATIC)) != Modifier.PUBLIC)) found = null;
            }
        } else {
            for (Class<?> at = of; at != null && found == null; at = at.getSuperclass()) found = search.in(at);
        }
        if (found != null) return of(found);
        List<Member> all = new ArrayList<>();
        for (Class<?> at = of; at != null; at = at.getSuperclass()) addAbove(search, at, all);
        for (Member one : all) if (found == null || isAbstract(found) && !isAbstract(one)) found = one;
        return search.end(found);
    }

    private static boolean isAbstract(Member one) {
        return Modifier.isAbstract(one.getModifiers());
    }

    /** Those of interfaces, without one that another overrides. */
    private static void addAbove(Search search, Class<?> of, List<Member> all) {
        for (Class<?> above : of.getInterfaces()) {
            Member found = search.in(above);
            if (found != null && (found.getModifiers() & (Modifier.PRIVATE | Modifier.STATIC)) == 0) {
                boolean isHidden = false;
                for (Member one : all) isHidden |= above.isAssignableFrom(one.getDeclaringClass());
                if (!isHidden) {
                    all.removeIf(one -> one.getDeclaringClass().isAssignableFrom(above));
                    all.add(found);
                }
            }
            addAbove(search, above, all);
        }
    }

    // What is known of it

    /** One that the program can change. */
    public Member member() {
        for (Member one : Members.declared(declaring(), kind)) if (one != null && is(one, name(), result, parameters)) return one;
        return member;
    }

    public Class<?> declaring() {
        return member.getDeclaringClass();
    }

    public String name() {
        return kind == CONSTRUCTOR ? "<init>" : member.getName();
    }

    public Class<?> result() {
        return result;
    }

    public Class<?>[] parameters() {
        return parameters;
    }

    public int modifiers() {
        return member instanceof Executable executable ? executable.modifiers : member.getModifiers();
    }

    public boolean isStatic() {
        return Modifier.isStatic(member.getModifiers());
    }

    // Access

    public static boolean isNest(Class<?> a, Class<?> b) {
        return Members.isNest(a, b);
    }

    public static boolean isModule(Class<?> a, Class<?> b) {
        return Members.isModule(a, b);
    }

    public static boolean isPackage(Class<?> a, Class<?> b) {
        return Members.isModule(a, b) && a.getPackageName().equals(b.getPackageName());
    }

    /** The name of its module, or null if it has none. */
    public static String module(Class<?> of) {
        return Members.moduleName(of);
    }

    /** What is known of other modules does not tell whether they open or export something. */
    public static void checkModule(Class<?> caller, Class<?> declaring) {
        Members.checkModule(caller, declaring);
    }

    // Use. Nothing here but the calls and the initializers can lose the turn.

    public void initialize() {
        initialize(declaring());
    }

    public static void initialize(Class<?> of) {
        Members.initialize(of);
    }

    /** {@code args} has what {@link Members#call} needs. */
    public Object call(Object target, Object[] args, boolean isVirtual) throws Throwable {
        if (number < 0) {
            String of = declaring().getName();
            if (Modifier.isNative(member.getModifiers()) && (of.equals("java.lang.invoke.MethodHandle") || of.equals("java.lang.invoke.VarHandle")))
                throw new UnsupportedOperationException("cannot reflectively invoke " + declaring().getSimpleName());
            throw Members.stop("a call of " + member);
        }
        return Members.call(declaring(), isVirtual || Modifier.isPrivate(member.getModifiers()) ? number : number + SPECIAL, target, args);
    }

    public Object read(Object target) {
        return Members.field(declaring(), number, target, null);
    }

    public void write(Object target, Object value) {
        Members.field(declaring(), number, target, new Object[] {value});
    }

    // Arrays

    /** The value is of the type of the elements. */
    public static void store(Object array, int index, Object value) {
        if (array instanceof Object[] all) Array.put(all, index, value);
        else Array.setNumber(array, index, value);
    }

    public static Object copy(Object array) {
        Class<?> element = array.getClass().getComponentType();
        if (array instanceof Object[] all) return Array.of(element, all);
        Object copy = Array.newInstance(element, Array.getLength(array));
        for (int i = 0; i < Array.getLength(array); i++) Array.setNumber(copy, i, Array.get(array, i));
        return copy;
    }

    public static Object array(Class<?> element, Object[] values) {
        if (!element.isPrimitive()) return Array.of(element, values);
        Object array = Array.newInstance(element, values.length);
        for (int i = 0; i < values.length; i++) Array.setNumber(array, i, values[i]);
        return array;
    }
}
