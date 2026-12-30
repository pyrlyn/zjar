package java.util;

import java.util.function.Consumer;
import java.util.random.RandomGenerator;
import java.util.random.RandomGenerator.SplittableGenerator;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import sun.security.provider.SystemRandom;

/** SplitMix64: a seed that grows by the same odd number, and mixers of its bits. */
public final class SplittableRandom implements RandomGenerator, SplittableGenerator {
    private static final long GOLDEN = 0x9E3779B97F4A7C15L;

    private long seed;
    private final long gamma;

    private SplittableRandom(long seed, long gamma) {
        this.seed = seed;
        this.gamma = gamma;
    }

    public SplittableRandom(long seed) {
        this(seed, GOLDEN);
    }

    public SplittableRandom() {
        this(seed(), GOLDEN);
    }

    private static long seed() {
        byte[] bytes = new byte[8];
        SystemRandom.fill(bytes);
        long seed = 0;
        for (byte b : bytes) seed = seed << 8 | b & 255;
        return seed;
    }

    private long next() {
        return seed += gamma;
    }

    private static long mix(long z, long first, long second) {
        z = (z ^ z >>> 30) * first;
        z = (z ^ z >>> 27) * second;
        return z ^ z >>> 31;
    }

    /** An odd number whose bits change often. */
    private static long mixGamma(long z) {
        z = (z ^ z >>> 33) * 0xFF51AFD7ED558CCDL;
        z = (z ^ z >>> 33) * 0xC4CEB9FE1A85EC53L;
        z = z ^ z >>> 33 | 1;
        return Long.bitCount(z ^ z >>> 1) < 24 ? z ^ 0xAAAAAAAAAAAAAAAAL : z;
    }

    public SplittableRandom split() {
        return new SplittableRandom(nextLong(), mixGamma(next()));
    }

    public SplittableRandom split(SplittableGenerator source) {
        return new SplittableRandom(source.nextLong(), mixGamma(source.nextLong()));
    }

    public int nextInt() {
        long z = next();
        z = (z ^ z >>> 33) * 0x62A9D9ED799705F5L;
        return (int) ((z ^ z >>> 28) * 0xCB24D0A5C88C35B3L >>> 32);
    }

    public long nextLong() {
        return mix(next(), 0xBF58476D1CE4E5B9L, 0x94D049BB133111EBL);
    }

    public void nextBytes(byte[] bytes) {
        SplittableGenerator.super.nextBytes(bytes);
    }

    public Stream<SplittableGenerator> splits() {
        return splits(Long.MAX_VALUE, this);
    }

    public Stream<SplittableGenerator> splits(long streamSize) {
        return splits(streamSize, this);
    }

    public Stream<SplittableGenerator> splits(SplittableGenerator source) {
        return splits(Long.MAX_VALUE, source);
    }

    public Stream<SplittableGenerator> splits(long streamSize, SplittableGenerator source) {
        Splits all = new Splits(this, streamSize, source);
        Objects.requireNonNull(source, "source should be non-null");
        return StreamSupport.stream(all, false);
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

    /** New generators, each made from the source when it is wanted. */
    private static final class Splits extends RandomNumbers implements Spliterator<SplittableGenerator> {
        private final SplittableGenerator source;

        Splits(RandomGenerator from, long left, SplittableGenerator source) {
            super(from, left);
            this.source = source;
        }

        public Spliterator<SplittableGenerator> trySplit() {
            long half = half();
            return half == 0 ? null : new Splits(from, half, source);
        }

        public boolean tryAdvance(Consumer<? super SplittableGenerator> action) {
            if (!take(action)) return false;
            action.accept(((SplittableGenerator) from).split(source));
            return true;
        }

        public void forEachRemaining(Consumer<? super SplittableGenerator> action) {
            for (long count = takeAll(action); count > 0; count--) action.accept(((SplittableGenerator) from).split(source));
        }
    }
}
