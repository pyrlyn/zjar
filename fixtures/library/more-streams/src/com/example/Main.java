package com.example;

import java.io.*;
import java.util.*;

@SuppressWarnings("deprecation")
public class Main {
    interface Act { Object run() throws Exception; }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + a.run()); } catch (Exception e) { System.out.println(n + " " + e); }
    }

    static final class Named extends ByteArrayInputStream {
        final String name;
        final boolean fails;
        Named(String name, boolean fails) { super(name.getBytes()); this.name = name; this.fails = fails; }
        public void close() throws IOException {
            System.out.print("(close " + name + ")");
            if (fails) throw new IOException("close " + name);
        }
    }

    static final class Upper extends FilterReader {
        Upper(Reader in) { super(in); }
        public int read() throws IOException { int c = super.read(); return c < 0 ? c : Character.toUpperCase(c); }
        boolean locked() { return Thread.holdsLock(lock); }
        Object lock() { return lock; }
    }

    static final class Quoted extends FilterWriter {
        Quoted(Writer out) { super(out); }
        public void write(int c) throws IOException { if (c == '"') super.write('\\'); super.write(c); }
        public void write(String s, int off, int len) throws IOException { for (int i = 0; i < len; i++) write(s.charAt(off + i)); }
        Object lock() { return lock; }
    }

    /** Uses its lock as Java's own readers do. */
    static class Ones extends Reader {
        int left = 5;
        Ones() {}
        Ones(Object o) { super(o); }
        public int read(char[] b, int off, int len) {
            synchronized (lock) {
                if (left == 0) return -1;
                left--;
                b[off] = '1';
                return Thread.holdsLock(lock) ? 1 : 0;
            }
        }
        public void close() { synchronized (lock) { left = 0; } }
        Object lock() { return lock; }
        void lock(Object o) { lock = o; }
        static Object lockOf(Ones o) { synchronized (o.lock) { return ""; } }
    }

    static Enumeration<InputStream> all(InputStream... in) { return Collections.enumeration(Arrays.asList(in)); }

    static String text(Reader r) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = r.read()) >= 0;) b.append((char) c);
        return b.toString();
    }

    public static void main(String[] args) throws Exception {
        // One after the other.
        say("sequence", () -> new String(new SequenceInputStream(new Named("ab", false), new Named("cd", false)).readAllBytes()));
        SequenceInputStream three = new SequenceInputStream(all(new Named("ab", false), new Named("", false), new Named("cde", false)));
        say("three", () -> { byte[] b = new byte[4]; return three.available() + " " + three.read(b) + " " + three.read(b, 0, 0) + " " + three.read(b) + " " + three.available() + " " + (char) b[0] + " " + three.read() + three.read(b) + three.read() + three.available(); });
        say("closed", () -> { three.close(); return three.read(new byte[1]); });
        say("range", () -> new SequenceInputStream(new Named("x", false), new Named("y", false)).read(new byte[1], 1, 1));
        say("none", () -> new SequenceInputStream(all()).read() + " " + new SequenceInputStream(all()).read(null, 1, 1));
        say("null", () -> new SequenceInputStream(null, new Named("y", false)));
        say("null later", () -> { SequenceInputStream s = new SequenceInputStream(new Named("x", false), null); return s.read() + " " + s.read(); });
        say("close", () -> { new SequenceInputStream(all(new Named("a", false), new Named("b", false))).close(); return ""; });
        try {
            new SequenceInputStream(all(new Named("a", true), new Named("b", true), new Named("c", false))).close();
        } catch (IOException e) {
            System.out.println(e + Arrays.toString(e.getSuppressed()));
        }

        // Bytes that go back.
        PushbackInputStream back = new PushbackInputStream(new ByteArrayInputStream("abcdef".getBytes()), 3);
        say("unread", () -> { int a = back.read(); back.unread('X'); back.unread(-1); return a + " " + back.available() + " " + back.read() + " " + back.read() + " " + back.read(); });
        say("unread array", () -> { back.unread("123".getBytes()); byte[] b = new byte[5]; return back.available() + " " + back.read(b) + new String(b) + back.read(b, 0, 0); });
        say("full", () -> { back.unread("1234".getBytes()); return ""; });
        say("full 1", () -> { PushbackInputStream p = new PushbackInputStream(new ByteArrayInputStream(new byte[2])); p.unread(1); p.unread(2); return ""; });
        say("skip", () -> { back.unread(new byte[] {7, 8}, 0, 2); return back.skip(1) + " " + back.read() + " " + back.skip(9) + " " + back.skip(-1) + " " + back.read() + back.read(new byte[2]); });
        say("back at end", () -> { back.unread(9); return back.read(new byte[4]) + " " + back.read(); });
        say("mark", () -> { back.mark(3); return back.markSupported(); });
        say("reset", () -> { back.reset(); return ""; });
        say("size", () -> new PushbackInputStream(System.in, 0));
        say("closed", () -> { back.close(); back.close(); return back.read(); });
        say("closed unread", () -> { back.unread(1); return ""; });
        say("closed available", back::available);
        say("closed skip", () -> back.skip(1));

        PushbackReader pr = new PushbackReader(new StringReader("abcdef"), 2);
        say("reader", () -> { int a = pr.read(); pr.unread(a); pr.unread('\u20AC'); char[] c = new char[4]; return pr.ready() + " " + pr.read(c) + new String(c) + (char) pr.read(); });
        say("reader full", () -> { pr.unread("123".toCharArray()); return ""; });
        say("reader part", () -> { pr.unread("123".toCharArray(), 1, 2); return pr.skip(1) + "" + (char) pr.read() + pr.skip(0) + pr.skip(1) + (char) pr.read() + pr.skip(5) + pr.read() + pr.read(new char[1]); });
        say("reader range", () -> pr.read(new char[1], 2, 0));
        say("reader range 1", () -> pr.read(new char[1], 0, 2));
        say("reader skip", () -> pr.skip(-1));
        say("reader mark", () -> { pr.mark(1); return ""; });
        say("reader reset", () -> { pr.reset(); return pr.markSupported(); });
        say("reader size", () -> new PushbackReader(new StringReader(""), -1));
        say("reader null", () -> new PushbackReader(null));
        say("reader closed", () -> { pr.close(); pr.close(); return pr.read(); });
        say("reader closed ready", pr::ready);
        say("reader closed unread", () -> { pr.unread(1); return ""; });

        // Lines and their numbers.
        String lines = "one\ntwo\r\n\rfour\r\rsix\n\nlast";
        LineNumberReader ln = new LineNumberReader(new StringReader(lines), 4);
        say("lines", () -> { StringBuilder b = new StringBuilder().append(ln.getLineNumber()); for (String s; (s = ln.readLine()) != null;) b.append('<').append(s).append('>').append(ln.getLineNumber()); return b + " " + ln.getLineNumber(); });
        LineNumberReader ch = new LineNumberReader(new StringReader(lines));
        say("chars", () -> { StringBuilder b = new StringBuilder(); for (int c; (c = ch.read()) != -1;) b.append(c == '\n' ? "/" + ch.getLineNumber() : (char) c + ""); return b + " " + ch.getLineNumber() + ch.read() + ch.getLineNumber(); });
        Random random = new Random(8);
        StringBuilder sum = new StringBuilder();
        for (int i = 0; i < 400; i++) {
            char[] t = new char[random.nextInt(14)];
            for (int j = 0; j < t.length; j++) t[j] = "ab\r\n".charAt(random.nextInt(4));
            LineNumberReader r = new LineNumberReader(new StringReader(new String(t)), 1 + random.nextInt(5));
            boolean marked = false;
            for (int j = 0; j < 9; j++) {
                switch (random.nextInt(7)) {
                    case 0 -> sum.append(r.read());
                    case 1 -> sum.append(r.readLine());
                    case 2 -> { char[] b = new char[3]; sum.append(r.read(b, 0, 1 + random.nextInt(3))).append(b); }
                    case 3 -> sum.append(r.skip(random.nextInt(4)));
                    case 4 -> { r.mark(20); marked = true; }
                    case 5 -> { if (marked) r.reset(); }
                    default -> r.setLineNumber(r.getLineNumber() + 10);
                }
                sum.append('@').append(r.getLineNumber()).append(' ');
            }
        }
        System.out.println(sum.length() + " " + sum.toString().hashCode() + " " + sum.substring(0, 300).replace('\r', 'R').replace('\n', 'N').replace('\0', '0'));
        say("line skip", () -> new LineNumberReader(new StringReader("a")).skip(-1));
        say("stream of lines", () -> new LineNumberReader(new StringReader("a\nb")).lines().toList());
        LineNumberInputStream li = new LineNumberInputStream(new ByteArrayInputStream("a\r\nb\rc\n\n".getBytes()));
        say("old lines", () -> { byte[] b = new byte[4]; int n = li.read(b); return n + Arrays.toString(b) + li.getLineNumber() + " " + li.available() + " " + li.skip(1) + li.read() + li.getLineNumber() + li.read() + li.read(b) + li.getLineNumber(); });

        // Chars in an array.
        CharArrayWriter cw = new CharArrayWriter(1);
        say("writer", () -> { cw.write('a'); cw.write("hello", 1, 3); cw.write("xyz".toCharArray(), 1, 2); cw.append('!').append(null).append("12345", 1, 3).append((CharSequence) "q"); cw.write("s"); return cw + " " + cw.size() + " " + new String(cw.toCharArray()); });
        say("writeTo", () -> { StringWriter s = new StringWriter(); cw.writeTo(s); cw.flush(); cw.close(); cw.write('z'); return s + " " + cw; });
        say("writer reset", () -> { cw.reset(); return cw.size() + cw.toString() + "."; });
        say("writer range", () -> { cw.write(new char[2], 1, 2); return ""; });
        say("writer size", () -> new CharArrayWriter(-1));
        CharArrayReader cr = new CharArrayReader("0123456789".toCharArray(), 2, 5);
        say("array", () -> { char[] c = new char[3]; cr.mark(0); return cr.read() + " " + cr.read(c, 1, 2) + c[1] + c[2] + cr.ready() + cr.skip(1) + " " + cr.read(c) + c[0] + cr.read() + cr.read(c) + cr.ready() + cr.skip(4) + cr.markSupported(); });
        say("array reset", () -> { cr.reset(); return text(cr); });
        say("array range", () -> { cr.reset(); return cr.read(new char[1], 1, 1); });
        say("array none", () -> cr.read(new char[1], 1, 0));
        say("array wrong", () -> new CharArrayReader(new char[2], 3, 1));
        say("array long", () -> text(new CharArrayReader("abc".toCharArray(), 1, 9)));
        say("array closed", () -> { cr.close(); return cr.read(); });
        StringBufferInputStream sb = new StringBufferInputStream("a\u20ACbcd");
        say("string bytes", () -> { byte[] b = new byte[2]; return sb.available() + " " + sb.read() + " " + sb.read() + " " + sb.skip(1) + sb.read(b) + b[0] + sb.read() + sb.read(b, 0, 0) + sb.available(); });

        // Filters and locks.
        StringReader source = new StringReader("abc");
        Upper upper = new Upper(source);
        say("filter", () -> { upper.mark(5); String s = text(upper); upper.reset(); return s + upper.markSupported() + upper.ready() + upper.skip(1) + upper.read(new char[1]) + (upper.lock() == source) + upper.locked(); });
        StringWriter sw = new StringWriter();
        Quoted q = new Quoted(sw);
        say("filter writer", () -> { q.write("say \"hi\""); q.write(new char[] {'"'}); q.append("!").flush(); q.close(); return sw + " " + (q.lock() == sw); });
        say("filter null", () -> new Upper(null));
        Ones ones = new Ones();
        say("lock", () -> (ones.lock() == ones) + text(ones) + text(new Ones("x")) + new Ones("x").lock());
        ones.lock("other");
        say("lock changed", () -> ones.lock() + " " + ones.read());
        say("lock of null", () -> Ones.lockOf(null));

        // Streams with nothing in them.
        InputStream ni = InputStream.nullInputStream();
        say("null in", () -> ni.read() + " " + ni.read(new byte[2]) + ni.read(new byte[0]) + ni.available() + ni.skip(3) + ni.readAllBytes().length + ni.readNBytes(3).length + ni.readNBytes(new byte[2], 0, 1) + ni.transferTo(System.out));
        say("null in skip", () -> { ni.skipNBytes(0); ni.skipNBytes(1); return ""; });
        say("null in range", () -> ni.read(new byte[1], 1, 1));
        say("null in closed", () -> { ni.close(); return ni.read(); });
        say("null in negative", () -> ni.readNBytes(-1));
        OutputStream no = OutputStream.nullOutputStream();
        say("null out", () -> { no.write(1); no.write(new byte[3]); no.flush(); no.close(); no.flush(); no.write(1); return ""; });
        Reader nr = Reader.nullReader();
        say("null reader", () -> nr.read() + " " + nr.read(new char[2]) + nr.read(new char[0]) + nr.ready() + nr.skip(2) + nr.transferTo(sw));
        say("null reader closed", () -> { nr.close(); return nr.read(new char[0], 0, 0); });
        Writer nw = Writer.nullWriter();
        say("null writer", () -> { nw.write(1); nw.write("abc"); nw.append('c').append("text").append("text", 1, 2).flush(); return nw.append(null) == nw; });
        say("null writer range", () -> { nw.write("abc", 2, 2); return ""; });
        say("null writer append", () -> nw.append("abc", 2, 5));
        say("null writer closed", () -> { nw.close(); nw.close(); nw.flush(); return ""; });
        say("errors", () -> new IOError(new IOException("x")) + " " + new InterruptedIOException("y").bytesTransferred + new CharConversionException("z") + new UTFDataFormatException());
    }
}
