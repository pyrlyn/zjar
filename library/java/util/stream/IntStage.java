package java.util.stream;

import java.util.Arrays;
import java.util.Comparator;
import java.util.IntSummaryStatistics;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.BiConsumer;
import java.util.function.IntBinaryOperator;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.IntToDoubleFunction;
import java.util.function.IntToLongFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;

/** A stream of numbers. */
class IntStage extends Stage<Integer, IntStream> implements IntStream {
    IntStage(Stage.Source source) {
        super(source);
    }

    IntStage(Stage<?, ?> previous, int cleared, int set) {
        super(previous, cleared, set);
    }

    /** For the methods that a class of the program that is such a stream need not have. */
    static IntStream over(IntStream stream) {
        return StreamSupport.intStream(stream.spliterator(), stream.isParallel()).onClose(() -> stream.close());
    }

    /** That of a source has no operation. */
    Sink<?> before(Sink<Integer> next) {
        return next;
    }

    public final Spliterator.OfInt spliterator() {
        use();
        return previous == null ? (Spliterator.OfInt) source.take() : new Pulled(this);
    }

    public final PrimitiveIterator.OfInt iterator() {
        return Spliterators.iterator(spliterator());
    }

    public final IntStream sequential() {
        return super.sequential();
    }

    public final IntStream parallel() {
        return super.parallel();
    }

    public final IntStream unordered() {
        if (!is(Spliterator.ORDERED)) return this;
        return new IntStage(this, Spliterator.ORDERED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return next;
            }
        };
    }

    public final IntStream filter(IntPredicate predicate) {
        Objects.requireNonNull(predicate);
        return new IntStage(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return filterSink(next, predicate);
            }
        };
    }

    private static Sink<Integer> filterSink(Sink<Integer> next, IntPredicate predicate) {
        return new Sink.Some<Integer, Integer>(next) {
            public void accept(int value) {
                if (predicate.test(value)) next.accept(value);
            }
        };
    }

    public final IntStream map(IntUnaryOperator mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Integer> next) {
                return mapSink(next, mapper);
            }
        };
    }

    private static Sink<Integer> mapSink(Sink<Integer> next, IntUnaryOperator mapper) {
        return new Sink.Link<Integer, Integer>(next) {
            public void accept(int value) {
                next.accept(mapper.applyAsInt(value));
            }
        };
    }

    public final <U> Stream<U> mapToObj(IntFunction<? extends U> mapper) {
        Objects.requireNonNull(mapper);
        return mapToObj(mapper, Spliterator.SORTED | Spliterator.DISTINCT);
    }

    private <U> Stream<U> mapToObj(IntFunction<? extends U> mapper, int cleared) {
        return new RefStage<>(this, cleared, 0) {
            Sink<?> before(Sink<U> next) {
                return mapToObjSink(next, mapper);
            }
        };
    }

    private static <U> Sink<Integer> mapToObjSink(Sink<U> next, IntFunction<? extends U> mapper) {
        return new Sink.Link<Integer, U>(next) {
            public void accept(int value) {
                next.accept(mapper.apply(value));
            }
        };
    }

    public final LongStream mapToLong(IntToLongFunction mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Long> next) {
                return mapToLongSink(next, mapper);
            }
        };
    }

    private static Sink<Integer> mapToLongSink(Sink<Long> next, IntToLongFunction mapper) {
        return new Sink.Link<Integer, Long>(next) {
            public void accept(int value) {
                next.accept(mapper.applyAsLong(value));
            }
        };
    }

    public final DoubleStream mapToDouble(IntToDoubleFunction mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Double> next) {
                return mapToDoubleSink(next, mapper);
            }
        };
    }

    private static Sink<Integer> mapToDoubleSink(Sink<Double> next, IntToDoubleFunction mapper) {
        return new Sink.Link<Integer, Double>(next) {
            public void accept(int value) {
                next.accept(mapper.applyAsDouble(value));
            }
        };
    }

    public final Stream<Integer> boxed() {
        return mapToObj(value -> value, 0);
    }

    public final LongStream asLongStream() {
        return new LongStage(this, 0, 0) {
            Sink<?> before(Sink<Long> next) {
                return asLongStreamSink(next);
            }
        };
    }

    private static Sink<Integer> asLongStreamSink(Sink<Long> next) {
        return new Sink.Link<Integer, Long>(next) {
            public void accept(int value) {
                next.accept((long) value);
            }
        };
    }

    public final DoubleStream asDoubleStream() {
        return new DoubleStage(this, 0, 0) {
            Sink<?> before(Sink<Double> next) {
                return asDoubleStreamSink(next);
            }
        };
    }

    private static Sink<Integer> asDoubleStreamSink(Sink<Double> next) {
        return new Sink.Link<Integer, Double>(next) {
            public void accept(int value) {
                next.accept((double) value);
            }
        };
    }

    public final IntStream flatMap(IntFunction<? extends IntStream> mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return flatMapSink(next, mapper);
            }
        };
    }

    private static Sink<Integer> flatMapSink(Sink<Integer> next, IntFunction<? extends IntStream> mapper) {
        return new Sink.Flat<Integer, Integer>(next) {
            public void accept(int value) {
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

    public final IntStream mapMulti(IntMapMultiConsumer mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return mapMultiSink(next, mapper);
            }
        };
    }

    private static Sink<Integer> mapMultiSink(Sink<Integer> next, IntMapMultiConsumer mapper) {
        return new Sink.Some<Integer, Integer>(next) {
            public void accept(int value) {
                mapper.accept(value, next);
            }
        };
    }

    public final IntStream distinct() {
        return boxed().distinct().mapToInt(value -> value);
    }

    public final IntStream sorted() {
        boolean sorted = is(Spliterator.SORTED);
        return new IntStage(this, 0, Spliterator.ORDERED | Spliterator.SORTED) {
            Sink<?> before(Sink<Integer> next) {
                return sorted ? next : new Sorting(next);
            }
        };
    }

    private static final class Sorting extends Sink.Flat<Integer, Integer> {
        private final Kept kept = new Kept();

        Sorting(Sink<Integer> next) {
            super(next);
        }

        void begin(long size) {}

        boolean cancelled() {
            asked = true;
            return false;
        }

        public void accept(int value) {
            kept.accept(value);
        }

        void end() {
            kept.sort();
            kept.give(next, asked);
        }
    }

    public final IntStream peek(IntConsumer action) {
        Objects.requireNonNull(action);
        return new IntStage(this, 0, 0) {
            Sink<?> before(Sink<Integer> next) {
                return peekSink(next, action);
            }
        };
    }

    private static Sink<Integer> peekSink(Sink<Integer> next, IntConsumer action) {
        return new Sink.Link<Integer, Integer>(next) {
            public void accept(int value) {
                action.accept(value);
                next.accept(value);
            }
        };
    }

    public final IntStream limit(long maxSize) {
        return slice(0, checked(maxSize), STOPS | RESIZED);
    }

    public final IntStream skip(long n) {
        return checked(n) == 0 ? this : slice(n, Long.MAX_VALUE, RESIZED);
    }

    private IntStream slice(long skip, long limit, int set) {
        return new IntStage(this, 0, set) {
            Sink<?> before(Sink<Integer> next) {
                return new Sink.Slice<>(next, skip, limit);
            }

            long resized(long size) {
                return Sink.Slice.size(previous.resized(size), skip, limit);
            }
        };
    }

    public final IntStream takeWhile(IntPredicate predicate) {
        Objects.requireNonNull(predicate);
        return new IntStage(this, Spliterator.SIZED, STOPS) {
            Sink<?> before(Sink<Integer> next) {
                return takeWhileSink(next, predicate);
            }
        };
    }

    private static Sink<Integer> takeWhileSink(Sink<Integer> next, IntPredicate predicate) {
        return new Sink.Some<Integer, Integer>(next) {
            private boolean past;

            boolean cancelled() {
                return past || next.cancelled();
            }

            public void accept(int value) {
                if (!past && predicate.test(value)) next.accept(value);
                else past = true;
            }
        };
    }

    public final IntStream dropWhile(IntPredicate predicate) {
        Objects.requireNonNull(predicate);
        return new IntStage(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Integer> next) {
                return dropWhileSink(next, predicate);
            }
        };
    }

    private static Sink<Integer> dropWhileSink(Sink<Integer> next, IntPredicate predicate) {
        return new Sink.Some<Integer, Integer>(next) {
            private boolean past;

            public void accept(int value) {
                if (!past && predicate.test(value)) return;
                past = true;
                next.accept(value);
            }
        };
    }

    public final void forEach(IntConsumer action) {
        if (previous == null) {
            use();
            ((Spliterator.OfInt) source.take()).forEachRemaining(action);
            return;
        }
        Objects.requireNonNull(action);
        run(new Each(action), false);
    }

    public final void forEachOrdered(IntConsumer action) {
        forEach(action);
    }

    public final int reduce(int identity, IntBinaryOperator accumulator) {
        Objects.requireNonNull(accumulator);
        return run(new Reducing(identity, true, accumulator), false).value;
    }

    public final OptionalInt reduce(IntBinaryOperator accumulator) {
        Objects.requireNonNull(accumulator);
        Reducing result = run(new Reducing(0, false, accumulator), false);
        return result.present ? OptionalInt.of(result.value) : OptionalInt.empty();
    }

    private static final class Reducing extends Sink<Integer> {
        int value;
        boolean present;
        private final IntBinaryOperator op;

        Reducing(int value, boolean present, IntBinaryOperator op) {
            this.value = value;
            this.present = present;
            this.op = op;
        }

        public void accept(int next) {
            value = present ? op.applyAsInt(value, next) : next;
            present = true;
        }
    }

    public final long count() {
        use();
        Spliterator<?> from = source.take();
        long size = size(from);
        if (size != -1) return size;
        Counting counting = new Counting();
        run(from, counting, false);
        return counting.count;
    }

    private static final class Counting extends Sink<Integer> {
        long count;

        public void accept(int value) {
            count++;
        }
    }

    public final boolean anyMatch(IntPredicate predicate) {
        return finds(predicate, true);
    }

    public final boolean allMatch(IntPredicate predicate) {
        return !finds(predicate, false);
    }

    public final boolean noneMatch(IntPredicate predicate) {
        return !finds(predicate, true);
    }

    private boolean finds(IntPredicate predicate, boolean wanted) {
        Objects.requireNonNull(predicate);
        return run(new Finding(predicate, wanted), true).found;
    }

    public final OptionalInt findFirst() {
        Finding result = run(new Finding(null, true), true);
        return result.found ? OptionalInt.of(result.value) : OptionalInt.empty();
    }

    public final OptionalInt findAny() {
        return findFirst();
    }

    /** The first element for which the predicate says what is wanted. */
    private static final class Finding extends Sink<Integer> {
        private final IntPredicate predicate;
        private final boolean wanted;
        boolean found;
        int value;

        Finding(IntPredicate predicate, boolean wanted) {
            this.predicate = predicate;
            this.wanted = wanted;
        }

        public void accept(int next) {
            if (found || (predicate != null && predicate.test(next) != wanted)) return;
            found = true;
            value = next;
        }

        boolean cancelled() {
            return found;
        }
    }

    public final int[] toArray() {
        return run(new Kept(), false).array();
    }

    public final <R> R collect(Supplier<R> supplier, ObjIntConsumer<R> accumulator, BiConsumer<R, R> combiner) {
        Objects.requireNonNull(supplier);
        Objects.requireNonNull(accumulator);
        Objects.requireNonNull(combiner);
        return run(new Collecting<>(supplier, accumulator), false).all;
    }

    private static final class Collecting<A> extends Sink<Integer> {
        private final Supplier<A> supplier;
        private final ObjIntConsumer<A> accumulator;
        A all;

        Collecting(Supplier<A> supplier, ObjIntConsumer<A> accumulator) {
            this.supplier = supplier;
            this.accumulator = accumulator;
        }

        void begin(long size) {
            all = supplier.get();
        }

        public void accept(int value) {
            accumulator.accept(all, value);
        }
    }

    public final IntSummaryStatistics summaryStatistics() {
        return collect(() -> new IntSummaryStatistics(), (all, value) -> all.accept(value), (to, from) -> to.combine(from));
    }

    public final int sum() {
        return (int) summaryStatistics().getSum();
    }

    public final OptionalDouble average() {
        IntSummaryStatistics all = summaryStatistics();
        return all.getCount() > 0 ? OptionalDouble.of(all.getAverage()) : OptionalDouble.empty();
    }

    public final OptionalInt min() {
        return reduce((a, b) -> Math.min(a, b));
    }

    public final OptionalInt max() {
        return reduce((a, b) -> Math.max(a, b));
    }

    /** Keeps elements. */
    static final class Kept extends Sink<Integer> {
        private int[] values = new int[8];
        int count;
        /** The first that nobody took. */
        private int next;

        public void accept(int value) {
            if (count == values.length) values = Arrays.copyOf(values, count * 2);
            values[count++] = value;
        }

        boolean has() {
            return next < count;
        }

        int take() {
            int value = values[next];
            if (++next == count) next = count = 0;
            return value;
        }

        void sort() {
            Arrays.sort(values, 0, count);
        }

        /** Gives all to the next one. Asks whether it has enough only if it was asked too. */
        void give(Sink<Integer> to, boolean asked) {
            to.begin(count);
            while (has() && !(asked && to.cancelled())) to.accept(take());
            to.end();
        }

        int[] array() {
            return Arrays.copyOf(values, count);
        }

        IntStream stream() {
            return StreamSupport.intStream(Spliterators.spliterator(values, 0, count, count < 2 ? Spliterator.ORDERED | Spliterator.IMMUTABLE : Spliterator.ORDERED), false);
        }
    }

    /** Sees the results of a stream from outside. */
    private static final class Pulled extends Stage.Pull<Integer> implements Spliterator.OfInt {
        private final Kept kept = new Kept();

        Pulled(Stage<Integer, ?> stage) {
            super(stage);
        }

        Sink<Integer> kept() {
            return kept;
        }

        boolean has() {
            return kept.has();
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (!fill()) return false;
            action.accept(kept.take());
            return true;
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            if (!all(new Each(action))) while (tryAdvance(action)) {}
        }

        public Spliterator.OfInt trySplit() {
            return null;
        }

        public Comparator<? super Integer> getComparator() {
            if (hasCharacteristics(SORTED)) return null;
            throw new IllegalStateException();
        }
    }

    private static final class Each extends Sink<Integer> {
        private final IntConsumer action;

        Each(IntConsumer action) {
            this.action = action;
        }

        public void accept(int value) {
            action.accept(value);
        }
    }

    /** One after the other. */
    static final class Joined implements Spliterator.OfInt {
        private final Spliterator.OfInt first;
        private final Spliterator.OfInt second;
        private boolean later;
        private final boolean sized;

        Joined(Spliterator.OfInt first, Spliterator.OfInt second) {
            this.first = first;
            this.second = second;
            sized = first.estimateSize() + second.estimateSize() >= 0;
        }

        public boolean tryAdvance(IntConsumer action) {
            if (!later) {
                if (first.tryAdvance(action)) return true;
                later = true;
            }
            return second.tryAdvance(action);
        }

        public void forEachRemaining(IntConsumer action) {
            if (!later) first.forEachRemaining(action);
            later = true;
            second.forEachRemaining(action);
        }

        public Spliterator.OfInt trySplit() {
            Spliterator.OfInt part = later ? second.trySplit() : first;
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

        public Comparator<? super Integer> getComparator() {
            if (!later) throw new IllegalStateException();
            return second.getComparator();
        }
    }

    /** From a first value on, each from the one before, as long as the condition says so. */
    static final class Iterated extends Spliterators.AbstractIntSpliterator {
        private int value;
        private final IntPredicate condition;
        private final IntUnaryOperator f;
        private boolean started;
        private boolean finished;

        Iterated(int seed, IntPredicate condition, IntUnaryOperator f) {
            super(Long.MAX_VALUE, ORDERED | IMMUTABLE | NONNULL);
            value = seed;
            this.condition = condition;
            this.f = f;
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (finished) return false;
            if (started) value = f.applyAsInt(value);
            started = true;
            if (condition != null && !condition.test(value)) {
                finished = true;
                return false;
            }
            action.accept(value);
            return true;
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            while (tryAdvance(action)) {}
        }
    }

    static final class Generated implements Spliterator.OfInt {
        private final IntSupplier supplier;
        private long estimate;

        Generated(IntSupplier supplier, long estimate) {
            this.supplier = supplier;
            this.estimate = estimate;
        }

        public long estimateSize() {
            return estimate;
        }

        public int characteristics() {
            return IMMUTABLE;
        }

        public Spliterator.OfInt trySplit() {
            return estimate == 0 ? null : new Generated(supplier, estimate >>>= 1);
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            action.accept(supplier.getAsInt());
            return true;
        }
    }

    static final class Building implements IntStream.Builder {
        private Kept kept = new Kept();

        public void accept(int t) {
            if (kept == null) throw new IllegalStateException();
            kept.accept(t);
        }

        public IntStream build() {
            if (kept == null) throw new IllegalStateException();
            Kept all = kept;
            kept = null;
            return all.stream();
        }
    }


    /** All numbers from one to another. */
    static final class Range implements Spliterator.OfInt {
        private int next;
        private long left;

        Range(int first, long end) {
            next = first;
            left = end - first;
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (left <= 0) return false;
            left--;
            action.accept(next++);
            return true;
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            long count = left;
            int first = next;
            left = 0;
            for (long i = 0; i < count; i++) action.accept(first++);
        }

        /** Of a long one it is an eighth. */
        public Spliterator.OfInt trySplit() {
            long size = left < 1 << 24 ? left / 2 : left / 8;
            if (size == 0) return null;
            Range part = new Range(next, next);
            part.left = size;
            next += size;
            left -= size;
            return part;
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return ORDERED | SIZED | SUBSIZED | IMMUTABLE | NONNULL | DISTINCT | SORTED;
        }

        public Comparator<? super Integer> getComparator() {
            return null;
        }
    }
}
