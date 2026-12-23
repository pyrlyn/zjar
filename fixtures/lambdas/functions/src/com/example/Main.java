package com.example;

import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.*;

/** The interfaces of `java.util.function` and their other methods. */
public final class Main {
    private static final StringBuilder LOG = new StringBuilder();

    private Main() {
    }

    static String log() {
        String text = LOG.toString();
        LOG.setLength(0);
        return text;
    }

    static boolean say(String name, boolean result) {
        LOG.append(name);
        return result;
    }

    static void attempt(String name, Runnable runnable) {
        try {
            runnable.run();
            System.out.println(name + " returned");
        } catch (RuntimeException e) {
            System.out.println(name + ": " + e + " " + log());
        }
    }

    static void consumers() {
        Consumer<String> one = value -> LOG.append("1").append(value);
        one.andThen(value -> LOG.append("2").append(value)).andThen(one).accept("x");
        System.out.println(log());
        BiConsumer<String, Integer> pair = (value, count) -> LOG.append(value).append(count);
        pair.andThen((value, count) -> LOG.append(count).append(value)).accept("p", 7);
        System.out.println(log());
        IntConsumer ints = value -> LOG.append(value);
        ints.andThen(value -> LOG.append(-value)).accept(3);
        LongConsumer longs = value -> LOG.append(value);
        longs.andThen(value -> LOG.append(-value)).accept(1L << 40);
        DoubleConsumer doubles = value -> LOG.append(value);
        doubles.andThen(value -> LOG.append(-value)).accept(0.5);
        System.out.println(log());
        ObjIntConsumer<String> objInt = (value, count) -> LOG.append(value).append(count);
        objInt.accept("i", 1);
        ObjLongConsumer<String> objLong = (value, count) -> LOG.append(value).append(count);
        objLong.accept("l", 2L);
        ObjDoubleConsumer<String> objDouble = (value, count) -> LOG.append(value).append(count);
        objDouble.accept("d", 3.0);
        System.out.println(log());
    }

    static void predicates() {
        for (int bits = 0; bits < 4; bits++) {
            boolean first = (bits & 1) != 0;
            boolean second = (bits & 2) != 0;
            Predicate<String> a = value -> say("a" + value, first);
            Predicate<String> b = value -> say("b" + value, second);
            System.out.println(a.and(b).test("1") + " " + a.or(b).test("2") + " " + a.negate().test("3") + " " + Predicate.not(b).test("4") + " " + log());
            BiPredicate<String, Integer> c = (value, count) -> say("c" + value + count, first);
            BiPredicate<String, Integer> d = (value, count) -> say("d" + value + count, second);
            System.out.println(c.and(d).test("1", 1) + " " + c.or(d).test("2", 2) + " " + c.negate().test("3", 3) + " " + log());
            IntPredicate i = value -> say("i" + value, first);
            IntPredicate j = value -> say("j" + value, second);
            System.out.println(i.and(j).test(1) + " " + i.or(j).test(2) + " " + i.negate().test(3) + " " + log());
            LongPredicate l = value -> say("l" + value, first);
            LongPredicate m = value -> say("m" + value, second);
            System.out.println(l.and(m).test(1L << 33) + " " + l.or(m).test(2) + " " + l.negate().test(3) + " " + log());
            DoublePredicate e = value -> say("e" + value, first);
            DoublePredicate f = value -> say("f" + value, second);
            System.out.println(e.and(f).test(1.5) + " " + e.or(f).test(2) + " " + e.negate().test(3) + " " + log());
        }
        Predicate<Object> equal = Predicate.isEqual("text");
        Predicate<Object> none = Predicate.isEqual(null);
        System.out.println(equal.test("te" + "xt".trim()) + " " + equal.test(null) + " " + equal.test(1) + " " + none.test(null) + " " + none.test("x"));
    }

    static void functions() {
        Function<Integer, Integer> more = value -> value + 1;
        Function<Integer, Integer> twice = value -> value * 2;
        System.out.println(more.andThen(twice).apply(5) + " " + more.compose(twice).apply(5) + " " + Function.<String>identity().apply("same"));
        System.out.println(more.andThen(value -> "<" + value + ">").apply(1) + more.compose(String::length).apply("abc"));
        BiFunction<Integer, Integer, Integer> sum = Integer::sum;
        System.out.println(sum.andThen(value -> value + "!").apply(20, 3));
        UnaryOperator<String> trim = String::trim;
        System.out.println(trim.andThen(String::length).apply("  abc ") + UnaryOperator.<String>identity().apply("u"));
        BinaryOperator<Integer> least = BinaryOperator.minBy(Integer::compare);
        BinaryOperator<String> most = BinaryOperator.maxBy((a, b) -> a.length() - b.length());
        System.out.println(least.apply(4, 3) + " " + least.apply(3, 4) + " " + most.apply("a", "bb") + " " + most.apply("cc", "bb") + " " + BinaryOperator.<String>minBy((a, b) -> 0).apply("first", "second"));
        IntUnaryOperator i = value -> value + 1;
        LongUnaryOperator l = value -> value + (1L << 32);
        DoubleUnaryOperator d = value -> value + 0.5;
        System.out.println(i.andThen(value -> value * 3).applyAsInt(1) + " " + i.compose(value -> value * 3).applyAsInt(1) + " " + IntUnaryOperator.identity().applyAsInt(9));
        System.out.println(l.andThen(value -> value * 3).applyAsLong(1) + " " + l.compose(value -> value * 3).applyAsLong(1) + " " + LongUnaryOperator.identity().applyAsLong(9));
        System.out.println(d.andThen(value -> value * 3).applyAsDouble(1) + " " + d.compose(value -> value * 3).applyAsDouble(1) + " " + DoubleUnaryOperator.identity().applyAsDouble(9));
    }

    static void others() throws Exception {
        BooleanSupplier yes = () -> true;
        IntSupplier i = () -> 1;
        LongSupplier l = () -> 2;
        DoubleSupplier d = () -> 3;
        Supplier<String> s = () -> "s";
        Callable<String> c = () -> "c";
        System.out.println(yes.getAsBoolean() + " " + i.getAsInt() + " " + l.getAsLong() + " " + d.getAsDouble() + " " + s.get() + " " + c.call());
        IntBinaryOperator ii = (a, b) -> a - b;
        LongBinaryOperator ll = (a, b) -> a - b;
        DoubleBinaryOperator dd = (a, b) -> a - b;
        System.out.println(ii.applyAsInt(5, 3) + " " + ll.applyAsLong(5, 3) + " " + dd.applyAsDouble(5, 3));
        IntFunction<String> io = value -> "i" + value;
        LongFunction<String> lo = value -> "l" + value;
        DoubleFunction<String> dob = value -> "d" + value;
        System.out.println(io.apply(1) + lo.apply(2) + dob.apply(3));
        IntToLongFunction il = value -> value;
        IntToDoubleFunction id = value -> value;
        LongToIntFunction li = value -> (int) value;
        LongToDoubleFunction ld = value -> value;
        DoubleToIntFunction di = value -> (int) value;
        DoubleToLongFunction dl = value -> (long) value;
        System.out.println(il.applyAsLong(1) + " " + id.applyAsDouble(2) + " " + li.applyAsInt((1L << 32) + 3) + " " + ld.applyAsDouble(4) + " " + di.applyAsInt(5.9) + " " + dl.applyAsLong(6.9));
        ToIntFunction<String> ti = String::length;
        ToLongFunction<String> tl = String::length;
        ToDoubleFunction<String> td = String::length;
        ToIntBiFunction<String, String> tii = (a, b) -> a.length() + b.length();
        ToLongBiFunction<String, String> tll = (a, b) -> a.length() + b.length();
        ToDoubleBiFunction<String, String> tdd = (a, b) -> a.length() + b.length();
        System.out.println(ti.applyAsInt("a") + " " + tl.applyAsLong("ab") + " " + td.applyAsDouble("abc") + " " + tii.applyAsInt("a", "b") + " " + tll.applyAsLong("a", "bc") + " " + tdd.applyAsDouble("ab", "cd"));
    }

    static void nulls() {
        attempt("Consumer.andThen", () -> ((Consumer<String>) value -> { }).andThen(null));
        attempt("BiConsumer.andThen", () -> ((BiConsumer<String, String>) (a, b) -> { }).andThen(null));
        attempt("IntConsumer.andThen", () -> ((IntConsumer) value -> { }).andThen(null));
        attempt("Predicate.and", () -> ((Predicate<String>) value -> true).and(null));
        attempt("Predicate.or", () -> ((Predicate<String>) value -> true).or(null));
        attempt("Predicate.not", () -> Predicate.not(null));
        attempt("LongPredicate.or", () -> ((LongPredicate) value -> true).or(null));
        attempt("Function.andThen", () -> Function.identity().andThen(null));
        attempt("Function.compose", () -> Function.identity().compose(null));
        attempt("BiFunction.andThen", () -> ((BiFunction<String, String, String>) (a, b) -> a).andThen(null));
        attempt("DoubleUnaryOperator.compose", () -> DoubleUnaryOperator.identity().compose(null));
        attempt("minBy", () -> BinaryOperator.minBy(null));
        attempt("requireNonNull", () -> Objects.requireNonNull(null, () -> "supplied"));
        attempt("requireNonNull null", () -> Objects.requireNonNull(null, (Supplier<String>) null));
        attempt("requireNonNull null text", () -> Objects.requireNonNull(null, () -> null));
        attempt("requireNonNull fine", () -> Objects.requireNonNull("x", (Supplier<String>) null));
        attempt("requireNonNullElseGet", () -> LOG.append(Objects.requireNonNullElseGet(null, () -> "other")));
        attempt("requireNonNullElseGet value", () -> LOG.append(Objects.requireNonNullElseGet("value", null)));
        System.out.println(log());
        attempt("requireNonNullElseGet null", () -> Objects.requireNonNullElseGet(null, null));
        attempt("requireNonNullElseGet null value", () -> Objects.requireNonNullElseGet(null, () -> null));
    }

    public static void main(String[] args) throws Exception {
        consumers();
        predicates();
        functions();
        others();
        nulls();
    }
}
