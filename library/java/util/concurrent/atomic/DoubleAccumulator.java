package java.util.concurrent.atomic;

import java.io.Serializable;
import java.util.function.DoubleBinaryOperator;

public class DoubleAccumulator extends Striped64 implements Serializable {
    private static final long serialVersionUID = 1;

    private double value;

    private final DoubleBinaryOperator function;
    private final double identity;

    public DoubleAccumulator(DoubleBinaryOperator accumulatorFunction, double identity) {
        function = accumulatorFunction;
        this.identity = identity;
        value = identity;
    }

    public void accumulate(double x) {
        for (;;) {
            double old = value;
            double made = function.applyAsDouble(old, x);
            // The function can have lost the turn.
            if (Double.doubleToRawLongBits(value) == Double.doubleToRawLongBits(old)) {
                value = made;
                return;
            }
        }
    }

    public double get() {
        return value;
    }

    public void reset() {
        value = identity;
    }

    public double getThenReset() {
        double old = value;
        value = identity;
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
}
