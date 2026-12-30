package java.io;

import java.lang.reflect.Array;

/**
 * All that an ObjectInputStream does to the objects in it. The cycle check (src/flow.zig) keeps
 * apart what happens below these methods: nothing there closes a circle, since the stream gives
 * no object that is not done to another one.
 */
final class Filler {
    private Filler() {
    }

    static Object create(Form form) {
        return form.create();
    }

    static Object record(Form form, Object[] values) {
        return form.record(values);
    }

    static void set(Form form, Object of, int field, Object value) {
        form.set(of, field, value);
    }

    static Object array(Class<?> component, int length) {
        return Array.newInstance(component, length);
    }

    static void store(Object[] all, int index, Object value) {
        all[index] = value;
    }

    static void read(Form form, Object of, ObjectInputStream from) throws IOException, ClassNotFoundException {
        form.read(of, from);
    }

    static void readNoData(Form form, Object of) throws ObjectStreamException {
        form.readNoData(of);
    }

    static Object resolve(Form form, Object of) throws ObjectStreamException {
        return form.resolve(of);
    }
}
