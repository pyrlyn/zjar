package java.util;

import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;
import java.util.random.RandomGenerator;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.StreamSupport;

/** The numbers of a generator that are left for a stream or a part of it. Each is made when it is wanted. */
abstract class RandomNumbers {
    final RandomGenerator from;
    long left;

    RandomNumbers(RandomGenerator from, long left) {
        if (left < 0) throw new IllegalArgumentException("size must be non-negative");
        this.from = from;
        this.left = left;
    }

    static IntStream ints(RandomGenerator from, long size) {
        return StreamSupport.intStream(new Ints(from, size, 0, 0), false);
    }

    static IntStream ints(RandomGenerator from, long size, int origin, int bound) {
        Ints numbers = new Ints(from, size, origin, bound);
        check(origin < bound);
        return StreamSupport.intStream(numbers, false);
    }

    static LongStream longs(RandomGenerator from, long size) {
        return StreamSupport.longStream(new Longs(from, size, 0, 0), false);
    }

    static LongStream longs(RandomGenerator from, long size, long origin, long bound) {
        Longs numbers = new Longs(from, size, origin, bound);
        check(origin < bound);
        return StreamSupport.longStream(numbers, false);
    }

    static DoubleStream doubles(RandomGenerator from, long size) {
        return StreamSupport.doubleStream(new Doubles(from, size, 0, 0), false);
    }

    static DoubleStream doubles(RandomGenerator from, long size, double origin, double bound) {
        Doubles numbers = new Doubles(from, size, origin, bound);
        check(origin < bound && bound - origin < Double.POSITIVE_INFINITY);
        return StreamSupport.doubleStream(numbers, false);
    }

    private static void check(boolean inOrder) {
        if (!inOrder) throw new IllegalArgumentException("bound must be greater than origin");
    }

    public final long estimateSize() {
        return left;
    }

    public final int characteristics() {
        return Spliterator.SIZED | Spliterator.SUBSIZED | Spliterator.NONNULL | Spliterator.IMMUTABLE;
    }

    /** Takes the first half away and gives its size. */
    final long half() {
        long half = left >>> 1;
        left -= half;
        return half;
    }

    /** Whether there is one more, which it takes away. */
    final boolean take(Object action) {
        Objects.requireNonNull(action);
        if (left == 0) return false;
        left--;
        return true;
    }

    /** Takes all away and gives how many there were. */
    final long takeAll(Object action) {
        Objects.requireNonNull(action);
        long all = left;
        left = 0;
        return all;
    }

    /** Of all numbers when the range is empty. */
    private static final class Ints extends RandomNumbers implements Spliterator.OfInt {
        private final int origin;
        private final int bound;

        Ints(RandomGenerator from, long left, int origin, int bound) {
            super(from, left);
            this.origin = origin;
            this.bound = bound;
        }

        public Spliterator.OfInt trySplit() {
            long half = half();
            return half == 0 ? null : new Ints(from, half, origin, bound);
        }

        private int next() {
            if (origin >= bound) return from.nextInt();
            return from instanceof Random ? ((Random) from).between(origin, bound) : from.nextInt(origin, bound);
        }

        public boolean tryAdvance(IntConsumer action) {
            if (!take(action)) return false;
            action.accept(next());
            return true;
        }

        public void forEachRemaining(IntConsumer action) {
            for (long count = takeAll(action); count > 0; count--) action.accept(next());
        }
    }

    private static final class Longs extends RandomNumbers implements Spliterator.OfLong {
        private final long origin;
        private final long bound;

        Longs(RandomGenerator from, long left, long origin, long bound) {
            super(from, left);
            this.origin = origin;
            this.bound = bound;
        }

        public Spliterator.OfLong trySplit() {
            long half = half();
            return half == 0 ? null : new Longs(from, half, origin, bound);
        }

        private long next() {
            if (origin >= bound) return from.nextLong();
            return from instanceof Random ? ((Random) from).between(origin, bound) : from.nextLong(origin, bound);
        }

        public boolean tryAdvance(LongConsumer action) {
            if (!take(action)) return false;
            action.accept(next());
            return true;
        }

        public void forEachRemaining(LongConsumer action) {
            for (long count = takeAll(action); count > 0; count--) action.accept(next());
        }
    }

    private static final class Doubles extends RandomNumbers implements Spliterator.OfDouble {
        private final double origin;
        private final double bound;

        Doubles(RandomGenerator from, long left, double origin, double bound) {
            super(from, left);
            this.origin = origin;
            this.bound = bound;
        }

        public Spliterator.OfDouble trySplit() {
            long half = half();
            return half == 0 ? null : new Doubles(from, half, origin, bound);
        }

        private double next() {
            if (origin >= bound) return from.nextDouble();
            return from instanceof Random ? ((Random) from).between(origin, bound) : from.nextDouble(origin, bound);
        }

        public boolean tryAdvance(DoubleConsumer action) {
            if (!take(action)) return false;
            action.accept(next());
            return true;
        }

        public void forEachRemaining(DoubleConsumer action) {
            for (long count = takeAll(action); count > 0; count--) action.accept(next());
        }
    }
}
