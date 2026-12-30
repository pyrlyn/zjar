package java.util.stream;

import java.util.Objects;
import java.util.Spliterator;
import java.util.function.Supplier;

public final class StreamSupport {
    private StreamSupport() {}

    public static <T> Stream<T> stream(Spliterator<T> spliterator, boolean parallel) {
        Objects.requireNonNull(spliterator);
        return new RefStage<>(new Stage.OfRef(spliterator, parallel));
    }

    public static <T> Stream<T> stream(Supplier<? extends Spliterator<T>> supplier, int characteristics, boolean parallel) {
        Objects.requireNonNull(supplier);
        return new RefStage<>(new Stage.OfRef(supplier, characteristics, parallel));
    }

    public static IntStream intStream(Spliterator.OfInt spliterator, boolean parallel) {
        return new IntStage(new Stage.OfInt(spliterator, parallel));
    }

    public static IntStream intStream(Supplier<? extends Spliterator.OfInt> supplier, int characteristics, boolean parallel) {
        return new IntStage(new Stage.OfInt(supplier, characteristics, parallel));
    }

    public static LongStream longStream(Spliterator.OfLong spliterator, boolean parallel) {
        return new LongStage(new Stage.OfLong(spliterator, parallel));
    }

    public static LongStream longStream(Supplier<? extends Spliterator.OfLong> supplier, int characteristics, boolean parallel) {
        return new LongStage(new Stage.OfLong(supplier, characteristics, parallel));
    }

    public static DoubleStream doubleStream(Spliterator.OfDouble spliterator, boolean parallel) {
        return new DoubleStage(new Stage.OfDouble(spliterator, parallel));
    }

    public static DoubleStream doubleStream(Supplier<? extends Spliterator.OfDouble> supplier, int characteristics, boolean parallel) {
        return new DoubleStage(new Stage.OfDouble(supplier, characteristics, parallel));
    }
}
