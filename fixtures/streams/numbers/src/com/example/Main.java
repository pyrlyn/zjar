package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.DoubleSummaryStatistics;
import java.util.IntSummaryStatistics;
import java.util.LongSummaryStatistics;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.stream.BaseStream;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;

/** The streams of int, long and double. */
public class Main {
    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static void known(BaseStream<?, ?> stream) {
        Spliterator<?> s = stream.spliterator();
        System.out.print(Integer.toHexString(s.characteristics()) + " " + s.estimateSize() + "; ");
    }

    static void ints() {
        System.out.println(Arrays.toString(IntStream.of(5, 3, 5, 1).sorted().toArray()) + Arrays.toString(IntStream.of(5, 3, 5, 1).distinct().toArray()));
        System.out.println(IntStream.range(0, 6).map(i -> i * i).filter(i -> i % 2 == 0).boxed().toList());
        System.out.println(IntStream.range(3, 3).max() + " " + IntStream.range(5, 1).count() + " " + IntStream.rangeClosed(5, 5).sum() + " " + IntStream.rangeClosed(6, 5).average());
        System.out.println(IntStream.rangeClosed(Integer.MAX_VALUE - 2, Integer.MAX_VALUE).boxed().toList() + " " + IntStream.rangeClosed(Integer.MIN_VALUE, Integer.MAX_VALUE).count());
        System.out.println(IntStream.of(Integer.MAX_VALUE, 1).sum() + " " + IntStream.of(Integer.MAX_VALUE, 1).average() + " " + IntStream.of(Integer.MAX_VALUE, 1).asLongStream().sum());
        System.out.println(IntStream.of(1, 2, 3, 4).reduce(1, (a, b) -> a * b) + " " + IntStream.of(4, 3).reduce((a, b) -> a - b) + " " + IntStream.empty().reduce((a, b) -> a));
        System.out.println(IntStream.of(7, 8).mapToObj(Integer::toBinaryString).toList() + " " + IntStream.of(7).mapToLong(i -> i * 10_000_000_000L).sum() + " " + IntStream.of(7).mapToDouble(i -> i / 2.0).sum());
        System.out.println(IntStream.iterate(1, i -> i * 2).limit(10).skip(8).boxed().toList() + " " + IntStream.iterate(1, i -> i < 20, i -> i * 3).sum());
        System.out.println(IntStream.of(1, 2, 9, 1).takeWhile(i -> i < 5).count() + " " + IntStream.of(1, 2, 9, 1).dropWhile(i -> i < 5).boxed().toList());
        System.out.println(IntStream.of(1, 2).flatMap(i -> IntStream.range(0, i)).boxed().toList() + " " + IntStream.of(1, 2).mapMulti((i, out) -> { out.accept(i); out.accept(-i); }).boxed().toList());
        System.out.println(IntStream.concat(IntStream.of(1), IntStream.range(5, 7)).<ArrayList<Integer>>collect(ArrayList::new, ArrayList::add, ArrayList::addAll));
        System.out.println(IntStream.of(1, 2).anyMatch(i -> i == 2) + " " + IntStream.of(1, 2).allMatch(i -> i == 2) + " " + IntStream.of(1, 2).noneMatch(i -> i == 2) + " " + IntStream.of(4, 2).findFirst() + IntStream.empty().findAny());
        IntSummaryStatistics all = IntStream.of(4, -2, 9).summaryStatistics();
        System.out.println(all + " " + new IntSummaryStatistics());
        all.combine(IntStream.of(100).summaryStatistics());
        System.out.println(all.getMax() + " " + all.getMin() + " " + all.getSum() + " " + all.getCount() + " " + all.getAverage());
        System.out.println(IntStream.builder().add(3).add(4).build().sum() + " " + IntStream.generate(() -> 5).limit(3).sum());
        PrimitiveIterator.OfInt it = IntStream.of(1, 2, 3).filter(i -> i != 2).iterator();
        System.out.print(it.nextInt() + " " + it.next() + " " + it.hasNext() + " ");
        fails(it::nextInt);
        IntStream.of(3, 1, 2).peek(i -> System.out.print("p" + i + " ")).sorted().forEachOrdered(i -> System.out.print(i + " "));
        System.out.println();
    }

    static void longs() {
        System.out.println(LongStream.rangeClosed(1, 20).reduce(1, (a, b) -> a * b) + " " + LongStream.range(-2, 2).boxed().toList() + " " + LongStream.of(3, 1).sorted().boxed().toList());
        System.out.println(LongStream.rangeClosed(Long.MAX_VALUE - 1, Long.MAX_VALUE).boxed().toList() + " " + LongStream.range(Long.MIN_VALUE, Long.MIN_VALUE + 2).max());
        System.out.println(LongStream.rangeClosed(Long.MIN_VALUE, Long.MAX_VALUE).limit(2).boxed().toList() + " " + LongStream.rangeClosed(Long.MIN_VALUE, Long.MAX_VALUE).skip(1).findFirst());
        System.out.println(LongStream.of(1, 2, 3).summaryStatistics() + " " + LongStream.of(1, 2).average() + " " + LongStream.empty().min() + new LongSummaryStatistics());
        System.out.println(LongStream.of(1, 2, 3).mapToInt(i -> (int) i).sum() + " " + LongStream.of(1, 2, 3).asDoubleStream().sum() + " " + LongStream.of(1, 2).mapToObj(Long::toString).toList() + LongStream.of(4).mapToDouble(i -> i / 8d).max());
        System.out.println(LongStream.iterate(5, i -> i - 1).takeWhile(i -> i > 2).distinct().boxed().toList() + " " + LongStream.of(1, 2).flatMap(i -> LongStream.of(i, i)).count() + LongStream.concat(LongStream.of(1), LongStream.of(2)).max());
        System.out.println(Arrays.toString(LongStream.of(3, 4, 5).skip(1).map(i -> -i).toArray()) + LongStream.of(1).anyMatch(i -> i > 0) + LongStream.of(8, 9).findFirst());
    }

    static void doubles() {
        System.out.println(DoubleStream.of(0.1, 0.2, 0.3, 0.4, 0.5, 0.6).sum() + " " + DoubleStream.generate(() -> 0.1).limit(10).sum() + " " + DoubleStream.of(1e100, 1, -1e100).sum());
        System.out.println(DoubleStream.of(1, Double.NaN, 3).max() + " " + DoubleStream.of(-0.0, 0.0).min() + " " + DoubleStream.of(Double.POSITIVE_INFINITY, 1).sum() + " " + DoubleStream.of(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY).sum()
                + " " + DoubleStream.of(-0.0).sum() + " " + DoubleStream.empty().sum() + " " + DoubleStream.empty().average());
        System.out.println(Arrays.toString(DoubleStream.of(2.5, Double.NaN, -0.0, 0.0, -1).sorted().toArray()) + DoubleStream.of(0.0, -0.0, 0.0, Double.NaN, Double.NaN).distinct().boxed().toList());
        System.out.println(DoubleStream.of(1.5, 2.5).summaryStatistics() + " " + new DoubleSummaryStatistics() + " " + DoubleStream.of(1.5, 2).average());
        System.out.println(DoubleStream.of(1.5, 2.5).mapToInt(d -> (int) d).sum() + " " + DoubleStream.of(1.5).mapToLong(Math::round).sum() + " " + DoubleStream.of(1.5).mapToObj(d -> "<" + d + ">").toList());
        System.out.println(DoubleStream.iterate(1, d -> d > 0.1, d -> d / 2).boxed().toList() + " " + DoubleStream.of(3, 4).reduce(1, (a, b) -> a / b) + " " + DoubleStream.of(1, 2, 3).skip(1).limit(1).findFirst());
        System.out.println(DoubleStream.concat(DoubleStream.of(1), DoubleStream.of(2)).map(Math::sqrt).boxed().toList() + " " + DoubleStream.of(1, 2).flatMap(d -> DoubleStream.of(d, d / 2)).sum());
    }

    static void sizes() {
        known(IntStream.of(1, 2));
        known(IntStream.range(0, 5));
        known(IntStream.range(0, 5).sorted());
        known(IntStream.range(0, 5).map(i -> i));
        known(IntStream.range(0, 5).boxed());
        known(IntStream.range(0, 5).asLongStream());
        known(IntStream.range(0, 5).asDoubleStream());
        known(IntStream.range(0, 5).limit(2));
        known(IntStream.of(1, 2).distinct());
        known(IntStream.empty());
        System.out.println();
        known(LongStream.range(0, 5));
        known(LongStream.range(5, 5));
        known(LongStream.rangeClosed(1, 5).asDoubleStream());
        known(LongStream.rangeClosed(Long.MIN_VALUE, Long.MAX_VALUE));
        known(LongStream.rangeClosed(0, Long.MAX_VALUE));
        known(LongStream.iterate(1, i -> i));
        known(DoubleStream.of(1, 2).sorted());
        known(DoubleStream.iterate(1, d -> d));
        known(DoubleStream.generate(() -> 1));
        known(DoubleStream.builder().add(1).build());
        System.out.println();
        Spliterator.OfInt rest = IntStream.range(0, 10).spliterator();
        Spliterator.OfInt part = rest.trySplit();
        part.forEachRemaining((int i) -> System.out.print(i + " "));
        System.out.print("| " + part.estimateSize() + " " + rest.estimateSize() + " | ");
        rest.tryAdvance((int i) -> System.out.print(i + " | "));
        rest.forEachRemaining((Integer i) -> System.out.print(i + " "));
        System.out.println(rest.trySplit() + " " + rest.getComparator());
    }

    static void wrong() {
        IntStream used = IntStream.of(1);
        used.sum();
        fails(used::sum);
        fails(() -> IntStream.of(1).limit(-1));
        fails(() -> IntStream.of(1).map(null));
        fails(() -> IntStream.of((int[]) null));
        fails(() -> IntStream.of(0).map(i -> 1 / i).sum());
        fails(() -> LongStream.of(1).skip(-2));
        fails(() -> DoubleStream.iterate(1, null));
        fails(() -> { IntStream.Builder b = IntStream.builder(); b.build(); b.accept(1); });
    }

    public static void main(String[] args) {
        ints();
        longs();
        doubles();
        sizes();
        wrong();
    }
}
