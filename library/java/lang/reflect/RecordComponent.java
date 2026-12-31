package java.lang.reflect;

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
}
