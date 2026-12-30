package java.lang.reflect;

import java.lang.annotation.Annotation;
import java.util.Arrays;

public final class Constructor<T> extends Executable {
    Constructor(Class<T> declaring, int modifiers, Class<?>[] parameters, Class<?>[] exceptions, int number, String[] named) {
        super(declaring, declaring.getName(), modifiers, parameters, exceptions, number, named);
    }

    @Override
    public void setAccessible(boolean flag) {
        if (flag) {
            if ((Object) declaring == Class.class) throw new SecurityException("Cannot make a java.lang.Class constructor accessible");
            Members.checkModule(Members.caller(), declaring);
        }
        open = flag;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Class<T> getDeclaringClass() {
        return (Class<T>) declaring;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int getModifiers() {
        return modifiers;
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

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Constructor<?> other && declaring == other.declaring && Arrays.equals(parameters, other.parameters);
    }

    @Override
    public int hashCode() {
        return name.hashCode();
    }

    @Override
    public String toString() {
        return Members.modifiers(modifiers & Modifier.constructorModifiers(), false) + declaring.getTypeName() + signature();
    }

    public T newInstance(Object... initargs) throws InstantiationException, IllegalAccessException, IllegalArgumentException, InvocationTargetException {
        return make(Members.caller(), initargs);
    }

    @SuppressWarnings("unchecked")
    T make(Class<?> caller, Object... args) throws InstantiationException, IllegalAccessException, InvocationTargetException {
        if (!open) Members.check(caller, declaring, declaring, modifiers);
        if ((declaring.getModifiers() & Members.ENUM) != 0) throw new IllegalArgumentException("Cannot reflectively create enum objects");
        if (Modifier.isAbstract(declaring.getModifiers())) throw new InstantiationException();
        Object[] all = checked(args);
        Members.initialize(declaring);
        try {
            return (T) Members.call(declaring, number, null, all);
        } catch (Throwable e) {
            throw new InvocationTargetException(e);
        }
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
    public TypeVariable<Constructor<T>>[] getTypeParameters() {
        return (TypeVariable<Constructor<T>>[]) GenericTypes.parameters(this);
    }

    @Override
    public String toGenericString() {
        String of = GenericTypes.parametersOf(this);
        return Members.modifiers(modifiers & Modifier.constructorModifiers(), false) + (of.isEmpty() ? "" : of + " ") + declaring.getTypeName() + GenericTypes.signatureOf(this);
    }
}
