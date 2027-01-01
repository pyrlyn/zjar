package com.example;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.Reader;
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CoderResult;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Locale;

/** Charsets, decoders and encoders of the program. */
public class Main {
    interface Run {
        Object run() throws Exception;
    }

    static void t(String n, Run r) {
        try {
            Object o = r.run();
            System.out.println(n + ": " + (o instanceof byte[] ? HexFormat.of().formatHex((byte[]) o) : o));
        } catch (Throwable e) {
            System.out.println(n + " ! " + e + (e.getCause() != null ? " / " + e.getCause() : ""));
        }
    }

    static class Dec extends CharsetDecoder {
        final StringBuilder log = new StringBuilder();
        int mode;
        Dec(Charset c, float a, float m) {
            super(c, a, m);
        }

        @Override protected CoderResult decodeLoop(ByteBuffer in, CharBuffer out) {
            log.append("d").append(in.remaining()).append('/').append(out.remaining()).append(' ');
            if (mode == 1) in.get(in.limit());
            if (mode == 2) throw new BufferOverflowException();
            if (mode == 3) throw new IllegalStateException("own");
            while (in.hasRemaining()) {
                int b = in.get(in.position());
                if (b < 0) return CoderResult.malformedForLength(1);
                if (b == '#') return CoderResult.unmappableForLength(1);
                if (!out.hasRemaining()) return CoderResult.OVERFLOW;
                in.get();
                out.put((char) (b ^ 1));
            }
            return CoderResult.UNDERFLOW;
        }

        @Override protected CoderResult implFlush(CharBuffer out) {
            log.append("f ");
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            out.put('.');
            return CoderResult.UNDERFLOW;
        }

        @Override protected void implReset() {
            log.append("r ");
        }

        @Override protected void implReplaceWith(String s) {
            if (log != null) log.append("w" + s + " ");
        }

        @Override protected void implOnMalformedInput(CodingErrorAction s) {
            log.append("m" + s + " ");
        }

        @Override protected void implOnUnmappableCharacter(CodingErrorAction s) {
            log.append("u" + s + " ");
        }
    }

    static class Enc extends CharsetEncoder {
        final StringBuilder log = new StringBuilder();
        int mode;
        Enc(Charset c, float a, float m) {
            super(c, a, m);
        }
        Enc(Charset c, float a, float m, byte[] r) {
            super(c, a, m, r);
        }

        @Override protected CoderResult encodeLoop(CharBuffer in, ByteBuffer out) {
            log.append("e").append(in.remaining()).append('/').append(out.remaining()).append(' ');
            if (mode == 1) in.get(in.limit());
            if (mode == 2) throw new BufferOverflowException();
            while (in.hasRemaining()) {
                char b = in.get(in.position());
                if (b > 127) return CoderResult.unmappableForLength(1);
                if (b == '#') return CoderResult.malformedForLength(1);
                if (!out.hasRemaining()) return CoderResult.OVERFLOW;
                in.get();
                out.put((byte) (b ^ 1));
            }
            return CoderResult.UNDERFLOW;
        }

        @Override protected CoderResult implFlush(ByteBuffer out) {
            log.append("f ");
            if (!out.hasRemaining()) return CoderResult.OVERFLOW;
            out.put((byte) '.');
            return CoderResult.UNDERFLOW;
        }

        @Override protected void implReset() {
            log.append("r ");
        }

        @Override protected void implReplaceWith(byte[] s) {
            if (log != null) log.append("w" + s.length + " ");
        }

        @Override protected void implOnMalformedInput(CodingErrorAction s) {
            log.append("m" + s + " ");
        }

        @Override protected void implOnUnmappableCharacter(CodingErrorAction s) {
            log.append("u" + s + " ");
        }
    }

    static class Cs extends Charset {
        static Dec d;
        static Enc e;
        Cs(String n, String... al) {
            super(n, al);
        }

        @Override public boolean contains(Charset c) {
            return c == this;
        }

        @Override public CharsetDecoder newDecoder() {
            return d = new Dec(this, 1, 1);
        }

        @Override public CharsetEncoder newEncoder() {
            return e = new Enc(this, 1, 1);
        }
    }

    public static void main(String[] a) throws Exception {
        for (String n : new String[] {"x-own", "", "a b", "-a", "UTF-8", "a/b", null}) t("name " + n, () -> new Cs(n, "k"));
        t("alias", () -> new Cs("x", "bad alias"));
        t("alias null", () -> new Cs("x", (String) null));
        t("aliases null", () -> new Cs("x", (String[]) null).aliases());
        t("order", () -> new Cs("x", "one", "two", "three", "four", "five", "six", "seven", "one", "x", "zz9", "utf", "alpha", "beta").aliases());
        t("few", () -> new Cs("x", "one", "two", "three").aliases());
        t("add", () -> new Cs("x", "one").aliases().add("k"));
        t("same", () -> {
            Cs c = new Cs("x", "one");
            return c.aliases() == c.aliases();
        });
        Cs c = new Cs("X-Own", "own1", "own2");
        t("props", () -> c + " " + c.name() + c.displayName() + c.displayName(Locale.US) + c.isRegistered() + c.canEncode() + c.hashCode()
                + new Cs("abc").isRegistered() + c.equals(new Cs("x-own")) + c.equals(new Cs("X-Own")) + c.compareTo(new Cs("x-own"))
                        + StandardCharsets.UTF_8.contains(c) + StandardCharsets.US_ASCII.contains(c) + StandardCharsets.UTF_8.contains(Charset.forName("CESU-8"))
                                + StandardCharsets.UTF_8.contains(Charset.forName("KOI8-R")) + StandardCharsets.US_ASCII.contains(Charset.forName("KOI8-R")));
        t("find", () -> Charset.isSupported("X-Own"));
        for (float[] f : new float[][] {{0, 1}, {1, 0}, {2, 1}, {-1, 1}, {Float.NaN, 1}, {.5f, .5f}, {1, .5f}}) {
            t("dec " + f[0] + " " + f[1], () -> new Dec(c, f[0], f[1]).log);
            t("enc " + f[0] + " " + f[1], () -> new Enc(c, f[0], f[1]).log);
        }
        t("dec null", () -> new Dec(null, 1, 1).charset());
        t("enc null", () -> new Enc(null, 1, 1).charset());
        for (byte[] r : new byte[][] {null, {}, {65, 66}, {65}, {-1}, {'#'}}) t("enc rep", () -> new Enc(c, 1, 1, r).replacement());
        t("decode", () -> c.decode(ByteBuffer.wrap("abc\u00e9#d".getBytes("ISO-8859-1"))) + " " + c.d.log);
        t("encode", () -> {
            String s = HexFormat.of().formatHex(new byte[0]);
            ByteBuffer b = c.encode("abc\u00e9#d");
            while (b.hasRemaining()) s += (char) b.get();
            return s + " " + c.e.log;
        });
        t("string", () -> new String("abc\u00e9#d".getBytes("ISO-8859-1"), c) + " " + c.d.log);
        t("string 0", () -> new String(new byte[0], c));
        t("string part", () -> new String("abc\u00e9#d".getBytes("ISO-8859-1"), 1, 3, c) + " " + c.d.log);
        t("bytes", () -> new String("abc\u00e9#d".getBytes(c), "ISO-8859-1") + " " + c.e.log);
        t("bytes 0", () -> "".getBytes(c));
        for (int m = 1; m < 4; m++) {
            int k = m;
            t("dec mode " + m, () -> {
                Dec d = new Dec(c, 1, 1);
                d.mode = k;
                return d.decode(ByteBuffer.wrap(new byte[] {65}));
            });
            t("enc mode " + m, () -> {
                Enc d = new Enc(c, 1, 1);
                d.mode = k;
                return d.encode(CharBuffer.wrap("a")).remaining();
            });
        }
        for (int m = 1; m < 4; m++) {
            int k = m;
            t("str mode " + m, () -> new String(new byte[] {65}, new Cs("m") {
                @Override public CharsetDecoder newDecoder() {
                    Dec d = new Dec(this, 1, 1);
                    d.mode = k;
                    return d;
                }
            }));
        }
        for (CodingErrorAction x : new CodingErrorAction[] {CodingErrorAction.REPORT, CodingErrorAction.IGNORE, CodingErrorAction.REPLACE}) {
            t("reader " + x, () -> {
                Dec d = (Dec) c.newDecoder().onMalformedInput(x).onUnmappableCharacter(x);
                Reader r = new InputStreamReader(new ByteArrayInputStream("ab\u00e9#d#x".getBytes("ISO-8859-1")), d);
                StringBuilder s = new StringBuilder(((InputStreamReader) r).getEncoding());
                for (int i = 0; i < 12; i++) try {
                    char[] b = new char[3];
                    int n = r.read(b);
                    s.append(n).append(n > 0 ? new String(b, 0, n) : "").append('|');
                } catch (IOException e) {
                    s.append(e).append('|');
                }
                return s + " " + d.log;
            });
            t("writer " + x, () -> {
                Enc e = (Enc) c.newEncoder().onMalformedInput(x).onUnmappableCharacter(x);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                OutputStreamWriter w = new OutputStreamWriter(o, e);
                StringBuilder s = new StringBuilder(w.getEncoding());
                for (String p : new String[] {"ab", "c\u00e9d", "x#y", "", "q"}) try {
                    w.write(p);
                    s.append(o.size()).append('|');
                } catch (IOException q) {
                    s.append(q).append('|');
                }
                w.flush();
                s.append(o).append('|');
                w.close();
                return s + o.toString() + " " + e.log;
            });
        }
        t("reader cs", () -> {
            BufferedReader r = new BufferedReader(new InputStreamReader(new ByteArrayInputStream("ab\u00e9#d#x\nk".getBytes("ISO-8859-1")), c));
            return r.readLine() + r.readLine() + c.d.log;
        });
        t("print", () -> {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            PrintStream p = new PrintStream(o, false, c);
            p.print("ab");
            p.println(1);
            p.write(65);
            p.flush();
            String s = o + "|";
            p.close();
            return s + o + c.e.log;
        });
        t("can", () -> c.newEncoder().canEncode('a') + " " + c.newEncoder().canEncode('\u00e9') + c.newEncoder().canEncode("ab#") + c.e.log);
        t("can state", () -> {
            Enc e = new Enc(c, 1, 1);
            e.encode(CharBuffer.wrap("a"), ByteBuffer.allocate(4), false);
            return e.canEncode('a');
        });
        t("nulls", () -> new String(new byte[1], (Charset) null));
        t("own null decoder", () -> new String(new byte[1], new Cs("n") {
            @Override public CharsetDecoder newDecoder() {
                return null;
            }
        }));
        t("own null enc", () -> "a".getBytes(new Cs("n") {
            @Override public CharsetEncoder newEncoder() {
                return null;
            }
        }));
        t("reader null dec", () -> new InputStreamReader(InputStream.nullInputStream(), new Cs("n") {
            @Override public CharsetDecoder newDecoder() {
                return null;
            }
        }));
        t("odd replacement", () -> {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            OutputStreamWriter w = new OutputStreamWriter(o, StandardCharsets.ISO_8859_1.newEncoder().replaceWith(new byte[] {'!'}).onUnmappableCharacter(CodingErrorAction.REPLACE));
            w.write("a\u0436b");
            w.close();
            return o;
        });
    }
}
