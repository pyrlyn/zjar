package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Spliterator;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** The operations of Stream: their results, and in which order an element goes through them. */
public class Main {
    static <T> T say(String what, T value) {
        System.out.println(what + " " + value);
        return value;
    }

    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static void known(Stream<?> stream) {
        Spliterator<?> s = stream.spliterator();
        System.out.println(Integer.toHexString(s.characteristics()) + " " + s.estimateSize() + " " + s.getExactSizeIfKnown());
    }

    static Stream<String> words() {
        return Stream.of("pear", "fig", "apple", "fig", "plum", "banana");
    }

    static void results() {
        say("filter", words().filter(w -> w.length() == 4).toList());
        say("map", words().map(String::length).toList());
        say("flatMap", words().limit(2).flatMap(w -> w.chars().mapToObj(c -> (char) c)).toList());
        say("flatMap null", words().flatMap(w -> w.length() == 3 ? null : Stream.of(w, w)).toList());
        say("mapMulti", words().<Integer>mapMulti((w, out) -> { for (int i = 3; i < w.length(); i++) out.accept(i); }).toList());
        say("distinct", words().distinct().toList());
        say("distinct null", Stream.of(null, "a", null, "a").distinct().toList());
        say("sorted", words().sorted().toList());
        say("sorted by", words().sorted(Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder())).toList());
        say("sorted distinct", words().sorted().distinct().toList());
        say("limit", words().limit(4).toList());
        say("skip", words().skip(4).toList());
        say("both", words().skip(1).limit(3).skip(1).toList());
        say("none", words().skip(10).toList());
        say("takeWhile", words().takeWhile(w -> !w.startsWith("a")).toList());
        say("dropWhile", words().dropWhile(w -> !w.startsWith("a")).toList());
        say("count", words().count() + " " + words().filter(w -> w.length() > 4).count());
        say("reduce", words().reduce("", (a, b) -> a + b.charAt(0)));
        say("reduce", words().reduce((a, b) -> b + "." + a) + " " + Stream.<String>empty().reduce((a, b) -> a));
        say("reduce", words().reduce(0, (n, w) -> n + w.length(), Integer::sum));
        say("min", words().min(Comparator.naturalOrder()) + " " + words().max(Comparator.comparing(String::length)));
        say("match", words().anyMatch("fig"::equals) + " " + words().allMatch("fig"::equals) + " " + words().noneMatch("fig"::equals));
        say("match none", Stream.of().anyMatch(x -> true) + " " + Stream.of().allMatch(x -> false) + " " + Stream.of().noneMatch(x -> true));
        say("find", words().findFirst() + " " + words().skip(3).findAny() + " " + Stream.empty().findFirst());
        say("collect", words().collect(StringBuilder::new, StringBuilder::append, StringBuilder::append));
        say("toArray", Arrays.toString(words().toArray()) + words().toArray(String[]::new).getClass());
        say("to numbers", words().mapToInt(String::length).sum() + " " + words().mapToLong(String::length).max() + " " + words().mapToDouble(String::length).average());
        say("flat numbers", words().flatMapToInt(String::chars).max() + " " + words().flatMapToLong(w -> w.chars().asLongStream()).min() + " "
                + words().flatMapToDouble(w -> w.chars().asDoubleStream()).sum());
        say("multi numbers", words().mapMultiToInt((w, out) -> { out.accept(w.length()); out.accept(1); }).sum() + " "
                + words().mapMultiToLong((w, out) -> out.accept(w.length())).sum() + " " + words().mapMultiToDouble((w, out) -> out.accept(0.5)).sum());
        say("parallel", words().parallel().isParallel() + " " + words().parallel().sequential().isParallel() + " " + words().parallel().map(w -> w + "!").toList());
        say("unordered", words().unordered().toList());
        words().parallel().forEachOrdered(w -> System.out.print(w + ";"));
        System.out.println();
    }

    /** What each operation is asked, and when. */
    static void order() {
        words().peek(w -> System.out.print("a" + w + " ")).filter(w -> w.length() < 5).peek(w -> System.out.print("b" + w + " ")).map(String::length).forEach(n -> System.out.print(n + " "));
        System.out.println();
        words().peek(w -> System.out.print("a" + w + " ")).sorted().peek(w -> System.out.print("b" + w + " ")).limit(2).forEach(w -> System.out.print("c" + w + " "));
        System.out.println();
        words().peek(w -> System.out.print("a" + w + " ")).limit(3).skip(1).forEach(w -> System.out.print("c" + w + " "));
        System.out.println();
        words().peek(w -> System.out.print("a" + w + " ")).takeWhile(w -> w.length() < 5).forEach(w -> System.out.print("c" + w + " "));
        System.out.println();
        words().peek(w -> System.out.print("a" + w + " ")).anyMatch(w -> w.length() == 3);
        System.out.println();
        Stream.of(1, 2, 3).flatMap(n -> Stream.of(n, n * 10, n * 100).peek(m -> System.out.print("i" + m + " "))).peek(m -> System.out.print("o" + m + " ")).limit(4).forEach(m -> {});
        System.out.println();
        Stream.of(1, 2, 3).flatMap(n -> Stream.of(n, n * 10).onClose(() -> System.out.print("closed" + n + " "))).filter(m -> m == 20).findFirst().ifPresent(System.out::println);
        // A known size needs no element.
        System.out.println(Stream.of(1, 2, 3).peek(m -> System.out.print("never")).map(m -> m + 1).skip(1).count());
        System.out.println(Stream.of(1, 2, 3).peek(m -> System.out.print("p" + m + " ")).filter(m -> true).count());
        System.out.println(Stream.of(1, 2, 3).peek(m -> System.out.print("s" + m + " ")).sorted(Comparator.reverseOrder()).toList());
        System.out.println(Stream.iterate(1, n -> { System.out.print("n" + n + " "); return n * 2; }).limit(4).toList());
        System.out.println(Stream.iterate(1, n -> n < 50, n -> n * 3).toList());
        int[] next = {0};
        System.out.println(Stream.generate(() -> next[0]++).skip(2).limit(3).toList() + " " + next[0]);
    }

    static void pulled() {
        Iterator<Integer> it = words().peek(w -> System.out.print("<" + w + ">")).filter(w -> w.length() != 3).map(String::length).iterator();
        System.out.println();
        while (it.hasNext()) System.out.print(it.next() + " ");
        System.out.println();
        fails(it::next);
        Iterator<Integer> flat = Stream.of(1, 2).flatMap(n -> Stream.of(n, -n)).iterator();
        System.out.println(flat.next() + " " + flat.next() + " " + flat.next() + " " + flat.next() + " " + flat.hasNext());
        Spliterator<String> s = words().sorted().spliterator();
        System.out.println(s.tryAdvance(System.out::println) + " " + s.estimateSize());
        s.forEachRemaining(w -> System.out.print(w + " "));
        System.out.println(s.tryAdvance(System.out::println));
        Spliterator<String> all = words().map(String::toUpperCase).spliterator();
        all.forEachRemaining(w -> System.out.print(w + " "));
        System.out.println(all.tryAdvance(System.out::println));
        // Endless, but only as much as is asked for.
        Iterator<Integer> endless = Stream.iterate(1, n -> n + 1).filter(n -> n % 3 == 0).iterator();
        System.out.println(endless.next() + " " + endless.next());
    }

    static void sizes() {
        known(words());
        known(words().map(String::length));
        known(words().filter(w -> true));
        known(words().sorted());
        known(words().sorted(Comparator.reverseOrder()));
        known(words().sorted().map(w -> w));
        known(words().distinct());
        known(words().sorted().distinct().peek(w -> {}));
        known(words().limit(2));
        known(words().skip(2));
        known(words().skip(9));
        known(words().unordered());
        known(words().flatMap(Stream::of));
        known(words().takeWhile(w -> true));
        known(Stream.empty());
        known(Stream.of(1));
        known(Stream.iterate(1, n -> n + 1));
        known(Stream.iterate(1, n -> n < 5, n -> n + 1));
        known(Stream.generate(() -> 1));
        known(Stream.concat(words(), words()));
        known(Stream.concat(words(), words().filter(w -> true)));
        known(Stream.builder().add(1).add(2).build());
        known(Stream.builder().build());
    }

    static void wrong() {
        Stream<String> used = words();
        used.map(String::length);
        fails(() -> used.map(String::length));
        fails(() -> used.forEach(System.out::println));
        fails(used::iterator);
        fails(() -> used.onClose(() -> {}));
        Stream<String> closed = words();
        closed.close();
        fails(closed::count);
        fails(() -> words().limit(-1));
        fails(() -> words().skip(-5));
        fails(() -> words().map(null));
        fails(() -> words().filter(null));
        fails(() -> words().forEach(null));
        fails(() -> words().sorted(null));
        fails(() -> Stream.of("a", null).findFirst().get().length());
        fails(() -> Stream.of(null, "a").findFirst());
        fails(() -> Stream.of("a", null).sorted().toList());
        fails(() -> Stream.of(new Object(), new Object()).sorted().toList());
        fails(() -> Stream.of("a", null).min(Comparator.naturalOrder()));
        fails(() -> words().toArray(Integer[]::new));
        fails(() -> words().toArray(n -> new String[n + 1]));
        fails(() -> words().map(w -> w.charAt(4)).toList());
        fails(() -> words().toList().add("x"));
        fails(() -> Stream.iterate(1, null));
        fails(() -> Stream.concat(null, words()));
        Stream.Builder<String> builder = Stream.builder();
        builder.add("one").accept("two");
        System.out.println(builder.build().toList());
        fails(() -> builder.add("three"));
        fails(builder::build);
        List<Integer> changing = new ArrayList<>(List.of(1, 2, 3));
        fails(() -> changing.stream().forEach(n -> changing.add(n)));
        System.out.println(changing);
        Stream<Integer> late = changing.stream();
        changing.add(7);
        System.out.println(late.toList());
    }

    static void closing() {
        try (Stream<String> s = words().onClose(() -> System.out.println("first")).map(w -> w + w).onClose(() -> System.out.println("second"))) {
            System.out.println(s.count());
        }
        Stream<String> bad = words().onClose(() -> { throw new IllegalStateException("one"); }).onClose(() -> { throw new IllegalArgumentException("two"); });
        try {
            bad.close();
        } catch (IllegalStateException e) {
            System.out.println(e + " " + Arrays.toString(e.getSuppressed()));
        }
        bad.close();
        Stream<Integer> both = Stream.concat(Stream.of(1).onClose(() -> System.out.println("a")), Stream.of(2).onClose(() -> System.out.println("b")));
        System.out.println(both.map(n -> n + 1).toList());
        both.close();
    }

    public static void main(String[] args) {
        results();
        order();
        pulled();
        sizes();
        wrong();
        closing();
        System.out.println(IntStream.rangeClosed(1, 5).boxed().collect(Collectors.toList()));
        System.out.println(Optional.of(3).stream().toList() + " " + Optional.empty().stream().count());
    }
}
