package java.lang.reflect;

import java.lang.annotation.Annotation;

public final class RecordComponent implements AnnotatedElement {
    private final Field field;
    private final Method accessor;

    RecordComponent(Field field, Method accessor) {
        this.field = field;
        this.accessor = accessor;
    }

    public String getName() {
        return field.getName();
    }

    public Class<?> getType() {
        return field.getType();
    }

    public Method getAccessor() {
        return accessor;
    }

    @Override
    public String toString() {
        return getType().getTypeName() + " " + getName();
    }

    public Class<?> getDeclaringRecord() {
        return field.getDeclaringClass();
    }

    public Type getGenericType() {
        return field.getGenericType();
    }

    public String getGenericSignature() {
        return GenericTypes.text(field.getDeclaringClass(), field.component() - Annotations.OF_COMPONENT);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends Annotation> T getAnnotation(Class<T> annotationClass) {
        return (T) Annotations.declared(field.getDeclaringClass(), field.component(), annotationClass);
    }

    @Override
    public Annotation[] getAnnotations() {
        return getDeclaredAnnotations();
    }

    @Override
    public Annotation[] getDeclaredAnnotations() {
        return Annotations.declared(field.getDeclaringClass(), field.component());
    }
}
