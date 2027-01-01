package java.lang.reflect;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import jdk.internal.loader.BuiltinClassLoader;

/** What {@code Class} has about members. src/reflection.zig finds them while it compiles the program. */
final class Members {
    static final int SYNTHETIC = 0x1000;
    static final int ENUM = 0x4000;

    private Members() {
    }

    /**
     * What the class declares, or null if zjar does not say. After null at the end
     * Java has others.
     */
    private static native Field[] fields(Class<?> of);

    private static native Method[] methods(Class<?> of);

    private static native Constructor<?>[] constructors(Class<?> of);

    /** Runs what the first use of the class runs. */
    static native void initialize(Class<?> of);

    /**
     * Calls the method or the constructor of the class with this number. The
     * target and the arguments have been checked.
     */
    static native Object call(Class<?> of, int number, Object target, Object[] args) throws Throwable;

    /** Reads the field with this number if {@code value} is null, or else writes what the array has. */
    static native Object field(Class<?> of, int number, Object target, Object[] value);

    /**
     * From now on each write that could close a circle of objects looks for one. For
     * {@link #call} and {@link #field} the compiler does it.
     */
    static native void follow();

    /** The same number for all classes of a nest. */
    private static native int nest(Class<?> of);

    /** The same number for all classes of a module. */
    private static native int module(Class<?> of);

    /** The class whose method has called the one of this package that asks before it does anything else. */
    static native Class<?> caller();

    /** An object of the proxy class for the interfaces, of which {@code first} is the first, or null if there is none. */
    static native Object proxy(Class<?> first, Class<?>[] interfaces, InvocationHandler handler);

    /**
     * What the class file says with this number: about the class, a member or
     * another part. Null if it says nothing.
     */
    static native Object annotations(Class<?> of, int number);

    static native Object signature(Class<?> of, int number);

    private static native Object nested(Class<?> of, int number);

    /** Null if the program does not have the type. */
    static native Object array(Class<?> of, int length);

    static native void end(String what);

    static Error stop(String what) {
        end(what);
        return new InternalError(what);
    }

    static Class<?> forName(String name) throws ClassNotFoundException {
        Class<?> found = find(name);
        initialize(found);
        return found;
    }

    static Class<?> forName(String name, boolean initialize, ClassLoader loader) throws ClassNotFoundException {
        Class<?> found;
        if (loader == null || loader instanceof BuiltinClassLoader || name != null && name.startsWith("[")) {
            found = find(name);
            // The others of Java do not know the program.
            if (found.getClassLoader() != null && (loader == null || loader == ClassLoader.getPlatformClassLoader())) throw new ClassNotFoundException(loader == null ? internal(name) : name);
        } else {
            if (name.indexOf('/') >= 0 || isWrong(name)) throw new ClassNotFoundException(internal(name));
            found = loader.loadClass(name);
            if (found == null || !found.getName().equals(name)) throw new ClassNotFoundException(internal(name));
        }
        if (initialize) initialize(found);
        return found;
    }

    /** As the JVM writes a name. */
    private static String internal(String name) {
        return name.replace('.', '/');
    }

    /** No class can have such a name. */
    private static boolean isWrong(String name) {
        return name.indexOf(';') >= 0 || name.indexOf('[') >= 0 || name.startsWith(".") || name.contains("..") || name.endsWith("\0") || name.contains("\0.");
    }

    static Class<?> find(String name) throws ClassNotFoundException {
        Class<?> found = Names.find(Objects.requireNonNull(name));
        if (found != null) return found;
        if (name.indexOf('/') >= 0) throw new ClassNotFoundException(name);
        String of = name;
        if (name.startsWith("[")) {
            int start = name.lastIndexOf('[') + 1;
            String held = name.substring(start);
            if (held.length() == 1 && "BCDFIJSZ".contains(held)) throw stop("Class.forName of " + name + ", because the program has the name in no string");
            if (!held.startsWith("L") || !held.endsWith(";")) throw new ClassNotFoundException(internal(name));
            of = held.substring(1, held.length() - 1);
            if (of.isEmpty()) throw new ClassNotFoundException(name);
        }
        if (isWrong(of)) throw new ClassNotFoundException(internal(name));
        int dot = of.lastIndexOf('.');
        String package_ = dot < 0 ? "" : of.substring(0, dot);
        boolean known = of.indexOf(' ') < 0 && Names.others().contains(" " + of + " ");
        if (known) throw stop("Class.forName of " + name + ", because the program has the name in no string and no file of --reflect has it");
        if (package_.equals("java") || package_.startsWith("java.") || !package_.isEmpty() && package_.indexOf(' ') < 0 && Names.packages().contains(" " + package_ + " "))
            throw stop("Class.forName of " + name + ", which zjar does not have or the program has in no string");
        throw new ClassNotFoundException(of);
    }

    /** Null if a value of the primitive type cannot be made from this one. */
    static Object widen(Class<?> to, Object from) {
        if (from instanceof Boolean) return to == boolean.class ? from : null;
        int rank;
        Number value;
        if (from instanceof Character c) {
            if (to == char.class) return from;
            rank = 3;
            value = (int) c;
        } else if (from instanceof Number number) {
            value = number;
            rank = from instanceof Byte ? 1 : from instanceof Short ? 2 : from instanceof Integer ? 3 : from instanceof Long ? 4 : from instanceof Float ? 5 : from instanceof Double ? 6 : 7;
        } else {
            return null;
        }
        if (to == byte.class) return rank == 1 ? from : null;
        if (to == short.class) return rank <= 2 ? (Object) value.shortValue() : null;
        if (to == int.class) return rank <= 3 ? (Object) value.intValue() : null;
        if (to == long.class) return rank <= 4 ? (Object) value.longValue() : null;
        if (to == float.class) return rank <= 5 ? (Object) value.floatValue() : null;
        if (to == double.class) return rank <= 6 ? (Object) value.doubleValue() : null;
        return null;
    }

    static String modifiers(int modifiers, boolean isDefault) {
        int access = modifiers & (Modifier.PUBLIC | Modifier.PROTECTED | Modifier.PRIVATE);
        String text = isDefault ? Modifier.toString(access) + " default " + Modifier.toString(modifiers & ~access) : Modifier.toString(modifiers);
        return text.isEmpty() || text.endsWith(" ") ? text : text + " ";
    }

    // For Linked.java

    /** The list ends with null if there can be others, and it is null if nothing is known. */
    static Member[] declared(Class<?> of, int kind) {
        if (isEmpty(of)) return new Member[0];
        return kind == 0 ? fields(of) : kind == 1 ? methods(of) : constructors(of);
    }

    static boolean isNest(Class<?> a, Class<?> b) {
        return !isEmpty(a) && !isEmpty(b) && nest(a) == nest(b);
    }

    static boolean isModule(Class<?> a, Class<?> b) {
        return module(a) == module(b);
    }

    /** The name of the module, or null if it has none. */
    static String moduleName(Class<?> of) {
        int module = module(of);
        if (module == 1) return null;
        return module != 0 ? Names.modules().split(" ")[module - 2] : of.getName().startsWith("java.util.logging.") ? "java.logging" : "java.base";
    }

    // Access (JLS 6.6)

    static boolean isUnnamed(Class<?> of) {
        return module(of) == 1;
    }

    static void checkModule(Class<?> caller, Class<?> declaring) {
        if (caller != null && declaring.getClassLoader() != null && module(caller) != module(declaring))
            throw stop("reflection on " + declaring.getName() + " from another module");
    }

    static boolean canAccess(Class<?> caller, Class<?> declaring, Class<?> target, int modifiers) {
        if (caller == declaring) return true;
        checkModule(caller, declaring);
        boolean samePackage = caller.getPackageName().equals(declaring.getPackageName());
        // A class file knows no private or protected class.
        if ((declaring.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) == 0 && !samePackage) return false;
        if (Modifier.isPublic(modifiers)) return true;
        if (Modifier.isPrivate(modifiers)) return nest(caller) == nest(declaring);
        if (samePackage) return true;
        if (!Modifier.isProtected(modifiers) || !declaring.isAssignableFrom(caller)) return false;
        return target == null || target == caller || caller.isAssignableFrom(target);
    }

    private static String inModule(Class<?> of) {
        String module = moduleName(of);
        return module == null ? "" : " (in module " + module + ")";
    }

    static void check(Class<?> caller, Class<?> declaring, Class<?> target, int modifiers) throws IllegalAccessException {
        if (canAccess(caller, declaring, target, modifiers)) return;
        throw new IllegalAccessException(caller + inModule(caller) + " cannot access a member of " + declaring + inModule(declaring) + " with modifiers \"" + Modifier.toString(modifiers) + "\"");
    }

    // Fields

    private static boolean isEmpty(Class<?> of) {
        return of.isPrimitive() || of.isArray();
    }

    private static boolean isLibrary(Class<?> of) {
        return of.getClassLoader() == null;
    }

    /** Whether Java can have other public ones. */
    private static boolean lacks(Object[] all) {
        return all == null || all.length != 0 && all[all.length - 1] == null;
    }

    /** All of them, or no return. */
    private static int whole(Class<?> of, Object[] all, boolean declared, String what) {
        if (lacks(all) || declared && isLibrary(of)) throw stop("all " + what + " of " + of.getName());
        return all.length;
    }

    static Field[] getDeclaredFields(Class<?> of) {
        if (isEmpty(of)) return new Field[0];
        Field[] all = fields(of);
        whole(of, all, true, "fields");
        return all;
    }

    static Field getDeclaredField(Class<?> of, String name) throws NoSuchFieldException {
        Objects.requireNonNull(name);
        if (!isEmpty(of)) {
            Field found = field(of, name, false);
            if (found != null) return found;
            if (isLibrary(of)) throw stop("the field " + name + " of " + of.getName());
        }
        throw new NoSuchFieldException(name);
    }

    private static Field field(Class<?> of, String name, boolean isPublic) {
        Field[] all = fields(of);
        if (all == null) throw stop("the fields of " + of.getName());
        for (Field one : all) if (one != null && one.getName().equals(name) && (!isPublic || Modifier.isPublic(one.getModifiers()))) return one;
        if (lacks(all)) throw stop("the field " + name + " of " + of.getName());
        return null;
    }

    static Field[] getFields(Class<?> of) {
        Set<Field> all = new LinkedHashSet<>();
        addFields(of, all);
        return all.toArray(new Field[0]);
    }

    private static void addFields(Class<?> of, Set<Field> all) {
        if (isEmpty(of)) return;
        Field[] own = fields(of);
        whole(of, own, false, "fields");
        for (Field one : own) if (Modifier.isPublic(one.getModifiers())) all.add(one);
        for (Class<?> above : of.getInterfaces()) addFields(above, all);
        if (of.getSuperclass() != null) addFields(of.getSuperclass(), all);
    }

    static Field getField(Class<?> of, String name) throws NoSuchFieldException {
        Field found = publicField(of, Objects.requireNonNull(name));
        if (found == null) throw new NoSuchFieldException(name);
        return found;
    }

    private static Field publicField(Class<?> of, String name) {
        if (isEmpty(of)) return null;
        Field found = field(of, name, true);
        for (Class<?> above : of.getInterfaces()) if (found == null) found = publicField(above, name);
        return found == null && of.getSuperclass() != null ? publicField(of.getSuperclass(), name) : found;
    }

    static RecordComponent[] getRecordComponents(Class<?> of) {
        if (!of.isRecord()) return null;
        List<RecordComponent> all = new ArrayList<>();
        for (Field one : getDeclaredFields(of)) if (!Modifier.isStatic(one.getModifiers())) all.add(new RecordComponent(one, declared(of, one.getName(), new Class<?>[0])));
        return all.toArray(new RecordComponent[0]);
    }

    // Constructors

    static Constructor<?>[] getDeclaredConstructors(Class<?> of) {
        if (isEmpty(of) || of.isInterface()) return new Constructor<?>[0];
        Constructor<?>[] all = constructors(of);
        whole(of, all, true, "constructors");
        return all;
    }

    static Constructor<?>[] getConstructors(Class<?> of) {
        if (isEmpty(of) || of.isInterface()) return new Constructor<?>[0];
        Constructor<?>[] own = constructors(of);
        whole(of, own, false, "constructors");
        List<Constructor<?>> all = new ArrayList<>();
        for (Constructor<?> one : own) if (Modifier.isPublic(one.getModifiers())) all.add(one);
        return all.toArray(new Constructor<?>[0]);
    }

    static Constructor<?> getDeclaredConstructor(Class<?> of, Class<?>... parameters) throws NoSuchMethodException {
        return constructor(of, false, parameters);
    }

    static Constructor<?> getConstructor(Class<?> of, Class<?>... parameters) throws NoSuchMethodException {
        return constructor(of, true, parameters);
    }

    private static Constructor<?> constructor(Class<?> of, boolean isPublic, Class<?>[] parameters) throws NoSuchMethodException {
        if (!isEmpty(of) && !of.isInterface()) {
            Constructor<?>[] all = constructors(of);
            if (all == null) throw stop("the constructors of " + of.getName() + ", because the program names the class nowhere");
            for (Constructor<?> one : all) {
                if (one != null && (!isPublic || Modifier.isPublic(one.getModifiers())) && same(one.parameters, parameters)) return one;
            }
            if (isLibrary(of) || lacks(all)) throw stop("the constructor " + text(of, "<init>", parameters));
        }
        throw new NoSuchMethodException(text(of, "<init>", parameters));
    }

    static Object newInstance(Class<?> of) throws Throwable {
        Class<?> caller = caller();
        Constructor<?> constructor;
        try {
            constructor = getDeclaredConstructor(of);
        } catch (NoSuchMethodException e) {
            throw (InstantiationException) new InstantiationException(of.getName()).initCause(e);
        }
        try {
            return constructor.make(caller);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    // Methods

    private static boolean same(Class<?>[] have, Class<?>[] wanted) {
        if (wanted == null) return have.length == 0;
        if (have.length != wanted.length) return false;
        for (int i = 0; i < have.length; i++) if (have[i] != wanted[i]) return false;
        return true;
    }

    private static String text(Class<?> of, String name, Class<?>[] parameters) {
        StringBuilder text = new StringBuilder(of.getName()).append('.').append(name).append('(');
        if (parameters != null) for (int i = 0; i < parameters.length; i++) text.append(i == 0 ? "" : ",").append(parameters[i] == null ? "null" : parameters[i].getName());
        return text.append(')').toString();
    }

    static Method[] getDeclaredMethods(Class<?> of) {
        if (isEmpty(of)) return new Method[0];
        Method[] all = methods(of);
        whole(of, all, true, "methods");
        return all;
    }

    static Method getDeclaredMethod(Class<?> of, String name, Class<?>... parameters) throws NoSuchMethodException {
        Objects.requireNonNull(name);
        Method found = isEmpty(of) ? null : declared(of, name, parameters);
        if (found == null) throw new NoSuchMethodException(text(of, name, parameters));
        return found;
    }

    /** Of two that differ only in what they return, one is a bridge. */
    private static Method declared(Class<?> of, String name, Class<?>[] parameters) {
        Method[] all = methods(of);
        if (all == null) throw stop("the methods of " + of.getName());
        Method found = null;
        for (Method one : all) if (one != null && one.getName().equals(name) && same(one.parameters, parameters)) found = closer(found, one);
        if (found == null && (isLibrary(of) || lacks(all))) throw stop("the method " + text(of, name, parameters));
        return found;
    }

    private static Method closer(Method found, Method one) {
        return found == null || found.getReturnType() != one.getReturnType() && found.getReturnType().isAssignableFrom(one.getReturnType()) ? one : found;
    }

    static Method[] getMethods(Class<?> of) {
        return new Public(null, null).of(of).toArray(new Method[0]);
    }

    static Method getMethod(Class<?> of, String name, Class<?>... parameters) throws NoSuchMethodException {
        Public all = new Public(Objects.requireNonNull(name), parameters);
        Method found = null;
        for (Method one : all.of(of)) found = closer(found, one);
        if (found != null) return found;
        if (all.unknown != null) throw stop("the method " + text(all.unknown, name, parameters));
        throw new NoSuchMethodException(text(of, name, parameters));
    }

    /** The methods that a proxy for the interface has to run, without those of Object. */
    static List<Method> abstracts(Class<?> of) {
        List<Method> found = new ArrayList<>();
        instance(of, found);
        found.removeIf(one -> !Modifier.isAbstract(one.getModifiers()) || isOfObject(one));
        return found;
    }

    private static void instance(Class<?> of, List<Method> all) {
        Method[] own = methods(of);
        if (own == null) throw stop("the methods of " + of.getName());
        for (Method one : own) if (one != null && (one.getModifiers() & (Modifier.PUBLIC | Modifier.STATIC)) == Modifier.PUBLIC) Public.add(all, one);
        for (Class<?> above : of.getInterfaces()) instance(above, all);
    }

    private static boolean isOfObject(Method one) {
        switch (one.getName()) {
            case "equals":
                return one.parameters.length == 1 && one.parameters[0] == Object.class;
            case "hashCode":
            case "toString":
                return one.parameters.length == 0;
            default:
                return false;
        }
    }

    /** The public methods that a class has, or those with one name and these parameters. */
    private static final class Public {
        private final String name;
        private final Class<?>[] parameters;
        /** A class of Java where the method can be, though zjar does not know it. */
        Class<?> unknown;

        Public(String name, Class<?>[] parameters) {
            this.name = name;
            this.parameters = parameters;
        }

        List<Method> of(Class<?> of) {
            List<Method> all = new ArrayList<>();
            if (of.isPrimitive()) return all;
            if (!of.isArray()) {
                Method[] own = methods(of);
                if (name == null) whole(of, own, false, "methods");
                else if (lacks(own)) unknown = of;
                if (own != null) for (Method one : own) {
                    if (one != null && Modifier.isPublic(one.getModifiers()) && (name == null || one.getName().equals(name) && same(one.parameters, parameters))) all.add(one);
                }
            }
            if (of.getSuperclass() != null) for (Method one : of(of.getSuperclass())) add(all, one);
            // Those of an array have no methods.
            if (!of.isArray()) for (Class<?> above : of.getInterfaces()) for (Method one : of(above)) if (!Modifier.isStatic(one.getModifiers())) add(all, one);
            return all;
        }

        /** An inherited one, unless the class has it from a class or from an interface below. */
        private static void add(List<Method> all, Method one) {
            for (int i = 0; i < all.size(); i++) {
                Method other = all.get(i);
                if (other.getReturnType() != one.getReturnType() || !other.getName().equals(one.getName()) || !same(other.parameters, one.parameters)) continue;
                if (!other.getDeclaringClass().isInterface() || one.getDeclaringClass().isAssignableFrom(other.getDeclaringClass())) return;
                if (other.getDeclaringClass().isAssignableFrom(one.getDeclaringClass())) all.remove(i--);
            }
            all.add(one);
        }
    }

    // Annotations

    static Annotation getAnnotation(Class<?> of, Class<?> type) {
        return Annotations.inherited(of, type);
    }

    static boolean isAnnotationPresent(Class<?> of, Class<?> type) {
        return Annotations.inherited(of, type) != null;
    }

    static Annotation[] getAnnotations(Class<?> of) {
        return Annotations.all(of);
    }

    static Annotation[] getAnnotationsByType(Class<?> of, Class<?> type) {
        return Annotations.byType(of, type);
    }

    static Annotation getDeclaredAnnotation(Class<?> of, Class<?> type) {
        return Annotations.declared(of, Annotations.OF_CLASS, type);
    }

    static Annotation[] getDeclaredAnnotationsByType(Class<?> of, Class<?> type) {
        return Annotations.byType(of, Annotations.OF_CLASS, type);
    }

    static Annotation[] getDeclaredAnnotations(Class<?> of) {
        return Annotations.declared(of, Annotations.OF_CLASS);
    }

    // Generic types

    static TypeVariable<?>[] getTypeParameters(Class<?> of) {
        return GenericTypes.parameters(of);
    }

    static Type getGenericSuperclass(Class<?> of) {
        return GenericTypes.superclass(of);
    }

    static Type[] getGenericInterfaces(Class<?> of) {
        return GenericTypes.interfaces(of);
    }

    static String toGenericString(Class<?> of) {
        if (of.isPrimitive()) return of.toString();
        Class<?> element = of;
        StringBuilder after = new StringBuilder();
        for (; element.isArray(); element = element.getComponentType()) after.append("[]");
        if (element != of) return (element.isPrimitive() ? element.getName() : element.getName() + GenericTypes.parametersOf(element)) + after;
        String kind = element.isAnnotation() ? "@interface" : element.isInterface() ? "interface" : element.isEnum() ? "enum" : element.isRecord() ? "record" : "class";
        return modifiers(element.getModifiers() & Modifier.classModifiers(), false) + kind + " " + element.getName() + GenericTypes.parametersOf(element);
    }

    static Class<?> arrayType(Class<?> of) {
        return Array.newInstance(of, 0).getClass();
    }

    // Classes in classes. The numbers are those of src/reflection.zig.

    private static Class<?>[] classes(Object[] all) {
        Class<?>[] found = new Class<?>[all.length];
        for (int i = 0; i < all.length; i++) {
            if (!(all[i] instanceof Class<?> one)) throw new NoClassDefFoundError((String) all[i]);
            found[i] = one;
        }
        return found;
    }

    static Class<?>[] getDeclaredClasses(Class<?> of) {
        if (isEmpty(of) || (Object) of == Object.class || (Object) of == Record.class) return new Class<?>[0];
        if (isLibrary(of)) throw stop("the classes in " + of.getName());
        Object all = nested(of, 0);
        return all == null ? new Class<?>[0] : classes((Object[]) all);
    }

    static Class<?>[] getClasses(Class<?> of) {
        List<Class<?>> all = new ArrayList<>();
        for (Class<?> from = of; from != null; from = from.getSuperclass()) for (Class<?> one : getDeclaredClasses(from)) if (Modifier.isPublic(one.getModifiers())) all.add(one);
        return all.toArray(new Class<?>[0]);
    }

    /** The method or the constructor in which the class is, or null. */
    static Object enclosing(Class<?> of) {
        if (isEmpty(of)) return null;
        if (isLibrary(of) && (of.isAnonymousClass() || of.isLocalClass())) throw stop("the method around " + of.getName());
        Object found = nested(of, 1);
        if (found instanceof String name) throw stop("the method " + name.replace('/', '.'));
        return found;
    }

    static Method getEnclosingMethod(Class<?> of) {
        return enclosing(of) instanceof Method method ? method : null;
    }

    static Constructor<?> getEnclosingConstructor(Class<?> of) {
        return enclosing(of) instanceof Constructor<?> constructor ? constructor : null;
    }

    static boolean isSealed(Class<?> of) {
        return !isEmpty(of) && nested(of, 2) != null;
    }

    static Class<?>[] getPermittedSubclasses(Class<?> of) {
        return isSealed(of) ? classes((Object[]) nested(of, 2)) : null;
    }
}
