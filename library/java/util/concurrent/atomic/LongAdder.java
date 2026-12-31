package java.util.concurrent.atomic;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;

public class LongAdder extends Striped64 implements Serializable {
    private static final long serialVersionUID = 1;

    private long value;

    public LongAdder() {}

    public void add(long x) {
        value += x;
    }

    public void increment() {
        add(1);
    }

    public void decrement() {
        add(-1);
    }

    public long sum() {
        return value;
    }

    public void reset() {
        value = 0;
    }

    public long sumThenReset() {
        long old = value;
        value = 0;
        return old;
    }

    public String toString() {
        return Long.toString(value);
    }

    public long longValue() {
        return value;
    }

    public int intValue() {
        return (int) value;
    }

    public float floatValue() {
        return value;
    }

    public double doubleValue() {
        return value;
    }

    private static class SerializationProxy implements Serializable {
        private static final long serialVersionUID = 1;

        private final long value;

        SerializationProxy(LongAdder of) {
            value = of.value;
        }

        private Object readResolve() {
            LongAdder made = new LongAdder();
            made.value = value;
            return made;
        }
    }

    private Object writeReplace() {
        return new SerializationProxy(this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Proxy required");
    }
}
