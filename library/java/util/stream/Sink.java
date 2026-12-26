package java.util.stream;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

/**
 * Takes the elements of a stream one by one. A class has one of the methods {@code accept}: that for its elements. The
 * others are for a source that gives them in another form.
 */
abstract class Sink<T> implements Consumer<T>, IntConsumer, LongConsumer, DoubleConsumer {
    /** Before the first one. The size is -1 if it is not known. */
    void begin(long size) {}

    void end() {}

    /** Whether more elements change nothing. */
    boolean cancelled() {
        return false;
    }

    @SuppressWarnings("unchecked")
    private T boxed(Object value) {
        return (T) value;
    }

    public void accept(T value) {
        if (value instanceof Integer) accept((int) (Integer) value);
        else if (value instanceof Long) accept((long) (Long) value);
        else accept((double) (Double) value);
    }

    public void accept(int value) {
        accept(boxed(value));
    }

    public void accept(long value) {
        accept(boxed(value));
    }

    public void accept(double value) {
        accept(boxed(value));
    }

    /** Gives elements to the next one. */
    abstract static class Link<T, R> extends Sink<T> {
        final Sink<R> next;

        Link(Sink<R> next) {
            this.next = next;
        }

        void begin(long size) {
            next.begin(size);
        }

        void end() {
            next.end();
        }

        boolean cancelled() {
            return next.cancelled();
        }
    }

    /** That of an operation after which the number of the elements is not known. */
    abstract static class Some<T, R> extends Link<T, R> {
        Some(Sink<R> next) {
            super(next);
        }

        void begin(long size) {
            next.begin(-1);
        }
    }

    /** Gives all elements of a stream for each one. */
    abstract static class Flat<T, R> extends Some<T, R> {
        /** Only then can the next one have enough before the end. */
        boolean asked;

        Flat(Sink<R> next) {
            super(next);
        }

        boolean cancelled() {
            asked = true;
            return next.cancelled();
        }
    }

    /** Those after the first {@code skip}, and not more than {@code limit}. */
    static final class Slice<T> extends Link<T, T> {
        private long skip;
        private long limit;

        Slice(Sink<T> next, long skip, long limit) {
            super(next);
            this.skip = skip;
            this.limit = limit;
        }

        static long size(long size, long skip, long limit) {
            return size < 0 ? -1 : Math.max(0, Math.min(size - skip, limit));
        }

        void begin(long size) {
            next.begin(size(size, skip, limit));
        }

        private boolean takes() {
            if (skip > 0) {
                skip--;
                return false;
            }
            if (limit == 0) return false;
            limit--;
            return true;
        }

        public void accept(T value) {
            if (takes()) next.accept(value);
        }

        public void accept(int value) {
            if (takes()) next.accept(value);
        }

        public void accept(long value) {
            if (takes()) next.accept(value);
        }

        public void accept(double value) {
            if (takes()) next.accept(value);
        }

        boolean cancelled() {
            return limit == 0 || next.cancelled();
        }
    }
}
