package java.util.concurrent.atomic;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.io.Serializable;

public class DoubleAdder extends Striped64 implements Serializable {
    private static final long serialVersionUID = 1;

    private double value;

    public DoubleAdder() {}

    public void add(double x) {
        value += x;
    }

    public double sum() {
        return value;
    }

    public void reset() {
        value = 0;
    }

    public double sumThenReset() {
        double old = value;
        value = 0;
        return old;
    }

    public String toString() {
        return Double.toString(value);
    }

    public long longValue() {
        return (long) value;
    }

    public int intValue() {
        return (int) value;
    }

    public float floatValue() {
        return (float) value;
    }

    public double doubleValue() {
        return value;
    }

    private static class SerializationProxy implements Serializable {
        private static final long serialVersionUID = 1;

        private final double value;

        SerializationProxy(DoubleAdder of) {
            value = of.value;
        }

        private Object readResolve() {
            DoubleAdder made = new DoubleAdder();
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
