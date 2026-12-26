package com.example;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** The collectors that fill a ConcurrentMap. */
public class Main {
    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static <T, A, R> R both(Collector<T, A, R> collector, List<T> first, List<T> second) {
        A one = collector.supplier().get();
        A two = collector.supplier().get();
        for (T value : first) collector.accumulator().accept(one, value);
        for (T value : second) collector.accumulator().accept(two, value);
        return collector.finisher().apply(collector.combiner().apply(one, two));
    }

    public static void main(String[] args) {
        List<String> words = List.of("one", "two", "three", "four", "five", "six");
        ConcurrentMap<Integer, List<String>> byLength = words.stream().collect(Collectors.groupingByConcurrent(String::length));
        System.out.println(byLength + " " + (byLength instanceof ConcurrentHashMap));
        System.out.println(words.stream().collect(Collectors.groupingByConcurrent(String::length, Collectors.counting())));
        System.out.println(words.parallelStream().collect(Collectors.groupingByConcurrent(w -> w.charAt(0), () -> new ConcurrentHashMap<>(64), Collectors.averagingInt(String::length))));
        System.out.println(words.stream().collect(Collectors.toConcurrentMap(w -> w, String::length)));
        System.out.println(words.stream().collect(Collectors.toConcurrentMap(String::length, w -> w, (a, b) -> a + "+" + b)));
        ConcurrentHashMap<Integer, String> last = words.stream().collect(Collectors.toConcurrentMap(String::length, w -> w, (a, b) -> b, ConcurrentHashMap::new));
        System.out.println(last);
        System.out.println(IntStream.range(0, 100).boxed().collect(Collectors.groupingByConcurrent(i -> i % 7, Collectors.summingInt(i -> i))));
        System.out.println(Collectors.groupingByConcurrent(String::length).characteristics() + " " + Collectors.groupingByConcurrent(String::length, Collectors.counting()).characteristics() + " " + Collectors.toConcurrentMap(w -> w, w -> w).characteristics());
        System.out.println(both(Collectors.<Integer, Integer>groupingByConcurrent(i -> i % 2), List.of(1, 2), List.of(3)));
        System.out.println(both(Collectors.toConcurrentMap((Integer i) -> i, i -> -i), List.of(1, 2), List.of(3)));
        fails(() -> both(Collectors.toConcurrentMap((Integer i) -> i, i -> -i), List.of(1, 2), List.of(2)));
        fails(() -> words.stream().collect(Collectors.toConcurrentMap(String::length, w -> w)));
        fails(() -> words.stream().collect(Collectors.toConcurrentMap(w -> w, w -> null)));
        fails(() -> words.stream().collect(Collectors.toConcurrentMap(w -> null, w -> w)));
        fails(() -> words.stream().collect(Collectors.groupingByConcurrent(w -> null)));
        fails(() -> Stream.of(1).collect(Collectors.groupingByConcurrent(i -> i, Collectors.reducing(null, (a, b) -> null))));
    }
}
