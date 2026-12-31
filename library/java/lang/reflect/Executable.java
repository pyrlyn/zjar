package java.lang.reflect;

import java.lang.annotation.Annotation;

public abstract sealed class Executable extends AccessibleObject implements Member, GenericDeclaration permits Constructor, Method {
    final Class<?> declaring;
    final String name;
    final int modifiers;
    final Class<?>[] parameters;
    final Class<?>[] exceptions;
    /** For {@link Members#call}. Below zero for one that can only be looked at. */
    final int number;
    /** For each parameter its modifiers, a space and its name, if the class file says them. */
    private final String[] named;

    @SuppressWarnings("deprecation")
    Executable(Class<?> declaring, String name, int modifiers, Class<?>[] parameters, Class<?>[] exceptions, int number, String[] named) {
        this.declaring = declaring;
        this.name = name;
        this.modifiers = modifiers;
        this.parameters = parameters;
        this.exceptions = exceptions;
        this.number = number;
        this.named = named;
    }

    public abstract Class<?> getDeclaringClass();

    public abstract String getName();

    public abstract int getModifiers();

    public abstract Class<?>[] getParameterTypes();

    public int getParameterCount() {
        return parameters.length;
    }

    public abstract Class<?>[] getExceptionTypes();

    public boolean isVarArgs() {
        return (modifiers & Modifier.TRANSIENT) != 0;
    }

    public boolean isSynthetic() {
        return (modifiers & Members.SYNTHETIC) != 0;
    }

    public Parameter[] getParameters() {
        Parameter[] all = new Parameter[parameters.length];
        boolean has = named != null && named.length == all.length;
        for (int i = 0; i < all.length; i++) {
            int space = has ? named[i].indexOf(' ') : 0;
            all[i] = has
                ? new Parameter(named[i].substring(space + 1), Integer.parseInt(named[i].substring(0, space)), this, i, true)
                : new Parameter("arg" + i, 0, this, i, false);
        }
        return all;
    }

    /** What Java's {@code toString} says from the parameters on. */
    String signature() {
        StringBuilder text = new StringBuilder("(");
        for (int i = 0; i < parameters.length; i++) text.append(i == 0 ? "" : ",").append(parameters[i].getTypeName());
        text.append(')');
        for (int i = 0; i < exceptions.length; i++) text.append(i == 0 ? " throws " : ",").append(exceptions[i].getTypeName());
        return text.toString();
    }

    /** With a primitive value as what the parameter takes. */
    Object[] checked(Object[] args) {
        if ((args == null ? 0 : args.length) != parameters.length) throw new IllegalArgumentException("wrong number of arguments");
        Object[] all = new Object[parameters.length];
        for (int i = 0; i < all.length; i++) {
            Class<?> type = parameters[i];
            all[i] = args[i];
            if (type.isPrimitive()) {
                if (args[i] == null) throw new IllegalArgumentException();
                all[i] = Members.widen(type, args[i]);
                if (all[i] == null) throw new IllegalArgumentException("argument type mismatch");
            } else if (args[i] != null && !type.isInstance(args[i])) {
                throw new IllegalArgumentException("argument type mismatch");
            }
        }
        return all;
    }

    /** Among what the class file declares. */
    int index() {
        return number < 0 ? ~number : number;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
        return (T) Annotations.declared(declaring, index(), annotationClass);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T[] getAnnotationsByType(Class<T> annotationClass) {
        return (T[]) Annotations.byType(declaring, index(), annotationClass);
    }

    @Override
    public Annotation[] getDeclaredAnnotations() {
        return Annotations.declared(declaring, index());
    }

    public abstract Annotation[][] getParameterAnnotations();

    public abstract TypeVariable<?>[] getTypeParameters();

    public abstract String toGenericString();

    public Type[] getGenericParameterTypes() {
        return GenericTypes.parameterTypes(this);
    }

    public Type[] getGenericExceptionTypes() {
        return GenericTypes.exceptions(this);
    }

    /** The signature does not count the parameters that the source does not have. */
    Type genericParameter(int index) {
        Type[] all = getGenericParameterTypes();
        if (all.length == parameters.length) return all[index];
        int at = 0;
        Parameter[] known = getParameters();
        for (Parameter one : known) if (!one.isSynthetic() && !one.isImplicit()) at++;
        if (at != all.length || known[index].isSynthetic() || known[index].isImplicit()) return parameters[index];
        at = 0;
        for (int i = 0; i < index; i++) if (!known[i].isSynthetic() && !known[i].isImplicit()) at++;
        return all[at];
    }
}
