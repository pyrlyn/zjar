package java.lang.reflect;

import java.lang.annotation.Annotation;
import java.util.Arrays;

public final class Method extends Executable {
    private final Class<?> result;

    Method(Class<?> declaring, String name, int modifiers, Class<?>[] parameters, Class<?>[] exceptions, int number, String[] named, Class<?> result) {
        super(declaring, name, modifiers, parameters, exceptions, number, named);
        this.result = result;
    }

    @Override
    public void setAccessible(boolean flag) {
        if (flag) Members.checkModule(Members.caller(), declaring);
        open = flag;
    }

    @Override
    public Class<?> getDeclaringClass() {
        return declaring;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int getModifiers() {
        return modifiers;
    }

    public Class<?> getReturnType() {
        return result;
    }

    @Override
    public Class<?>[] getParameterTypes() {
        return parameters.clone();
    }

    @Override
    public int getParameterCount() {
        return super.getParameterCount();
    }

    @Override
    public Class<?>[] getExceptionTypes() {
        return exceptions.clone();
    }

    @Override
    public boolean isVarArgs() {
        return super.isVarArgs();
    }

    @Override
    public boolean isSynthetic() {
        return super.isSynthetic();
    }

    public boolean isBridge() {
        return (modifiers & Modifier.VOLATILE) != 0;
    }

    public boolean isDefault() {
        return (modifiers & (Modifier.ABSTRACT | Modifier.PUBLIC | Modifier.STATIC)) == Modifier.PUBLIC && declaring.isInterface();
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Method other && declaring == other.declaring && name.equals(other.name) && result == other.result
            && Arrays.equals(parameters, other.parameters);
    }

    @Override
    public int hashCode() {
        return declaring.getName().hashCode() ^ name.hashCode();
    }

    @Override
    public String toString() {
        String before = Members.modifiers(modifiers & Modifier.methodModifiers(), isDefault());
        return before + result.getTypeName() + " " + declaring.getTypeName() + "." + name + signature();
    }

    public Object invoke(Object obj, Object... args) throws IllegalAccessException, InvocationTargetException {
        Class<?> caller = Members.caller();
        boolean isStatic = Modifier.isStatic(modifiers);
        if (!open) Members.check(caller, declaring, isStatic ? null : obj.getClass(), modifiers);
        if (!isStatic && !declaring.isAssignableFrom(obj.getClass())) throw new IllegalArgumentException("object is not an instance of declaring class");
        Object[] all = checked(args);
        if (number < 0) throw uncalled();
        if (isStatic) Members.initialize(declaring);
        try {
            return Members.call(declaring, number, isStatic ? null : obj, all);
        } catch (Throwable e) {
            throw new InvocationTargetException(e);
        }
    }

    private InvocationTargetException uncalled() {
        boolean isHandle = declaring.getName().equals("java.lang.invoke.MethodHandle");
        if (!Modifier.isNative(modifiers) || !isHandle && !declaring.getName().equals("java.lang.invoke.VarHandle")) throw Members.stop("a call of " + this);
        return new InvocationTargetException(isHandle
            ? new UnsupportedOperationException("MethodHandle." + name + " cannot be invoked reflectively")
            : new UnsatisfiedLinkError("'" + result.getTypeName() + " " + declaring.getName() + "." + name + "(java.lang.Object[])'"));
    }

    @Override
    public Annotation[] getDeclaredAnnotations() {
        return super.getDeclaredAnnotations();
    }

    @Override
    public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
        return super.getAnnotation(annotationClass);
    }

    @Override
    public Annotation[][] getParameterAnnotations() {
        return Annotations.ofParameters(this, null);
    }

    @Override
    public Type[] getGenericParameterTypes() {
        return super.getGenericParameterTypes();
    }

    @Override
    public Type[] getGenericExceptionTypes() {
        return super.getGenericExceptionTypes();
    }

    @Override
    @SuppressWarnings("unchecked")
    public TypeVariable<Method>[] getTypeParameters() {
        return (TypeVariable<Method>[]) GenericTypes.parameters(this);
    }

    public Type getGenericReturnType() {
        return GenericTypes.result(this);
    }

    public Object getDefaultValue() {
        return Annotations.defaultValue(this);
    }

    @Override
    public String toGenericString() {
        String of = GenericTypes.parametersOf(this);
        return Members.modifiers(modifiers & Modifier.methodModifiers(), isDefault()) + (of.isEmpty() ? "" : of + " ") + getGenericReturnType().getTypeName() + " "
            + declaring.getTypeName() + "." + name + GenericTypes.signatureOf(this);
    }
}
