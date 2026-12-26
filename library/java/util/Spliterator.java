package java.util;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

public interface Spliterator<T> {
    int ORDERED = 0x10;
    int DISTINCT = 0x1;
    int SORTED = 0x4;
    int SIZED = 0x40;
    int NONNULL = 0x100;
    int IMMUTABLE = 0x400;
    int CONCURRENT = 0x1000;
    int SUBSIZED = 0x4000;

    boolean tryAdvance(Consumer<? super T> action);

    default void forEachRemaining(Consumer<? super T> action) {
        while (tryAdvance(action)) {}
    }

    Spliterator<T> trySplit();

    long estimateSize();

    default long getExactSizeIfKnown() {
        return (characteristics() & SIZED) == 0 ? -1 : estimateSize();
    }

    int characteristics();

    default boolean hasCharacteristics(int characteristics) {
        return (characteristics() & characteristics) == characteristics;
    }

    default Comparator<? super T> getComparator() {
        throw new IllegalStateException();
    }

    interface OfPrimitive<T, T_CONS, T_SPLITR extends Spliterator.OfPrimitive<T, T_CONS, T_SPLITR>> extends Spliterator<T> {
        T_SPLITR trySplit();

        @SuppressWarnings("overloads")
        boolean tryAdvance(T_CONS action);

        @SuppressWarnings("overloads")
        default void forEachRemaining(T_CONS action) {
            while (tryAdvance(action)) {}
        }
    }

    interface OfInt extends OfPrimitive<Integer, IntConsumer, OfInt> {
        OfInt trySplit();

        boolean tryAdvance(IntConsumer action);

        default void forEachRemaining(IntConsumer action) {
            while (tryAdvance(action)) {}
        }

        default boolean tryAdvance(Consumer<? super Integer> action) {
            return tryAdvance(action instanceof IntConsumer ? (IntConsumer) action : (IntConsumer) action::accept);
        }

        default void forEachRemaining(Consumer<? super Integer> action) {
            forEachRemaining(action instanceof IntConsumer ? (IntConsumer) action : (IntConsumer) action::accept);
        }
    }

    interface OfLong extends OfPrimitive<Long, LongConsumer, OfLong> {
        OfLong trySplit();

        boolean tryAdvance(LongConsumer action);

        default void forEachRemaining(LongConsumer action) {
            while (tryAdvance(action)) {}
        }

        default boolean tryAdvance(Consumer<? super Long> action) {
            return tryAdvance(action instanceof LongConsumer ? (LongConsumer) action : (LongConsumer) action::accept);
        }

        default void forEachRemaining(Consumer<? super Long> action) {
            forEachRemaining(action instanceof LongConsumer ? (LongConsumer) action : (LongConsumer) action::accept);
        }
    }

    interface OfDouble extends OfPrimitive<Double, DoubleConsumer, OfDouble> {
        OfDouble trySplit();

        boolean tryAdvance(DoubleConsumer action);

        default void forEachRemaining(DoubleConsumer action) {
            while (tryAdvance(action)) {}
        }

        default boolean tryAdvance(Consumer<? super Double> action) {
            return tryAdvance(action instanceof DoubleConsumer ? (DoubleConsumer) action : (DoubleConsumer) action::accept);
        }

        default void forEachRemaining(Consumer<? super Double> action) {
            forEachRemaining(action instanceof DoubleConsumer ? (DoubleConsumer) action : (DoubleConsumer) action::accept);
        }
    }
}
