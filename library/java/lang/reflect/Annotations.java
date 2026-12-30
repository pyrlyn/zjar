package java.lang.reflect;

import java.lang.annotation.Annotation;
import java.lang.annotation.IncompleteAnnotationException;
import java.lang.annotation.Inherited;
import java.lang.annotation.Repeatable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The annotations of a program. src/reflection.zig writes the methods that make them, and the
 * classes of the proxies. Each question makes new ones.
 */
final class Annotations {
    // The numbers of what has annotations besides the members, as src/reflection.zig has them.
    static final int OF_CLASS = -1;
    static final int OF_PARAMETERS = 1 << 20;
    private static final int DEFAULTS = 2 << 20;
    static final int OF_COMPONENT = 3 << 20;

    private Annotations() {
    }

    /** A value that the program cannot get, because it does not have the class or the constant. */
    private static final class Missing {
        private final Object type;
        private final String constant;

        Missing(Object type, String constant) {
            this.type = type;
            this.constant = constant;
        }

        private String typeName() {
            return type instanceof Class<?> known ? known.getName() : ((String) type).replace('/', '.');
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        RuntimeException failure() {
            if (type instanceof Class<?> known) return new EnumConstantNotPresentException((Class<? extends Enum>) known, constant);
            return notPresent((String) type);
        }

        @Override
        public String toString() {
            if (type instanceof Class<?>) return constant + " /* Warning: constant not present! */";
            return typeName() + ".class /* Warning: type not present! */";
        }
    }

    static RuntimeException notPresent(String type) {
        String name = type.replace('/', '.');
        if (isOfJava(name)) throw Members.stop(name + ", which zjar does not have");
        return new TypeNotPresentException(name, new ClassNotFoundException(name));
    }

    private static boolean isOfJava(String name) {
        int dot = name.lastIndexOf('.');
        String packageName = dot < 0 ? "" : name.substring(0, dot);
        return packageName.startsWith("java.") || !packageName.isEmpty() && Names.packages().contains(" " + packageName + " ");
    }

    /** What a proxy asks. */
    private static final class Handler implements InvocationHandler {
        private final Class<?> type;
        /** A name before each. */
        private final Object[] values;

        Handler(Class<?> type, Object[] values) {
            this.type = type;
            this.values = values;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            String name = method.getName();
            if (method.getParameterCount() != 0) return isEqual(proxy, args[0]);
            if (name.equals("toString")) return text();
            if (name.equals("hashCode")) return hash();
            if (name.equals("annotationType")) return type;
            return copy(value(name));
        }

        @SuppressWarnings("unchecked")
        Object value(String name) {
            Object value = find(values, name);
            if (value == null) throw new IncompleteAnnotationException((Class<? extends Annotation>) type, name);
            if (value instanceof Missing missing) throw missing.failure();
            return value;
        }

        private boolean isEqual(Object proxy, Object other) {
            if (proxy == other) return true;
            if (!type.isInstance(other)) return false;
            Handler its = Proxy.isProxyClass(other.getClass()) && Proxy.getInvocationHandler(other) instanceof Handler handler ? handler : null;
            for (Method one : Members.getDeclaredMethods(type)) {
                if (Modifier.isStatic(one.getModifiers())) continue;
                Object value = find(values, one.getName());
                Object theirs;
                if (its != null) {
                    theirs = find(its.values, one.getName());
                } else {
                    try {
                        one.setAccessible(true);
                        theirs = one.invoke(other);
                    } catch (InvocationTargetException e) {
                        return false;
                    } catch (IllegalAccessException e) {
                        throw new AssertionError(e);
                    }
                }
                if (!same(value, theirs)) return false;
            }
            return true;
        }

        private int hash() {
            int result = 0;
            for (int i = 0; i < values.length; i += 2) result += 127 * values[i].hashCode() ^ hashOf(values[i + 1]);
            return result;
        }

        private String text() {
            StringBuilder text = new StringBuilder("@").append(type.getName()).append('(');
            for (int i = 0; i < values.length; i += 2) {
                if (i != 0) text.append(", ");
                if (values.length != 2 || !values[i].equals("value")) text.append(values[i]).append('=');
                write(text, values[i + 1]);
            }
            return text.append(')').toString();
        }
    }

    private static Object copy(Object value) {
        if (value instanceof Object[] all) return all.clone();
        if (value instanceof int[] all) return all.clone();
        if (value instanceof long[] all) return all.clone();
        if (value instanceof byte[] all) return all.clone();
        if (value instanceof char[] all) return all.clone();
        if (value instanceof short[] all) return all.clone();
        if (value instanceof boolean[] all) return all.clone();
        if (value instanceof float[] all) return all.clone();
        if (value instanceof double[] all) return all.clone();
        return value;
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Object[] all) return b instanceof Object[] other && Arrays.equals(all, other);
        if (a instanceof int[] all) return b instanceof int[] other && Arrays.equals(all, other);
        if (a instanceof long[] all) return b instanceof long[] other && Arrays.equals(all, other);
        if (a instanceof byte[] all) return b instanceof byte[] other && Arrays.equals(all, other);
        if (a instanceof char[] all) return b instanceof char[] other && Arrays.equals(all, other);
        if (a instanceof short[] all) return b instanceof short[] other && Arrays.equals(all, other);
        if (a instanceof boolean[] all) return b instanceof boolean[] other && Arrays.equals(all, other);
        if (a instanceof float[] all) return b instanceof float[] other && Arrays.equals(all, other);
        if (a instanceof double[] all) return b instanceof double[] other && Arrays.equals(all, other);
        return a != null && a.equals(b);
    }

    private static int hashOf(Object value) {
        if (value instanceof Object[] all) return Arrays.hashCode(all);
        if (value instanceof int[] all) return Arrays.hashCode(all);
        if (value instanceof long[] all) return Arrays.hashCode(all);
        if (value instanceof byte[] all) return Arrays.hashCode(all);
        if (value instanceof char[] all) return Arrays.hashCode(all);
        if (value instanceof short[] all) return Arrays.hashCode(all);
        if (value instanceof boolean[] all) return Arrays.hashCode(all);
        if (value instanceof float[] all) return Arrays.hashCode(all);
        if (value instanceof double[] all) return Arrays.hashCode(all);
        return value.hashCode();
    }

    // As in Java source

    private static void write(StringBuilder text, Object value) {
        if (!value.getClass().isArray()) {
            writeOne(text, value);
            return;
        }
        text.append('{');
        int length = Array.getLength(value);
        for (int i = 0; i < length; i++) {
            if (i != 0) text.append(", ");
            writeOne(text, Array.get(value, i));
        }
        text.append('}');
    }

    private static void writeOne(StringBuilder text, Object value) {
        if (value instanceof Class<?> type) {
            text.append(type.getTypeName()).append(".class");
        } else if (value instanceof String string) {
            text.append('"');
            for (int i = 0; i < string.length(); i++) quote(text, string.charAt(i), '"');
            text.append('"');
        } else if (value instanceof Character c) {
            text.append('\'');
            quote(text, c, '\'');
            text.append('\'');
        } else if (value instanceof Byte b) {
            text.append("(byte)0x").append(Character.forDigit(b >> 4 & 15, 16)).append(Character.forDigit(b & 15, 16));
        } else if (value instanceof Long n) {
            text.append(n.longValue()).append('L');
        } else if (value instanceof Float n) {
            if (Float.isFinite(n)) text.append(n.floatValue()).append('f');
            else text.append(n.isNaN() ? "0.0f/0.0f" : n < 0 ? "-1.0f/0.0f" : "1.0f/0.0f");
        } else if (value instanceof Double n) {
            if (Double.isFinite(n)) text.append(n.doubleValue());
            else text.append(n.isNaN() ? "0.0/0.0" : n < 0 ? "-1.0/0.0" : "1.0/0.0");
        } else if (value instanceof Enum<?> constant) {
            text.append(constant.name());
        } else {
            text.append(value);
        }
    }

    private static void quote(StringBuilder text, char c, char mark) {
        switch (c) {
            case '\b' -> text.append("\\b");
            case '\f' -> text.append("\\f");
            case '\n' -> text.append("\\n");
            case '\r' -> text.append("\\r");
            case '\t' -> text.append("\\t");
            case '\\' -> text.append("\\\\");
            case '"' -> text.append("\\\"");
            case '\'' -> text.append("\\'");
            default -> text.append(c);
        }
    }

    // Called by what src/reflection.zig writes

    static Object make(Class<?> type, Object[] given) {
        // Java too has the defaults first, in the order of such a map.
        Object[] defaults = (Object[]) Members.annotations(type, DEFAULTS);
        Set<String> order = new HashSet<>();
        if (defaults != null) addNames(order, defaults);
        Set<String> names = new LinkedHashSet<>(order);
        addNames(names, given);
        Object[] values = new Object[2 * names.size()];
        int count = 0;
        for (String name : names) {
            Object own = find(given, name);
            values[count++] = name;
            values[count++] = own == null ? find(defaults, name) : own;
        }
        return Proxy.make(new Class<?>[] {type}, new Handler(type, values));
    }

    private static void addNames(Set<String> to, Object[] all) {
        // A name that the type does not have is null.
        for (int i = 0; i < all.length; i += 2) if (all[i] != null) to.add((String) all[i]);
    }

    private static Object find(Object[] all, String name) {
        for (int i = 0; i < all.length; i += 2) if (name.equals(all[i])) return all[i + 1];
        return null;
    }

    static Object missing(Object type, String constant) {
        return new Missing(type, constant);
    }

    // Questions

    static Object defaultValue(Method of) {
        Object[] all = (Object[]) Members.annotations(of.getDeclaringClass(), DEFAULTS);
        Object value = all == null ? null : find(all, of.getName());
        if (value instanceof Missing missing) throw missing.failure();
        return value;
    }

    /** Of a class or a member of it. With a type, null stands for those that zjar does not know and that are not this one. */
    private static Annotation[] of(Class<?> declaring, int number, Class<?> wanted) {
        Object all = Members.annotations(declaring, number);
        if (all == null && (declaring != Object.class || number != OF_CLASS) && isUnknown(declaring, wanted)) throw Members.stop("the annotations of " + declaring.getName() + (number == OF_CLASS ? "" : " or of its members"));
        return list(all, wanted);
    }

    /** Whether the class is one of Java, and the type too, so that Java can have such an annotation there. */
    private static boolean isUnknown(Class<?> declaring, Class<?> wanted) {
        return declaring.getClassLoader() == null && !declaring.isAnnotation() && !declaring.isArray() && !declaring.isPrimitive() && (wanted == null || wanted.getClassLoader() == null);
    }

    static Annotation[] list(Object from, Class<?> wanted) {
        if (from == null) return new Annotation[0];
        List<Annotation> all = new ArrayList<>();
        for (Object one : (Object[]) from) {
            if (one instanceof Annotation annotation) all.add(annotation);
            else if (one != null && wanted == null) throw Members.stop("the annotation " + ((String) one).replace('/', '.'));
        }
        return all.toArray(new Annotation[0]);
    }

    static Annotation[] declared(Class<?> declaring, int number) {
        return of(declaring, number, null);
    }

    static Annotation declared(Class<?> declaring, int number, Class<?> type) {
        return find(of(declaring, number, Objects.requireNonNull(type)), type);
    }

    static Annotation find(Annotation[] all, Class<?> type) {
        for (Annotation one : all) if (one.annotationType() == type) return one;
        return null;
    }

    private static boolean isInherited(Class<?> type) {
        return declared(type, OF_CLASS, Inherited.class) != null;
    }

    /** No class of Java has one that others inherit. */
    static Annotation[] all(Class<?> of) {
        Map<Class<?>, Annotation> all = new LinkedHashMap<>();
        for (Class<?> above = of.getSuperclass(); above != null; above = above.getSuperclass()) {
            if (above.getClassLoader() == null) break;
            Map<Class<?>, Annotation> its = new LinkedHashMap<>();
            for (Annotation one : declared(above, OF_CLASS)) if (isInherited(one.annotationType())) its.put(one.annotationType(), one);
            // The ones of the class further up are first.
            all.forEach(its::put);
            all = its;
        }
        for (Annotation one : declared(of, OF_CLASS)) all.put(one.annotationType(), one);
        return all.values().toArray(new Annotation[0]);
    }

    static Annotation inherited(Class<?> of, Class<?> type) {
        Annotation found = declared(of, OF_CLASS, type);
        if (found != null || !isInherited(type)) return found;
        for (Class<?> above = of.getSuperclass(); found == null && above != null && above.getClassLoader() != null; above = above.getSuperclass()) found = declared(above, OF_CLASS, type);
        return found;
    }

    /** With those in the one that holds several. */
    static Annotation[] repeated(Annotation[] all, Class<?> type) {
        List<Annotation> found = new ArrayList<>();
        Repeatable repeatable = (Repeatable) declared(Objects.requireNonNull(type), OF_CLASS, Repeatable.class);
        for (Annotation one : all) {
            if (one.annotationType() == type) found.add(one);
            else if (repeatable != null && one.annotationType() == repeatable.value()) found.addAll(Arrays.asList((Annotation[]) ((Handler) Proxy.getInvocationHandler(one)).value("value")));
        }
        Annotation[] typed = (Annotation[]) Array.newInstance(type, found.size());
        return found.toArray(typed);
    }

    static Annotation[] byType(Class<?> declaring, int number, Class<?> type) {
        return repeated(of(declaring, number, Objects.requireNonNull(type)), type);
    }

    static Annotation[] byType(Class<?> of, Class<?> type) {
        Annotation[] found = byType(of, OF_CLASS, type);
        if (found.length != 0 || !isInherited(type)) return found;
        Class<?> above = of.getSuperclass();
        return above == null || above.getClassLoader() == null ? found : byType(above, type);
    }

    static Annotation[][] ofParameters(Executable of, Class<?> wanted) {
        Class<?> declaring = of.getDeclaringClass();
        Annotation[][] all = new Annotation[of.parameters.length][];
        Arrays.fill(all, new Annotation[0]);
        Object[] known = (Object[]) Members.annotations(declaring, OF_PARAMETERS + of.index());
        if (known == null) {
            if (isUnknown(declaring, wanted)) throw Members.stop("the annotations of the parameters of " + of);
            return all;
        }
        // The class file does not count what javac puts before the others.
        int more = all.length - known.length;
        boolean isInner = declaring.isMemberClass() && !Modifier.isStatic(declaring.getModifiers());
        if (more != 0 && !(of instanceof Constructor && (more == 1 && isInner || more == 2 && declaring.isEnum()))) {
            more = 0;
            all = new Annotation[known.length][];
        }
        for (int i = 0; i < known.length; i++) all[more + i] = list(known[i], wanted);
        return all;
    }
}
