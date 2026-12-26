package java.util;

import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

/** Those methods of Arrays that make streams. */
final class ArrayStreams {
    private static final int KNOWN = Spliterator.ORDERED | Spliterator.IMMUTABLE;

    private ArrayStreams() {}

    static <T> Spliterator<T> spliterator(T[] array) {
        return Spliterators.spliterator(array, KNOWN);
    }

    static <T> Spliterator<T> spliterator(T[] array, int startInclusive, int endExclusive) {
        return Spliterators.spliterator(array, startInclusive, endExclusive, KNOWN);
    }

    static <T> Stream<T> stream(T[] array) {
        return stream(array, 0, array.length);
    }

    static <T> Stream<T> stream(T[] array, int startInclusive, int endExclusive) {
        return StreamSupport.stream(spliterator(array, startInclusive, endExclusive), false);
    }

    static Spliterator.OfInt spliterator(int[] array) {
        return Spliterators.spliterator(array, KNOWN);
    }

    static Spliterator.OfInt spliterator(int[] array, int startInclusive, int endExclusive) {
        return Spliterators.spliterator(array, startInclusive, endExclusive, KNOWN);
    }

    static IntStream stream(int[] array) {
        return stream(array, 0, array.length);
    }

    static IntStream stream(int[] array, int startInclusive, int endExclusive) {
        return StreamSupport.intStream(spliterator(array, startInclusive, endExclusive), false);
    }

    static Spliterator.OfLong spliterator(long[] array) {
        return Spliterators.spliterator(array, KNOWN);
    }

    static Spliterator.OfLong spliterator(long[] array, int startInclusive, int endExclusive) {
        return Spliterators.spliterator(array, startInclusive, endExclusive, KNOWN);
    }

    static LongStream stream(long[] array) {
        return stream(array, 0, array.length);
    }

    static LongStream stream(long[] array, int startInclusive, int endExclusive) {
        return StreamSupport.longStream(spliterator(array, startInclusive, endExclusive), false);
    }

    static Spliterator.OfDouble spliterator(double[] array) {
        return Spliterators.spliterator(array, KNOWN);
    }

    static Spliterator.OfDouble spliterator(double[] array, int startInclusive, int endExclusive) {
        return Spliterators.spliterator(array, startInclusive, endExclusive, KNOWN);
    }

    static DoubleStream stream(double[] array) {
        return stream(array, 0, array.length);
    }

    static DoubleStream stream(double[] array, int startInclusive, int endExclusive) {
        return StreamSupport.doubleStream(spliterator(array, startInclusive, endExclusive), false);
    }
}
