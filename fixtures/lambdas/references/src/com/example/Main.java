package com.example;

import java.util.function.BiFunction;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.IntToLongFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.LongSupplier;
import java.util.function.ObjIntConsumer;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;
import java.util.function.ToLongFunction;

/** Method references: each kind, and each way to fit a value to its place. */
public final class Main {
    static final class Point {
        final int x;
        final int y;

        Point() {
            this(1, 2);
        }

        Point(int x) {
            this(x, x);
        }

        Point(int x, int y) {
            this.x = x;
            this.y = y;
        }

        int sum() {
            return x + y;
        }

        private int secret(int by) {
            return x * by;
        }

        @Override
        public String toString() {
            return "(" + x + ", " + y + ")";
        }
    }

    static final class Lazy {
        static {
            System.out.println("Lazy starts");
        }

        static int seven() {
            return 7;
        }
    }

    interface Shape {
        double area();

        static Shape square(double side) {
            return () -> side * side;
        }

        default String text() {
            return "area " + area();
        }
    }

    interface TakesAll {
        long take(byte b, char c, int i, Integer boxed, Character letter);
    }

    interface Ints {
        int apply(int value);
    }

    interface ToObject<T> {
        Object apply(T value);
    }

    enum Color {
        RED, GREEN
    }

    private Main() {
    }

    static long wide(long b, int c, double i, long boxed, int letter) {
        return b + c + (long) i + boxed + letter;
    }

    static Integer boxedSum(Integer a, int b) {
        return a + b;
    }

    static int count(Object value) {
        return value.toString().length();
    }

    static long half(long value) {
        return value / 2;
    }

    static void report(Object value) {
        System.out.println("report " + value);
    }

    static <T extends Number> double doubled(T value) {
        return value.doubleValue() * 2;
    }

    static char letter() {
        return 'q';
    }

    static <R> R make(Supplier<R> maker) {
        return maker.get();
    }

    static String nothing() {
        return null;
    }

    static void attempt(String name, Runnable runnable) {
        try {
            runnable.run();
            System.out.println(name + " returned");
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        // Static, of a value, of an argument, constructors.
        IntUnaryOperator abs = Math::abs;
        System.out.println(abs.applyAsInt(-5));
        Point point = new Point(3, 4);
        IntSupplier sum = point::sum;
        ToIntFunction<Point> sumOf = Point::sum;
        System.out.println(sum.getAsInt() + " " + sumOf.applyAsInt(new Point(5)));
        BiFunction<Point, Integer, Integer> secret = Point::secret;
        System.out.println(secret.apply(point, 10));
        Supplier<Point> none = Point::new;
        IntFunction<Point> one = Point::new;
        BiFunction<Integer, Integer, Point> two = Point::new;
        System.out.println(none.get() + " " + one.apply(8) + " " + two.apply(6, 7));
        Function<String, Integer> length = String::length;
        System.out.println(length.apply("four"));
        BiFunction<String, String, Boolean> same = String::equalsIgnoreCase;
        System.out.println(same.apply("a", "A"));
        IntFunction<int[]> array = int[]::new;
        System.out.println(array.apply(3).length);
        Supplier<Object> copy = new int[] {1, 2}::clone;
        System.out.println(((int[]) copy.get())[1]);

        // Of interfaces: static, default and abstract methods.
        DoubleFunction<Shape> square = Shape::square;
        Shape shape = square.apply(1.5);
        Function<Shape, String> text = Shape::text;
        DoubleSupplier area = shape::area;
        System.out.println(text.apply(shape) + " " + area.getAsDouble());
        ToObject<Color> name = Color::name;
        System.out.println(name.apply(Color.GREEN));
        Supplier<Color[]> values = Color::values;
        System.out.println(values.get().length);

        // The class starts when the method runs.
        IntSupplier seven = Lazy::seven;
        System.out.println("before");
        System.out.println(seven.getAsInt());

        // Wider, into an object and out of it.
        TakesAll takes = Main::wide;
        System.out.println(takes.take((byte) -1, 'a', 3, 4, 'b'));
        BiFunction<Integer, Integer, Integer> boxed = Main::boxedSum;
        System.out.println(boxed.apply(1000, 1));
        IntToLongFunction half = Main::half;
        System.out.println(half.applyAsLong(9));
        ToLongFunction<Integer> longOf = Main::half;
        System.out.println(longOf.applyAsLong(11));
        ToDoubleFunction<Integer> twice = Main::doubled;
        System.out.println(twice.applyAsDouble(4));
        Supplier<Character> letter = Main::letter;
        IntSupplier code = Main::letter;
        LongSupplier wideCode = Main::letter;
        DoubleSupplier realCode = Main::letter;
        System.out.println(letter.get() + " " + code.getAsInt() + " " + wideCode.getAsLong() + " " + realCode.getAsDouble());
        Supplier<Object> anything = Main::letter;
        System.out.println(anything.get().getClass());
        IntPredicate digit = Character::isDigit;
        System.out.println(digit.test('4') + " " + digit.test('x'));
        Ints parsed = Integer::valueOf;
        System.out.println(parsed.apply(12));
        ToLongFunction<Character> charToLong = Character::charValue;
        System.out.println(charToLong.applyAsLong('A'));
        ObjIntConsumer<String> dropped = String::charAt;
        dropped.accept("abc", 1);
        ToDoubleFunction<Long> dropsNothing = Long::longValue;
        System.out.println(dropsNothing.applyAsDouble(1L << 53));
        java.util.function.Consumer<Long> droppedLong = Long::longValue;
        droppedLong.accept(5L);
        java.util.function.Consumer<Object> report = Main::report;
        report.accept(point);
        System.out.println(make(StringBuilder::new).append("made"));

        // What goes wrong, and what the exceptions say.
        attempt("null receiver", () -> length.apply(null));
        attempt("null number", () -> boxed.apply(1, null));
        attempt("null to int", () -> ((ToIntFunction<Integer>) Integer::intValue).applyAsInt(null));
        attempt("null result", () -> ((Function<String, String>) String::trim).apply(null));
        attempt("wrong argument", () -> ((Function) length).apply(5));
        attempt("wrong number", () -> ((BiFunction) boxed).apply("a", 1));
        attempt("past the end", () -> dropped.accept("abc", 3));
        attempt("null value", () -> {
            Point missing = null;
            IntSupplier late = missing::sum;
            late.getAsInt();
        });
        attempt("null text", () -> System.out.println(Main.<String>make(Main::nothing)));
    }
}
