package com.example;

import java.util.Arrays;
import java.util.HexFormat;
import java.util.Random;

/** Formats and parsers of bytes and numbers as hexadecimal digits. */
public class Main {
    interface F {
        Object f() throws Exception;
    }

    static String s(Object o) {
        return o instanceof byte[] ? Arrays.toString((byte[]) o) : String.valueOf(o);
    }

    static void p(String n, F f) {
        String r;
        try {
            r = s(f.f());
        } catch (Throwable e) {
            r = e.toString();
        }
        System.out.println(n + " " + r);
    }

    public static void main(String[] args) {
        HexFormat[] fs = {HexFormat.of(), HexFormat.of().withUpperCase(), HexFormat.ofDelimiter(":"), HexFormat.ofDelimiter(", ").withPrefix("0x"),
                HexFormat.of().withPrefix("<").withSuffix(">"), HexFormat.ofDelimiter("-").withUpperCase().withSuffix("h"),
                HexFormat.of().withPrefix("a").withDelimiter("b").withSuffix("c")};
        for (HexFormat f : fs) {
            p("f", () -> f + "|" + f.hashCode() + "|" + f.delimiter() + "|" + f.prefix() + "|" + f.suffix() + "|" + f.isUpperCase() + f.equals(HexFormat.of()) + f.equals(null)
                    + f.withLowerCase());
            for (HexFormat g : fs) p("eq", () -> f.equals(g) + " " + (f == g) + (f.withLowerCase() == f) + (f.withUpperCase() == f) + (f.withPrefix(f.prefix()) == f));
        }
        p("same", () -> HexFormat.of() == HexFormat.of());
        p("same", () -> HexFormat.ofDelimiter("") == HexFormat.of());
        p("same", () -> HexFormat.ofDelimiter("").equals(HexFormat.of()));
        HexFormat h = fs[0];
        p("null", () -> HexFormat.ofDelimiter(null));
        p("null", () -> h.withPrefix(null));
        p("null", () -> h.withSuffix(null));
        p("null", () -> h.withDelimiter(null));
        p("null", () -> h.formatHex(null));
        p("null", () -> h.formatHex(null, 0, 1));
        p("null", () -> h.formatHex((StringBuilder) null, new byte[1]));
        p("null", () -> h.formatHex((StringBuilder) null, new byte[0]));
        p("null", () -> h.formatHex(new StringBuilder(), null));
        p("null", () -> h.parseHex(null));
        p("null", () -> h.parseHex((CharSequence) null, 0, 0));
        p("null", () -> h.parseHex((char[]) null, 0, 0));
        p("null", () -> HexFormat.fromHexDigits(null));
        p("null", () -> HexFormat.fromHexDigitsToLong(null));
        p("null", () -> HexFormat.fromHexDigits(null, 0, 1));
        p("null", () -> h.toHexDigits((StringBuilder) null, (byte) 1));
        for (int i = -3; i < 300; i++) {
            int c = i;
            p("d" + i, () -> "" + HexFormat.isHexDigit(c) + h.toLowHexDigit(c) + h.toHighHexDigit(c) + fs[1].toLowHexDigit(c) + fs[1].toHighHexDigit(c));
            p("d" + i, () -> HexFormat.fromHexDigit(c));
        }
        p("big", () -> HexFormat.fromHexDigit(0x10041));
        p("big", () -> HexFormat.isHexDigit(0x10041));
        p("big", () -> HexFormat.fromHexDigit(-65));
        String chars = "09afAFgG:x, <>-h\u00e9\u0430";
        for (int seed = Integer.getInteger("from", 0); seed < Integer.getInteger("to", 4000); seed++) {
            Random r = new Random(seed);
            int n = r.nextInt(6);
            byte[] b = new byte[n];
            r.nextBytes(b);
            int k = r.nextInt(fs.length);
            HexFormat f = fs[k];
            String m = seed + " " + k + " ";
            long v = r.nextLong() >> r.nextInt(64);
            int x = r.nextInt(8) - 1, y = r.nextInt(8) - 1;
            p(m, () -> f.formatHex(b));
            p(m, () -> f.formatHex(b, x, y));
            p(m, () -> {
                StringBuilder o = new StringBuilder("x");
                return f.formatHex(o, b) == o ? o : null;
            });
            p(m, () -> f.formatHex(new StringBuffer(), b, x, y));
            p(m, () -> f.toHexDigits(v) + " " + f.toHexDigits((int) v) + " " + f.toHexDigits((short) v) + " " + f.toHexDigits((char) v) + " " + f.toHexDigits((byte) v)
                    + f.toHexDigits(new StringBuilder(), (byte) v));
            p(m, () -> f.toHexDigits(v, r.nextInt(20) - 1));
            String t = f.formatHex(b);
            if (r.nextInt(3) == 0) {
                StringBuilder o = new StringBuilder(t);
                int at = r.nextInt(t.length() + 1);
                switch (r.nextInt(3)) {
                    case 0:
                        o.insert(at, chars.charAt(r.nextInt(chars.length())));
                        break;
                    case 1:
                        if (at < t.length()) o.deleteCharAt(at);
                        break;
                    default:
                        if (at < t.length()) o.setCharAt(at, chars.charAt(r.nextInt(chars.length())));
                }
                t = o.toString();
            }
            if (r.nextInt(5) == 0) t = t.toUpperCase();
            String u = t;
            m += u + " ";
            p(m, () -> f.parseHex(u));
            p(m, () -> f.parseHex("zz" + u + "y", 2, 2 + u.length()));
            p(m, () -> f.parseHex(("z" + u + "y").toCharArray(), 1, 1 + u.length()));
            p(m, () -> f.parseHex(u, x, y));
            p(m, () -> f.parseHex(u.toCharArray(), x, y));
            StringBuilder d = new StringBuilder();
            for (int i = r.nextInt(20); i > 0; i--) d.append(r.nextInt(20) == 0 ? chars.charAt(r.nextInt(chars.length())) : Character.forDigit(r.nextInt(16), 16));
            p(m + d, () -> Integer.toString(HexFormat.fromHexDigits(d)));
            p(m + d, () -> HexFormat.fromHexDigitsToLong(d));
            p(m + d, () -> HexFormat.fromHexDigits(d, x, y));
            p(m + d, () -> HexFormat.fromHexDigitsToLong(d, x, y));
        }
    }
}
