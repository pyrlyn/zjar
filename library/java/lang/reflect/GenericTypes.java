package java.lang.reflect;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Reads a {@code Signature} (JVMS 4.7.9.1). With the text come the classes that it names, in its
 * order, as src/reflection.zig finds them.
 */
final class GenericTypes {
    private static final Type[] NONE = {};
    private static final Type[] OBJECT = {Object.class};

    /** Where the variables are looked up. */
    private final GenericDeclaration where;
    private final Object[] named;
    private final String text;
    private int at;
    private int next = 1;

    private GenericTypes(GenericDeclaration where, Object[] named) {
        this.where = where;
        this.named = named;
        this.text = (String) named[0];
    }

    /** Null if what has the number is not generic. */
    private static Object[] signature(Class<?> of, int number) {
        Object[] found = (Object[]) Members.signature(of, number);
        if (number == Annotations.OF_CLASS ? found != null && found.length == 0 : found == null && Members.signature(of, BUILT_IN) != null)
            throw Members.stop("the generic types of " + of.getName() + (number == Annotations.OF_CLASS ? "" : " or its members"));
        return found;
    }

    /** As src/reflection.zig has it. */
    private static final int BUILT_IN = 4 << 20;

    private static Object[] signature(GenericDeclaration of) {
        if (of instanceof Class<?> type) return signature(type, Annotations.OF_CLASS);
        Executable executable = (Executable) of;
        return signature(executable.getDeclaringClass(), executable.index());
    }

    // What the classes of this package ask

    /** Of the field with this index. */
    static String text(Class<?> of, int index) {
        Object[] named = signature(of, -2 - index);
        return named == null ? null : (String) named[0];
    }

    static TypeVariable<?>[] parameters(GenericDeclaration of) {
        Object[] named = signature(of);
        return named == null ? new TypeVariable<?>[0] : variables(of, (String) named[0]);
    }

    static Type superclass(Class<?> of) {
        Object[] named = signature(of, Annotations.OF_CLASS);
        if (named == null) return of.getSuperclass();
        if (of.isInterface()) return null;
        GenericTypes read = new GenericTypes(of, named);
        read.bounds(-1);
        return read.type();
    }

    static Type[] interfaces(Class<?> of) {
        Object[] named = signature(of, Annotations.OF_CLASS);
        if (named == null) return of.getInterfaces();
        GenericTypes read = new GenericTypes(of, named);
        read.bounds(-1);
        read.type();
        return read.until('.');
    }

    static Type field(Field of, int number) {
        Object[] named = signature(of.getDeclaringClass(), number);
        return named == null ? of.getType() : new GenericTypes(of.getDeclaringClass(), named).type();
    }

    static Type[] parameterTypes(Executable of) {
        Object[] named = signature(of);
        if (named == null) return of.getParameterTypes();
        GenericTypes read = new GenericTypes(of, named);
        read.bounds(-1);
        read.at++;
        return read.until(')');
    }

    static Type result(Method of) {
        Object[] named = signature(of);
        if (named == null) return of.getReturnType();
        GenericTypes read = new GenericTypes(of, named);
        read.bounds(-1);
        read.at++;
        read.until(')');
        return read.type();
    }

    static Type[] exceptions(Executable of) {
        Object[] named = signature(of);
        if (named == null || ((String) named[0]).indexOf('^') < 0) return of.getExceptionTypes();
        GenericTypes read = new GenericTypes(of, named);
        read.bounds(-1);
        read.at++;
        read.until(')');
        read.type();
        return read.until('.');
    }

    // Reading

    /** Goes over the character too. In the array of a list types could seem to hold each other. */
    private Type[] until(char end) {
        Type[] all = new Type[text.length() - at];
        int count = 0;
        while (at < text.length() && text.charAt(at) != end) {
            // Before each exception.
            if (text.charAt(at) == '^') at++;
            all[count++] = argument();
        }
        at++;
        return Arrays.copyOf(all, count);
    }

    /** Goes over the type parameters and gives the bounds of one. */
    private Type[] bounds(int wanted) {
        Type[] found = NONE;
        if (text.charAt(at) != '<') return found;
        at++;
        for (int i = 0; text.charAt(at) != '>'; i++) {
            at = text.indexOf(':', at);
            Type[] all = new Type[text.length() - at];
            int count = 0;
            while (text.charAt(at) == ':') {
                at++;
                // Only interfaces follow.
                if (text.charAt(at) != ':') all[count++] = type();
            }
            if (i == wanted) found = Arrays.copyOf(all, count);
        }
        at++;
        return found;
    }

    private Type type() {
        char c = text.charAt(at++);
        switch (c) {
            case 'B':
                return byte.class;
            case 'C':
                return char.class;
            case 'D':
                return double.class;
            case 'F':
                return float.class;
            case 'I':
                return int.class;
            case 'J':
                return long.class;
            case 'S':
                return short.class;
            case 'Z':
                return boolean.class;
            case 'V':
                return void.class;
            case 'T':
                int end = text.indexOf(';', at);
                String name = text.substring(at, end);
                at = end + 1;
                return variable(name);
            case '[':
                return array();
            default:
                return object();
        }
    }

    private Class<?> named() {
        Object found = named[next++];
        if (found instanceof Class<?> type) return type;
        String name = (String) found;
        throw Annotations.notPresent(name.startsWith("[") ? name.substring(name.indexOf('L') + 1, name.length() - 1) : name);
    }

    private Type array() {
        int element = at;
        while (text.charAt(element) == '[') element++;
        int end = element + 1;
        char c = text.charAt(element);
        if (c == 'L') while (";<.".indexOf(text.charAt(end - 1)) < 0) end++;
        if (c != 'T' && (c != 'L' || text.charAt(end - 1) == ';')) {
            at = end;
            return named();
        }
        return new ArrayOf(type());
    }

    private Type object() {
        Class<?> raw = named();
        Type outer = null;
        while (true) {
            while (";<.".indexOf(text.charAt(at)) < 0) at++;
            Type[] given = NONE;
            if (text.charAt(at) == '<') {
                at++;
                given = until('>');
            }
            Type type = given.length == 0 && !(outer instanceof ParameterizedType) ? raw : new Parameterized(raw, outer instanceof ParameterizedType ? outer : raw.getDeclaringClass(), given);
            if (text.charAt(at++) == ';') return type;
            outer = type;
            raw = named();
        }
    }

    private Type argument() {
        switch (text.charAt(at)) {
            case '*':
                at++;
                return new Wildcard(OBJECT, NONE);
            case '+':
                at++;
                return new Wildcard(new Type[] {type()}, NONE);
            case '-':
                at++;
                return new Wildcard(OBJECT, new Type[] {type()});
            default:
                return type();
        }
    }

    // Variables

    private Type variable(String name) {
        for (GenericDeclaration in = where; in != null; in = around(in)) {
            Object[] its = signature(in);
            if (its == null) continue;
            for (TypeVariable<?> one : variables(in, (String) its[0])) if (one.getName().equals(name)) return one;
        }
        throw new TypeNotPresentException(name, null);
    }

    private static GenericDeclaration around(GenericDeclaration of) {
        if (!(of instanceof Class<?> type)) return ((Executable) of).getDeclaringClass();
        return Members.enclosing(type) instanceof Executable executable ? executable : type.getEnclosingClass();
    }

    private static TypeVariable<?>[] variables(GenericDeclaration of, String text) {
        List<TypeVariable<?>> all = new ArrayList<>();
        if (text.startsWith("<")) {
            for (int at = 1; text.charAt(at) != '>';) {
                int colon = text.indexOf(':', at);
                all.add(new Variable<>(of, text.substring(at, colon), all.size()));
                at = colon;
                while (text.charAt(at) == ':') if (text.charAt(++at) != ':') at = after(text, at);
            }
        }
        return all.toArray(new TypeVariable<?>[0]);
    }

    /** Where the type ends that starts there. */
    private static int after(String text, int at) {
        while (text.charAt(at) == '[') at++;
        char c = text.charAt(at++);
        if (c != 'L' && c != 'T') return at;
        for (int depth = 0;; at++) {
            c = text.charAt(at);
            if (c == '<') depth++;
            if (c == '>') depth--;
            if (c == ';' && depth == 0) return at + 1;
        }
    }

    private static String join(Type[] all, String between) {
        StringBuilder text = new StringBuilder();
        for (Type one : all) text.append(text.length() == 0 ? "" : between).append(one.getTypeName());
        return text.toString();
    }

    /** What {@code toGenericString} says, with nothing if there are none. */
    static String parametersOf(GenericDeclaration of) {
        StringBuilder text = new StringBuilder();
        for (TypeVariable<?> one : of.getTypeParameters()) {
            text.append(text.length() == 0 ? "<" : ",").append(one.getTypeName());
            Type[] bounds = one.getBounds();
            if (bounds.length != 1 || bounds[0] != Object.class) text.append(" extends ").append(join(bounds, " & "));
        }
        return text.append(text.length() == 0 ? "" : ">").toString();
    }

    /** From the parameters on. */
    static String signatureOf(Executable of) {
        Type[] given = of.getGenericParameterTypes();
        String text = "(" + join(given, ",");
        if (of.isVarArgs() && text.endsWith("[]")) text = text.substring(0, text.length() - 2) + "...";
        Type[] thrown = of.getGenericExceptionTypes();
        return text + ")" + (thrown.length == 0 ? "" : " throws " + join(thrown, ","));
    }

    // The types. The bounds of a variable can name it, so it reads them each time.

    private static final class Variable<D extends GenericDeclaration> implements TypeVariable<D> {
        private final D of;
        private final String name;
        private final int index;

        Variable(D of, String name, int index) {
            this.of = of;
            this.name = name;
            this.index = index;
        }

        @Override
        public Type[] getBounds() {
            return new GenericTypes(of, signature(of)).bounds(index);
        }

        @Override
        public D getGenericDeclaration() {
            return of;
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
            throw Members.stop("the annotations of a type parameter");
        }

        @Override
        public Annotation[] getAnnotations() {
            throw Members.stop("the annotations of a type parameter");
        }

        @Override
        public Annotation[] getDeclaredAnnotations() {
            throw Members.stop("the annotations of a type parameter");
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof Variable<?> other && of.equals(other.of) && name.equals(other.name);
        }

        @Override
        public int hashCode() {
            return of.hashCode() ^ name.hashCode();
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static final class Parameterized implements ParameterizedType {
        private final Class<?> raw;
        private final Type owner;
        private final Type[] given;

        Parameterized(Class<?> raw, Type owner, Type[] given) {
            this.raw = raw;
            this.owner = owner;
            this.given = given;
        }

        @Override
        public Type[] getActualTypeArguments() {
            return given.clone();
        }

        @Override
        public Type getRawType() {
            return raw;
        }

        @Override
        public Type getOwnerType() {
            return owner;
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof ParameterizedType other && raw.equals(other.getRawType()) && Objects.equals(owner, other.getOwnerType())
                && Arrays.equals(given, other.getActualTypeArguments());
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(given) ^ Objects.hashCode(owner) ^ raw.hashCode();
        }

        @Override
        public String toString() {
            String text = owner == null ? raw.getName() : owner.getTypeName() + "$" + raw.getSimpleName();
            return given.length == 0 ? text : text + "<" + join(given, ", ") + ">";
        }
    }

    private static final class ArrayOf implements GenericArrayType {
        private final Type component;

        ArrayOf(Type component) {
            this.component = component;
        }

        @Override
        public Type getGenericComponentType() {
            return component;
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof GenericArrayType other && component.equals(other.getGenericComponentType());
        }

        @Override
        public int hashCode() {
            return component.hashCode();
        }

        @Override
        public String toString() {
            return component.getTypeName() + "[]";
        }
    }

    private static final class Wildcard implements WildcardType {
        private final Type[] upper;
        private final Type[] lower;

        Wildcard(Type[] upper, Type[] lower) {
            this.upper = upper;
            this.lower = lower;
        }

        @Override
        public Type[] getUpperBounds() {
            return upper.clone();
        }

        @Override
        public Type[] getLowerBounds() {
            return lower.clone();
        }

        @Override
        public boolean equals(Object obj) {
            return obj instanceof WildcardType other && Arrays.equals(upper, other.getUpperBounds()) && Arrays.equals(lower, other.getLowerBounds());
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(lower) ^ Arrays.hashCode(upper);
        }

        @Override
        public String toString() {
            if (lower.length != 0) return "? super " + join(lower, " & ");
            return upper[0] == Object.class ? "?" : "? extends " + join(upper, " & ");
        }
    }
}
