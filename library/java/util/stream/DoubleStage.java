package java.util.stream;

import java.util.Arrays;
import java.util.Comparator;
import java.util.DoubleSummaryStatistics;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.PrimitiveIterator;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.function.BiConsumer;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleToIntFunction;
import java.util.function.DoubleToLongFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.ObjDoubleConsumer;
import java.util.function.Supplier;

/** A stream of numbers. */
class DoubleStage extends Stage<Double, DoubleStream> implements DoubleStream {
    DoubleStage(Stage.Source source) {
        super(source);
    }

    DoubleStage(Stage<?, ?> previous, int cleared, int set) {
        super(previous, cleared, set);
    }

    /** For the methods that a class of the program that is such a stream need not have. */
    static DoubleStream over(DoubleStream stream) {
        return StreamSupport.doubleStream(stream.spliterator(), stream.isParallel()).onClose(() -> stream.close());
    }

    /** That of a source has no operation. */
    Sink<?> before(Sink<Double> next) {
        return next;
    }

    public final Spliterator.OfDouble spliterator() {
        use();
        return previous == null ? (Spliterator.OfDouble) source.take() : new Pulled(this);
    }

    public final PrimitiveIterator.OfDouble iterator() {
        return Spliterators.iterator(spliterator());
    }

    public final DoubleStream sequential() {
        return super.sequential();
    }

    public final DoubleStream parallel() {
        return super.parallel();
    }

    public final DoubleStream unordered() {
        if (!is(Spliterator.ORDERED)) return this;
        return new DoubleStage(this, Spliterator.ORDERED, 0) {
            Sink<?> before(Sink<Double> next) {
                return next;
            }
        };
    }

    public final DoubleStream filter(DoublePredicate predicate) {
        Objects.requireNonNull(predicate);
        return new DoubleStage(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Double> next) {
                return filterSink(next, predicate);
            }
        };
    }

    private static Sink<Double> filterSink(Sink<Double> next, DoublePredicate predicate) {
        return new Sink.Some<Double, Double>(next) {
            public void accept(double value) {
                if (predicate.test(value)) next.accept(value);
            }
        };
    }

    public final DoubleStream map(DoubleUnaryOperator mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Double> next) {
                return mapSink(next, mapper);
            }
        };
    }

    private static Sink<Double> mapSink(Sink<Double> next, DoubleUnaryOperator mapper) {
        return new Sink.Link<Double, Double>(next) {
            public void accept(double value) {
                next.accept(mapper.applyAsDouble(value));
            }
        };
    }

    public final <U> Stream<U> mapToObj(DoubleFunction<? extends U> mapper) {
        Objects.requireNonNull(mapper);
        return mapToObj(mapper, Spliterator.SORTED | Spliterator.DISTINCT);
    }

    private <U> Stream<U> mapToObj(DoubleFunction<? extends U> mapper, int cleared) {
        return new RefStage<>(this, cleared, 0) {
            Sink<?> before(Sink<U> next) {
                return mapToObjSink(next, mapper);
            }
        };
    }

    private static <U> Sink<Double> mapToObjSink(Sink<U> next, DoubleFunction<? extends U> mapper) {
        return new Sink.Link<Double, U>(next) {
            public void accept(double value) {
                next.accept(mapper.apply(value));
            }
        };
    }

    public final IntStream mapToInt(DoubleToIntFunction mapper) {
        Objects.requireNonNull(mapper);
        return new IntStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Integer> next) {
                return mapToIntSink(next, mapper);
            }
        };
    }

    private static Sink<Double> mapToIntSink(Sink<Integer> next, DoubleToIntFunction mapper) {
        return new Sink.Link<Double, Integer>(next) {
            public void accept(double value) {
                next.accept(mapper.applyAsInt(value));
            }
        };
    }

    public final LongStream mapToLong(DoubleToLongFunction mapper) {
        Objects.requireNonNull(mapper);
        return new LongStage(this, Spliterator.SORTED | Spliterator.DISTINCT, 0) {
            Sink<?> before(Sink<Long> next) {
                return mapToLongSink(next, mapper);
            }
        };
    }

    private static Sink<Double> mapToLongSink(Sink<Long> next, DoubleToLongFunction mapper) {
        return new Sink.Link<Double, Long>(next) {
            public void accept(double value) {
                next.accept(mapper.applyAsLong(value));
            }
        };
    }

    public final Stream<Double> boxed() {
        return mapToObj(value -> value, 0);
    }

    public final DoubleStream flatMap(DoubleFunction<? extends DoubleStream> mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Double> next) {
                return flatMapSink(next, mapper);
            }
        };
    }

    private static Sink<Double> flatMapSink(Sink<Double> next, DoubleFunction<? extends DoubleStream> mapper) {
        return new Sink.Flat<Double, Double>(next) {
            public void accept(double value) {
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

    public final DoubleStream mapMulti(DoubleMapMultiConsumer mapper) {
        Objects.requireNonNull(mapper);
        return new DoubleStage(this, Spliterator.SORTED | Spliterator.DISTINCT | Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Double> next) {
                return mapMultiSink(next, mapper);
            }
        };
    }

    private static Sink<Double> mapMultiSink(Sink<Double> next, DoubleMapMultiConsumer mapper) {
        return new Sink.Some<Double, Double>(next) {
            public void accept(double value) {
                mapper.accept(value, next);
            }
        };
    }

    public final DoubleStream distinct() {
        return boxed().distinct().mapToDouble(value -> value);
    }

    public final DoubleStream sorted() {
        boolean sorted = is(Spliterator.SORTED);
        return new DoubleStage(this, 0, Spliterator.ORDERED | Spliterator.SORTED) {
            Sink<?> before(Sink<Double> next) {
                return sorted ? next : new Sorting(next);
            }
        };
    }

    private static final class Sorting extends Sink.Flat<Double, Double> {
        private final Kept kept = new Kept();

        Sorting(Sink<Double> next) {
            super(next);
        }

        void begin(long size) {}

        boolean cancelled() {
            asked = true;
            return false;
        }

        public void accept(double value) {
            kept.accept(value);
        }

        void end() {
            kept.sort();
            kept.give(next, asked);
        }
    }

    public final DoubleStream peek(DoubleConsumer action) {
        Objects.requireNonNull(action);
        return new DoubleStage(this, 0, 0) {
            Sink<?> before(Sink<Double> next) {
                return peekSink(next, action);
            }
        };
    }

    private static Sink<Double> peekSink(Sink<Double> next, DoubleConsumer action) {
        return new Sink.Link<Double, Double>(next) {
            public void accept(double value) {
                action.accept(value);
                next.accept(value);
            }
        };
    }

    public final DoubleStream limit(long maxSize) {
        return slice(0, checked(maxSize), STOPS | RESIZED);
    }

    public final DoubleStream skip(long n) {
        return checked(n) == 0 ? this : slice(n, Long.MAX_VALUE, RESIZED);
    }

    private DoubleStream slice(long skip, long limit, int set) {
        return new DoubleStage(this, 0, set) {
            Sink<?> before(Sink<Double> next) {
                return new Sink.Slice<>(next, skip, limit);
            }

            long resized(long size) {
                return Sink.Slice.size(previous.resized(size), skip, limit);
            }
        };
    }

    public final DoubleStream takeWhile(DoublePredicate predicate) {
        Objects.requireNonNull(predicate);
        return new DoubleStage(this, Spliterator.SIZED, STOPS) {
            Sink<?> before(Sink<Double> next) {
                return takeWhileSink(next, predicate);
            }
        };
    }

    private static Sink<Double> takeWhileSink(Sink<Double> next, DoublePredicate predicate) {
        return new Sink.Some<Double, Double>(next) {
            private boolean past;

            boolean cancelled() {
                return past || next.cancelled();
            }

            public void accept(double value) {
                if (!past && predicate.test(value)) next.accept(value);
                else past = true;
            }
        };
    }

    public final DoubleStream dropWhile(DoublePredicate predicate) {
        Objects.requireNonNull(predicate);
        return new DoubleStage(this, Spliterator.SIZED, 0) {
            Sink<?> before(Sink<Double> next) {
                return dropWhileSink(next, predicate);
            }
        };
    }

    private static Sink<Double> dropWhileSink(Sink<Double> next, DoublePredicate predicate) {
        return new Sink.Some<Double, Double>(next) {
            private boolean past;

            public void accept(double value) {
                if (!past && predicate.test(value)) return;
                past = true;
                next.accept(value);
            }
        };
    }

    public final void forEach(DoubleConsumer action) {
        if (previous == null) {
            use();
            ((Spliterator.OfDouble) source.take()).forEachRemaining(action);
            return;
        }
        Objects.requireNonNull(action);
        run(new Each(action), false);
    }

    public final void forEachOrdered(DoubleConsumer action) {
        forEach(action);
    }

    public final double reduce(double identity, DoubleBinaryOperator accumulator) {
        Objects.requireNonNull(accumulator);
        return run(new Reducing(identity, true, accumulator), false).value;
    }

    public final OptionalDouble reduce(DoubleBinaryOperator accumulator) {
        Objects.requireNonNull(accumulator);
        Reducing result = run(new Reducing(0, false, accumulator), false);
        return result.present ? OptionalDouble.of(result.value) : OptionalDouble.empty();
    }

    private static final class Reducing extends Sink<Double> {
        double value;
        boolean present;
        private final DoubleBinaryOperator op;

        Reducing(double value, boolean present, DoubleBinaryOperator op) {
            this.value = value;
            this.present = present;
            this.op = op;
        }

        public void accept(double next) {
            value = present ? op.applyAsDouble(value, next) : next;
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

    private static final class Counting extends Sink<Double> {
        long count;

        public void accept(double value) {
            count++;
        }
    }

    public final boolean anyMatch(DoublePredicate predicate) {
        return finds(predicate, true);
    }

    public final boolean allMatch(DoublePredicate predicate) {
        return !finds(predicate, false);
    }

    public final boolean noneMatch(DoublePredicate predicate) {
        return !finds(predicate, true);
    }

    private boolean finds(DoublePredicate predicate, boolean wanted) {
        Objects.requireNonNull(predicate);
        return run(new Finding(predicate, wanted), true).found;
    }

    public final OptionalDouble findFirst() {
        Finding result = run(new Finding(null, true), true);
        return result.found ? OptionalDouble.of(result.value) : OptionalDouble.empty();
    }

    public final OptionalDouble findAny() {
        return findFirst();
    }

    /** The first element for which the predicate says what is wanted. */
    private static final class Finding extends Sink<Double> {
        private final DoublePredicate predicate;
        private final boolean wanted;
        boolean found;
        double value;

        Finding(DoublePredicate predicate, boolean wanted) {
            this.predicate = predicate;
            this.wanted = wanted;
        }

        public void accept(double next) {
            if (found || (predicate != null && predicate.test(next) != wanted)) return;
            found = true;
            value = next;
        }

        boolean cancelled() {
            return found;
        }
    }

    public final double[] toArray() {
        return run(new Kept(), false).array();
    }

    public final <R> R collect(Supplier<R> supplier, ObjDoubleConsumer<R> accumulator, BiConsumer<R, R> combiner) {
        Objects.requireNonNull(supplier);
        Objects.requireNonNull(accumulator);
        Objects.requireNonNull(combiner);
        return run(new Collecting<>(supplier, accumulator), false).all;
    }

    private static final class Collecting<A> extends Sink<Double> {
        private final Supplier<A> supplier;
        private final ObjDoubleConsumer<A> accumulator;
        A all;

        Collecting(Supplier<A> supplier, ObjDoubleConsumer<A> accumulator) {
            this.supplier = supplier;
            this.accumulator = accumulator;
        }

        void begin(long size) {
            all = supplier.get();
        }

        public void accept(double value) {
            accumulator.accept(all, value);
        }
    }

    public final DoubleSummaryStatistics summaryStatistics() {
        return collect(() -> new DoubleSummaryStatistics(), (all, value) -> all.accept(value), (to, from) -> to.combine(from));
    }

    public final double sum() {
        return summaryStatistics().getSum();
    }

    public final OptionalDouble average() {
        DoubleSummaryStatistics all = summaryStatistics();
        return all.getCount() > 0 ? OptionalDouble.of(all.getAverage()) : OptionalDouble.empty();
    }

    public final OptionalDouble min() {
        return reduce((a, b) -> Math.min(a, b));
    }

    public final OptionalDouble max() {
        return reduce((a, b) -> Math.max(a, b));
    }

    /** Keeps elements. */
    static final class Kept extends Sink<Double> {
        private double[] values = new double[8];
        int count;
        /** The first that nobody took. */
        private int next;

        public void accept(double value) {
            if (count == values.length) values = Arrays.copyOf(values, count * 2);
            values[count++] = value;
        }

        boolean has() {
            return next < count;
        }

        double take() {
            double value = values[next];
            if (++next == count) next = count = 0;
            return value;
        }

        void sort() {
            Arrays.sort(values, 0, count);
        }

        /** Gives all to the next one. Asks whether it has enough only if it was asked too. */
        void give(Sink<Double> to, boolean asked) {
            to.begin(count);
            while (has() && !(asked && to.cancelled())) to.accept(take());
            to.end();
        }

        double[] array() {
            return Arrays.copyOf(values, count);
        }

        DoubleStream stream() {
            return StreamSupport.doubleStream(Spliterators.spliterator(values, 0, count, count < 2 ? Spliterator.ORDERED | Spliterator.IMMUTABLE : Spliterator.ORDERED), false);
        }
    }

    /** Sees the results of a stream from outside. */
    private static final class Pulled extends Stage.Pull<Double> implements Spliterator.OfDouble {
        private final Kept kept = new Kept();

        Pulled(Stage<Double, ?> stage) {
            super(stage);
        }

        Sink<Double> kept() {
            return kept;
        }

        boolean has() {
            return kept.has();
        }

        public boolean tryAdvance(DoubleConsumer action) {
            Objects.requireNonNull(action);
            if (!fill()) return false;
            action.accept(kept.take());
            return true;
        }

        public void forEachRemaining(DoubleConsumer action) {
            Objects.requireNonNull(action);
            if (!all(new Each(action))) while (tryAdvance(action)) {}
        }

        public Spliterator.OfDouble trySplit() {
            return null;
        }

        public Comparator<? super Double> getComparator() {
            if (hasCharacteristics(SORTED)) return null;
            throw new IllegalStateException();
        }
    }

    private static final class Each extends Sink<Double> {
        private final DoubleConsumer action;

        Each(DoubleConsumer action) {
            this.action = action;
        }

        public void accept(double value) {
            action.accept(value);
        }
    }

    /** One after the other. */
    static final class Joined implements Spliterator.OfDouble {
        private final Spliterator.OfDouble first;
        private final Spliterator.OfDouble second;
        private boolean later;
        private final boolean sized;

        Joined(Spliterator.OfDouble first, Spliterator.OfDouble second) {
            this.first = first;
            this.second = second;
            sized = first.estimateSize() + second.estimateSize() >= 0;
        }

        public boolean tryAdvance(DoubleConsumer action) {
            if (!later) {
                if (first.tryAdvance(action)) return true;
                later = true;
            }
            return second.tryAdvance(action);
        }

        public void forEachRemaining(DoubleConsumer action) {
            if (!later) first.forEachRemaining(action);
            later = true;
            second.forEachRemaining(action);
        }

        public Spliterator.OfDouble trySplit() {
            Spliterator.OfDouble part = later ? second.trySplit() : first;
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

        public Comparator<? super Double> getComparator() {
            if (!later) throw new IllegalStateException();
            return second.getComparator();
        }
    }

    /** From a first value on, each from the one before, as long as the condition says so. */
    static final class Iterated extends Spliterators.AbstractDoubleSpliterator {
        private double value;
        private final DoublePredicate condition;
        private final DoubleUnaryOperator f;
        private boolean started;
        private boolean finished;

        Iterated(double seed, DoublePredicate condition, DoubleUnaryOperator f) {
            super(Long.MAX_VALUE, ORDERED | IMMUTABLE | NONNULL);
            value = seed;
            this.condition = condition;
            this.f = f;
        }

        public boolean tryAdvance(DoubleConsumer action) {
            Objects.requireNonNull(action);
            if (finished) return false;
            if (started) value = f.applyAsDouble(value);
            started = true;
            if (condition != null && !condition.test(value)) {
                finished = true;
                return false;
            }
            action.accept(value);
            return true;
        }

        public void forEachRemaining(DoubleConsumer action) {
            Objects.requireNonNull(action);
            while (tryAdvance(action)) {}
        }
    }

    static final class Generated implements Spliterator.OfDouble {
        private final DoubleSupplier supplier;
        private long estimate;

        Generated(DoubleSupplier supplier, long estimate) {
            this.supplier = supplier;
            this.estimate = estimate;
        }

        public long estimateSize() {
            return estimate;
        }

        public int characteristics() {
            return IMMUTABLE;
        }

        public Spliterator.OfDouble trySplit() {
            return estimate == 0 ? null : new Generated(supplier, estimate >>>= 1);
        }

        public boolean tryAdvance(DoubleConsumer action) {
            Objects.requireNonNull(action);
            action.accept(supplier.getAsDouble());
            return true;
        }
    }

    static final class Building implements DoubleStream.Builder {
        private Kept kept = new Kept();

        public void accept(double t) {
            if (kept == null) throw new IllegalStateException();
            kept.accept(t);
        }

        public DoubleStream build() {
            if (kept == null) throw new IllegalStateException();
            Kept all = kept;
            kept = null;
            return all.stream();
        }
    }

}
