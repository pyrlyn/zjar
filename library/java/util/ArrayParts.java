package java.util;

import java.util.function.BinaryOperator;
import java.util.function.DoubleBinaryOperator;
import java.util.function.IntBinaryOperator;
import java.util.function.LongBinaryOperator;

/** Methods of {@link Arrays} about two arrays of objects, prefixes and copies with another type. It calls them. */
final class ArrayParts {
    private ArrayParts() {}

    private static void check(int length, int fromIndex, int toIndex) {
        if (fromIndex > toIndex) throw new IllegalArgumentException("fromIndex(" + fromIndex + ") > toIndex(" + toIndex + ")");
        if (fromIndex < 0) throw new ArrayIndexOutOfBoundsException(fromIndex);
        if (toIndex > length) throw new ArrayIndexOutOfBoundsException(toIndex);
    }

    @SuppressWarnings("unchecked")
    private static int compare(Object x, Object y) {
        if (x == null || y == null) return x == null ? -1 : 1;
        return ((Comparable<Object>) x).compareTo(y);
    }

    static int compare(Comparable<?>[] a, Comparable<?>[] b) {
        if (a == b) return 0;
        if (a == null || b == null) return a == null ? -1 : 1;
        return compareAll(a, 0, a.length, b, 0, b.length, null);
    }

    static int compare(Comparable<?>[] a, int aFromIndex, int aToIndex, Comparable<?>[] b, int bFromIndex, int bToIndex) {
        check(a.length, aFromIndex, aToIndex);
        check(b.length, bFromIndex, bToIndex);
        return compareAll(a, aFromIndex, aToIndex, b, bFromIndex, bToIndex, null);
    }

    static int compare(Object[] a, Object[] b, Comparator<Object> cmp) {
        Objects.requireNonNull(cmp);
        if (a == b) return 0;
        if (a == null || b == null) return a == null ? -1 : 1;
        return compareAll(a, 0, a.length, b, 0, b.length, cmp);
    }

    static int compare(Object[] a, int aFromIndex, int aToIndex, Object[] b, int bFromIndex, int bToIndex, Comparator<Object> cmp) {
        Objects.requireNonNull(cmp);
        check(a.length, aFromIndex, aToIndex);
        check(b.length, bFromIndex, bToIndex);
        return compareAll(a, aFromIndex, aToIndex, b, bFromIndex, bToIndex, cmp);
    }

    private static int compareAll(Object[] a, int aFrom, int aTo, Object[] b, int bFrom, int bTo, Comparator<Object> cmp) {
        int length = Math.min(aTo - aFrom, bTo - bFrom);
        for (int i = 0; i < length; i++) {
            Object x = a[aFrom + i], y = b[bFrom + i];
            if (x == y) continue;
            int order = cmp == null ? compare(x, y) : cmp.compare(x, y);
            if (order != 0) return order;
        }
        return aTo - aFrom - (bTo - bFrom);
    }

    static boolean equals(Object[] a, Object[] a2, Comparator<Object> cmp) {
        Objects.requireNonNull(cmp);
        if (a == a2) return true;
        return a != null && a2 != null && a.length == a2.length && equalAll(a, 0, a2, 0, a.length, cmp);
    }

    static boolean equals(Object[] a, int aFromIndex, int aToIndex, Object[] b, int bFromIndex, int bToIndex, Comparator<Object> cmp) {
        Objects.requireNonNull(cmp);
        check(a.length, aFromIndex, aToIndex);
        check(b.length, bFromIndex, bToIndex);
        int length = aToIndex - aFromIndex;
        return length == bToIndex - bFromIndex && equalAll(a, aFromIndex, b, bFromIndex, length, cmp);
    }

    /** As in Java, this asks the comparator also about an object and itself. The other methods do not. */
    private static boolean equalAll(Object[] a, int aFrom, Object[] b, int bFrom, int length, Comparator<Object> cmp) {
        for (int i = 0; i < length; i++) {
            if (cmp.compare(a[aFrom + i], b[bFrom + i]) != 0) return false;
        }
        return true;
    }

    static int mismatch(Object[] a, Object[] b) {
        int length = Math.min(a.length, b.length);
        return a == b ? -1 : mismatchOrEnd(a, 0, a.length, b, 0, b.length, length, null);
    }

    static int mismatch(Object[] a, Object[] b, Comparator<Object> cmp) {
        Objects.requireNonNull(cmp);
        int length = Math.min(a.length, b.length);
        return a == b ? -1 : mismatchOrEnd(a, 0, a.length, b, 0, b.length, length, cmp);
    }

    static int mismatch(Object[] a, int aFromIndex, int aToIndex, Object[] b, int bFromIndex, int bToIndex) {
        check(a.length, aFromIndex, aToIndex);
        check(b.length, bFromIndex, bToIndex);
        return mismatchOrEnd(a, aFromIndex, aToIndex, b, bFromIndex, bToIndex, Math.min(aToIndex - aFromIndex, bToIndex - bFromIndex), null);
    }

    static int mismatch(Object[] a, int aFromIndex, int aToIndex, Object[] b, int bFromIndex, int bToIndex, Comparator<Object> cmp) {
        Objects.requireNonNull(cmp);
        check(a.length, aFromIndex, aToIndex);
        check(b.length, bFromIndex, bToIndex);
        return mismatchOrEnd(a, aFromIndex, aToIndex, b, bFromIndex, bToIndex, Math.min(aToIndex - aFromIndex, bToIndex - bFromIndex), cmp);
    }

    private static int mismatchOrEnd(Object[] a, int aFrom, int aTo, Object[] b, int bFrom, int bTo, int length, Comparator<Object> cmp) {
        int at = mismatchOf(a, aFrom, b, bFrom, length, cmp);
        return at >= 0 || aTo - aFrom == bTo - bFrom ? at : length;
    }

    private static int mismatchOf(Object[] a, int aFrom, Object[] b, int bFrom, int length, Comparator<Object> cmp) {
        for (int i = 0; i < length; i++) {
            Object x = a[aFrom + i], y = b[bFrom + i];
            if (cmp == null ? !Objects.equals(x, y) : x != y && cmp.compare(x, y) != 0) return i;
        }
        return -1;
    }

    static void parallelPrefix(Object[] array, BinaryOperator<Object> op) {
        Objects.requireNonNull(op);
        parallelPrefix(array, 0, array.length, op);
    }

    static void parallelPrefix(Object[] array, int fromIndex, int toIndex, BinaryOperator<Object> op) {
        Objects.requireNonNull(op);
        check(array.length, fromIndex, toIndex);
        for (int i = fromIndex + 1; i < toIndex; i++) array[i] = op.apply(array[i - 1], array[i]);
    }

    static void parallelPrefix(int[] array, IntBinaryOperator op) {
        Objects.requireNonNull(op);
        parallelPrefix(array, 0, array.length, op);
    }

    static void parallelPrefix(int[] array, int fromIndex, int toIndex, IntBinaryOperator op) {
        Objects.requireNonNull(op);
        check(array.length, fromIndex, toIndex);
        for (int i = fromIndex + 1; i < toIndex; i++) array[i] = op.applyAsInt(array[i - 1], array[i]);
    }

    static void parallelPrefix(long[] array, LongBinaryOperator op) {
        Objects.requireNonNull(op);
        parallelPrefix(array, 0, array.length, op);
    }

    static void parallelPrefix(long[] array, int fromIndex, int toIndex, LongBinaryOperator op) {
        Objects.requireNonNull(op);
        check(array.length, fromIndex, toIndex);
        for (int i = fromIndex + 1; i < toIndex; i++) array[i] = op.applyAsLong(array[i - 1], array[i]);
    }

    static void parallelPrefix(double[] array, DoubleBinaryOperator op) {
        Objects.requireNonNull(op);
        parallelPrefix(array, 0, array.length, op);
    }

    static void parallelPrefix(double[] array, int fromIndex, int toIndex, DoubleBinaryOperator op) {
        Objects.requireNonNull(op);
        check(array.length, fromIndex, toIndex);
        for (int i = fromIndex + 1; i < toIndex; i++) array[i] = op.applyAsDouble(array[i - 1], array[i]);
    }

    private static Object[] make(Class<?> newType, int length) {
        return newType == Object[].class ? new Object[length] : (Object[]) java.lang.reflect.Array.newInstance(newType.getComponentType(), length);
    }

    static Object[] copyOf(Object[] original, int newLength, Class<?> newType) {
        Object[] copy = make(newType, newLength);
        System.arraycopy(original, 0, copy, 0, Math.min(original.length, newLength));
        return copy;
    }

    static Object[] copyOfRange(Object[] original, int from, int to, Class<?> newType) {
        int newLength = to - from;
        if (newLength < 0) throw new IllegalArgumentException(from + " > " + to);
        Object[] copy = make(newType, newLength);
        System.arraycopy(original, from, copy, 0, Math.min(original.length - from, newLength));
        return copy;
    }
}
