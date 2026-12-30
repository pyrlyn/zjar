package com.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Numbers with and without a sign from parts of texts, in every radix. */
public class Main {
    interface F {
        Object f() throws Exception;
    }

    static void p(String n, F f) {
        String r;
        try {
            r = String.valueOf(f.f());
        } catch (Throwable e) {
            r = e.toString();
        }
        System.out.println(n + " " + r);
    }

    public static void main(String[] args) {
        String[] texts = {"", "-", "+", "0", "-0", "12", "+12", "2147483647", "2147483648", "-2147483648", "-2147483649", "4294967295", "4294967296", "-1",
                "18446744073709551615", "18446744073709551616", "18446744073709551614", "9223372036854775807", "9223372036854775808", "-9223372036854775808",
                "-9223372036854775809", "99999999999999999999", "1z", "zz", " 1", "\u0661", "ffffffff", "100000000", "ffffffffffffffff", "10000000000000000", "1y2p0ij32e8e7",
                "3w5e11264sgsf", "3w5e11264sgsg", "7fffffff", "1--2", "+-1"};
        Random r = new Random(3);
        List<String> all = new ArrayList<>(Arrays.asList(texts));
        for (int i = 0; i < 200; i++) {
            long v = r.nextLong() >> r.nextInt(64);
            int x = 2 + r.nextInt(35);
            String s = r.nextBoolean() ? Long.toString(v, x) : Long.toUnsignedString(v, x);
            if (r.nextInt(6) == 0) s += r.nextInt(3);
            if (r.nextInt(9) == 0) s = s.substring(0, s.length() / 2) + "!" + s;
            all.add(s);
        }
        for (String s : all) for (int x : new int[] {10, 16, 2 + r.nextInt(35), r.nextInt(12) == 0 ? r.nextInt(50) - 5 : 36}) {
            int y = r.nextInt(6) - 1, z = r.nextInt(12) - 1;
            String n = s + " " + x + " " + y + " " + z;
            p(n, () -> Integer.parseInt(s, 0, s.length(), x));
            p(n, () -> Long.parseLong(s, 0, s.length(), x));
            p(n, () -> Integer.parseUnsignedInt(s, x));
            p(n, () -> Long.parseUnsignedLong(s, x));
            p(n, () -> Integer.parseUnsignedInt("a" + s + "b", 1, s.length() + 1, x));
            p(n, () -> Long.parseUnsignedLong("ab" + s, 2, s.length() + 2, x));
            p(n, () -> Integer.parseInt(new StringBuilder(s), y, z, x));
            p(n, () -> Long.parseLong(s, y, z, x));
            p(n, () -> Integer.parseUnsignedInt(s, y, z, x));
            p(n, () -> Long.parseUnsignedLong(s, y, z, x));
        }
        for (String s : texts) {
            p(s, () -> Integer.parseUnsignedInt(s));
            p(s, () -> Long.parseUnsignedLong(s));
        }
        p("null", () -> Integer.parseUnsignedInt(null));
        p("null", () -> Long.parseUnsignedLong(null));
        p("null", () -> Integer.parseInt(null, 0, 0, 10));
        p("null", () -> Long.parseLong(null, 0, 0, 10));
        p("null", () -> Integer.parseUnsignedInt(null, 0, 0, 10));
        p("null", () -> Long.parseUnsignedLong(null, 0, 0, 10));
        p("null", () -> Integer.parseUnsignedInt(null, 1));
        p("null", () -> Long.parseUnsignedLong(null, 99));
    }
}
