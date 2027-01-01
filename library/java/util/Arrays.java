package java.util;

import java.io.Serializable;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/**
 * Only the nested classes go into the JAR. Arrays itself is in src/arrays.zig, asList too: what is
 * here of it is for the classes that call it.
 */
public class Arrays {
    public static native int[] copyOfRange(int[] original, int from, int to);

    public static native byte[] copyOfRange(byte[] original, int from, int to);

    public static native char[] copyOfRange(char[] original, int from, int to);

    public static native boolean equals(int[] a, int[] a2);

    public static native boolean equals(byte[] a, byte[] a2);

    public static native boolean equals(long[] a, long[] a2);

    public static native boolean equals(double[] a, double[] a2);

    public static native boolean equals(Object[] a, Object[] a2);

    public static native boolean deepEquals(Object[] a1, Object[] a2);

    public static native int deepHashCode(Object[] a);

    public static native int binarySearch(int[] a, int key);

    public static native int binarySearch(long[] a, long key);

    public static native int hashCode(long[] a);

    public static native int hashCode(int[] a);

    public static native int hashCode(byte[] a);

    public static native int hashCode(char[] a);

    public static native int hashCode(short[] a);

    public static native int hashCode(boolean[] a);

    public static native int hashCode(float[] a);

    public static native int hashCode(double[] a);

    public static native boolean equals(char[] a, char[] a2);

    public static native boolean equals(short[] a, short[] a2);

    public static native boolean equals(boolean[] a, boolean[] a2);

    public static native boolean equals(float[] a, float[] a2);

    private Arrays() {}

    public static native int[] copyOf(int[] original, int newLength);

    public static native boolean[] copyOf(boolean[] original, int newLength);

    public static native byte[] copyOf(byte[] original, int newLength);

    public static native int mismatch(byte[] a, int aFromIndex, int aToIndex, byte[] b, int bFromIndex, int bToIndex);

    public static native char[] copyOf(char[] original, int newLength);

    public static native long[] copyOf(long[] original, int newLength);

    public static native double[] copyOf(double[] original, int newLength);

    public static native void sort(int[] a, int fromIndex, int toIndex);

    public static native void sort(long[] a, int fromIndex, int toIndex);

    public static native void sort(double[] a, int fromIndex, int toIndex);

    @SafeVarargs
    public static native <T> List<T> asList(T... a);

    public static native <T> Stream<T> stream(T[] array);

    public static native IntStream stream(int[] array);

    public static native LongStream stream(long[] array);

    public static native DoubleStream stream(double[] array);

    public static native void fill(int[] a, int val);

    public static native void fill(byte[] a, byte val);

    public static native void fill(byte[] a, int fromIndex, int toIndex, byte val);

    public static native void fill(char[] a, int fromIndex, int toIndex, char val);

    public static native void fill(char[] a, char val);

    public static native void fill(boolean[] a, boolean val);

    public static native void fill(Object[] a, Object val);

    public static native <T> T[] copyOf(T[] original, int newLength);

    public static native <T> T[] copyOfRange(T[] original, int from, int to);

    public static native String toString(Object[] a);

    public static native int hashCode(Object[] a);

    public static native void fill(Object[] a, int fromIndex, int toIndex, Object val);

    public static native <T> void sort(T[] a, Comparator<? super T> c);

    public static native <T> void sort(T[] a, int fromIndex, int toIndex, Comparator<? super T> c);

    /** The list of asList, which writes through to the array. */
    private static class ArrayList<E> extends AbstractList<E> implements RandomAccess, Serializable {
        private static final long serialVersionUID = 1L;

        @SuppressWarnings("serial")
        private final E[] a;

        ArrayList(E[] elements) {
            a = Objects.requireNonNull(elements);
        }

        @Override
        public int size() {
            return a.length;
        }

        @Override
        public E get(int index) {
            return a[index];
        }

        @Override
        public E set(int index, E element) {
            E old = a[index];
            a[index] = element;
            return old;
        }

        @Override
        public int indexOf(Object o) {
            for (int i = 0; i < a.length; i++) if (o == null ? a[i] == null : o.equals(a[i])) return i;
            return -1;
        }

        @Override
        public boolean contains(Object o) {
            return indexOf(o) >= 0;
        }

        @Override
        public Object[] toArray() {
            Object[] copy = new Object[a.length];
            System.arraycopy(a, 0, copy, 0, copy.length);
            return copy;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T> T[] toArray(T[] a) {
            int size = this.a.length;
            T[] array = a.length < size ? copyOf(a, size) : a;
            System.arraycopy(this.a, 0, array, 0, size);
            if (array.length > size) array[size] = null;
            return array;
        }

        @Override
        public void forEach(Consumer<? super E> action) {
            Objects.requireNonNull(action);
            for (E element : a) action.accept(element);
        }

        @Override
        public void replaceAll(UnaryOperator<E> operator) {
            Objects.requireNonNull(operator);
            for (int i = 0; i < a.length; i++) a[i] = operator.apply(a[i]);
        }

        @Override
        public void sort(Comparator<? super E> c) {
            Arrays.sort(a, c);
        }

        @Override
        public Iterator<E> iterator() {
            return new ArrayItr<>(a);
        }

        @Override
        public Spliterator<E> spliterator() {
            return Spliterators.spliterator(a, Spliterator.ORDERED);
        }
    }

    /** Sees each change of the array, and never throws a ConcurrentModificationException. */
    private static class ArrayItr<E> implements Iterator<E> {
        private final E[] elements;
        private int next;

        ArrayItr(E[] elements) {
            this.elements = elements;
        }

        @Override
        public boolean hasNext() {
            return next < elements.length;
        }

        @Override
        public E next() {
            if (next >= elements.length) throw new NoSuchElementException();
            return elements[next++];
        }
    }
}
