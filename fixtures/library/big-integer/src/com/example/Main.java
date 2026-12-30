package com.example;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Random;
import java.util.function.Supplier;

public final class Main {
    private static final Random random = new Random(11);

    private static void show(String name, Supplier<Object> value) {
        String text;
        try {
            text = String.valueOf(value.get());
        } catch (RuntimeException e) {
            text = e.toString();
        }
        System.out.println(name + ": " + text);
    }

    /** The whole of a short number, and what stands for a long one. */
    private static String text(BigInteger v) {
        String hex = v.toString(16);
        return hex.length() < 60 ? hex : hex.length() + ":" + hex.hashCode() + ":" + v.hashCode();
    }

    /** Often with long runs of the same bit, where a carry goes far. */
    private static BigInteger number(int bits) {
        BigInteger v;
        switch (random.nextInt(6)) {
            case 0:
                v = BigInteger.ONE.shiftLeft(random.nextInt(bits + 1));
                break;
            case 1:
                v = BigInteger.ONE.shiftLeft(random.nextInt(bits + 1)).subtract(BigInteger.ONE);
                break;
            case 2:
                v = new BigInteger(bits, random).shiftLeft(bits / 2);
                break;
            default:
                v = new BigInteger(random.nextInt(bits + 1), random);
        }
        return random.nextBoolean() ? v.negate() : v;
    }

    private static void made() {
        for (String s : new String[] {"", "-", "+", "0", "-0", "00", "-00012", "+5", "--1", "+-1", "1-", "1a", "0x1", "-12345678901234567890123", "1234567890123456789012x", "12345-6789012345678", "\u0661\u0662", " 1", "9223372036854775808", "abc", "z"}) {
            show("[" + s + "]", () -> new BigInteger(s));
            for (int radix : new int[] {2, 16, 36, 1, 37}) show("[" + s + "] " + radix, () -> new BigInteger(s, radix));
        }
        for (byte[] bytes : new byte[][] {{}, {0}, {-1}, {0, -1}, {-128}, {127}, {-1, 0}, {1, 2, 3, 4, 5}, {-1, -1, -1, -1, -1}, {-128, 0, 0, 0, 0}}) {
            show(Arrays.toString(bytes), () -> new BigInteger(bytes));
            for (int sign : new int[] {-1, 0, 1, 2}) show(Arrays.toString(bytes) + " " + sign, () -> new BigInteger(sign, bytes));
            show(Arrays.toString(bytes) + " part", () -> new BigInteger(bytes, 1, 2));
        }
        for (int bits = -1; bits < 70; bits += 7) {
            int count = bits;
            show(bits + " bits", () -> new BigInteger(count, new Random(count)));
        }
    }

    private static void converted() {
        for (long l : new long[] {0, 1, -1, 16, 17, -17, 127, 128, -128, -129, 32768, -32769, 2147483648L, -2147483649L, 4294967296L, Long.MAX_VALUE, Long.MIN_VALUE}) {
            BigInteger v = BigInteger.valueOf(l);
            show(l + "", () -> v.hashCode() + " " + v.bitLength() + " " + v.bitCount() + " " + v.getLowestSetBit() + " " + v.signum() + " " + Arrays.toString(v.toByteArray()));
            show(l + " values", () -> v.intValue() + " " + v.longValue() + " " + v.doubleValue() + " " + v.floatValue() + " " + v.byteValue() + " " + v.shortValue());
            for (BigInteger w : new BigInteger[] {v, v.add(BigInteger.ONE)}) {
                show(w + " long", w::longValueExact);
                show(w + " int", w::intValueExact);
                show(w + " short", w::shortValueExact);
                show(w + " byte", w::byteValueExact);
            }
        }
        show("constants", () -> BigInteger.valueOf(1) == BigInteger.ONE && BigInteger.valueOf(10) == BigInteger.TEN && BigInteger.valueOf(0) == BigInteger.ZERO);
        show("radix", () -> BigInteger.TEN.toString(1) + BigInteger.TEN.toString(37) + BigInteger.TEN.toString(36));
    }

    private static void refused() {
        BigInteger one = BigInteger.ONE, two = BigInteger.TWO, zero = BigInteger.ZERO, minus = one.negate();
        show("divide", () -> one.divide(zero));
        show("remainder", () -> one.remainder(zero));
        show("mod", () -> one.mod(zero));
        show("mod", () -> one.mod(minus));
        show("modPow", () -> one.modPow(one, zero));
        show("modPow", () -> two.modPow(minus, BigInteger.TEN));
        show("modInverse", () -> two.modInverse(BigInteger.TEN));
        show("modInverse", () -> one.modInverse(zero));
        show("pow", () -> two.pow(-1));
        show("pow", () -> two.pow(Integer.MAX_VALUE));
        show("shift", () -> one.shiftLeft(Integer.MAX_VALUE));
        show("shift", () -> one.shiftLeft(Integer.MIN_VALUE));
        show("sqrt", minus::sqrt);
        show("testBit", () -> one.testBit(-1));
        show("setBit", () -> one.setBit(-1));
        show("nextProbablePrime", minus::nextProbablePrime);
        show("probablePrime", () -> BigInteger.probablePrime(1, random));
        show("null", () -> one.equals(null));
    }

    private static void primes() {
        StringBuilder found = new StringBuilder();
        for (int i = 0; i < 300; i++) if (BigInteger.valueOf(i).isProbablePrime(20)) found.append(i).append(' ');
        System.out.println(found);
        for (String s : new String[] {"561", "3215031751", "2147483647", "18446744073709551557", "170141183460469231731687303715884105727", "3825123056546413051", "318665857834031151167461"}) {
            BigInteger v = new BigInteger(s);
            show(s, () -> v.isProbablePrime(30) + " " + v.nextProbablePrime());
        }
        for (int bits : new int[] {2, 16, 33, 95}) {
            // The prime is another one than in Java.
            BigInteger p = BigInteger.probablePrime(bits, new Random(bits));
            show(bits + " bits", () -> p.bitLength() + " " + p.isProbablePrime(50));
        }
    }

    private static void calculated(int i, BigInteger a, BigInteger b) {
        int by = random.nextInt(300) - 150, bit = random.nextInt(a.bitLength() + 40), radix = 2 + random.nextInt(35);
        show(i + " sum", () -> text(a.add(b)) + " " + text(a.subtract(b)) + " " + text(a.multiply(b)) + " " + text(a.multiply(a)) + " " + text(a.pow(3)));
        show(i + " quotient", () -> text(a.divide(b)) + " " + text(a.remainder(b)) + " " + text(a.mod(b.abs())) + " " + text(a.divideAndRemainder(b)[1]));
        show(i + " gcd", () -> text(a.gcd(b)) + " " + text(a.abs().sqrt()) + " " + text(a.abs().sqrtAndRemainder()[1]));
        show(i + " bits", () -> text(a.and(b)) + " " + text(a.or(b)) + " " + text(a.xor(b)) + " " + text(a.andNot(b)) + " " + text(a.not()));
        show(i + " shift", () -> text(a.shiftLeft(by)) + " " + text(a.shiftRight(by)));
        show(i + " bit", () -> a.testBit(bit) + " " + text(a.setBit(bit)) + " " + text(a.clearBit(bit)) + " " + text(a.flipBit(bit)) + " " + a.bitCount() + " " + a.bitLength() + " " + a.getLowestSetBit());
        show(i + " order", () -> a.compareTo(b) + " " + a.equals(b) + " " + text(a.min(b)) + " " + text(a.max(b)));
        show(i + " values", () -> a.doubleValue() + " " + a.floatValue() + " " + a.longValue() + " " + a.intValue() + " " + Arrays.hashCode(a.toByteArray()));
        show(i + " text", () -> a.toString().hashCode() + " " + a.toString(radix).hashCode() + " " + new BigInteger(a.toString(radix), radix).equals(a) + " " + new BigInteger(a.toByteArray()).equals(a));
        if (a.bitLength() <= 900 && b.bitLength() <= 900) {
            show(i + " modular", () -> text(a.modPow(b.abs().shiftRight(3), b.abs().setBit(0))) + " " + text(a.modPow(BigInteger.valueOf(65537), b.abs())));
            show(i + " inverse", () -> text(a.modInverse(b.abs())));
        }
    }

    public static void main(String[] args) {
        made();
        converted();
        refused();
        primes();
        int[] sizes = {40, 70, 130, 300, 900, 3000};
        for (int i = 0; i < 150; i++) calculated(i, number(sizes[random.nextInt(5)]), number(sizes[random.nextInt(5)]));
        // Long enough for the ways to multiply and divide that take fewer steps.
        for (int i = 150; i < 154; i++) calculated(i, number(20000), number(9000));
        BigInteger factorial = BigInteger.ONE;
        for (int i = 2; i <= 60; i++) factorial = factorial.multiply(BigInteger.valueOf(i));
        System.out.println(factorial);
    }
}
