package java.util.stream;

import java.util.Arrays;
import java.util.Comparator;
import java.util.LongSummaryStatistics;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.BiConsumer;
import java.util.function.LongBinaryOperator;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import java.util.function.LongToDoubleFunction;
import java.util.function.LongToIntFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.ObjLongConsumer;
import java.util.function.Supplier;

/** A stream of numbers. */
class LongStage extends Stage<Long, LongStream> implements LongStream {
    LongStage(Stage.Source source) {
        super(source);
    }

    LongStage(Stage<?, ?> previous, int cleared, int set) {
        super(previous, cleared, set);
    }

    /** For the methods that a class of the program that is such a stream need not have. */
    static LongStream over(LongStream stream) {
        return StreamSupport.longStream(stream.spliterator(), stream.isParallel()).onClose(() -> stream.close());
    }

    /** That of a source has no operation. */
    Sink<?> before(Sink<Long> next) {
        return next;
    }

    public final Spliterator.OfLong spliterator() {
        use();
        return previous == null ? (Spliterator.OfLong) source.take() : new Pulled(this);
    }

    public final PrimitiveIterator.OfLong iterator() {
        return Spliterators.iterator(spliterator());
    }

    public final LongStream sequential() {
        return super.sequential();
    }

    public final LongStream parallel() {
        return super.parallel();
    }

    public final LongStream unordered() {
        if (!is(Spliterator.ORDERED)) return this;
        return new LongStage(this, Spliterator.ORDERED, 0) {
            Sink<?> before(Sink<Long> next) {
                return next;
            }
        };
    }

    public final LongStream filter(LongPredicate predicate) {
        Objects.requireNonNull(predicate);
        return new LongStage(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Long> next) {
                return filterSink(next, predicate);
            }
        };
    }

    private static Sink<Long> filterSink(Sink<Long> next, LongPredicate predicate) {
        return new Sink.Some<Long, Long>(next) {
            public void accept(long value) {
                if (predicate.test(value)) next.accept(value);
            }
        };
    }

    public final LongStream map(LongUnaryOperator mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Long> next) {
                return mapSink(next, mapper);
            }
        };
    }

    private static Sink<Long> mapSink(Sink<Long> next, LongUnaryOperator mapper) {
        return new Sink.Link<Long, Long>(next) {
            public void accept(long value) {
                next.accept(mapper.applyAsLong(value));
            }
        };
    }

    public final <U> Stream<U> mapToObj(LongFunction<? extends U> mapper) {
        Objects.requireNonNull(mapper);
        return mapToObj(mapper, Spliterator.SORTED | Spliterator.DISTINCT);
    }

    private <U> Stream<U> mapToObj(LongFunction<? extends U> mapper, int cleared) {
        return new RefStage<>(this, cleared, 0) {
            Sink<?> before(Sink<U> next) {
                return mapToObjSink(next, mapper);
            }
        };
    }

    private static <U> Sink<Long> mapToObjSink(Sink<U> next, LongFunction<? extends U> mapper) {
        return new Sink.Link<Long, U>(next) {
            public void accept(long value) {
                next.accept(mapper.apply(value));
            }
        };
    }

    public final IntStream mapToInt(LongToIntFunction mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Integer> next) {
                return mapToIntSink(next, mapper);
            }
        };
    }

    private static Sink<Long> mapToIntSink(Sink<Integer> next, LongToIntFunction mapper) {
        return new Sink.Link<Long, Integer>(next) {
            public void accept(long value) {
                next.accept(mapper.applyAsInt(value));
            }
        };
    }

    public final DoubleStream mapToDouble(LongToDoubleFunction mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Double> next) {
                return mapToDoubleSink(next, mapper);
            }
        };
    }

    private static Sink<Long> mapToDoubleSink(Sink<Double> next, LongToDoubleFunction mapper) {
        return new Sink.Link<Long, Double>(next) {
            public void accept(long value) {
                next.accept(mapper.applyAsDouble(value));
            }
        };
    }

    public final Stream<Long> boxed() {
        return mapToObj(value -> value, 0);
    }

    public final DoubleStream asDoubleStream() {
        return new DoubleStage(this, Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Double> next) {
                return asDoubleStreamSink(next);
            }
        };
    }

    private static Sink<Long> asDoubleStreamSink(Sink<Double> next) {
        return new Sink.Link<Long, Double>(next) {
            public void accept(long value) {
                next.accept((double) value);
            }
        };
    }

    public final LongStream flatMap(LongFunction<? extends LongStream> mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Long> next) {
                return flatMapSink(next, mapper);
            }
        };
    }

    private static Sink<Long> flatMapSink(Sink<Long> next, LongFunction<? extends LongStream> mapper) {
        return new Sink.Flat<Long, Long>(next) {
            public void accept(long value) {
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

    public final LongStream mapMulti(LongMapMultiConsumer mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Long> next) {
                return mapMultiSink(next, mapper);
            }
        };
    }

    private static Sink<Long> mapMultiSink(Sink<Long> next, LongMapMultiConsumer mapper) {
        return new Sink.Some<Long, Long>(next) {
            public void accept(long value) {
                mapper.accept(value, next);
            }
        };
    }

    public final LongStream distinct() {
        return boxed().distinct().mapToLong(value -> value);
    }

    public final LongStream sorted() {
        boolean sorted = is(Spliterator.SORTED);
        return new LongStage(this, 0, Spliterator.ORDERED | Spliterator.SORTED) {
            Sink<?> before(Sink<Long> next) {
                return sorted ? next : new Sorting(next);
            }
        };
    }

    private static final class Sorting extends Sink.Flat<Long, Long> {
        private final Kept kept = new Kept();

        Sorting(Sink<Long> next) {
            super(next);
        }

        void begin(long size) {}

        boolean cancelled() {
            asked = true;
            return false;
        }

        public void accept(long value) {
            kept.accept(value);
        }

        void end() {
            kept.sort();
            kept.give(next, asked);
        }
    }

    public final LongStream peek(LongConsumer action) {
        Objects.requireNonNull(action);
        return new LongStage(this, 0, 0) {
            Sink<?> before(Sink<Long> next) {
                return peekSink(next, action);
            }
        };
    }

    private static Sink<Long> peekSink(Sink<Long> next, LongConsumer action) {
        return new Sink.Link<Long, Long>(next) {
            public void accept(long value) {
                action.accept(value);
                next.accept(value);
            }
        };
    }

    public final LongStream limit(long maxSize) {
        return slice(0, checked(maxSize), STOPS | RESIZED);
    }

    public final LongStream skip(long n) {
        return checked(n) == 0 ? this : slice(n, Long.MAX_VALUE, RESIZED);
    }

    private LongStream slice(long skip, long limit, int set) {
        return new LongStage(this, 0, set) {
            Sink<?> before(Sink<Long> next) {
                return new Sink.Slice<>(next, skip, limit);
            }

            long resized(long size) {
                return Sink.Slice.size(previous.resized(size), skip, limit);
            }
        };
    }

    public final LongStream takeWhile(LongPredicate predicate) {
        Objects.requireNonNull(predicate);
        return new LongStage(this, Spliterator.SIZED, STOPS) {
            Sink<?> before(Sink<Long> next) {
                return takeWhileSink(next, predicate);
            }
        };
    }

    private static Sink<Long> takeWhileSink(Sink<Long> next, LongPredicate predicate) {
        return new Sink.Some<Long, Long>(next) {
            private boolean past;

            boolean cancelled() {
                return past || next.cancelled();
            }

            public void accept(long value) {
                if (!past && predicate.test(value)) next.accept(value);
                else past = true;
            }
        };
    }

    public final LongStream dropWhile(LongPredicate predicate) {
        Objects.requireNonNull(predicate);
        return new LongStage(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Long> next) {
                return dropWhileSink(next, predicate);
            }
        };
    }

    private static Sink<Long> dropWhileSink(Sink<Long> next, LongPredicate predicate) {
        return new Sink.Some<Long, Long>(next) {
            private boolean past;

            public void accept(long value) {
                if (!past && predicate.test(value)) return;
                past = true;
                next.accept(value);
            }
        };
    }

    public final void forEach(LongConsumer action) {
        if (previous == null) {
            use();
            ((Spliterator.OfLong) source.take()).forEachRemaining(action);
            return;
        }
        Objects.requireNonNull(action);
        run(new Each(action), false);
    }

    public final void forEachOrdered(LongConsumer action) {
        forEach(action);
    }

    public final long reduce(long identity, LongBinaryOperator accumulator) {
        Objects.requireNonNull(accumulator);
        return run(new Reducing(identity, true, accumulator), false).value;
    }

    public final OptionalLong reduce(LongBinaryOperator accumulator) {
        Objects.requireNonNull(accumulator);
        Reducing result = run(new Reducing(0, false, accumulator), false);
        return result.present ? OptionalLong.of(result.value) : OptionalLong.empty();
    }

    private static final class Reducing extends Sink<Long> {
        long value;
        boolean present;
        private final LongBinaryOperator op;

        Reducing(long value, boolean present, LongBinaryOperator op) {
            this.value = value;
            this.present = present;
            this.op = op;
        }

        public void accept(long next) {
            value = present ? op.applyAsLong(value, next) : next;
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

    private static final class Counting extends Sink<Long> {
        long count;

        public void accept(long value) {
            count++;
        }
    }

    public final boolean anyMatch(LongPredicate predicate) {
        return finds(predicate, true);
    }

    public final boolean allMatch(LongPredicate predicate) {
        return !finds(predicate, false);
    }

    public final boolean noneMatch(LongPredicate predicate) {
        return !finds(predicate, true);
    }

    private boolean finds(LongPredicate predicate, boolean wanted) {
        Objects.requireNonNull(predicate);
        return run(new Finding(predicate, wanted), true).found;
    }

    public final OptionalLong findFirst() {
        Finding result = run(new Finding(null, true), true);
        return result.found ? OptionalLong.of(result.value) : OptionalLong.empty();
    }

    public final OptionalLong findAny() {
        return findFirst();
    }

    /** The first element for which the predicate says what is wanted. */
    private static final class Finding extends Sink<Long> {
        private final LongPredicate predicate;
        private final boolean wanted;
        boolean found;
        long value;

        Finding(LongPredicate predicate, boolean wanted) {
            this.predicate = predicate;
            this.wanted = wanted;
        }

        public void accept(long next) {
            if (found || (predicate != null && predicate.test(next) != wanted)) return;
            found = true;
            value = next;
        }

        boolean cancelled() {
            return found;
        }
    }

    public final long[] toArray() {
        return run(new Kept(), false).array();
    }

    public final <R> R collect(Supplier<R> supplier, ObjLongConsumer<R> accumulator, BiConsumer<R, R> combiner) {
        Objects.requireNonNull(supplier);
        Objects.requireNonNull(accumulator);
        Objects.requireNonNull(combiner);
        return run(new Collecting<>(supplier, accumulator), false).all;
    }

    private static final class Collecting<A> extends Sink<Long> {
        private final Supplier<A> supplier;
        private final ObjLongConsumer<A> accumulator;
        A all;

        Collecting(Supplier<A> supplier, ObjLongConsumer<A> accumulator) {
            this.supplier = supplier;
            this.accumulator = accumulator;
        }

        void begin(long size) {
            all = supplier.get();
        }

        public void accept(long value) {
            accumulator.accept(all, value);
        }
    }

    public final LongSummaryStatistics summaryStatistics() {
        return collect(() -> new LongSummaryStatistics(), (all, value) -> all.accept(value), (to, from) -> to.combine(from));
    }

    public final long sum() {
        return summaryStatistics().getSum();
    }

    public final OptionalDouble average() {
        LongSummaryStatistics all = summaryStatistics();
        return all.getCount() > 0 ? OptionalDouble.of(all.getAverage()) : OptionalDouble.empty();
    }

    public final OptionalLong min() {
        return reduce((a, b) -> Math.min(a, b));
    }

    public final OptionalLong max() {
        return reduce((a, b) -> Math.max(a, b));
    }

    /** Keeps elements. */
    static final class Kept extends Sink<Long> {
        private long[] values = new long[8];
        int count;
        /** The first that nobody took. */
        private int next;

        public void accept(long value) {
            if (count == values.length) values = Arrays.copyOf(values, count * 2);
            values[count++] = value;
        }

        boolean has() {
            return next < count;
        }

        long take() {
            long value = values[next];
            if (++next == count) next = count = 0;
            return value;
        }

        void sort() {
            Arrays.sort(values, 0, count);
        }

        /** Gives all to the next one. Asks whether it has enough only if it was asked too. */
        void give(Sink<Long> to, boolean asked) {
            to.begin(count);
            while (has() && !(asked && to.cancelled())) to.accept(take());
            to.end();
        }

        long[] array() {
            return Arrays.copyOf(values, count);
        }

        LongStream stream() {
            return StreamSupport.longStream(Spliterators.spliterator(values, 0, count, count < 2 ? Spliterator.ORDERED | Spliterator.IMMUTABLE : Spliterator.ORDERED), false);
        }
    }

    /** Sees the results of a stream from outside. */
    private static final class Pulled extends Stage.Pull<Long> implements Spliterator.OfLong {
        private final Kept kept = new Kept();

        Pulled(Stage<Long, ?> stage) {
            super(stage);
        }

        Sink<Long> kept() {
            return kept;
        }

        boolean has() {
            return kept.has();
        }

        public boolean tryAdvance(LongConsumer action) {
            Objects.requireNonNull(action);
            if (!fill()) return false;
            action.accept(kept.take());
            return true;
        }

        public void forEachRemaining(LongConsumer action) {
            Objects.requireNonNull(action);
            if (!all(new Each(action))) while (tryAdvance(action)) {}
        }

        public Spliterator.OfLong trySplit() {
            return null;
        }

        public Comparator<? super Long> getComparator() {
            if (hasCharacteristics(SORTED)) return null;
            throw new IllegalStateException();
        }
    }

    private static final class Each extends Sink<Long> {
        private final LongConsumer action;

        Each(LongConsumer action) {
            this.action = action;
        }

        public void accept(long value) {
            action.accept(value);
        }
    }

    /** One after the other. */
    static final class Joined implements Spliterator.OfLong {
        private final Spliterator.OfLong first;
        private final Spliterator.OfLong second;
        private boolean later;
        private final boolean sized;

        Joined(Spliterator.OfLong first, Spliterator.OfLong second) {
            this.first = first;
            this.second = second;
            sized = first.estimateSize() + second.estimateSize() >= 0;
        }

        public boolean tryAdvance(LongConsumer action) {
            if (!later) {
                if (first.tryAdvance(action)) return true;
                later = true;
            }
            return second.tryAdvance(action);
        }

        public void forEachRemaining(LongConsumer action) {
            if (!later) first.forEachRemaining(action);
            later = true;
            second.forEachRemaining(action);
        }

        public Spliterator.OfLong trySplit() {
            Spliterator.OfLong part = later ? second.trySplit() : first;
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

        public Comparator<? super Long> getComparator() {
            if (!later) throw new IllegalStateException();
            return second.getComparator();
        }
    }

    /** From a first value on, each from the one before, as long as the condition says so. */
    static final class Iterated extends Spliterators.AbstractLongSpliterator {
        private long value;
        private final LongPredicate condition;
        private final LongUnaryOperator f;
        private boolean started;
        private boolean finished;

        Iterated(long seed, LongPredicate condition, LongUnaryOperator f) {
            super(Long.MAX_VALUE, ORDERED | IMMUTABLE | NONNULL);
            value = seed;
            this.condition = condition;
            this.f = f;
        }

        public boolean tryAdvance(LongConsumer action) {
            Objects.requireNonNull(action);
            if (finished) return false;
            if (started) value = f.applyAsLong(value);
            started = true;
            if (condition != null && !condition.test(value)) {
                finished = true;
                return false;
            }
            action.accept(value);
            return true;
        }

        public void forEachRemaining(LongConsumer action) {
            Objects.requireNonNull(action);
            while (tryAdvance(action)) {}
        }
    }

    static final class Generated implements Spliterator.OfLong {
        private final LongSupplier supplier;
        private long estimate;

        Generated(LongSupplier supplier, long estimate) {
            this.supplier = supplier;
            this.estimate = estimate;
        }

        public long estimateSize() {
            return estimate;
        }

        public int characteristics() {
            return IMMUTABLE;
        }

        public Spliterator.OfLong trySplit() {
            return estimate == 0 ? null : new Generated(supplier, estimate >>>= 1);
        }

        public boolean tryAdvance(LongConsumer action) {
            Objects.requireNonNull(action);
            action.accept(supplier.getAsLong());
            return true;
        }
    }

    static final class Building implements LongStream.Builder {
        private Kept kept = new Kept();

        public void accept(long t) {
            if (kept == null) throw new IllegalStateException();
            kept.accept(t);
        }

        public LongStream build() {
            if (kept == null) throw new IllegalStateException();
            Kept all = kept;
            kept = null;
            return all.stream();
        }
    }


    /** With the last one. */
    static Spliterator.OfLong range(long first, long last) {
        if (last - first >= 0 && last - first + 1 > 0) return new Range(first, last);
        // More than a long can count.
        long middle = first + Long.divideUnsigned(last - first, 2);
        return new Joined(range(first, middle), range(middle + 1, last));
    }

    /** All numbers from one to another. */
    static final class Range implements Spliterator.OfLong {
        private long next;
        private long left;

        Range(long first, long last) {
            next = first;
            left = last - first + 1;
        }

        public boolean tryAdvance(LongConsumer action) {
            Objects.requireNonNull(action);
            if (left <= 0) return false;
            left--;
            action.accept(next++);
            return true;
        }

        public void forEachRemaining(LongConsumer action) {
            Objects.requireNonNull(action);
            long count = left;
            long first = next;
            left = 0;
            for (long i = 0; i < count; i++) action.accept(first++);
        }

        /** Of a long one it is an eighth. */
        public Spliterator.OfLong trySplit() {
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

        public Comparator<? super Long> getComparator() {
            return null;
        }
    }
}
