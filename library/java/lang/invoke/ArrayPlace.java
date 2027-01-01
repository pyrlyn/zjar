package java.lang.invoke;

import java.lang.reflect.Array;
import java.lang.reflect.Linked;

/** The elements of arrays. */
final class ArrayPlace implements VarHandle.Place {
    private final Class<?> element;

    ArrayPlace(Class<?> element) {
        this.element = element;
    }

    @Override
    public void check(Object[] args, boolean isPlain, boolean writes) {
        Object array = args[0];
        if (array == null) throw new NullPointerException((!isPlain ? "Cannot read the array length" : (writes ? "Cannot store to " : "Cannot load from ") + MethodHandles.kind(element) + " array") + " because \"array\" is null");
        MethodHandles.checkIndex(array, (int) args[1]);
        if (isPlain || !writes || element.isPrimitive()) return;
        Object value = args[args.length - 1];
        if (value != null && !array.getClass().getComponentType().isInstance(value)) throw new ArrayStoreException();
    }

    @Override
    public Object read(Object[] args) {
        return Array.get(args[0], (int) args[1]);
    }

    @Override
    public void write(Object[] args, Object value) {
        Linked.store(args[0], (int) args[1], value);
    }
}
