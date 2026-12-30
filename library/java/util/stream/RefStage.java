package java.util.stream;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.LongConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;
import java.util.function.UnaryOperator;
import jdk.internal.access.SharedSecrets;

/** A stream of objects. */
class RefStage<T> extends Stage<T, Stream<T>> implements Stream<T> {
    RefStage(Stage.Source source) {
        super(source);
    }

    RefStage(Stage<?, ?> previous, int cleared, int set) {
        super(previous, cleared, set);
    }

    /** For the methods that a class of the program that is a Stream need not have. */
    static <T> Stream<T> over(Stream<T> stream) {
        return StreamSupport.stream(stream.spliterator(), stream.isParallel()).onClose(() -> stream.close());
    }

    static <T> Stream<T> of(Object[] values) {
        return StreamSupport.stream(Spliterators.spliterator(values, Spliterator.ORDERED | Spliterator.IMMUTABLE), false);
    }

    /** That of a source has no operation. */
    Sink<?> before(Sink<T> next) {
        return next;
    }

    @SuppressWarnings("unchecked")
    public final Spliterator<T> spliterator() {
        use();
        return previous == null ? (Spliterator<T>) source.take() : new Pulled<>(this);
    }

    public final Iterator<T> iterator() {
        return Spliterators.iterator(spliterator());
    }

    public final Stream<T> unordered() {
        return is(Spliterator.ORDERED) ? passing(Spliterator.ORDERED, 0) : this;
    }

    /** The same elements. */
    private Stream<T> passing(int cleared, int set) {
        return new RefStage<>(this, cleared, set) {
            Sink<?> before(Sink<T> next) {
                return next;
            }
        };
    }

    public final Stream<T> filter(Predicate<? super T> predicate) {
        Objects.requireNonNull(predicate);
        return new RefStage<>(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<T> next) {
                return filterSink(next, predicate);
            }
        };
    }

    private static <T> Sink<T> filterSink(Sink<T> next, Predicate<? super T> predicate) {
        return new Sink.Some<T, T>(next) {
            public void accept(T value) {
                if (predicate.test(value)) next.accept(value);
            }
        };
    }

    public final <R> Stream<R> map(Function<? super T, ? extends R> mapper) {
        Objects.requireNonNull(mapper);
        return new RefStage<>(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<R> next) {
                return mapSink(next, mapper);
            }
        };
    }

    private static <T, R> Sink<T> mapSink(Sink<R> next, Function<? super T, ? extends R> mapper) {
        return new Sink.Link<T, R>(next) {
            public void accept(T value) {
                next.accept(mapper.apply(value));
            }
        };
    }

    public final IntStream mapToInt(ToIntFunction<? super T> mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Integer> next) {
                return mapToIntSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> mapToIntSink(Sink<Integer> next, ToIntFunction<? super T> mapper) {
        return new Sink.Link<T, Integer>(next) {
            public void accept(T value) {
                next.accept(mapper.applyAsInt(value));
            }
        };
    }

    public final LongStream mapToLong(ToLongFunction<? super T> mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Long> next) {
                return mapToLongSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> mapToLongSink(Sink<Long> next, ToLongFunction<? super T> mapper) {
        return new Sink.Link<T, Long>(next) {
            public void accept(T value) {
                next.accept(mapper.applyAsLong(value));
            }
        };
    }

    public final DoubleStream mapToDouble(ToDoubleFunction<? super T> mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Double> next) {
                return mapToDoubleSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> mapToDoubleSink(Sink<Double> next, ToDoubleFunction<? super T> mapper) {
        return new Sink.Link<T, Double>(next) {
            public void accept(T value) {
                next.accept(mapper.applyAsDouble(value));
            }
        };
    }

    public final <R> Stream<R> flatMap(Function<? super T, ? extends Stream<? extends R>> mapper) {
        Objects.requireNonNull(mapper);
        return new RefStage<>(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<R> next) {
                return flatMapSink(next, mapper);
            }
        };
    }

    private static <T, R> Sink<T> flatMapSink(Sink<R> next, Function<? super T, ? extends Stream<? extends R>> mapper) {
        return new Sink.Flat<T, R>(next) {
            public void accept(T value) {
                try (Stream<? extends R> result = mapper.apply(value)) {
                    if (result == null) return;
                    if (asked) {
                        Spliterator<? extends R> from = result.sequential().spliterator();
                        while (!next.cancelled() && from.tryAdvance(next)) {}
                    } else {
                        result.sequential().forEach(next);
                    }
                }
            }
        };
    }

    public final IntStream flatMapToInt(Function<? super T, ? extends IntStream> mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return flatMapToIntSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> flatMapToIntSink(Sink<Integer> next, Function<? super T, ? extends IntStream> mapper) {
        return new Sink.Flat<T, Integer>(next) {
            public void accept(T value) {
                try (IntStream result = mapper.apply(value)) {
                    if (result == null) return;
                    if (asked) {
                        Spliterator.OfInt from = result.sequential().spliterator();
                        while (!next.cancelled() && from.tryAdvance((IntConsumer) next)) {}
                    } else {
                        result.sequential().forEach((IntConsumer) next);
                    }
                }
            }
        };
    }

    public final LongStream flatMapToLong(Function<? super T, ? extends LongStream> mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Long> next) {
                return flatMapToLongSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> flatMapToLongSink(Sink<Long> next, Function<? super T, ? extends LongStream> mapper) {
        return new Sink.Flat<T, Long>(next) {
            public void accept(T value) {
                try (LongStream result = mapper.apply(value)) {
                    if (result == null) return;
                    if (asked) {
                        Spliterator.OfLong from = result.sequential().spliterator();
                        while (!next.cancelled() && from.tryAdvance((LongConsumer) next)) {}
                    } else {
                        result.sequential().forEach((LongConsumer) next);
                    }
                }
            }
        };
    }

    public final DoubleStream flatMapToDouble(Function<? super T, ? extends DoubleStream> mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Double> next) {
                return flatMapToDoubleSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> flatMapToDoubleSink(Sink<Double> next, Function<? super T, ? extends DoubleStream> mapper) {
        return new Sink.Flat<T, Double>(next) {
            public void accept(T value) {
                try (DoubleStream result = mapper.apply(value)) {
                    if (result == null) return;
                    if (asked) {
                        Spliterator.OfDouble from = result.sequential().spliterator();
                        while (!next.cancelled() && from.tryAdvance((DoubleConsumer) next)) {}
                    } else {
                        result.sequential().forEach((DoubleConsumer) next);
                    }
                }
            }
        };
    }

    public final <R> Stream<R> mapMulti(BiConsumer<? super T, ? super Consumer<R>> mapper) {
        Objects.requireNonNull(mapper);
        return new RefStage<>(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<R> next) {
                return mapMultiSink(next, mapper);
            }
        };
    }

    private static <T, R> Sink<T> mapMultiSink(Sink<R> next, BiConsumer<? super T, ? super Consumer<R>> mapper) {
        return new Sink.Some<T, R>(next) {
            public void accept(T value) {
                mapper.accept(value, next);
            }
        };
    }

    public final IntStream mapMultiToInt(BiConsumer<? super T, ? super IntConsumer> mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return mapMultiToIntSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> mapMultiToIntSink(Sink<Integer> next, BiConsumer<? super T, ? super IntConsumer> mapper) {
        return new Sink.Some<T, Integer>(next) {
            public void accept(T value) {
                mapper.accept(value, next);
            }
        };
    }

    public final LongStream mapMultiToLong(BiConsumer<? super T, ? super LongConsumer> mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Long> next) {
                return mapMultiToLongSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> mapMultiToLongSink(Sink<Long> next, BiConsumer<? super T, ? super LongConsumer> mapper) {
        return new Sink.Some<T, Long>(next) {
            public void accept(T value) {
                mapper.accept(value, next);
            }
        };
    }

    public final DoubleStream mapMultiToDouble(BiConsumer<? super T, ? super DoubleConsumer> mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Double> next) {
                return mapMultiToDoubleSink(next, mapper);
            }
        };
    }

    private static <T> Sink<T> mapMultiToDoubleSink(Sink<Double> next, BiConsumer<? super T, ? super DoubleConsumer> mapper) {
        return new Sink.Some<T, Double>(next) {
            public void accept(T value) {
                mapper.accept(value, next);
            }
        };
    }

    public final Stream<T> distinct() {
        if (is(Spliterator.DISTINCT)) return passing(0, 0);
        boolean sorted = is(Spliterator.SORTED);
        return new RefStage<>(this, Spliterator.SIZED, Spliterator.DISTINCT) {
            Sink<?> before(Sink<T> next) {
                return sorted ? new Changing<>(next) : new Unseen<>(next);
            }
        };
    }

    private static final class Unseen<T> extends Sink.Some<T, T> {
        private HashSet<T> seen;

        Unseen(Sink<T> next) {
            super(next);
        }

        void begin(long size) {
            seen = new HashSet<>();
            next.begin(-1);
        }

        void end() {
            seen = null;
            next.end();
        }

        public void accept(T value) {
            if (seen.add(value)) next.accept(value);
        }
    }

    /** Of sorted elements: those that differ from the one before. */
    private static final class Changing<T> extends Sink.Some<T, T> {
        private boolean seenNull;
        private T last;

        Changing(Sink<T> next) {
            super(next);
        }

        void end() {
            last = null;
            next.end();
        }

        public void accept(T value) {
            if (value == null) {
                if (seenNull) return;
                seenNull = true;
                last = null;
                next.accept(value);
            } else if (last == null || !value.equals(last)) {
                last = value;
                next.accept(value);
            }
        }
    }

    @SuppressWarnings("unchecked")
    public final Stream<T> sorted() {
        if (is(Spliterator.SORTED)) return passing(0, 0);
        return sorted((Comparator<? super T>) Comparator.naturalOrder(), 0, Spliterator.ORDERED | Spliterator.SORTED);
    }

    public final Stream<T> sorted(Comparator<? super T> comparator) {
        Objects.requireNonNull(comparator);
        return sorted(comparator, Spliterator.SORTED, Spliterator.ORDERED);
    }

    private Stream<T> sorted(Comparator<? super T> comparator, int cleared, int set) {
        return new RefStage<>(this, cleared, set) {
            Sink<?> before(Sink<T> next) {
                return new Sorting<>(next, comparator);
            }
        };
    }

    private static final class Sorting<T> extends Sink.Flat<T, T> {
        private final Comparator<? super T> comparator;
        private Kept<T> kept;

        Sorting(Sink<T> next, Comparator<? super T> comparator) {
            super(next);
            this.comparator = comparator;
        }

        void begin(long size) {
            kept = new Kept<>();
        }

        boolean cancelled() {
            asked = true;
            return false;
        }

        public void accept(T value) {
            kept.accept(value);
        }

        void end() {
            kept.sort(comparator);
            kept.give(next, asked);
            kept = null;
        }
    }

    public final Stream<T> peek(Consumer<? super T> action) {
        Objects.requireNonNull(action);
        return new RefStage<>(this, 0, 0) {
            Sink<?> before(Sink<T> next) {
                return peekSink(next, action);
            }
        };
    }

    private static <T> Sink<T> peekSink(Sink<T> next, Consumer<? super T> action) {
        return new Sink.Link<T, T>(next) {
            public void accept(T value) {
                action.accept(value);
                next.accept(value);
            }
        };
    }

    public final Stream<T> limit(long maxSize) {
        return slice(0, checked(maxSize), STOPS | RESIZED);
    }

    public final Stream<T> skip(long n) {
        return checked(n) == 0 ? this : slice(n, Long.MAX_VALUE, RESIZED);
    }

    private Stream<T> slice(long skip, long limit, int set) {
        return new RefStage<>(this, 0, set) {
            Sink<?> before(Sink<T> next) {
                return new Sink.Slice<>(next, skip, limit);
            }

            long resized(long size) {
                return Sink.Slice.size(previous.resized(size), skip, limit);
            }
        };
    }

    public final Stream<T> takeWhile(Predicate<? super T> predicate) {
        Objects.requireNonNull(predicate);
        return new RefStage<>(this, Spliterator.SIZED, STOPS) {
            Sink<?> before(Sink<T> next) {
                return takeWhileSink(next, predicate);
            }
        };
    }

    private static <T> Sink<T> takeWhileSink(Sink<T> next, Predicate<? super T> predicate) {
        return new Sink.Some<T, T>(next) {
            private boolean past;

            boolean cancelled() {
                return past || next.cancelled();
            }

            public void accept(T value) {
                if (!past && predicate.test(value)) next.accept(value);
                else past = true;
            }
        };
    }

    public final Stream<T> dropWhile(Predicate<? super T> predicate) {
        Objects.requireNonNull(predicate);
        return new RefStage<>(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<T> next) {
                return dropWhileSink(next, predicate);
            }
        };
    }

    private static <T> Sink<T> dropWhileSink(Sink<T> next, Predicate<? super T> predicate) {
        return new Sink.Some<T, T>(next) {
            private boolean past;

            public void accept(T value) {
                if (!past && predicate.test(value)) return;
                past = true;
                next.accept(value);
            }
        };
    }

    @SuppressWarnings("unchecked")
    public final void forEach(Consumer<? super T> action) {
        if (previous == null) {
            use();
            ((Spliterator<T>) source.take()).forEachRemaining(action);
            return;
        }
        Objects.requireNonNull(action);
        run(new Each<>(action), false);
    }

    public final void forEachOrdered(Consumer<? super T> action) {
        forEach(action);
    }

    public final T reduce(T identity, BinaryOperator<T> accumulator) {
        Objects.requireNonNull(accumulator);
        return run(new Reducing<>(identity, true, accumulator), false).value;
    }

    public final Optional<T> reduce(BinaryOperator<T> accumulator) {
        Objects.requireNonNull(accumulator);
        Reducing<T> result = run(new Reducing<>(null, false, accumulator), false);
        return result.present ? Optional.of(result.value) : Optional.empty();
    }

    private static final class Reducing<T> extends Sink<T> {
        T value;
        boolean present;
        private final BinaryOperator<T> op;

        Reducing(T value, boolean present, BinaryOperator<T> op) {
            this.value = value;
            this.present = present;
            this.op = op;
        }

        public void accept(T next) {
            value = present ? op.apply(value, next) : next;
            present = true;
        }
    }

    public final long count() {
        use();
        Spliterator<?> from = source.take();
        long size = size(from);
        if (size != -1) return size;
        Counting<T> counting = new Counting<>();
        run(from, counting, false);
        return counting.count;
    }

    private static final class Counting<T> extends Sink<T> {
        long count;

        public void accept(T value) {
            count++;
        }
    }

    public final boolean anyMatch(Predicate<? super T> predicate) {
        return finds(predicate, true);
    }

    public final boolean allMatch(Predicate<? super T> predicate) {
        return !finds(predicate, false);
    }

    public final boolean noneMatch(Predicate<? super T> predicate) {
        return !finds(predicate, true);
    }

    private boolean finds(Predicate<? super T> predicate, boolean wanted) {
        Objects.requireNonNull(predicate);
        return run(new Finding<>(predicate, wanted), true).found;
    }

    public final Optional<T> findFirst() {
        Finding<T> result = run(new Finding<>(null, true), true);
        return result.found ? Optional.of(result.value) : Optional.empty();
    }

    public final Optional<T> findAny() {
        return findFirst();
    }

    /** The first element for which the predicate says what is wanted. */
    private static final class Finding<T> extends Sink<T> {
        private final Predicate<? super T> predicate;
        private final boolean wanted;
        boolean found;
        T value;

        Finding(Predicate<? super T> predicate, boolean wanted) {
            this.predicate = predicate;
            this.wanted = wanted;
        }

        public void accept(T next) {
            if (found || (predicate != null && predicate.test(next) != wanted)) return;
            found = true;
            value = next;
        }

        boolean cancelled() {
            return found;
        }
    }

    public final Object[] toArray() {
        return toArray(size -> new Object[size]);
    }

    public final <A> A[] toArray(IntFunction<A[]> generator) {
        use();
        Spliterator<?> from = source.take();
        long size = size(from);
        if (size < 0) {
            Kept<T> kept = new Kept<>();
            run(from, kept, false);
            Object[] values = kept.array();
            A[] array = generator.apply(values.length);
            System.arraycopy(values, 0, array, 0, values.length);
            return array;
        }
        if (size > Integer.MAX_VALUE - 8) throw new IllegalArgumentException("Stream size exceeds max array size");
        Filling<T> filling = new Filling<>(generator.apply((int) size));
        run(from, filling, false);
        return filling.result();
    }

    private static final class Filling<T> extends Sink<T> {
        private final Object[] array;
        private int count;

        Filling(Object[] array) {
            this.array = array;
        }

        void begin(long size) {
            if (size != array.length) throw new IllegalStateException("Begin size " + size + " is not equal to fixed size " + array.length);
        }

        public void accept(T value) {
            if (count == array.length) throw new IllegalStateException("Accept exceeded fixed size of " + array.length);
            array[count++] = value;
        }

        @SuppressWarnings("unchecked")
        <A> A[] result() {
            if (count < array.length) throw new IllegalStateException("End size " + count + " is less than fixed size " + array.length);
            return (A[]) array;
        }
    }

    public final List<T> toList() {
        return SharedSecrets.getJavaUtilCollectionAccess().listFromTrustedArrayNullsAllowed(toArray());
    }

    public final <U> U reduce(U identity, BiFunction<U, ? super T, U> accumulator, BinaryOperator<U> combiner) {
        Objects.requireNonNull(accumulator);
        Objects.requireNonNull(combiner);
        return run(new Folding<U, T>(identity, accumulator), false).value;
    }

    private static final class Folding<U, T> extends Sink<T> {
        U value;
        private final BiFunction<U, ? super T, U> op;

        Folding(U value, BiFunction<U, ? super T, U> op) {
            this.value = value;
            this.op = op;
        }

        public void accept(T next) {
            value = op.apply(value, next);
        }
    }

    public final <R> R collect(Supplier<R> supplier, BiConsumer<R, ? super T> accumulator, BiConsumer<R, R> combiner) {
        Objects.requireNonNull(supplier);
        Objects.requireNonNull(accumulator);
        Objects.requireNonNull(combiner);
        return run(new Collecting<>(supplier, accumulator), false).all;
    }

    @SuppressWarnings("unchecked")
    public final <R, A> R collect(Collector<? super T, A, R> collector) {
        Supplier<A> supplier = Objects.requireNonNull(collector).supplier();
        BiConsumer<A, ? super T> accumulator = collector.accumulator();
        collector.combiner();
        A all = run(new Collecting<>(supplier, accumulator), false).all;
        return collector.characteristics().contains(Collector.Characteristics.IDENTITY_FINISH) ? (R) all : collector.finisher().apply(all);
    }

    private static final class Collecting<A, T> extends Sink<T> {
        private final Supplier<A> supplier;
        private final BiConsumer<A, ? super T> accumulator;
        A all;

        Collecting(Supplier<A> supplier, BiConsumer<A, ? super T> accumulator) {
            this.supplier = supplier;
            this.accumulator = accumulator;
        }

        void begin(long size) {
            all = supplier.get();
        }

        public void accept(T value) {
            accumulator.accept(all, value);
        }
    }

    public final Optional<T> min(Comparator<? super T> comparator) {
        return reduce(BinaryOperator.minBy(comparator));
    }

    public final Optional<T> max(Comparator<? super T> comparator) {
        return reduce(BinaryOperator.maxBy(comparator));
    }

    /** Keeps elements. */
    static final class Kept<T> extends Sink<T> {
        private Object[] values = new Object[8];
        int count;
        /** The first that nobody took. */
        private int next;

        public void accept(T value) {
            if (count == values.length) values = Arrays.copyOf(values, count * 2);
            values[count++] = value;
        }

        boolean has() {
            return next < count;
        }

        @SuppressWarnings("unchecked")
        T take() {
            T value = (T) values[next];
            values[next] = null;
            if (++next == count) next = count = 0;
            return value;
        }

        @SuppressWarnings("unchecked")
        void sort(Comparator<? super T> comparator) {
            Arrays.sort((T[]) values, 0, count, comparator);
        }

        /** Gives all to the next one. Asks whether it has enough only if it was asked too. */
        void give(Sink<T> to, boolean asked) {
            to.begin(count);
            while (has() && !(asked && to.cancelled())) to.accept(take());
            to.end();
        }

        Object[] array() {
            return Arrays.copyOf(values, count);
        }

        Stream<T> stream() {
            return StreamSupport.stream(Spliterators.spliterator(values, 0, count, count < 2 ? Spliterator.ORDERED | Spliterator.IMMUTABLE : Spliterator.ORDERED), false);
        }
    }

    /** Sees the results of a stream from outside. */
    private static final class Pulled<T> extends Stage.Pull<T> implements Spliterator<T> {
        private final Kept<T> kept = new Kept<>();

        Pulled(Stage<T, ?> stage) {
            super(stage);
        }

        Sink<T> kept() {
            return kept;
        }

        boolean has() {
            return kept.has();
        }

        public boolean tryAdvance(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (!fill()) return false;
            action.accept(kept.take());
            return true;
        }

        public void forEachRemaining(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (!all(new Each<>(action))) while (tryAdvance(action)) {}
        }

        public Spliterator<T> trySplit() {
            return null;
        }

        public Comparator<? super T> getComparator() {
            if (hasCharacteristics(SORTED)) return null;
            throw new IllegalStateException();
        }
    }

    private static final class Each<T> extends Sink<T> {
        private final Consumer<? super T> action;

        Each(Consumer<? super T> action) {
            this.action = action;
        }

        public void accept(T value) {
            action.accept(value);
        }
    }

    /** One after the other. */
    static final class Joined<T> implements Spliterator<T> {
        private final Spliterator<T> first;
        private final Spliterator<T> second;
        private boolean later;
        private final boolean sized;

        Joined(Spliterator<T> first, Spliterator<T> second) {
            this.first = first;
            this.second = second;
            sized = first.estimateSize() + second.estimateSize() >= 0;
        }

        public boolean tryAdvance(Consumer<? super T> action) {
            if (!later) {
                if (first.tryAdvance(action)) return true;
                later = true;
            }
            return second.tryAdvance(action);
        }

        public void forEachRemaining(Consumer<? super T> action) {
            if (!later) first.forEachRemaining(action);
            later = true;
            second.forEachRemaining(action);
        }

        public Spliterator<T> trySplit() {
            Spliterator<T> part = later ? second.trySplit() : first;
            later = true;
            return part;
        }

        public long estimateSize() {
            if (later) return second.estimateSize();
            long size = first.estimateSize() + second.estimateSize();
            return size >= 0 ? size : Long.MAX_VALUE;
        }

        public int characteristics() {
            if (later) return second.characteristics();
            return first.characteristics() & second.characteristics() & ~(DISTINCT | SORTED | (sized ? 0 : SIZED | SUBSIZED));
        }

        public Comparator<? super T> getComparator() {
            if (!later) throw new IllegalStateException();
            return second.getComparator();
        }
    }

    /** From a first value on, each from the one before, as long as the condition says so. */
    static final class Iterated<T> extends Spliterators.AbstractSpliterator<T> {
        private T value;
        private final Predicate<? super T> condition;
        private final UnaryOperator<T> f;
        private boolean started;
        private boolean finished;

        Iterated(T seed, Predicate<? super T> condition, UnaryOperator<T> f) {
            super(Long.MAX_VALUE, ORDERED | IMMUTABLE);
            value = seed;
            this.condition = condition;
            this.f = f;
        }

        public boolean tryAdvance(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (finished) return false;
            if (started) value = f.apply(value);
            started = true;
            if (condition != null && !condition.test(value)) {
                finished = true;
                value = null;
                return false;
            }
            action.accept(value);
            return true;
        }

        public void forEachRemaining(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            while (tryAdvance(action)) {}
        }
    }

    static final class Generated<T> implements Spliterator<T> {
        private final Supplier<? extends T> supplier;
        private long estimate;

        Generated(Supplier<? extends T> supplier, long estimate) {
            this.supplier = supplier;
            this.estimate = estimate;
        }

        public long estimateSize() {
            return estimate;
        }

        public int characteristics() {
            return IMMUTABLE;
        }

        public Spliterator<T> trySplit() {
            return estimate == 0 ? null : new Generated<>(supplier, estimate >>>= 1);
        }

        public boolean tryAdvance(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            action.accept(supplier.get());
            return true;
        }
    }

    static final class Building<T> implements Stream.Builder<T> {
        private Kept<T> kept = new Kept<>();

        public void accept(T t) {
            if (kept == null) throw new IllegalStateException();
            kept.accept(t);
        }

        public Stream<T> build() {
            if (kept == null) throw new IllegalStateException();
            Kept<T> all = kept;
            kept = null;
            return all.stream();
        }
    }

}
