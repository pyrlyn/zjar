package java.util.stream;

import java.util.Objects;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;
import java.util.function.Supplier;

/**
 * A stream: the source, or an operation on another stream. The last operation makes a chain of sinks, from its own
 * to that of the first one, and the source gives its elements to it. What refers to another object here had it when it
 * was made, so no stream leads back to itself.
 *
 * There is one thread, and a parallel stream is one that only says so.
 */
abstract class Stage<T, S extends BaseStream<T, S>> implements BaseStream<T, S> {
    /** What is known of the elements: some characteristics of a Spliterator, and these two. */
    static final int KNOWN = Spliterator.DISTINCT | Spliterator.SORTED | Spliterator.ORDERED | Spliterator.SIZED;
    /** An operation can have enough before the end. */
    static final int STOPS = 1 << 20;
    /** An operation changes the size, but it is known. */
    static final int RESIZED = 1 << 21;

    final Source source;
    /** Null for the source. */
    final Stage<?, ?> previous;
    final int flags;
    private boolean used;

    Stage(Source source) {
        this.source = source;
        previous = null;
        flags = source.flags;
    }

    Stage(Stage<?, ?> previous, int cleared, int set) {
        previous.use();
        this.previous = previous;
        source = previous.source;
        flags = previous.flags & ~cleared | set;
    }

    /** What gives the elements, and what all streams on it share. */
    abstract static class Source {
        private Spliterator<?> spliterator;
        private Supplier<? extends Spliterator<?>> supplier;
        final int flags;
        Runnable closing;
        boolean parallel;

        Source(Spliterator<?> spliterator, boolean parallel) {
            this.spliterator = spliterator;
            int known = spliterator.characteristics() & KNOWN;
            // Another order than that of the elements themselves counts for nothing.
            flags = (known & Spliterator.SORTED) != 0 && spliterator.getComparator() != null ? known & ~Spliterator.SORTED : known;
            this.parallel = parallel;
        }

        Source(Supplier<? extends Spliterator<?>> supplier, int characteristics, boolean parallel) {
            this.supplier = supplier;
            flags = characteristics & KNOWN;
            this.parallel = parallel;
        }

        /** Can be called once. */
        final Spliterator<?> take() {
            Spliterator<?> taken = spliterator;
            if (taken == null && supplier != null) taken = supplier.get();
            if (taken == null) throw new IllegalStateException("source already consumed or closed");
            forget();
            return taken;
        }

        final void forget() {
            spliterator = null;
            supplier = null;
        }

        abstract boolean one(Spliterator<?> from, Sink<?> to);

        abstract void all(Spliterator<?> from, Sink<?> to);
    }

    static final class OfRef extends Source {
        OfRef(Spliterator<?> spliterator, boolean parallel) {
            super(spliterator, parallel);
        }

        OfRef(Supplier<? extends Spliterator<?>> supplier, int characteristics, boolean parallel) {
            super(supplier, characteristics, parallel);
        }

        @SuppressWarnings("unchecked")
        boolean one(Spliterator<?> from, Sink<?> to) {
            return ((Spliterator<Object>) from).tryAdvance((Consumer<Object>) to);
        }

        @SuppressWarnings("unchecked")
        void all(Spliterator<?> from, Sink<?> to) {
            ((Spliterator<Object>) from).forEachRemaining((Consumer<Object>) to);
        }
    }

    static final class OfInt extends Source {
        OfInt(Spliterator<?> spliterator, boolean parallel) {
            super(spliterator, parallel);
        }

        OfInt(Supplier<? extends Spliterator<?>> supplier, int characteristics, boolean parallel) {
            super(supplier, characteristics, parallel);
        }

        boolean one(Spliterator<?> from, Sink<?> to) {
            return ((Spliterator.OfInt) from).tryAdvance((IntConsumer) to);
        }

        void all(Spliterator<?> from, Sink<?> to) {
            ((Spliterator.OfInt) from).forEachRemaining((IntConsumer) to);
        }
    }

    static final class OfLong extends Source {
        OfLong(Spliterator<?> spliterator, boolean parallel) {
            super(spliterator, parallel);
        }

        OfLong(Supplier<? extends Spliterator<?>> supplier, int characteristics, boolean parallel) {
            super(supplier, characteristics, parallel);
        }

        boolean one(Spliterator<?> from, Sink<?> to) {
            return ((Spliterator.OfLong) from).tryAdvance((LongConsumer) to);
        }

        void all(Spliterator<?> from, Sink<?> to) {
            ((Spliterator.OfLong) from).forEachRemaining((LongConsumer) to);
        }
    }

    static final class OfDouble extends Source {
        OfDouble(Spliterator<?> spliterator, boolean parallel) {
            super(spliterator, parallel);
        }

        OfDouble(Supplier<? extends Spliterator<?>> supplier, int characteristics, boolean parallel) {
            super(supplier, characteristics, parallel);
        }

        boolean one(Spliterator<?> from, Sink<?> to) {
            return ((Spliterator.OfDouble) from).tryAdvance((DoubleConsumer) to);
        }

        void all(Spliterator<?> from, Sink<?> to) {
            ((Spliterator.OfDouble) from).forEachRemaining((DoubleConsumer) to);
        }
    }

    /** The sink that does this operation and gives its results to the next one. */
    abstract Sink<?> before(Sink<T> next);

    final void use() {
        if (used) throw new IllegalStateException("stream has already been operated upon or closed");
        used = true;
    }

    final boolean is(int flag) {
        return (flags & flag) != 0;
    }

    final Sink<?> chain(Sink<T> last) {
        return previous == null ? last : previous.link(before(last));
    }

    /** The sink takes what this stage gives. */
    @SuppressWarnings("unchecked")
    private Sink<?> link(Sink<?> next) {
        return chain((Sink<T>) next);
    }

    /** Gives all elements to the last operation. */
    final <K extends Sink<T>> K run(K last, boolean stops) {
        use();
        run(source.take(), last, stops);
        return last;
    }

    final void run(Spliterator<?> from, Sink<T> last, boolean stops) {
        Sink<?> first = chain(last);
        first.begin(from.getExactSizeIfKnown());
        if (!stops && !is(STOPS)) source.all(from, first);
        else while (!first.cancelled() && source.one(from, first)) {}
        first.end();
    }

    /** How many elements there are, or -1 if only going through them tells. */
    final long size(Spliterator<?> from) {
        if (!is(Spliterator.SIZED)) return -1;
        return is(RESIZED) ? resized(from.getExactSizeIfKnown()) : from.getExactSizeIfKnown();
    }

    /** @param size of the source */
    long resized(long size) {
        return previous == null ? size : previous.resized(size);
    }

    static long checked(long count) {
        if (count < 0) throw new IllegalArgumentException(Long.toString(count));
        return count;
    }

    public final boolean isParallel() {
        return source.parallel;
    }

    @SuppressWarnings("unchecked")
    private S self() {
        return (S) this;
    }

    public S sequential() {
        source.parallel = false;
        return self();
    }

    public S parallel() {
        source.parallel = true;
        return self();
    }

    public final S onClose(Runnable closeHandler) {
        if (used) throw new IllegalStateException("stream has already been operated upon or closed");
        Objects.requireNonNull(closeHandler);
        Runnable before = source.closing;
        source.closing = before == null ? closeHandler : new Both(before, closeHandler);
        return self();
    }

    /** Runs the second one even if the first one throws. A class, so that the compiler can tell those of different streams apart. */
    static final class Both implements Runnable {
        private final Runnable first;
        private final Runnable second;

        Both(Runnable first, Runnable second) {
            this.first = first;
            this.second = second;
        }

        public void run() {
            try {
                first.run();
            } catch (Throwable thrown) {
                try {
                    second.run();
                } catch (Throwable other) {
                    if (other != thrown) thrown.addSuppressed(other);
                }
                throw thrown;
            }
            second.run();
        }
    }

    public final void close() {
        used = true;
        source.forget();
        Runnable closing = source.closing;
        source.closing = null;
        if (closing != null) closing.run();
    }

    /** Goes through the results of a stream one by one: it keeps those that an element of the source led to. */
    abstract static class Pull<T> {
        private final Stage<T, ?> stage;
        private Spliterator<?> from;
        private Sink<?> first;
        private boolean finished;

        Pull(Stage<T, ?> stage) {
            this.stage = stage;
        }

        /** Keeps what it gets. */
        abstract Sink<T> kept();

        abstract boolean has();

        private Spliterator<?> from() {
            if (from == null) from = stage.source.take();
            return from;
        }

        /** Whether there is another result. */
        final boolean fill() {
            if (first == null) {
                if (finished) return false;
                Spliterator<?> source = from();
                first = stage.chain(kept());
                first.begin(source.getExactSizeIfKnown());
            }
            while (!has()) {
                if (finished) return false;
                if (first.cancelled() || !stage.source.one(from, first)) {
                    finished = true;
                    first.end();
                }
            }
            return true;
        }

        /** Whether the sink got all: the first call can go the short way. */
        final boolean all(Sink<T> last) {
            if (first != null || finished) return false;
            finished = true;
            stage.run(from(), last, false);
            return true;
        }

        public final long estimateSize() {
            Spliterator<?> source = from();
            long size = stage.size(source);
            return size == -1 ? source.estimateSize() : size;
        }

        public final long getExactSizeIfKnown() {
            return stage.is(Spliterator.SIZED) ? stage.size(from()) : -1;
        }

        public final int characteristics() {
            int known = stage.flags & KNOWN;
            if ((known & Spliterator.SIZED) == 0) return known;
            return known & ~Spliterator.SIZED | from().characteristics() & (Spliterator.SIZED | Spliterator.SUBSIZED);
        }
    }
}
