package java.util;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import java.util.function.LongConsumer;

public final class Spliterators {
    /** How many more elements each part from an iterator has than the one before, and how many it can have. */
    static final int MORE = 1 << 10;
    static final int MOST = 1 << 25;

    private Spliterators() {}

    public static <T> Spliterator<T> emptySpliterator() {
        return new OfArray<>(new Object[0], 0, 0, 0);
    }

    public static Spliterator.OfInt emptyIntSpliterator() {
        return new OfIntArray(new int[0], 0, 0, 0);
    }

    public static Spliterator.OfLong emptyLongSpliterator() {
        return new OfLongArray(new long[0], 0, 0, 0);
    }

    public static Spliterator.OfDouble emptyDoubleSpliterator() {
        return new OfDoubleArray(new double[0], 0, 0, 0);
    }

    public static <T> Spliterator<T> spliterator(Object[] array, int additionalCharacteristics) {
        return new OfArray<>(Objects.requireNonNull(array), 0, array.length, additionalCharacteristics);
    }

    public static <T> Spliterator<T> spliterator(Object[] array, int fromIndex, int toIndex, int additionalCharacteristics) {
        checkRange(Objects.requireNonNull(array).length, fromIndex, toIndex);
        return new OfArray<>(array, fromIndex, toIndex, additionalCharacteristics);
    }

    public static Spliterator.OfInt spliterator(int[] array, int additionalCharacteristics) {
        return new OfIntArray(Objects.requireNonNull(array), 0, array.length, additionalCharacteristics);
    }

    public static Spliterator.OfInt spliterator(int[] array, int fromIndex, int toIndex, int additionalCharacteristics) {
        checkRange(Objects.requireNonNull(array).length, fromIndex, toIndex);
        return new OfIntArray(array, fromIndex, toIndex, additionalCharacteristics);
    }

    public static Spliterator.OfLong spliterator(long[] array, int additionalCharacteristics) {
        return new OfLongArray(Objects.requireNonNull(array), 0, array.length, additionalCharacteristics);
    }

    public static Spliterator.OfLong spliterator(long[] array, int fromIndex, int toIndex, int additionalCharacteristics) {
        checkRange(Objects.requireNonNull(array).length, fromIndex, toIndex);
        return new OfLongArray(array, fromIndex, toIndex, additionalCharacteristics);
    }

    public static Spliterator.OfDouble spliterator(double[] array, int additionalCharacteristics) {
        return new OfDoubleArray(Objects.requireNonNull(array), 0, array.length, additionalCharacteristics);
    }

    public static Spliterator.OfDouble spliterator(double[] array, int fromIndex, int toIndex, int additionalCharacteristics) {
        checkRange(Objects.requireNonNull(array).length, fromIndex, toIndex);
        return new OfDoubleArray(array, fromIndex, toIndex, additionalCharacteristics);
    }

    private static void checkRange(int length, int origin, int fence) {
        if (origin > fence) throw new ArrayIndexOutOfBoundsException("origin(" + origin + ") > fence(" + fence + ")");
        if (origin < 0) throw new ArrayIndexOutOfBoundsException(origin);
        if (fence > length) throw new ArrayIndexOutOfBoundsException(fence);
    }

    public static <T> Spliterator<T> spliterator(Collection<? extends T> c, int characteristics) {
        return new OfIterator<>(Objects.requireNonNull(c), null, 0, (characteristics & Spliterator.CONCURRENT) == 0 ? characteristics | Spliterator.SIZED | Spliterator.SUBSIZED : characteristics);
    }

    public static <T> Spliterator<T> spliterator(Iterator<? extends T> iterator, long size, int characteristics) {
        return new OfIterator<>(null, Objects.requireNonNull(iterator), size, (characteristics & Spliterator.CONCURRENT) == 0 ? characteristics | Spliterator.SIZED | Spliterator.SUBSIZED : characteristics);
    }

    public static <T> Spliterator<T> spliteratorUnknownSize(Iterator<? extends T> iterator, int characteristics) {
        return new OfIterator<>(null, Objects.requireNonNull(iterator), Long.MAX_VALUE, characteristics & ~(Spliterator.SIZED | Spliterator.SUBSIZED));
    }

    public static Spliterator.OfInt spliterator(PrimitiveIterator.OfInt iterator, long size, int characteristics) {
        return new OfIntIterator(Objects.requireNonNull(iterator), size, (characteristics & Spliterator.CONCURRENT) == 0 ? characteristics | Spliterator.SIZED | Spliterator.SUBSIZED : characteristics);
    }

    public static Spliterator.OfInt spliteratorUnknownSize(PrimitiveIterator.OfInt iterator, int characteristics) {
        return new OfIntIterator(Objects.requireNonNull(iterator), Long.MAX_VALUE, characteristics & ~(Spliterator.SIZED | Spliterator.SUBSIZED));
    }

    public static Spliterator.OfLong spliterator(PrimitiveIterator.OfLong iterator, long size, int characteristics) {
        return new OfLongIterator(Objects.requireNonNull(iterator), size, (characteristics & Spliterator.CONCURRENT) == 0 ? characteristics | Spliterator.SIZED | Spliterator.SUBSIZED : characteristics);
    }

    public static Spliterator.OfLong spliteratorUnknownSize(PrimitiveIterator.OfLong iterator, int characteristics) {
        return new OfLongIterator(Objects.requireNonNull(iterator), Long.MAX_VALUE, characteristics & ~(Spliterator.SIZED | Spliterator.SUBSIZED));
    }

    public static Spliterator.OfDouble spliterator(PrimitiveIterator.OfDouble iterator, long size, int characteristics) {
        return new OfDoubleIterator(Objects.requireNonNull(iterator), size, (characteristics & Spliterator.CONCURRENT) == 0 ? characteristics | Spliterator.SIZED | Spliterator.SUBSIZED : characteristics);
    }

    public static Spliterator.OfDouble spliteratorUnknownSize(PrimitiveIterator.OfDouble iterator, int characteristics) {
        return new OfDoubleIterator(Objects.requireNonNull(iterator), Long.MAX_VALUE, characteristics & ~(Spliterator.SIZED | Spliterator.SUBSIZED));
    }

    public static <T> Iterator<T> iterator(Spliterator<? extends T> spliterator) {
        return new Pulling<>(Objects.requireNonNull(spliterator));
    }

    public static PrimitiveIterator.OfInt iterator(Spliterator.OfInt spliterator) {
        return new PullingInt(Objects.requireNonNull(spliterator));
    }

    public static PrimitiveIterator.OfLong iterator(Spliterator.OfLong spliterator) {
        return new PullingLong(Objects.requireNonNull(spliterator));
    }

    public static PrimitiveIterator.OfDouble iterator(Spliterator.OfDouble spliterator) {
        return new PullingDouble(Objects.requireNonNull(spliterator));
    }

    static <T> Comparator<? super T> comparatorOf(int characteristics) {
        if ((characteristics & Spliterator.SORTED) != 0) return null;
        throw new IllegalStateException();
    }

    private static final class OfArray<T> implements Spliterator<T> {
        private final Object[] array;
        private int next;
        private final int end;
        private final int characteristics;

        OfArray(Object[] array, int next, int end, int characteristics) {
            this.array = array;
            this.next = next;
            this.end = end;
            this.characteristics = characteristics | SIZED | SUBSIZED;
        }

        public Spliterator<T> trySplit() {
            int from = next;
            int middle = (from + end) >>> 1;
            if (from >= middle) return null;
            next = middle;
            return new OfArray<>(array, from, middle, characteristics);
        }

        @SuppressWarnings("unchecked")
        public void forEachRemaining(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            int from = next;
            next = end;
            for (int i = from; i < end; i++) action.accept((T) array[i]);
        }

        @SuppressWarnings("unchecked")
        public boolean tryAdvance(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (next >= end) return false;
            action.accept((T) array[next++]);
            return true;
        }

        public long estimateSize() {
            return end - next;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super T> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    private static final class OfIntArray implements Spliterator.OfInt {
        private final int[] array;
        private int next;
        private final int end;
        private final int characteristics;

        OfIntArray(int[] array, int next, int end, int characteristics) {
            this.array = array;
            this.next = next;
            this.end = end;
            this.characteristics = characteristics | SIZED | SUBSIZED;
        }

        public Spliterator.OfInt trySplit() {
            int from = next;
            int middle = (from + end) >>> 1;
            if (from >= middle) return null;
            next = middle;
            return new OfIntArray(array, from, middle, characteristics);
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            int from = next;
            next = end;
            for (int i = from; i < end; i++) action.accept(array[i]);
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (next >= end) return false;
            action.accept(array[next++]);
            return true;
        }

        public long estimateSize() {
            return end - next;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super Integer> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    private static final class OfLongArray implements Spliterator.OfLong {
        private final long[] array;
        private int next;
        private final int end;
        private final int characteristics;

        OfLongArray(long[] array, int next, int end, int characteristics) {
            this.array = array;
            this.next = next;
            this.end = end;
            this.characteristics = characteristics | SIZED | SUBSIZED;
        }

        public Spliterator.OfLong trySplit() {
            int from = next;
            int middle = (from + end) >>> 1;
            if (from >= middle) return null;
            next = middle;
            return new OfLongArray(array, from, middle, characteristics);
        }

        public void forEachRemaining(LongConsumer action) {
            Objects.requireNonNull(action);
            int from = next;
            next = end;
            for (int i = from; i < end; i++) action.accept(array[i]);
        }

        public boolean tryAdvance(LongConsumer action) {
            Objects.requireNonNull(action);
            if (next >= end) return false;
            action.accept(array[next++]);
            return true;
        }

        public long estimateSize() {
            return end - next;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super Long> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    private static final class OfDoubleArray implements Spliterator.OfDouble {
        private final double[] array;
        private int next;
        private final int end;
        private final int characteristics;

        OfDoubleArray(double[] array, int next, int end, int characteristics) {
            this.array = array;
            this.next = next;
            this.end = end;
            this.characteristics = characteristics | SIZED | SUBSIZED;
        }

        public Spliterator.OfDouble trySplit() {
            int from = next;
            int middle = (from + end) >>> 1;
            if (from >= middle) return null;
            next = middle;
            return new OfDoubleArray(array, from, middle, characteristics);
        }

        public void forEachRemaining(DoubleConsumer action) {
            Objects.requireNonNull(action);
            int from = next;
            next = end;
            for (int i = from; i < end; i++) action.accept(array[i]);
        }

        public boolean tryAdvance(DoubleConsumer action) {
            Objects.requireNonNull(action);
            if (next >= end) return false;
            action.accept(array[next++]);
            return true;
        }

        public long estimateSize() {
            return end - next;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super Double> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    public abstract static class AbstractSpliterator<T> implements Spliterator<T> {
        private final int characteristics;
        private long left;
        /** Of the last part. */
        private int batch;

        protected AbstractSpliterator(long est, int additionalCharacteristics) {
            left = est;
            characteristics = (additionalCharacteristics & Spliterator.SIZED) != 0 ? additionalCharacteristics | Spliterator.SUBSIZED : additionalCharacteristics;
        }

        public Spliterator<T> trySplit() {
            Held<T> held = new Held<>();
            if (left <= 1 || !tryAdvance(held)) return null;
            Object[] part = new Object[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = held.value; while (++count < part.length && tryAdvance(held));
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfArray<>(part, 0, count, characteristics);
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }
    }

    private static final class Held<T> implements Consumer<T> {
        T value;

        public void accept(T value) {
            this.value = value;
        }
    }

    public abstract static class AbstractIntSpliterator implements Spliterator.OfInt {
        private final int characteristics;
        private long left;
        /** Of the last part. */
        private int batch;

        protected AbstractIntSpliterator(long est, int additionalCharacteristics) {
            left = est;
            characteristics = (additionalCharacteristics & Spliterator.SIZED) != 0 ? additionalCharacteristics | Spliterator.SUBSIZED : additionalCharacteristics;
        }

        public Spliterator.OfInt trySplit() {
            HeldInt held = new HeldInt();
            if (left <= 1 || !tryAdvance(held)) return null;
            int[] part = new int[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = held.value; while (++count < part.length && tryAdvance(held));
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfIntArray(part, 0, count, characteristics);
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }
    }

    private static final class HeldInt implements IntConsumer {
        int value;

        public void accept(int value) {
            this.value = value;
        }
    }

    public abstract static class AbstractLongSpliterator implements Spliterator.OfLong {
        private final int characteristics;
        private long left;
        /** Of the last part. */
        private int batch;

        protected AbstractLongSpliterator(long est, int additionalCharacteristics) {
            left = est;
            characteristics = (additionalCharacteristics & Spliterator.SIZED) != 0 ? additionalCharacteristics | Spliterator.SUBSIZED : additionalCharacteristics;
        }

        public Spliterator.OfLong trySplit() {
            HeldLong held = new HeldLong();
            if (left <= 1 || !tryAdvance(held)) return null;
            long[] part = new long[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = held.value; while (++count < part.length && tryAdvance(held));
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfLongArray(part, 0, count, characteristics);
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }
    }

    private static final class HeldLong implements LongConsumer {
        long value;

        public void accept(long value) {
            this.value = value;
        }
    }

    public abstract static class AbstractDoubleSpliterator implements Spliterator.OfDouble {
        private final int characteristics;
        private long left;
        /** Of the last part. */
        private int batch;

        protected AbstractDoubleSpliterator(long est, int additionalCharacteristics) {
            left = est;
            characteristics = (additionalCharacteristics & Spliterator.SIZED) != 0 ? additionalCharacteristics | Spliterator.SUBSIZED : additionalCharacteristics;
        }

        public Spliterator.OfDouble trySplit() {
            HeldDouble held = new HeldDouble();
            if (left <= 1 || !tryAdvance(held)) return null;
            double[] part = new double[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = held.value; while (++count < part.length && tryAdvance(held));
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfDoubleArray(part, 0, count, characteristics);
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }
    }

    private static final class HeldDouble implements DoubleConsumer {
        double value;

        public void accept(double value) {
            this.value = value;
        }
    }

    /** Of a collection, whose iterator it asks for when it is used first, or of an iterator. */
    static class OfIterator<T> implements Spliterator<T> {
        private final Collection<? extends T> collection;
        private Iterator<? extends T> iterator;
        private final int characteristics;
        private long left;
        private int batch;

        OfIterator(Collection<? extends T> collection, Iterator<? extends T> iterator, long left, int characteristics) {
            this.collection = collection;
            this.iterator = iterator;
            this.left = left;
            this.characteristics = characteristics;
        }

        private Iterator<? extends T> start() {
            if (iterator == null) {
                iterator = collection.iterator();
                left = collection.size();
            }
            return iterator;
        }

        public Spliterator<T> trySplit() {
            Iterator<? extends T> from = start();
            if (left <= 1 || !from.hasNext()) return null;
            Object[] part = new Object[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = from.next(); while (++count < part.length && from.hasNext());
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfArray<>(part, 0, count, characteristics);
        }

        public void forEachRemaining(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            start().forEachRemaining(action);
        }

        public boolean tryAdvance(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (!start().hasNext()) return false;
            action.accept(iterator.next());
            return true;
        }

        public long estimateSize() {
            start();
            return left;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super T> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    /**
     * Goes through a collection that must not change meanwhile. It asks for the size when it is used first, and tells of
     * a change once it has given an element, or all if it gives all.
     */
    abstract static class Walk<T> implements Spliterator<T> {
        private final int characteristics;
        private boolean started;
        int expected;

        Walk(int characteristics) {
            this.characteristics = characteristics;
        }

        /** Goes to the first element. */
        abstract void start();

        abstract boolean more();

        abstract T take();

        /** How many are left. */
        abstract long left();

        abstract int changes();

        final void begin() {
            if (started) return;
            started = true;
            expected = changes();
            start();
        }

        private void check() {
            if (changes() != expected) throw new ConcurrentModificationException();
        }

        public Spliterator<T> trySplit() {
            return null;
        }

        public final boolean tryAdvance(Consumer<? super T> action) {
            if (action == null) throw new NullPointerException();
            begin();
            if (!more()) return false;
            action.accept(take());
            check();
            return true;
        }

        public final void forEachRemaining(Consumer<? super T> action) {
            if (action == null) throw new NullPointerException();
            begin();
            while (more()) action.accept(take());
            check();
        }

        public final long estimateSize() {
            begin();
            return left();
        }

        public final int characteristics() {
            return characteristics;
        }
    }

    /** Goes through what has places from 0 on. A half of it is another one. */
    abstract static class Places<T> extends Walk<T> {
        private int next;
        private int end;

        Places(int characteristics) {
            super(characteristics);
        }

        abstract int count();

        abstract T at(int index);

        /** Another one of the same elements. */
        abstract Places<T> again();

        final void start() {
            end = count();
        }

        final boolean more() {
            return next < end;
        }

        final T take() {
            return at(next++);
        }

        final long left() {
            return end - next;
        }

        public final Spliterator<T> trySplit() {
            begin();
            int middle = next + end >>> 1;
            if (next >= middle) return null;
            Places<T> half = again();
            half.begin();
            half.expected = expected;
            half.next = next;
            half.end = next = middle;
            return half;
        }
    }

    /** What a list with quick access has if it has no better one. */
    static final class OfList<T> extends Places<T> {
        private final List<T> list;

        OfList(List<T> list) {
            super(ORDERED | SIZED | SUBSIZED);
            this.list = list;
        }

        int count() {
            return list.size();
        }

        T at(int index) {
            try {
                return list.get(index);
            } catch (IndexOutOfBoundsException shorter) {
                throw new ConcurrentModificationException();
            }
        }

        int changes() {
            return list instanceof AbstractList ? ((AbstractList<T>) list).modCount : 0;
        }

        Places<T> again() {
            return new OfList<>(list);
        }
    }

    private static final class OfIntIterator implements Spliterator.OfInt {
        private final PrimitiveIterator.OfInt iterator;
        private final int characteristics;
        private long left;
        private int batch;

        OfIntIterator(PrimitiveIterator.OfInt iterator, long left, int characteristics) {
            this.iterator = iterator;
            this.left = left;
            this.characteristics = characteristics;
        }

        public Spliterator.OfInt trySplit() {
            if (left <= 1 || !iterator.hasNext()) return null;
            int[] part = new int[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = iterator.nextInt(); while (++count < part.length && iterator.hasNext());
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfIntArray(part, 0, count, characteristics);
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            iterator.forEachRemaining(action);
        }

        public boolean tryAdvance(IntConsumer action) {
            Objects.requireNonNull(action);
            if (!iterator.hasNext()) return false;
            action.accept(iterator.nextInt());
            return true;
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super Integer> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    private static final class OfLongIterator implements Spliterator.OfLong {
        private final PrimitiveIterator.OfLong iterator;
        private final int characteristics;
        private long left;
        private int batch;

        OfLongIterator(PrimitiveIterator.OfLong iterator, long left, int characteristics) {
            this.iterator = iterator;
            this.left = left;
            this.characteristics = characteristics;
        }

        public Spliterator.OfLong trySplit() {
            if (left <= 1 || !iterator.hasNext()) return null;
            long[] part = new long[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = iterator.nextLong(); while (++count < part.length && iterator.hasNext());
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfLongArray(part, 0, count, characteristics);
        }

        public void forEachRemaining(LongConsumer action) {
            Objects.requireNonNull(action);
            iterator.forEachRemaining(action);
        }

        public boolean tryAdvance(LongConsumer action) {
            Objects.requireNonNull(action);
            if (!iterator.hasNext()) return false;
            action.accept(iterator.nextLong());
            return true;
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super Long> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    private static final class OfDoubleIterator implements Spliterator.OfDouble {
        private final PrimitiveIterator.OfDouble iterator;
        private final int characteristics;
        private long left;
        private int batch;

        OfDoubleIterator(PrimitiveIterator.OfDouble iterator, long left, int characteristics) {
            this.iterator = iterator;
            this.left = left;
            this.characteristics = characteristics;
        }

        public Spliterator.OfDouble trySplit() {
            if (left <= 1 || !iterator.hasNext()) return null;
            double[] part = new double[(int) Math.min(left, Math.min(batch + MORE, MOST))];
            int count = 0;
            do part[count] = iterator.nextDouble(); while (++count < part.length && iterator.hasNext());
            batch = count;
            if (left != Long.MAX_VALUE) left -= count;
            return new OfDoubleArray(part, 0, count, characteristics);
        }

        public void forEachRemaining(DoubleConsumer action) {
            Objects.requireNonNull(action);
            iterator.forEachRemaining(action);
        }

        public boolean tryAdvance(DoubleConsumer action) {
            Objects.requireNonNull(action);
            if (!iterator.hasNext()) return false;
            action.accept(iterator.nextDouble());
            return true;
        }

        public long estimateSize() {
            return left;
        }

        public int characteristics() {
            return characteristics;
        }

        public Comparator<? super Double> getComparator() {
            return comparatorOf(characteristics);
        }
    }

    private static final class Pulling<T> implements Iterator<T>, Consumer<T> {
        private final Spliterator<? extends T> from;
        private boolean ready;
        private T value;

        Pulling(Spliterator<? extends T> from) {
            this.from = from;
        }

        public void accept(T value) {
            ready = true;
            this.value = value;
        }

        public boolean hasNext() {
            if (!ready) from.tryAdvance(this);
            return ready;
        }

        public T next() {
            if (!ready && !hasNext()) throw new NoSuchElementException();
            ready = false;
            T value = this.value;
            this.value = null;
            return value;
        }

        public void forEachRemaining(Consumer<? super T> action) {
            Objects.requireNonNull(action);
            if (ready) {
                ready = false;
                T value = this.value;
                this.value = null;
                action.accept(value);
            }
            from.forEachRemaining(action);
        }
    }

    private static final class PullingInt implements PrimitiveIterator.OfInt, IntConsumer {
        private final Spliterator.OfInt from;
        private boolean ready;
        private int value;

        PullingInt(Spliterator.OfInt from) {
            this.from = from;
        }

        public void accept(int value) {
            ready = true;
            this.value = value;
        }

        public boolean hasNext() {
            if (!ready) from.tryAdvance(this);
            return ready;
        }

        public int nextInt() {
            if (!ready && !hasNext()) throw new NoSuchElementException();
            ready = false;
            return value;
        }

        public void forEachRemaining(IntConsumer action) {
            Objects.requireNonNull(action);
            if (ready) {
                ready = false;
                int value = this.value;
                action.accept(value);
            }
            from.forEachRemaining(action);
        }
    }

    private static final class PullingLong implements PrimitiveIterator.OfLong, LongConsumer {
        private final Spliterator.OfLong from;
        private boolean ready;
        private long value;

        PullingLong(Spliterator.OfLong from) {
            this.from = from;
        }

        public void accept(long value) {
            ready = true;
            this.value = value;
        }

        public boolean hasNext() {
            if (!ready) from.tryAdvance(this);
            return ready;
        }

        public long nextLong() {
            if (!ready && !hasNext()) throw new NoSuchElementException();
            ready = false;
            return value;
        }

        public void forEachRemaining(LongConsumer action) {
            Objects.requireNonNull(action);
            if (ready) {
                ready = false;
                long value = this.value;
                action.accept(value);
            }
            from.forEachRemaining(action);
        }
    }

    private static final class PullingDouble implements PrimitiveIterator.OfDouble, DoubleConsumer {
        private final Spliterator.OfDouble from;
        private boolean ready;
        private double value;

        PullingDouble(Spliterator.OfDouble from) {
            this.from = from;
        }

        public void accept(double value) {
            ready = true;
            this.value = value;
        }

        public boolean hasNext() {
            if (!ready) from.tryAdvance(this);
            return ready;
        }

        public double nextDouble() {
            if (!ready && !hasNext()) throw new NoSuchElementException();
            ready = false;
            return value;
        }

        public void forEachRemaining(DoubleConsumer action) {
            Objects.requireNonNull(action);
            if (ready) {
                ready = false;
                double value = this.value;
                action.accept(value);
            }
            from.forEachRemaining(action);
        }
    }
}
