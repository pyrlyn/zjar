package java.util;

import java.util.function.DoubleConsumer;

/** The sum is that of Kahan, "Further remarks on reducing truncation errors" (1965). */
public class DoubleSummaryStatistics implements DoubleConsumer {
    private long count;
    private double sum;
    /** How much the sum has too much. */
    private double excess;
    /** Tells the infinite results, which make a NaN of the other sum. */
    private double plainSum;
    private double min = Double.POSITIVE_INFINITY;
    private double max = Double.NEGATIVE_INFINITY;

    public DoubleSummaryStatistics() {}

    public DoubleSummaryStatistics(long count, double min, double max, double sum) throws IllegalArgumentException {
        if (count < 0) throw new IllegalArgumentException("Negative count value");
        if (count == 0) return;
        if (min > max) throw new IllegalArgumentException("Minimum greater than maximum");
        boolean none = Double.isNaN(min);
        if (none != Double.isNaN(max) || none != Double.isNaN(sum)) throw new IllegalArgumentException("Some, not all, of the minimum, maximum, or sum is NaN");
        this.count = count;
        this.sum = sum;
        plainSum = sum;
        this.min = min;
        this.max = max;
    }

    public void accept(double value) {
        count++;
        plainSum += value;
        add(value);
        min = Math.min(min, value);
        max = Math.max(max, value);
    }

    public void combine(DoubleSummaryStatistics other) {
        count += other.count;
        plainSum += other.plainSum;
        add(other.sum);
        add(-other.excess);
        min = Math.min(min, other.min);
        max = Math.max(max, other.max);
    }

    private void add(double value) {
        double wanted = value - excess;
        double next = sum + wanted;
        excess = next - sum - wanted;
        sum = next;
    }

    public final long getCount() {
        return count;
    }

    public final double getSum() {
        double exact = sum - excess;
        return Double.isNaN(exact) && Double.isInfinite(plainSum) ? plainSum : exact;
    }

    public final double getMin() {
        return min;
    }

    public final double getMax() {
        return max;
    }

    public final double getAverage() {
        return count > 0 ? getSum() / count : 0.0;
    }

    public String toString() {
        return String.format("%s{count=%d, sum=%f, min=%f, average=%f, max=%f}", getClass().getSimpleName(), getCount(), getSum(), getMin(), getAverage(), getMax());
    }
}
