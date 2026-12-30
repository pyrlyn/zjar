package java.util.random;

import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/** Without the ways to find other generators, and without `nextGaussian` and `nextExponential`. */
public interface RandomGenerator {
    long nextLong();

    default int nextInt() {
        return (int) (nextLong() >>> 32);
    }

    default boolean nextBoolean() {
        return nextInt() < 0;
    }

    default float nextFloat() {
        return (nextInt() >>> 8) / (float) (1 << 24);
    }

    default double nextDouble() {
        return (nextLong() >>> 11) / (double) (1L << 53);
    }

    default void nextBytes(byte[] bytes) {
        long number = 0;
        for (int i = 0; i < bytes.length; i++) {
            if ((i & 7) == 0) number = nextLong();
            bytes[i] = (byte) number;
            number >>>= 8;
        }
    }

    default int nextInt(int bound) {
        if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
        return between(this, 0, bound);
    }

    default int nextInt(int origin, int bound) {
        if (origin >= bound) throw notInOrder();
        return between(this, origin, bound);
    }

    default long nextLong(long bound) {
        if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
        return between(this, 0, bound);
    }

    default long nextLong(long origin, long bound) {
        if (origin >= bound) throw notInOrder();
        return between(this, origin, bound);
    }

    default float nextFloat(float bound) {
        if (!(bound > 0 && bound < Float.POSITIVE_INFINITY)) throw new IllegalArgumentException("bound must be finite and positive");
        // Adding -0.0 changes nothing.
        return between(this, -0.0f, bound);
    }

    default float nextFloat(float origin, float bound) {
        if (!(origin < bound && bound - origin < Float.POSITIVE_INFINITY)) throw notInOrder();
        return between(this, origin, bound);
    }

    default double nextDouble(double bound) {
        if (!(bound > 0 && bound < Double.POSITIVE_INFINITY)) throw new IllegalArgumentException("bound must be finite and positive");
        return between(this, -0.0, bound);
    }

    default double nextDouble(double origin, double bound) {
        if (!(origin < bound && bound - origin < Double.POSITIVE_INFINITY)) throw notInOrder();
        return between(this, origin, bound);
    }

    default IntStream ints() {
        return IntStream.generate(() -> nextInt());
    }

    default IntStream ints(long streamSize) {
        checkSize(streamSize);
        return ints().limit(streamSize);
    }

    default IntStream ints(int randomNumberOrigin, int randomNumberBound) {
        if (randomNumberOrigin >= randomNumberBound) throw notInOrder();
        return IntStream.generate(() -> nextInt(randomNumberOrigin, randomNumberBound));
    }

    default IntStream ints(long streamSize, int randomNumberOrigin, int randomNumberBound) {
        checkSize(streamSize);
        return ints(randomNumberOrigin, randomNumberBound).limit(streamSize);
    }

    default LongStream longs() {
        return LongStream.generate(() -> nextLong());
    }

    default LongStream longs(long streamSize) {
        checkSize(streamSize);
        return longs().limit(streamSize);
    }

    default LongStream longs(long randomNumberOrigin, long randomNumberBound) {
        if (randomNumberOrigin >= randomNumberBound) throw notInOrder();
        return LongStream.generate(() -> nextLong(randomNumberOrigin, randomNumberBound));
    }

    default LongStream longs(long streamSize, long randomNumberOrigin, long randomNumberBound) {
        checkSize(streamSize);
        return longs(randomNumberOrigin, randomNumberBound).limit(streamSize);
    }

    default DoubleStream doubles() {
        return DoubleStream.generate(() -> nextDouble());
    }

    default DoubleStream doubles(long streamSize) {
        checkSize(streamSize);
        return doubles().limit(streamSize);
    }

    default DoubleStream doubles(double randomNumberOrigin, double randomNumberBound) {
        if (!(randomNumberOrigin < randomNumberBound && randomNumberBound - randomNumberOrigin < Double.POSITIVE_INFINITY)) throw notInOrder();
        return DoubleStream.generate(() -> nextDouble(randomNumberOrigin, randomNumberBound));
    }

    default DoubleStream doubles(long streamSize, double randomNumberOrigin, double randomNumberBound) {
        checkSize(streamSize);
        return doubles(randomNumberOrigin, randomNumberBound).limit(streamSize);
    }

    private static void checkSize(long size) {
        if (size < 0) throw new IllegalArgumentException("size must be non-negative");
    }

    private static IllegalArgumentException notInOrder() {
        return new IllegalArgumentException("bound must be greater than origin");
    }

    private static int between(RandomGenerator from, int origin, int bound) {
        int number = from.nextInt(), count = bound - origin, last = count - 1;
        if ((count & last) == 0) return (number & last) + origin;
        if (count > 0) {
            // Again for a number after the last whole range.
            for (int u = number >>> 1; u + last - (number = u % count) < 0;) u = from.nextInt() >>> 1;
            return number + origin;
        }
        // Half of the numbers or more are in the range.
        while (number < origin || number >= bound) number = from.nextInt();
        return number;
    }

    private static long between(RandomGenerator from, long origin, long bound) {
        long number = from.nextLong(), count = bound - origin, last = count - 1;
        if ((count & last) == 0) return (number & last) + origin;
        if (count > 0) {
            for (long u = number >>> 1; u + last - (number = u % count) < 0;) u = from.nextLong() >>> 1;
            return number + origin;
        }
        while (number < origin || number >= bound) number = from.nextLong();
        return number;
    }

    /** What rounds up to the bound becomes the number before it, as Java finds it: right only above 0. */
    private static float between(RandomGenerator from, float origin, float bound) {
        float number = from.nextFloat() * (bound - origin) + origin;
        return number >= bound ? Float.intBitsToFloat(Float.floatToIntBits(bound) - 1) : number;
    }

    private static double between(RandomGenerator from, double origin, double bound) {
        double number = from.nextDouble() * (bound - origin) + origin;
        return number >= bound ? Math.nextAfter(bound, origin) : number;
    }

    default boolean isDeprecated() {
        return false;
    }

    interface StreamableGenerator extends RandomGenerator {
        Stream<RandomGenerator> rngs();

        default Stream<RandomGenerator> rngs(long streamSize) {
            checkSize(streamSize);
            return rngs().limit(streamSize);
        }
    }

    interface SplittableGenerator extends StreamableGenerator {
        SplittableGenerator split();

        SplittableGenerator split(SplittableGenerator source);

        default Stream<SplittableGenerator> splits() {
            return splits(this);
        }

        Stream<SplittableGenerator> splits(long streamSize);

        Stream<SplittableGenerator> splits(SplittableGenerator source);

        Stream<SplittableGenerator> splits(long streamSize, SplittableGenerator source);

        default Stream<RandomGenerator> rngs() {
            return splits().map(made -> made);
        }

        default Stream<RandomGenerator> rngs(long streamSize) {
            return splits(streamSize).map(made -> made);
        }
    }
}
