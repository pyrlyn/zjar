package java.lang.reflect;

import java.lang.annotation.Annotation;

public final class Parameter implements AnnotatedElement {
    private final String name;
    private final int modifiers;
    private final Executable executable;
    private final int index;
    private final boolean present;

    Parameter(String name, int modifiers, Executable executable, int index, boolean present) {
        this.name = name;
        this.modifiers = modifiers;
        this.executable = executable;
        this.index = index;
        this.present = present;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Parameter other && other.executable.equals(executable) && other.index == index;
    }

    @Override
    public int hashCode() {
        return executable.hashCode() ^ index;
    }

    public boolean isNamePresent() {
        return present && !name.isEmpty();
    }

    @Override
    public String toString() {
        String type = getParameterizedType().getTypeName();
        if (isVarArgs()) type = type.substring(0, type.length() - 2) + "...";
        return Members.modifiers(modifiers & Modifier.parameterModifiers(), false) + type + " " + getName();
    }

    public Executable getDeclaringExecutable() {
        return executable;
    }

    public int getModifiers() {
        return modifiers;
    }

    public String getName() {
        return name.isEmpty() ? "arg" + index : name;
    }

    public Class<?> getType() {
        return executable.parameters[index];
    }

    public boolean isImplicit() {
        return (modifiers & 0x8000) != 0;
    }

    public boolean isSynthetic() {
        return (modifiers & Members.SYNTHETIC) != 0;
    }

    public boolean isVarArgs() {
        return executable.isVarArgs() && index == executable.parameters.length - 1;
    }

    public Type getParameterizedType() {
        return executable.genericParameter(index);
    }

    private Annotation[] annotations(Class<?> wanted) {
        Annotation[][] all = Annotations.ofParameters(executable, wanted);
        return index < all.length ? all[index] : new Annotation[0];
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
        if (annotationClass == null) throw new NullPointerException();
        return (T) Annotations.find(annotations(annotationClass), annotationClass);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T[] getAnnotationsByType(Class<T> annotationClass) {
        if (annotationClass == null) throw new NullPointerException();
        return (T[]) Annotations.repeated(annotations(annotationClass), annotationClass);
    }

    @Override
    public Annotation[] getDeclaredAnnotations() {
        return annotations(null);
    }

    @Override
    public <T extends Annotation> T getDeclaredAnnotation(Class<T> annotationClass) {
        return getAnnotation(annotationClass);
    }

    @Override
    public <T extends Annotation> T[] getDeclaredAnnotationsByType(Class<T> annotationClass) {
        return getAnnotationsByType(annotationClass);
    }

    @Override
    public Annotation[] getAnnotations() {
        return getDeclaredAnnotations();
    }
}
