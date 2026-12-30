package java.io;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What a stream of objects has for a Throwable. src/serial.zig gives and takes what it holds. */
final class Failures {
    static final ObjectStreamField[] FIELDS = {
        new ObjectStreamField("cause", Throwable.class),
        new ObjectStreamField("detailMessage", String.class),
        new ObjectStreamField("stackTrace", StackTraceElement[].class),
        new ObjectStreamField("suppressedExceptions", List.class),
    };

    /** Stands for the trace of an exception that never gets one. */
    private static final StackTraceElement[] UNTRACED = {new StackTraceElement("", "", null, Integer.MIN_VALUE)};

    private Failures() {
    }

    static void write(Throwable of, ObjectOutputStream to, String message, boolean computed, Throwable cause, boolean hasCause, StackTraceElement[] trace, boolean untraced, Throwable[] suppressed, boolean unsuppressing) throws IOException {
        ObjectOutputStream.PutField fields = to.putFields();
        fields.put("cause", hasCause ? cause : of);
        // Java has none that it makes only when asked.
        fields.put("detailMessage", computed ? null : message);
        fields.put("stackTrace", untraced ? UNTRACED : trace);
        fields.put("suppressedExceptions", unsuppressing ? null : suppressed.length == 0 ? Collections.emptyList() : to.listOf(of, suppressed));
        to.writeFields();
    }

    private static <T> T field(ObjectInputStream.GetField from, Throwable of, int index, Class<T> type) throws IOException {
        String name = FIELDS[index].getName();
        Object value = from.get(name, null);
        if (value == null || type.isInstance(value)) return type.cast(value);
        throw new ClassCastException("cannot assign instance of " + value.getClass().getName() + " to field java.lang.Throwable." + name + " of type " + type.getName() + " in instance of " + of.getClass().getName());
    }

    /** What `-refill` of Throwable takes. */
    static Object[] read(Throwable of, ObjectInputStream from) throws IOException, ClassNotFoundException {
        ObjectInputStream.GetField fields = from.readFields();
        Throwable cause = field(fields, of, 0, Throwable.class);
        String message = field(fields, of, 1, String.class);
        StackTraceElement[] trace = field(fields, of, 2, StackTraceElement[].class);
        List<?> list = field(fields, of, 3, List.class);
        from.checkFound();
        List<Throwable> suppressed = new ArrayList<>();
        if (list != null) {
            if (list.getClass().getClassLoader() != null) throw new StreamCorruptedException("List implementation not in base module.");
            for (Object one : list) {
                if (one == null) throw new NullPointerException("Cannot suppress a null exception.");
                if (one == of) throw new IllegalArgumentException("Self-suppression not permitted");
                suppressed.add((Throwable) one);
            }
        }
        boolean untraced = trace != null && trace.length == 1 && UNTRACED[0].equals(trace[0]);
        if (trace != null) {
            for (StackTraceElement one : trace) if (one == null) throw new NullPointerException("null StackTraceElement in serial stream. ");
        }
        return new Object[] {message, cause == of ? null : cause, cause != of, untraced || trace == null ? new StackTraceElement[0] : trace, untraced, suppressed.toArray(new Throwable[0]), list == null};
    }
}
