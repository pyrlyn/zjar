package java.util;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.io.StreamCorruptedException;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/** The generator that the documentation of Java defines, with the same numbers for each seed. */
public class Random implements RandomGenerator, Serializable {
    private static final long serialVersionUID = 3905348978240129619L;

    private long seed;
    private double nextNextGaussian;
    private boolean haveNextNextGaussian;

    public Random() {
        this((long) (Math.random() * (1L << 48)));
    }

    public Random(long seed) {
        if (getClass() == Random.class) this.seed = first(seed);
        else setSeed(seed);
    }

    private static long first(long seed) {
        return (seed ^ 0x5DEECE66DL) & (1L << 48) - 1;
    }

    public synchronized void setSeed(long seed) {
        this.seed = first(seed);
        haveNextNextGaussian = false;
    }

    protected int next(int bits) {
        seed = seed * 0x5DEECE66DL + 0xB & (1L << 48) - 1;
        return (int) (seed >>> 48 - bits);
    }

    public void nextBytes(byte[] bytes) {
        int number = 0;
        for (int i = 0; i < bytes.length; i++) {
            if ((i & 3) == 0) number = nextInt();
            bytes[i] = (byte) number;
            number >>= 8;
        }
    }

    public int nextInt() {
        return next(32);
    }

    public int nextInt(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
        int bits = next(31);
        if ((bound & bound - 1) == 0) return (int) (bound * (long) bits >> 31);
        int number;
        while (bits - (number = bits % bound) + (bound - 1) < 0) bits = next(31);
        return number;
    }

    public long nextLong() {
        return ((long) next(32) << 32) + next(32);
    }

    public boolean nextBoolean() {
        return next(1) != 0;
    }

    public float nextFloat() {
        return next(24) / (float) (1 << 24);
    }

    public double nextDouble() {
        return (((long) next(26) << 27) + next(27)) / (double) (1L << 53);
    }

    /** Two at a time, from a point in the circle. */
    public synchronized double nextGaussian() {
        if (haveNextNextGaussian) {
            haveNextNextGaussian = false;
            return nextNextGaussian;
        }
        double x, y, square;
        do {
            x = 2 * nextDouble() - 1;
            y = 2 * nextDouble() - 1;
            square = x * x + y * y;
        } while (square >= 1 || square == 0);
        double factor = StrictMath.sqrt(-2 * StrictMath.log(square) / square);
        nextNextGaussian = y * factor;
        haveNextNextGaussian = true;
        return x * factor;
    }

    // The streams do not call the methods for ranges that a subclass has.

    int between(int origin, int bound) {
        return RandomGenerator.super.nextInt(origin, bound);
    }

    long between(long origin, long bound) {
        return RandomGenerator.super.nextLong(origin, bound);
    }

    double between(double origin, double bound) {
        return RandomGenerator.super.nextDouble(origin, bound);
    }

    public IntStream ints(long streamSize) {
        return RandomNumbers.ints(this, streamSize);
    }

    public IntStream ints() {
        return RandomNumbers.ints(this, Long.MAX_VALUE);
    }

    public IntStream ints(long streamSize, int randomNumberOrigin, int randomNumberBound) {
        return RandomNumbers.ints(this, streamSize, randomNumberOrigin, randomNumberBound);
    }

    public IntStream ints(int randomNumberOrigin, int randomNumberBound) {
        return RandomNumbers.ints(this, Long.MAX_VALUE, randomNumberOrigin, randomNumberBound);
    }

    public LongStream longs(long streamSize) {
        return RandomNumbers.longs(this, streamSize);
    }

    public LongStream longs() {
        return RandomNumbers.longs(this, Long.MAX_VALUE);
    }

    public LongStream longs(long streamSize, long randomNumberOrigin, long randomNumberBound) {
        return RandomNumbers.longs(this, streamSize, randomNumberOrigin, randomNumberBound);
    }

    public LongStream longs(long randomNumberOrigin, long randomNumberBound) {
        return RandomNumbers.longs(this, Long.MAX_VALUE, randomNumberOrigin, randomNumberBound);
    }

    public DoubleStream doubles(long streamSize) {
        return RandomNumbers.doubles(this, streamSize);
    }

    public DoubleStream doubles() {
        return RandomNumbers.doubles(this, Long.MAX_VALUE);
    }

    public DoubleStream doubles(long streamSize, double randomNumberOrigin, double randomNumberBound) {
        return RandomNumbers.doubles(this, streamSize, randomNumberOrigin, randomNumberBound);
    }

    public DoubleStream doubles(double randomNumberOrigin, double randomNumberBound) {
        return RandomNumbers.doubles(this, Long.MAX_VALUE, randomNumberOrigin, randomNumberBound);
    }

    private synchronized void writeObject(ObjectOutputStream s) throws IOException {
        if (this instanceof ThreadLocalRandom) {
            // That one has its seed elsewhere.
            s.putFields();
            s.writeFields();
            return;
        }
        s.defaultWriteObject();
    }

    private void readObject(ObjectInputStream s) throws IOException, ClassNotFoundException {
        s.defaultReadObject();
        if (seed < 0) throw new StreamCorruptedException("Random: invalid seed");
    }
}
