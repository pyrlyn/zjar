package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The ready collectors and one of its own. */
public class Main {
    enum Kind { FRUIT, NUT, BERRY }

    record Item(String name, Kind kind, int weight, double price) {}

    static final List<Item> ITEMS = List.of(
            new Item("apple", Kind.FRUIT, 150, 0.4), new Item("walnut", Kind.NUT, 12, 0.1), new Item("pear", Kind.FRUIT, 170, 0.5),
            new Item("cherry", Kind.BERRY, 8, 0.05), new Item("almond", Kind.NUT, 2, 0.02), new Item("fig", Kind.FRUIT, 50, 0.3));

    static <R> void say(String what, Collector<? super Item, ?, R> collector) {
        R all = ITEMS.stream().collect(collector);
        System.out.println(what + " " + all + " " + collector.characteristics());
    }

    static void fails(Runnable action) {
        try {
            action.run();
            System.out.println("no exception");
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    static void lists() {
        say("list", Collectors.mapping(Item::name, Collectors.toList()));
        say("fixed list", Collectors.mapping(Item::weight, Collectors.toUnmodifiableList()));
        say("set", Collectors.mapping(Item::kind, Collectors.toCollection(TreeSet::new)));
        System.out.println(ITEMS.stream().map(Item::weight).collect(Collectors.toSet()));
        System.out.println(ITEMS.stream().map(Item::kind).collect(Collectors.toUnmodifiableSet()).size());
        say("filtering", Collectors.filtering(i -> i.weight() > 40, Collectors.mapping(Item::name, Collectors.toList())));
        say("flatMapping", Collectors.flatMapping(i -> i.name().chars().mapToObj(c -> (char) c), Collectors.toCollection(TreeSet::new)));
        say("then", Collectors.collectingAndThen(Collectors.toList(), List::size));
        say("joining", Collectors.mapping(Item::name, Collectors.joining()));
        say("joining", Collectors.mapping(Item::name, Collectors.joining(", ")));
        say("joining", Collectors.mapping(Item::name, Collectors.joining(", ", "[", "]")));
        System.out.println(Stream.<String>empty().collect(Collectors.joining("-", "<", ">")));
    }

    static void numbers() {
        say("counting", Collectors.counting());
        say("sum", Collectors.summingInt(Item::weight));
        say("sum", Collectors.summingLong(Item::weight));
        say("sum", Collectors.summingDouble(Item::price));
        say("average", Collectors.averagingInt(Item::weight));
        say("average", Collectors.averagingLong(Item::weight));
        say("average", Collectors.averagingDouble(Item::price));
        say("all", Collectors.summarizingInt(Item::weight));
        say("all", Collectors.summarizingLong(Item::weight));
        DoubleSummaryStatistics prices = ITEMS.stream().collect(Collectors.summarizingDouble(Item::price));
        System.out.println(prices.getMin() + " " + prices.getMax() + " " + prices.getCount());
        say("min", Collectors.minBy(Comparator.comparing(Item::weight)));
        say("max", Collectors.maxBy(Comparator.comparing(Item::name)));
        System.out.println(ITEMS.stream().map(Item::weight).collect(Collectors.reducing(Integer::sum)) + " " + ITEMS.stream().map(Item::weight).collect(Collectors.reducing(1, Integer::max)));
        say("reducing", Collectors.reducing(0, i -> i.name().length(), Integer::sum));
        say("teeing", Collectors.teeing(Collectors.counting(), Collectors.summingInt(Item::weight), (n, sum) -> sum + "/" + n));
        System.out.println(Stream.<Item>empty().collect(Collectors.averagingInt(Item::weight)));
    }

    static void maps() {
        Map<Integer, List<String>> byLength = ITEMS.stream().map(Item::name).collect(Collectors.groupingBy(String::length));
        System.out.println(byLength);
        say("grouping", Collectors.groupingBy(Item::kind, TreeMap::new, Collectors.counting()));
        say("grouping", Collectors.groupingBy(Item::kind, () -> new java.util.EnumMap<>(Kind.class), Collectors.mapping(Item::name, Collectors.joining("+"))));
        say("nested", Collectors.groupingBy(Item::kind, TreeMap::new, Collectors.groupingBy(i -> i.name().length(), Collectors.averagingDouble(Item::weight))));
        say("partition", Collectors.partitioningBy(i -> i.weight() > 20, Collectors.mapping(Item::name, Collectors.toList())));
        Map<Boolean, List<Item>> parts = ITEMS.stream().collect(Collectors.partitioningBy(i -> i.weight() > 1000));
        System.out.println(parts.get(true) + " " + parts.get(false).size() + " " + parts.size() + " " + parts.containsKey(false) + " " + parts.keySet());
        fails(() -> parts.put(true, null));
        Map<String, Integer> weights = ITEMS.stream().collect(Collectors.toMap(Item::name, Item::weight));
        System.out.println(new TreeMap<>(weights));
        System.out.println("" + ITEMS.stream().collect(Collectors.toMap(Item::kind, Item::weight, Integer::sum, TreeMap::new)));
        System.out.println("" + ITEMS.stream().collect(Collectors.toMap(i -> i.name().charAt(0), Item::name, (a, b) -> a + "|" + b, LinkedHashMap::new)));
        System.out.println(new TreeMap<>(ITEMS.stream().collect(Collectors.toUnmodifiableMap(Item::name, Item::price))));
        System.out.println(Stream.of(3, 1, 3, 2, 1, 3).collect(Collectors.groupingBy(Function.identity(), Collectors.counting())));
        fails(() -> ITEMS.stream().collect(Collectors.toMap(Item::kind, Item::name)));
        fails(() -> ITEMS.stream().collect(Collectors.toMap(Item::name, i -> null)));
        fails(() -> ITEMS.stream().collect(Collectors.groupingBy(i -> null)));
        fails(() -> ITEMS.stream().collect(Collectors.toUnmodifiableList()).add(null));
        fails(() -> Stream.of("a", null).collect(Collectors.toUnmodifiableList()));
        fails(() -> ITEMS.stream().collect(Collectors.toUnmodifiableMap(Item::name, Item::weight)).clear());
    }

    /** Collects what comes in pairs. */
    static <T> Collector<T, ?, List<List<T>>> pairs() {
        return Collector.of(ArrayList::new, (List<List<T>> all, T value) -> {
            if (all.isEmpty() || all.get(all.size() - 1).size() == 2) all.add(new ArrayList<>());
            all.get(all.size() - 1).add(value);
        }, (a, b) -> {
            throw new AssertionError();
        });
    }

    static void own() {
        System.out.println(ITEMS.stream().map(Item::name).collect(pairs()) + " " + pairs().characteristics());
        Collector<String, StringBuilder, String> text = Collector.of(StringBuilder::new, StringBuilder::append, StringBuilder::append, StringBuilder::toString, Collector.Characteristics.UNORDERED);
        System.out.println(Stream.of("x", "y").collect(text) + " " + text.characteristics() + " " + text.combiner().apply(new StringBuilder("a"), new StringBuilder("b")));
        System.out.println(Collectors.toList().characteristics() + " " + Collectors.toSet().characteristics() + " " + Collectors.joining().characteristics() + " " + Collectors.counting().characteristics());
        Collector<Integer, ?, List<Integer>> list = Collectors.toList();
        System.out.println(both(list, List.of(1, 2), List.of(3)));
        System.out.println(both(Collectors.<Integer, Integer>groupingBy(i -> i % 2), List.of(1, 2), List.of(3)));
        System.out.println(both(Collectors.<Integer>partitioningBy(i -> i % 2 == 0), List.of(1, 2), List.of(3)));
        System.out.println(both(Collectors.averagingInt((Integer i) -> i), List.of(1, 2), List.of(3)));
        System.out.println(both(Collectors.toMap((Integer i) -> i, i -> -i), List.of(1, 2), List.of(3)));
        fails(() -> both(Collectors.toMap((Integer i) -> i, i -> -i), List.of(1, 2), List.of(2)));
        System.out.println(both(Collectors.mapping((Integer i) -> "" + i, Collectors.joining("/", "(", ")")), List.of(1, 2), List.of(3)));
        System.out.println((Object) both(Collectors.teeing(Collectors.minBy(Comparator.<Integer>naturalOrder()), Collectors.counting(), (a, b) -> a + " " + b), List.of(1, 2), List.of(3)));
        Set<Integer> set = both(Collectors.toSet(), new HashSet<>(Arrays.asList(1, 2)), List.of(3));
        System.out.println(set);
    }

    /** Two parts put together, as a parallel stream does it. */
    static <T, A, R> R both(Collector<T, A, R> collector, Collection<T> first, Collection<T> second) {
        A one = collector.supplier().get();
        A two = collector.supplier().get();
        for (T value : first) collector.accumulator().accept(one, value);
        for (T value : second) collector.accumulator().accept(two, value);
        return collector.finisher().apply(collector.combiner().apply(one, two));
    }

    public static void main(String[] args) {
        lists();
        numbers();
        maps();
        own();
    }
}
