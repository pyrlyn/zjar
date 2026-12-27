package com.example;

import java.util.Arrays;
import java.util.Comparator;

/** What Java says about wrong arguments of Arrays and of System.arraycopy. */
@SuppressWarnings({"unchecked", "rawtypes", "SuspiciousSystemArraycopy"})
public final class Main {
    private interface Action {
        Object run();
    }

    private static final int[] NO_INTS = null;
    private static final Object[] NO_OBJECTS = null;
    private static final Integer[] NO_INTEGERS = null;

    private static void of(String name, Action action) {
        try {
            System.out.println(name + ": " + action.run());
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e);
        }
    }

    private static void does(String name, Runnable action) {
        of(name, () -> {
            action.run();
            return "done";
        });
    }

    private static Object copy(Object from, int at, Object to, int put, int count) {
        System.arraycopy(from, at, to, put, count);
        return "copied";
    }

    private static String name(Object object) {
        return object == null ? "null" : object.getClass().getName();
    }

    public static void main(String[] args) {
        fills();
        copies();
        ranges();
        sorts();
        elements();
        searches();
        comparisons();
        generators();
        arraycopy();
    }

    private static void fills() {
        does("fill", () -> Arrays.fill(NO_INTS, 1));
        does("fill part", () -> Arrays.fill(NO_INTS, 0, 1, 1));
        does("fill objects", () -> Arrays.fill(NO_OBJECTS, 1));
        does("fill part of objects", () -> Arrays.fill(NO_OBJECTS, 0, 1, 1));
        does("fill strings", () -> Arrays.fill(new String[1], 1));
        does("fill no strings", () -> Arrays.fill(new String[0], 1));
    }

    private static void copies() {
        of("copyOf", () -> Arrays.copyOf(NO_INTS, 1));
        of("copyOf less", () -> Arrays.copyOf(NO_INTS, -1));
        of("copyOf objects", () -> Arrays.copyOf(NO_OBJECTS, 1));
        of("copyOf less objects", () -> Arrays.copyOf(NO_OBJECTS, -1));
        of("copyOf less strings", () -> Arrays.copyOf(new String[1], -3));
        of("copyOfRange", () -> Arrays.copyOfRange(NO_INTS, 0, 1));
        of("copyOfRange back", () -> Arrays.copyOfRange(NO_INTS, 2, 1));
        of("copyOfRange objects", () -> Arrays.copyOfRange(NO_OBJECTS, 0, 1));
        of("copyOfRange back objects", () -> Arrays.copyOfRange(NO_OBJECTS, 2, 1));
    }

    private static void ranges() {
        int[][] ranges = {
            {-1, 2}, {4, 5}, {3, 5}, {5, 4}, {Integer.MIN_VALUE, 5}, {-1, -1}, {4, 4}, {0, 4}, {3, 3},
            {Integer.MAX_VALUE, Integer.MAX_VALUE}, {-2000000000, 2000000000},
        };
        for (int[] range : ranges) {
            int from = range[0];
            int to = range[1];
            String where = " " + from + " to " + to;
            of("copyOfRange" + where, () -> Arrays.copyOfRange(new int[3], from, to).length);
            of("copyOfRange of strings" + where, () -> Arrays.copyOfRange(new String[3], from, to).length);
            does("fill" + where, () -> Arrays.fill(new long[3], from, to, 1));
            does("sort" + where, () -> Arrays.sort(new char[3], from, to));
            does("sort strings" + where, () -> Arrays.sort(new String[] {"a", "b", "c"}, from, to, null));
            of("search" + where, () -> Arrays.binarySearch(new int[3], from, to, 1));
            of("equals" + where, () -> Arrays.equals(new Object[3], 0, 0, new Object[3], from, to));
            of("compare" + where, () -> Arrays.compare(new byte[3], from, to, new byte[3], 0, 1));
        }
    }

    private static void sorts() {
        does("sort", () -> Arrays.sort(NO_INTS));
        does("sort part", () -> Arrays.sort(NO_INTS, 0, 1));
        does("sort objects", () -> Arrays.sort(NO_OBJECTS));
        does("sort part of objects", () -> Arrays.sort(NO_OBJECTS, 0, 1));
        does("sort by null", () -> Arrays.sort(NO_OBJECTS, null));
        does("sort by order", () -> Arrays.sort(NO_INTEGERS, Comparator.naturalOrder()));
        does("sort part by order", () -> Arrays.sort(NO_INTEGERS, 0, 1, Comparator.naturalOrder()));
        does("parallelSort", () -> Arrays.parallelSort(NO_INTS));
        does("parallelSort part", () -> Arrays.parallelSort(NO_INTS, 0, 1));
        does("parallelSort objects", () -> Arrays.parallelSort(NO_INTEGERS));
        does("parallelSort part of objects", () -> Arrays.parallelSort(NO_INTEGERS, 0, 1));
        does("parallelSort by null", () -> Arrays.parallelSort(NO_INTEGERS, null));
        does("parallelSort part by null", () -> Arrays.parallelSort(NO_INTEGERS, 0, 1, null));
    }

    /** Elements that cannot be compared, wherever the sort meets them. */
    private static void elements() {
        Object[][] arrays = {
            {1, null, 2}, {null, 1, 2}, {new Object(), 1}, {1, "a"}, {1, 2, 3, null}, {3, 2, 1, null}, {1, 3, 2, null},
            {1, 3, 2, new Object()}, {null, null}, {null}, {new Object()}, {},
        };
        for (int i = 0; i < arrays.length; i++) {
            Object[] array = arrays[i];
            does("sort of " + i, () -> Arrays.sort(array.clone()));
            does("reverse sort of " + i, () -> Arrays.sort(array.clone(), (Comparator) Comparator.reverseOrder()));
        }
        does("parallelSort null first", () -> Arrays.parallelSort(new Integer[] {null, 2, 1}));
        does("parallelSort null between", () -> Arrays.parallelSort(new Integer[] {1, null, 1}));
        does("parallelSort null last", () -> Arrays.parallelSort(new Integer[] {1, 3, 2, null}, null));
    }

    private static void searches() {
        of("binarySearch", () -> Arrays.binarySearch(NO_INTS, 1));
        of("binarySearch part", () -> Arrays.binarySearch(NO_INTS, 0, 1, 1));
        of("binarySearch objects", () -> Arrays.binarySearch(NO_OBJECTS, 1));
        of("binarySearch part of objects", () -> Arrays.binarySearch(NO_OBJECTS, 0, 1, 1));
        of("binarySearch by null", () -> Arrays.binarySearch(NO_INTEGERS, 1, null));
        of("binarySearch part by null", () -> Arrays.binarySearch(NO_INTEGERS, 0, 1, 1, null));
        of("binarySearch in nulls", () -> Arrays.binarySearch(new Object[2], 1));
        of("binarySearch for null", () -> Arrays.binarySearch(new Object[] {1, "a"}, null));
        of("binarySearch in others", () -> Arrays.binarySearch(new Object[] {new Object(), 1}, 1));
        of("binarySearch in nulls by null", () -> Arrays.binarySearch(new Object[2], 1, null));
    }

    private static void comparisons() {
        int[] one = {1};
        of("equals", () -> Arrays.equals(NO_INTS, 0, 0, one, 0, 0));
        of("equals other", () -> Arrays.equals(one, 0, 0, NO_INTS, 0, 0));
        of("equals objects", () -> Arrays.equals(NO_OBJECTS, 0, 0, NO_OBJECTS, 0, 0));
        of("mismatch", () -> Arrays.mismatch(NO_INTS, one));
        of("mismatch other", () -> Arrays.mismatch(one, NO_INTS));
        of("mismatch part", () -> Arrays.mismatch(one, 0, 1, NO_INTS, 0, 1));
        of("compare part", () -> Arrays.compare(NO_INTS, 0, 1, NO_INTS, 0, 1));
        of("compareUnsigned part", () -> Arrays.compareUnsigned(one, 0, 2, NO_INTS, 0, 1));
    }

    private static void generators() {
        does("setAll", () -> Arrays.setAll(NO_INTS, i -> i));
        does("setAll by null", () -> Arrays.setAll(NO_INTS, null));
        does("setAll objects", () -> Arrays.setAll(NO_OBJECTS, i -> i));
        does("setAll strings", () -> Arrays.setAll((Object[]) new String[1], i -> i));
        does("parallelSetAll", () -> Arrays.parallelSetAll(NO_INTS, i -> i));
        does("parallelSetAll by null", () -> Arrays.parallelSetAll(new int[1], null));
        does("parallelSetAll objects", () -> Arrays.parallelSetAll(NO_OBJECTS, i -> i));
    }

    private static void arraycopy() {
        Object[] objects = {
            null, "s", new int[3], new long[3], new String[3], new Object[] {"a", 1, null}, new int[3][], new boolean[3], new byte[3],
            new char[3], new short[3], new float[3], new double[3], new Integer[3], new Comparable[] {"b", null, 2}, new String[3][2],
        };
        for (Object from : objects) {
            for (Object to : objects) of("copy " + name(from) + " " + name(to), () -> copy(from, 0, to, 0, 2));
        }
        int[][] places = {
            {-1, 0, 1}, {0, -1, 1}, {0, 0, -1}, {-1, -1, -1}, {2, 0, 2}, {0, 2, 2}, {3, 3, 0}, {4, 0, 0}, {0, 4, 0}, {4, 0, -1},
            {Integer.MAX_VALUE, 0, 1}, {1, Integer.MAX_VALUE, 1}, {0, 0, Integer.MAX_VALUE},
        };
        for (int[] place : places) {
            for (Object array : new Object[] {new int[3], new String[3], new String[3][2]}) {
                of("copy of " + name(array) + Arrays.toString(place), () -> copy(array, place[0], array, place[1], place[2]));
            }
        }
        String[] strings = {"x", "y", "z", null};
        of("copy until one does not fit", () -> copy(new Object[] {"a", null, 1, "c"}, 0, strings, 0, 4));
        System.out.println(Arrays.toString(strings));
        of("copy from outside to another type", () -> copy(new Object[1], 5, new int[1], 0, 1));
        of("copy int[][] to String[]", () -> copy(new int[1][1], 0, new String[1], 0, 1));
        of("copy nothing", () -> copy(new Object[] {1}, 0, new String[1], 0, 0));
    }
}
