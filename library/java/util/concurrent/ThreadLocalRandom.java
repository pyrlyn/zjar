package java.util.concurrent;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamField;
import java.util.Random;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/** One is enough for all threads, as nobody can tell its numbers from others. */
public class ThreadLocalRandom extends Random {
    private static final long serialVersionUID = 1;

    private static final ObjectStreamField[] serialPersistentFields = {
        new ObjectStreamField("rnd", long.class),
        new ObjectStreamField("initialized", boolean.class),
    };

    private static final ThreadLocalRandom all = new ThreadLocalRandom();

    private final transient boolean made;

    private ThreadLocalRandom() {
        made = true;
    }

    public static ThreadLocalRandom current() {
        return all;
    }

    public void setSeed(long seed) {
        if (made) throw new UnsupportedOperationException();
        super.setSeed(seed);
    }

    protected int next(int bits) {
        return super.next(bits);
    }

    public boolean nextBoolean() {
        return super.nextBoolean();
    }

    public int nextInt() {
        return super.nextInt();
    }

    public int nextInt(int bound) {
        return super.nextInt(bound);
    }

    public int nextInt(int origin, int bound) {
        return super.nextInt(origin, bound);
    }

    public long nextLong() {
        return super.nextLong();
    }

    public long nextLong(long bound) {
        return super.nextLong(bound);
    }

    public long nextLong(long origin, long bound) {
        return super.nextLong(origin, bound);
    }

    public float nextFloat() {
        return super.nextFloat();
    }

    public float nextFloat(float bound) {
        return super.nextFloat(bound);
    }

    public float nextFloat(float origin, float bound) {
        return super.nextFloat(origin, bound);
    }

    public double nextDouble() {
        return super.nextDouble();
    }

    public double nextDouble(double bound) {
        return super.nextDouble(bound);
    }

    public double nextDouble(double origin, double bound) {
        return super.nextDouble(origin, bound);
    }

    public IntStream ints(long streamSize) {
        return super.ints(streamSize);
    }

    public IntStream ints() {
        return super.ints();
    }

    public IntStream ints(long streamSize, int randomNumberOrigin, int randomNumberBound) {
        return super.ints(streamSize, randomNumberOrigin, randomNumberBound);
    }

    public IntStream ints(int randomNumberOrigin, int randomNumberBound) {
        return super.ints(randomNumberOrigin, randomNumberBound);
    }

    public LongStream longs(long streamSize) {
        return super.longs(streamSize);
    }

    public LongStream longs() {
        return super.longs();
    }

    public LongStream longs(long streamSize, long randomNumberOrigin, long randomNumberBound) {
        return super.longs(streamSize, randomNumberOrigin, randomNumberBound);
    }

    public LongStream longs(long randomNumberOrigin, long randomNumberBound) {
        return super.longs(randomNumberOrigin, randomNumberBound);
    }

    public DoubleStream doubles(long streamSize) {
        return super.doubles(streamSize);
    }

    public DoubleStream doubles() {
        return super.doubles();
    }

    public DoubleStream doubles(long streamSize, double randomNumberOrigin, double randomNumberBound) {
        return super.doubles(streamSize, randomNumberOrigin, randomNumberBound);
    }

    public DoubleStream doubles(double randomNumberOrigin, double randomNumberBound) {
        return super.doubles(randomNumberOrigin, randomNumberBound);
    }

    private void writeObject(ObjectOutputStream s) throws IOException {
        ObjectOutputStream.PutField fields = s.putFields();
        fields.put("rnd", super.nextLong());
        fields.put("initialized", true);
        s.writeFields();
    }

    private Object readResolve() {
        return all;
    }
}
