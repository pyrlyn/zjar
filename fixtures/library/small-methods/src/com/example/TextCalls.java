package com.example;

import java.io.*;
import java.util.*;
import java.util.function.*;

/** Methods of strings and numbers. */
@SuppressWarnings({"deprecation", "removal"})
final class TextCalls {
    interface T {
        Object get() throws Throwable;
    }

    static void p(String w, T t) {
        String r;
        try {
            r = String.valueOf(t.get());
        } catch (Throwable e) {
            r = e.toString();
        }
        StringBuilder b = new StringBuilder();
        for (char c : r.toCharArray()) b.append(c >= 32 && c < 127 ? "" + c : "{" + Integer.toHexString(c) + "}");
        System.out.println(w + " = " + b);
    }

    static void main(String[] a) {
        String[] ts = {
            "", " ", "a", "\n", "a\n", " a\n  b\n", "  a\r\n  b\r\n", "\ta\n\t b", "a\n\n  \n b", "   \n  a\n ", "  a  \n    b\t\n    ", "  a\n b\n",
                    "\u2003x\n\u2003y", "  a\r b\r", "  a\r\r\n  b", "  x\n\n\n", "    \n    \n  ", "\u00a0 a\n  b", "a  ", "  \u3000 \n   b"
        };
        for (int i = 0; i < ts.length; i++) {
            String t = ts[i];
            p("strip " + i, t::stripIndent);
            for (int n : new int[]{0,1,2,3,-1,-2,-9,Integer.MIN_VALUE}) p("indent " + i + " " + n, () -> t.indent(n));
        }
        for (String t : new String[]{ "", "a", "\\n", "\\b\\t\\n\\f\\r\\s\\\"\\'\\\\", "\\0", "\\7", "\\07", "\\007", "\\377", "\\400", "\\477", "\\1234", "\\8",
                "\\", "a\\", "\\u0041", "\\x", "\\\n", "a\\\nb", "a\\\r\nb", "a\\\rb", "\\\r", "\\18", "\\3777", "\\Q", "\\\u00e9", "\\\u0000", "\\\u2028x",
                        "\ud83d\ude00\\t" }) p("esc", t::translateEscapes);
        p("transform", () -> "abc".transform(s -> s.length()));
        p("transform null", () -> "abc".transform(null));
        p("transform x", () -> "abc".transform(s -> {
            throw new IllegalStateException("x");
        }));
        byte[] bs = {
            0,1,-1,127,-128
        };
        for (byte x : bs) for (byte y : bs) p("b " + x + y, () -> Byte.compareUnsigned(x, y));
        short[] ss = {
            0,1,-1,32767,-32768
        };
        for (short x : ss) for (short y : ss) p("s " + x + y, () -> Short.compareUnsigned(x, y));
        double[] ds = {
            0,-0.0,1,-1,1.5,Math.PI,Double.MIN_VALUE,Double.MAX_VALUE,Double.MIN_NORMAL,Double.NaN,1/0.0,-1/0.0,1e-310,-1e300,0x1p-1022,0x1.8p-1023,0.1,1024,3e-5
        };
        for (double d : ds) {
            p("hex " + d, () -> Double.toHexString(d));
            p("fhex " + d, () -> Float.toHexString((float) d));
        }
        for (float f : new float[]{Float.MIN_VALUE,Float.MAX_VALUE,Float.MIN_NORMAL,1e-40f,-3e-39f,0.1f}) p("fhex " + f, () -> Float.toHexString(f));
        p("F(d)", () -> new Float(1e40));
        p("F(d)2", () -> new Float(0.1));
        p("F(d) ==", () -> new Float(0.1) == new Float(0.1));
        p("I", () -> new Integer("12"));
        p("I", () -> new Integer("x"));
        p("I", () -> new Integer((String) null));
        p("L", () -> new Long("-12"));
        p("L", () -> new Long("x"));
        p("S", () -> new Short("7"));
        p("S", () -> new Short("70000"));
        p("By", () -> new Byte("-128"));
        p("By", () -> new Byte("128"));
        p("D", () -> new Double("1.5"));
        p("D", () -> new Double("q"));
        p("D", () -> new Double((String) null));
        p("F", () -> new Float("1.1"));
        p("F", () -> new Float(""));
        p("Z", () -> new Boolean("TRUE"));
        p("Z", () -> new Boolean("yes"));
        p("Z", () -> new Boolean((String) null));
        p("I same", () -> new Integer("1") == new Integer("1"));
        p("order", () -> String.CASE_INSENSITIVE_ORDER.compare("a", "B"));
        p("getBytes", () -> {
            byte[] q = new byte[6];
            "ab\u00e9\u4e00x".getBytes(1, 4, q, 2);
            return Arrays.toString(q);
        });
        p("getBytes2", () -> {
            "abc".getBytes(1, 4, new byte[6], 2);
            return 0;
        });
        p("getBytes3", () -> {
            "abc".getBytes(2, 1, new byte[6], 2);
            return 0;
        });
        p("getBytes4", () -> {
            "abc".getBytes(-1, 1, new byte[6], 2);
            return 0;
        });
        p("getBytes5", () -> {
            "abc".getBytes(0, 3, new byte[4], 2);
            return 0;
        });
        p("getBytes6", () -> {
            "abc".getBytes(0, 3, null, 2);
            return 0;
        });
        p("getBytes7", () -> {
            "abc".getBytes(0, 1, new byte[4], -1);
            return 0;
        });
        p("baos", () -> {
            var o = new ByteArrayOutputStream();
            o.write(65);
            o.write(200);
            return o.toString(0) + o.toString(1);
        });
        p("entry", () -> Map.Entry.copyOf(Map.entry("a", 1)));
        p("entry2", () -> Map.Entry.copyOf(new AbstractMap.SimpleEntry<>("a", 1)));
        p("entry3", () -> Map.Entry.copyOf(null));
        p("entry4", () -> Map.Entry.copyOf(new AbstractMap.SimpleEntry<>(null, 1)));
        p("entry5", () -> {
            var e = Map.entry("a", 1);
            return e == Map.Entry.copyOf(e);
        });
        p("desc", () -> int.class.descriptorString() + String.class.descriptorString() + int[][].class.descriptorString() + TextCalls[].class.descriptorString());
        p("hidden", () -> String.class.isHidden());
        for (Class<?> c : new Class<?>[]{boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class, void.class, T.class,
                T[].class, long[].class, Map.Entry[][].class}) p("d", c::descriptorString);
    }
}
