package com.example;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Random;
import java.util.function.Supplier;

public final class Main {
    private static final MathContext[] contexts = {
        MathContext.UNLIMITED, MathContext.DECIMAL32, MathContext.DECIMAL128, new MathContext(3, RoundingMode.DOWN), new MathContext(1),
        new MathContext(2, RoundingMode.UNNECESSARY), new MathContext(20, RoundingMode.CEILING), new MathContext(5, RoundingMode.HALF_DOWN),
    };

    private static void show(String name, Supplier<Object> value) {
        String text;
        try {
            Object made = value.get();
            text = made instanceof BigDecimal ? text((BigDecimal) made) : String.valueOf(made);
        } catch (RuntimeException e) {
            text = e.toString();
        }
        System.out.println(name + ": " + text);
    }

    private static String text(BigDecimal v) {
        return v + " " + v.unscaledValue() + " " + v.scale() + " " + v.precision();
    }

    private static void made() {
        for (String s : new String[] {
            "", "+", "-", ".", "1.", "-.5", "+.5e", "1e", "1e+", "1e5", "1E-5", "1e+05", "1..2", "1.2.3", "a", "1a", "1ea", "--1", "1-", "1e12345678901", "1e2147483647",
            "1e2147483648", "1e-2147483647", "1e00000000012", " 1", "1 ", "0e5", "0.00", "-0.00", "00012.50", "\u0661.\u0662", "1e--5", "e5", "0x1", "NaN",
            "123456789012345678901234567890.123", "1234567890123456789012x", "0.0000000000000000000000001",
        }) show("[" + s + "]", () -> new BigDecimal(s));
        char[] chars = "xx12.5yy".toCharArray();
        show("part", () -> new BigDecimal(chars, 2, 4));
        show("part", () -> new BigDecimal(chars, 6, 4));
        show("part", () -> new BigDecimal(chars, 2, 0));
        for (double v : new double[] {0, -0.0, 0.1, 1, 1e300, Double.MIN_VALUE, -2.75, Double.NaN, Double.POSITIVE_INFINITY, 100}) {
            show(v + " exact", () -> new BigDecimal(v));
            show(v + " short", () -> BigDecimal.valueOf(v));
            show(v + " rounded", () -> new BigDecimal(v, new MathContext(5)));
        }
        show("constants", () -> BigDecimal.valueOf(1) == BigDecimal.ONE && BigDecimal.valueOf(0) == BigDecimal.ZERO && BigDecimal.valueOf(10) == BigDecimal.TEN);
        for (String s : new String[] {"precision=7 roundingMode=HALF_EVEN", "precision=7", "precision=-7 roundingMode=UP", "precision=7 roundingMode=NO", "precision=0 roundingMode=DOWN"}) {
            show("[" + s + "]", () -> new MathContext(s));
        }
        show("context", () -> new MathContext(-1));
        show("context", () -> new MathContext(3).equals(new MathContext(3)) + " " + new MathContext(3).equals(MathContext.DECIMAL32));
        show("mode", () -> RoundingMode.valueOf(3) + " " + RoundingMode.valueOf("UP"));
        show("mode", () -> RoundingMode.valueOf(8));
    }

    private static void changed(BigDecimal v) {
        show(v + " same", () -> v.negate() + " " + v.abs() + " " + v.plus() + " " + v.ulp() + " " + v.stripTrailingZeros() + " " + v.hashCode() + " " + v.signum());
        show(v + " text", () -> v.toEngineeringString() + " " + v.toPlainString() + " " + v.toBigInteger());
        show(v + " values", () -> v.floatValue() + " " + v.doubleValue() + " " + v.longValue() + " " + v.intValue() + " " + v.shortValue() + " " + v.byteValue());
        show(v + " long", v::longValueExact);
        show(v + " int", v::intValueExact);
        show(v + " short", v::shortValueExact);
        show(v + " byte", v::byteValueExact);
        show(v + " whole", v::toBigIntegerExact);
        for (int by : new int[] {0, 1, -3}) show(v + " move " + by, () -> text(v.scaleByPowerOfTen(by)) + ", " + text(v.movePointLeft(by)) + ", " + text(v.movePointRight(by)));
        for (MathContext context : contexts) {
            show(v + " round " + context, () -> v.round(context));
            show(v + " sqrt " + context, () -> v.sqrt(context));
            for (int power : new int[] {0, 3, -2, 1000000000}) show(v + " pow " + power + " " + context, () -> v.pow(power, context));
        }
        for (int power : new int[] {-1, 0, 7}) show(v + " pow " + power, () -> v.pow(power));
        for (RoundingMode mode : RoundingMode.values()) {
            for (int scale : new int[] {0, 1, -1, 8}) {
                show(v + " scale " + scale + mode, () -> v.setScale(scale, mode));
                show(v + " third " + scale + mode, () -> v.divide(new BigDecimal("-0.7"), scale, mode));
            }
        }
    }

    private static void together(BigDecimal a, BigDecimal b) {
        String name = a + " and " + b;
        show(name + " order", () -> a.compareTo(b) + " " + a.equals(b) + " " + a.min(b) + " " + a.max(b));
        show(name + " sum", () -> text(a.add(b)) + ", " + text(a.subtract(b)) + ", " + text(a.multiply(b)));
        show(name + " quotient", () -> a.divide(b));
        show(name + " whole", () -> text(a.divideToIntegralValue(b)) + ", " + text(a.remainder(b)));
        for (MathContext context : contexts) {
            show(name + " sum " + context, () -> text(a.add(b, context)) + ", " + text(a.subtract(b, context)) + ", " + text(a.multiply(b, context)));
            show(name + " quotient " + context, () -> a.divide(b, context));
            show(name + " whole " + context, () -> text(a.divideToIntegralValue(b, context)) + ", " + text(a.remainder(b, context)));
        }
    }

    private static void refused() {
        BigDecimal one = BigDecimal.ONE;
        show("divide", () -> one.divide(BigDecimal.ZERO));
        show("divide", () -> BigDecimal.ZERO.divide(BigDecimal.ZERO));
        show("divide", () -> one.divide(new BigDecimal(3)));
        show("divide", () -> one.divide(new BigDecimal(3), 2, -1));
        show("scale", () -> new BigDecimal("1.5").setScale(0));
        show("scale", () -> one.setScale(0, 8));
        show("sqrt", () -> one.negate().sqrt(MathContext.DECIMAL32));
        show("null", () -> one.equals(null));
    }

    public static void main(String[] args) {
        made();
        refused();
        for (String s : new String[] {"0", "0.00", "0E+3", "2.5", "-7.45", "1E+5", "-1.23E-7", "1000.000", "12345678901234567890.5", "99.95", "-1234E+7", "9223372036854775808", "-129.0", "144E+3", "1.44"}) changed(new BigDecimal(s));
        String[] numbers = {"0", "0.00", "0E+3", "-1", "3", "7.50", "1E+5", "1.23E-7", "12345678901234567890.5", "9.99", "1E+20"};
        for (String a : numbers) for (String b : numbers) together(new BigDecimal(a), new BigDecimal(b));
        Random random = new Random(4);
        RoundingMode[] modes = RoundingMode.values();
        for (int i = 0; i < 120; i++) {
            BigDecimal a = new BigDecimal(new BigInteger(random.nextInt(200), random), random.nextInt(60) - 30);
            BigDecimal b = new BigDecimal(new BigInteger(1 + random.nextInt(120), random).negate(), random.nextInt(60) - 30);
            MathContext context = new MathContext(1 + random.nextInt(40), modes[random.nextInt(7)]);
            int power = random.nextInt(60) - 30;
            show(a + " and " + b + " " + context, () -> text(a.divide(b, context)) + ", " + text(a.add(b, context)) + ", " + text(a.multiply(b, context)) + ", " + text(a.sqrt(context)));
            show("power " + power, () -> b.pow(power, new MathContext(context.getPrecision() + 3, context.getRoundingMode())));
            show("values", () -> a.compareTo(b) + " " + a.doubleValue() + " " + b.floatValue() + " " + a.toEngineeringString() + " " + a.remainder(b));
        }
        // The digits of e.
        BigDecimal sum = BigDecimal.ONE, term = BigDecimal.ONE;
        for (int i = 1; i < 80; i++) {
            term = term.divide(BigDecimal.valueOf(i), 110, RoundingMode.HALF_EVEN);
            sum = sum.add(term);
        }
        System.out.println(sum.setScale(100, RoundingMode.HALF_UP));
    }
}
