package java.lang.invoke;

import java.lang.reflect.Linked;

/** A field. */
final class FieldPlace implements VarHandle.Place {
    private final Linked field;

    FieldPlace(Linked field) {
        this.field = field;
    }

    private Object target(Object[] args) {
        return field.isStatic() ? null : args[0];
    }

    @Override
    public void check(Object[] args, boolean isPlain, boolean writes) {
        if (!field.isStatic() && args[0] == null) throw new NullPointerException();
    }

    @Override
    public Object read(Object[] args) {
        return field.read(target(args));
    }

    @Override
    public void write(Object[] args, Object value) {
        field.write(target(args), value);
    }
}
