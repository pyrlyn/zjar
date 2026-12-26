package java.util.stream;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.Iterator;
import java.util.List;
import java.util.LongSummaryStatistics;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

public final class Collectors {
    private static final Set<Collector.Characteristics> NONE = Collections.emptySet();
    private static final Set<Collector.Characteristics> SAME = set(true);
    private static final Set<Collector.Characteristics> UNORDERED = set(false, Collector.Characteristics.UNORDERED);
    private static final Set<Collector.Characteristics> SAME_UNORDERED = set(true, Collector.Characteristics.UNORDERED);

    private static final Set<Collector.Characteristics> SHARED = set(false, Collector.Characteristics.CONCURRENT, Collector.Characteristics.UNORDERED);
    private static final Set<Collector.Characteristics> SAME_SHARED = set(true, Collector.Characteristics.CONCURRENT, Collector.Characteristics.UNORDERED);

    private Collectors() {}

    /** @param same whether what the collector fills is its result */
    static Set<Collector.Characteristics> set(boolean same, Collector.Characteristics... given) {
        if (!same && given.length == 0) return NONE;
        EnumSet<Collector.Characteristics> all = EnumSet.noneOf(Collector.Characteristics.class);
        if (same) all.add(Collector.Characteristics.IDENTITY_FINISH);
        for (Collector.Characteristics each : given) all.add(each);
        return Collections.unmodifiableSet(all);
    }

    static final class Parts<T, A, R> implements Collector<T, A, R> {
        private final Supplier<A> supplier;
        private final BiConsumer<A, T> accumulator;
        private final BinaryOperator<A> combiner;
        private final Function<A, R> finisher;
        private final Set<Characteristics> characteristics;

        Parts(Supplier<A> supplier, BiConsumer<A, T> accumulator, BinaryOperator<A> combiner, Function<A, R> finisher, Set<Characteristics> characteristics) {
            this.supplier = supplier;
            this.accumulator = accumulator;
            this.combiner = combiner;
            this.finisher = finisher;
            this.characteristics = characteristics;
        }

        public Supplier<A> supplier() {
            return supplier;
        }

        public BiConsumer<A, T> accumulator() {
            return accumulator;
        }

        public BinaryOperator<A> combiner() {
            return combiner;
        }

        public Function<A, R> finisher() {
            return finisher;
        }

        public Set<Characteristics> characteristics() {
            return characteristics;
        }
    }

    private static <T, R, S extends R> Collector<T, ?, R> same(Supplier<S> supplier, BiConsumer<S, T> accumulator, BinaryOperator<S> combiner, Set<Collector.Characteristics> characteristics) {
        return new Parts<>(supplier, accumulator, combiner, all -> all, characteristics);
    }

    private static <E, C extends Collection<E>> C join(C to, C from) {
        to.addAll(from);
        return to;
    }

    public static <T, C extends Collection<T>> Collector<T, ?, C> toCollection(Supplier<C> collectionFactory) {
        return Collectors.<T, C, C>same(collectionFactory, (all, each) -> all.add(each), (to, from) -> join(to, from), SAME);
    }

    public static <T> Collector<T, ?, List<T>> toList() {
        return Collectors.<T, List<T>, ArrayList<T>>same(() -> new ArrayList<>(), (all, each) -> all.add(each), (to, from) -> join(to, from), SAME);
    }

    @SuppressWarnings("unchecked")
    public static <T> Collector<T, ?, List<T>> toUnmodifiableList() {
        return new Parts<T, ArrayList<T>, List<T>>(() -> new ArrayList<>(), (all, each) -> all.add(each), (to, from) -> join(to, from), all -> (List<T>) List.of(all.toArray()), NONE);
    }

    public static <T> Collector<T, ?, Set<T>> toSet() {
        return Collectors.<T, Set<T>, HashSet<T>>same(() -> new HashSet<>(), (all, each) -> all.add(each), (to, from) -> join(to, from), SAME_UNORDERED);
    }

    @SuppressWarnings("unchecked")
    public static <T> Collector<T, ?, Set<T>> toUnmodifiableSet() {
        return new Parts<T, HashSet<T>, Set<T>>(() -> new HashSet<>(), (all, each) -> all.add(each), (to, from) -> join(to, from), all -> (Set<T>) Set.of(all.toArray()), UNORDERED);
    }

    public static Collector<CharSequence, ?, String> joining() {
        return new Parts<CharSequence, StringBuilder, String>(() -> new StringBuilder(), (text, each) -> text.append(each), (to, from) -> to.append(from), text -> text.toString(), NONE);
    }

    public static Collector<CharSequence, ?, String> joining(CharSequence delimiter) {
        return joining(delimiter, "", "");
    }

    public static Collector<CharSequence, ?, String> joining(CharSequence delimiter, CharSequence prefix, CharSequence suffix) {
        return new Parts<CharSequence, StringJoiner, String>(() -> new StringJoiner(delimiter, prefix, suffix), (text, each) -> text.add(each), (to, from) -> to.merge(from), text -> text.toString(), NONE);
    }

    public static <T, U, A, R> Collector<T, ?, R> mapping(Function<? super T, ? extends U> mapper, Collector<? super U, A, R> downstream) {
        BiConsumer<A, ? super U> accumulator = downstream.accumulator();
        return new Parts<T, A, R>(downstream.supplier(), (all, each) -> accumulator.accept(all, mapper.apply(each)), downstream.combiner(), downstream.finisher(), downstream.characteristics());
    }

    public static <T, U, A, R> Collector<T, ?, R> flatMapping(Function<? super T, ? extends Stream<? extends U>> mapper, Collector<? super U, A, R> downstream) {
        BiConsumer<A, ? super U> accumulator = downstream.accumulator();
        return new Parts<T, A, R>(downstream.supplier(), (all, each) -> {
            try (Stream<? extends U> result = mapper.apply(each)) {
                if (result != null) result.sequential().forEach(u -> accumulator.accept(all, u));
            }
        }, downstream.combiner(), downstream.finisher(), downstream.characteristics());
    }

    public static <T, A, R> Collector<T, ?, R> filtering(Predicate<? super T> predicate, Collector<? super T, A, R> downstream) {
        BiConsumer<A, ? super T> accumulator = downstream.accumulator();
        return new Parts<T, A, R>(downstream.supplier(), (all, each) -> {
            if (predicate.test(each)) accumulator.accept(all, each);
        }, downstream.combiner(), downstream.finisher(), downstream.characteristics());
    }

    public static <T, A, R, RR> Collector<T, A, RR> collectingAndThen(Collector<T, A, R> downstream, Function<R, RR> finisher) {
        Set<Collector.Characteristics> characteristics = downstream.characteristics();
        if (characteristics.contains(Collector.Characteristics.IDENTITY_FINISH)) {
            EnumSet<Collector.Characteristics> others = EnumSet.copyOf(characteristics);
            others.remove(Collector.Characteristics.IDENTITY_FINISH);
            characteristics = others.isEmpty() ? NONE : Collections.unmodifiableSet(others);
        }
        return new Parts<>(downstream.supplier(), downstream.accumulator(), downstream.combiner(), downstream.finisher().andThen(finisher), characteristics);
    }

    public static <T> Collector<T, ?, Long> counting() {
        return summingLong(each -> 1);
    }

    public static <T> Collector<T, ?, Optional<T>> minBy(Comparator<? super T> comparator) {
        return reducing(BinaryOperator.minBy(comparator));
    }

    public static <T> Collector<T, ?, Optional<T>> maxBy(Comparator<? super T> comparator) {
        return reducing(BinaryOperator.maxBy(comparator));
    }

    public static <T> Collector<T, ?, Integer> summingInt(ToIntFunction<? super T> mapper) {
        return new Parts<T, int[], Integer>(() -> new int[1], (sum, each) -> sum[0] += mapper.applyAsInt(each), (to, from) -> {
            to[0] += from[0];
            return to;
        }, sum -> sum[0], NONE);
    }

    public static <T> Collector<T, ?, Long> summingLong(ToLongFunction<? super T> mapper) {
        return new Parts<T, long[], Long>(() -> new long[1], (sum, each) -> sum[0] += mapper.applyAsLong(each), (to, from) -> {
            to[0] += from[0];
            return to;
        }, sum -> sum[0], NONE);
    }

    public static <T> Collector<T, ?, Double> summingDouble(ToDoubleFunction<? super T> mapper) {
        return doubles(mapper, all -> all.getSum());
    }

    /** The statistics have the same sum as Java's collectors. */
    private static <T> Collector<T, ?, Double> doubles(ToDoubleFunction<? super T> mapper, Function<DoubleSummaryStatistics, Double> finisher) {
        return new Parts<T, DoubleSummaryStatistics, Double>(() -> new DoubleSummaryStatistics(), (all, each) -> all.accept(mapper.applyAsDouble(each)), (to, from) -> {
            to.combine(from);
            return to;
        }, finisher, NONE);
    }

    public static <T> Collector<T, ?, Double> averagingInt(ToIntFunction<? super T> mapper) {
        return averagingLong(each -> mapper.applyAsInt(each));
    }

    public static <T> Collector<T, ?, Double> averagingLong(ToLongFunction<? super T> mapper) {
        return new Parts<T, long[], Double>(() -> new long[2], (all, each) -> {
            all[0] += mapper.applyAsLong(each);
            all[1]++;
        }, (to, from) -> {
            to[0] += from[0];
            to[1] += from[1];
            return to;
        }, all -> all[1] == 0 ? 0.0 : (double) all[0] / all[1], NONE);
    }

    public static <T> Collector<T, ?, Double> averagingDouble(ToDoubleFunction<? super T> mapper) {
        return doubles(mapper, all -> all.getAverage());
    }

    /** What a reduction has so far. */
    private static final class Box<T> {
        T value;
        boolean present;

        Box(T value, boolean present) {
            this.value = value;
            this.present = present;
        }

        void add(T next, BinaryOperator<T> op) {
            value = present ? op.apply(value, next) : next;
            present = true;
        }

        Box<T> join(Box<T> from, BinaryOperator<T> op) {
            if (from.present) add(from.value, op);
            return this;
        }
    }

    public static <T> Collector<T, ?, T> reducing(T identity, BinaryOperator<T> op) {
        return new Parts<T, Box<T>, T>(() -> new Box<>(identity, true), (box, each) -> box.add(each, op), (to, from) -> to.join(from, op), box -> box.value, NONE);
    }

    public static <T> Collector<T, ?, Optional<T>> reducing(BinaryOperator<T> op) {
        return new Parts<T, Box<T>, Optional<T>>(() -> new Box<>(null, false), (box, each) -> box.add(each, op), (to, from) -> to.join(from, op), box -> Optional.ofNullable(box.value), NONE);
    }

    public static <T, U> Collector<T, ?, U> reducing(U identity, Function<? super T, ? extends U> mapper, BinaryOperator<U> op) {
        return new Parts<T, Box<U>, U>(() -> new Box<>(identity, true), (box, each) -> box.add(mapper.apply(each), op), (to, from) -> to.join(from, op), box -> box.value, NONE);
    }

    private static <K, V, M extends Map<K, V>> BinaryOperator<M> joinMaps(BinaryOperator<V> op) {
        return (to, from) -> {
            for (Map.Entry<K, V> each : from.entrySet()) to.merge(each.getKey(), each.getValue(), op);
            return to;
        };
    }

    public static <T, K> Collector<T, ?, Map<K, List<T>>> groupingBy(Function<? super T, ? extends K> classifier) {
        return groupingBy(classifier, toList());
    }

    public static <T, K, A, D> Collector<T, ?, Map<K, D>> groupingBy(Function<? super T, ? extends K> classifier, Collector<? super T, A, D> downstream) {
        return groupingBy(classifier, () -> new HashMap<>(), downstream);
    }

    @SuppressWarnings("unchecked")
    public static <T, K, D, A, M extends Map<K, D>> Collector<T, ?, M> groupingBy(Function<? super T, ? extends K> classifier, Supplier<M> mapFactory, Collector<? super T, A, D> downstream) {
        return grouping(classifier, mapFactory, downstream, SAME, NONE);
    }

    public static <T, K> Collector<T, ?, ConcurrentMap<K, List<T>>> groupingByConcurrent(Function<? super T, ? extends K> classifier) {
        return groupingByConcurrent(classifier, () -> new ConcurrentHashMap<>(), toList());
    }

    public static <T, K, A, D> Collector<T, ?, ConcurrentMap<K, D>> groupingByConcurrent(Function<? super T, ? extends K> classifier, Collector<? super T, A, D> downstream) {
        return groupingByConcurrent(classifier, () -> new ConcurrentHashMap<>(), downstream);
    }

    public static <T, K, A, D, M extends ConcurrentMap<K, D>> Collector<T, ?, M> groupingByConcurrent(Function<? super T, ? extends K> classifier, Supplier<M> mapFactory, Collector<? super T, A, D> downstream) {
        return grouping(classifier, mapFactory, downstream, SAME_SHARED, SHARED);
    }

    @SuppressWarnings("unchecked")
    private static <T, K, D, A, M extends Map<K, D>> Collector<T, ?, M> grouping(Function<? super T, ? extends K> classifier, Supplier<M> mapFactory, Collector<? super T, A, D> downstream, Set<Collector.Characteristics> same, Set<Collector.Characteristics> other) {
        Supplier<A> supplier = downstream.supplier();
        BiConsumer<A, ? super T> accumulator = downstream.accumulator();
        BiConsumer<Map<K, A>, T> add = (map, each) -> {
            K key = Objects.requireNonNull(classifier.apply(each), "element cannot be mapped to a null key");
            accumulator.accept(map.computeIfAbsent(key, k -> supplier.get()), each);
        };
        BinaryOperator<Map<K, A>> combiner = joinMaps(downstream.combiner());
        // The map has what the other collector fills, and then its results.
        Supplier<Map<K, A>> factory = (Supplier<Map<K, A>>) (Supplier<?>) mapFactory;
        if (downstream.characteristics().contains(Collector.Characteristics.IDENTITY_FINISH)) return new Parts<>(factory, add, combiner, map -> (M) map, same);
        Function<A, A> finisher = (Function<A, A>) downstream.finisher();
        return new Parts<>(factory, add, combiner, map -> {
            map.replaceAll((k, v) -> finisher.apply(v));
            return (M) map;
        }, other);
    }

    public static <T> Collector<T, ?, Map<Boolean, List<T>>> partitioningBy(Predicate<? super T> predicate) {
        return partitioningBy(predicate, toList());
    }

    @SuppressWarnings("unchecked")
    public static <T, D, A> Collector<T, ?, Map<Boolean, D>> partitioningBy(Predicate<? super T> predicate, Collector<? super T, A, D> downstream) {
        Supplier<A> supplier = downstream.supplier();
        BiConsumer<A, ? super T> accumulator = downstream.accumulator();
        BinaryOperator<A> op = downstream.combiner();
        BiConsumer<Partition<A>, T> add = (parts, each) -> accumulator.accept(predicate.test(each) ? parts.yes : parts.no, each);
        BinaryOperator<Partition<A>> combiner = (to, from) -> new Partition<>(op.apply(to.yes, from.yes), op.apply(to.no, from.no));
        Supplier<Partition<A>> factory = () -> new Partition<>(supplier.get(), supplier.get());
        if (downstream.characteristics().contains(Collector.Characteristics.IDENTITY_FINISH)) return new Parts<>(factory, add, combiner, parts -> (Map<Boolean, D>) parts, SAME);
        Function<A, D> finisher = downstream.finisher();
        return new Parts<>(factory, add, combiner, parts -> new Partition<>(finisher.apply(parts.yes), finisher.apply(parts.no)), NONE);
    }

    private static final class Partition<T> extends AbstractMap<Boolean, T> {
        final T yes;
        final T no;

        Partition(T yes, T no) {
            this.yes = yes;
            this.no = no;
        }

        public T get(Object key) {
            return key instanceof Boolean ? (Boolean) key ? yes : no : null;
        }

        public Set<Map.Entry<Boolean, T>> entrySet() {
            return new AbstractSet<>() {
                public Iterator<Map.Entry<Boolean, T>> iterator() {
                    return List.<Map.Entry<Boolean, T>>of(new SimpleImmutableEntry<>(false, no), new SimpleImmutableEntry<>(true, yes)).iterator();
                }

                public int size() {
                    return 2;
                }
            };
        }
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper) {
        return Collectors.<T, Map<K, U>, HashMap<K, U>>same(() -> new HashMap<>(), (map, each) -> putNew(map, keyMapper.apply(each), Objects.requireNonNull(valueMapper.apply(each))), (to, from) -> {
            for (Map.Entry<K, U> each : from.entrySet()) putNew(to, each.getKey(), Objects.requireNonNull(each.getValue()));
            return to;
        }, SAME);
    }

    private static <K, U> void putNew(Map<K, U> map, K key, U value) {
        U old = map.putIfAbsent(key, value);
        if (old != null) throw new IllegalStateException("Duplicate key " + key + " (attempted merging values " + old + " and " + value + ")");
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper) {
        Objects.requireNonNull(keyMapper, "keyMapper");
        Objects.requireNonNull(valueMapper, "valueMapper");
        return collectingAndThen(toMap(keyMapper, valueMapper), map -> Map.copyOf(map));
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> toMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper, BinaryOperator<U> mergeFunction) {
        return toMap(keyMapper, valueMapper, mergeFunction, () -> new HashMap<>());
    }

    public static <T, K, U> Collector<T, ?, Map<K, U>> toUnmodifiableMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper, BinaryOperator<U> mergeFunction) {
        Objects.requireNonNull(keyMapper, "keyMapper");
        Objects.requireNonNull(valueMapper, "valueMapper");
        Objects.requireNonNull(mergeFunction, "mergeFunction");
        return collectingAndThen(toMap(keyMapper, valueMapper, mergeFunction), map -> Map.copyOf(map));
    }

    public static <T, K, U, M extends Map<K, U>> Collector<T, ?, M> toMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper, BinaryOperator<U> mergeFunction, Supplier<M> mapFactory) {
        return Collectors.<T, M, M>same(mapFactory, (map, each) -> map.merge(keyMapper.apply(each), valueMapper.apply(each), mergeFunction), joinMaps(mergeFunction), SAME);
    }

    public static <T, K, U> Collector<T, ?, ConcurrentMap<K, U>> toConcurrentMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper) {
        return Collectors.<T, ConcurrentMap<K, U>, ConcurrentHashMap<K, U>>same(() -> new ConcurrentHashMap<>(), (map, each) -> putNew(map, keyMapper.apply(each), Objects.requireNonNull(valueMapper.apply(each))), (to, from) -> {
            for (Map.Entry<K, U> each : from.entrySet()) putNew(to, each.getKey(), Objects.requireNonNull(each.getValue()));
            return to;
        }, SAME_SHARED);
    }

    public static <T, K, U> Collector<T, ?, ConcurrentMap<K, U>> toConcurrentMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper, BinaryOperator<U> mergeFunction) {
        return toConcurrentMap(keyMapper, valueMapper, mergeFunction, () -> new ConcurrentHashMap<>());
    }

    public static <T, K, U, M extends ConcurrentMap<K, U>> Collector<T, ?, M> toConcurrentMap(Function<? super T, ? extends K> keyMapper, Function<? super T, ? extends U> valueMapper, BinaryOperator<U> mergeFunction, Supplier<M> mapFactory) {
        return Collectors.<T, M, M>same(mapFactory, (map, each) -> map.merge(keyMapper.apply(each), valueMapper.apply(each), mergeFunction), joinMaps(mergeFunction), SAME_SHARED);
    }

    public static <T> Collector<T, ?, IntSummaryStatistics> summarizingInt(ToIntFunction<? super T> mapper) {
        return Collectors.<T, IntSummaryStatistics, IntSummaryStatistics>same(() -> new IntSummaryStatistics(), (all, each) -> all.accept(mapper.applyAsInt(each)), (to, from) -> {
            to.combine(from);
            return to;
        }, SAME);
    }

    public static <T> Collector<T, ?, LongSummaryStatistics> summarizingLong(ToLongFunction<? super T> mapper) {
        return Collectors.<T, LongSummaryStatistics, LongSummaryStatistics>same(() -> new LongSummaryStatistics(), (all, each) -> all.accept(mapper.applyAsLong(each)), (to, from) -> {
            to.combine(from);
            return to;
        }, SAME);
    }

    public static <T> Collector<T, ?, DoubleSummaryStatistics> summarizingDouble(ToDoubleFunction<? super T> mapper) {
        return Collectors.<T, DoubleSummaryStatistics, DoubleSummaryStatistics>same(() -> new DoubleSummaryStatistics(), (all, each) -> all.accept(mapper.applyAsDouble(each)), (to, from) -> {
            to.combine(from);
            return to;
        }, SAME);
    }

    public static <T, R1, R2, R> Collector<T, ?, R> teeing(Collector<? super T, ?, R1> downstream1, Collector<? super T, ?, R2> downstream2, BiFunction<? super R1, ? super R2, R> merger) {
        return both(downstream1, downstream2, merger);
    }

    private static final class Pair<A, B> {
        A first;
        B second;

        Pair(A first, B second) {
            this.first = first;
            this.second = second;
        }
    }

    private static <T, A1, A2, R1, R2, R> Collector<T, ?, R> both(Collector<? super T, A1, R1> downstream1, Collector<? super T, A2, R2> downstream2, BiFunction<? super R1, ? super R2, R> merger) {
        Objects.requireNonNull(downstream1, "downstream1");
        Objects.requireNonNull(downstream2, "downstream2");
        Objects.requireNonNull(merger, "merger");
        Supplier<A1> supplier1 = Objects.requireNonNull(downstream1.supplier(), "downstream1 supplier");
        Supplier<A2> supplier2 = Objects.requireNonNull(downstream2.supplier(), "downstream2 supplier");
        BiConsumer<A1, ? super T> accumulator1 = Objects.requireNonNull(downstream1.accumulator(), "downstream1 accumulator");
        BiConsumer<A2, ? super T> accumulator2 = Objects.requireNonNull(downstream2.accumulator(), "downstream2 accumulator");
        BinaryOperator<A1> combiner1 = Objects.requireNonNull(downstream1.combiner(), "downstream1 combiner");
        BinaryOperator<A2> combiner2 = Objects.requireNonNull(downstream2.combiner(), "downstream2 combiner");
        Function<A1, R1> finisher1 = Objects.requireNonNull(downstream1.finisher(), "downstream1 finisher");
        Function<A2, R2> finisher2 = Objects.requireNonNull(downstream2.finisher(), "downstream2 finisher");
        EnumSet<Collector.Characteristics> shared = EnumSet.noneOf(Collector.Characteristics.class);
        shared.addAll(downstream1.characteristics());
        shared.retainAll(downstream2.characteristics());
        shared.remove(Collector.Characteristics.IDENTITY_FINISH);
        return new Parts<T, Pair<A1, A2>, R>(() -> new Pair<>(supplier1.get(), supplier2.get()), (pair, each) -> {
            accumulator1.accept(pair.first, each);
            accumulator2.accept(pair.second, each);
        }, (to, from) -> {
            to.first = combiner1.apply(to.first, from.first);
            to.second = combiner2.apply(to.second, from.second);
            return to;
        }, pair -> {
            R1 first = finisher1.apply(pair.first);
            return merger.apply(first, finisher2.apply(pair.second));
        }, shared.isEmpty() ? NONE : Collections.unmodifiableSet(shared));
    }
}
