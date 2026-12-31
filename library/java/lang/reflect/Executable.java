package java.lang.reflect;

public abstract class Executable extends AccessibleObject implements Member, GenericDeclaration {
    final Class<?> declaring;
    final String name;
    final int modifiers;
    final Class<?>[] parameters;
    final Class<?>[] exceptions;
    /** For {@link Members#call}. */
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
}
