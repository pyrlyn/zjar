package com.example;

import java.io.*;
import java.util.*;

@SuppressWarnings("deprecation")
public class Main {
    interface Act { Object run() throws Exception; }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + a.run()); } catch (Exception e) { System.out.println(n + " " + e); }
    }

    /** Prints each call that it gets. */
    static final class Log extends OutputStream {
        final ByteArrayOutputStream kept = new ByteArrayOutputStream();
        final StringBuilder calls = new StringBuilder();
        public void write(int b) { calls.append(" w").append(b); kept.write(b); }
        public void write(byte[] b, int off, int len) { calls.append(" [").append(b.length).append(',').append(off).append(',').append(len).append(']'); kept.write(b, off, len); }
        public void flush() { calls.append(" flush"); }
        public void close() { calls.append(" close"); }
        String take() { String s = calls.toString(); calls.setLength(0); return s; }
    }

    /** Gives at most three bytes at a time, and prints each call. */
    static final class Slow extends ByteArrayInputStream {
        final StringBuilder calls = new StringBuilder();
        Slow(byte[] b) { super(b); }
        public synchronized int read() { calls.append(" r"); return super.read(); }
        public synchronized int read(byte[] b, int off, int len) { calls.append(" [").append(off).append(',').append(len).append(']'); return super.read(b, off, Math.min(3, len)); }
        public synchronized long skip(long n) { calls.append(" s").append(n); return super.skip(Math.min(n, 4)); }
        String take() { String s = calls.toString(); calls.setLength(0); return s; }
    }

    static final class Counted extends DataOutputStream {
        Counted(OutputStream out, int from) { super(out); written = from; }
        int written() { return written; }
    }

    static DataInputStream of(int... bytes) {
        byte[] b = new byte[bytes.length];
        for (int i = 0; i < b.length; i++) b[i] = (byte) bytes[i];
        return new DataInputStream(new ByteArrayInputStream(b));
    }

    static String repeat(char c, int n) {
        char[] all = new char[n];
        Arrays.fill(all, c);
        return new String(all);
    }

    public static void main(String[] args) throws Exception {
        Log log = new Log();
        DataOutputStream out = new DataOutputStream(log);
        say("boolean", () -> { out.writeBoolean(true); out.writeBoolean(false); return out.size() + log.take(); });
        say("byte", () -> { out.writeByte(-2); out.writeByte(0x1FF); out.write(7); return out.size() + log.take(); });
        say("short", () -> { out.writeShort(-2); out.writeShort(0x12345); return out.size() + log.take(); });
        say("char", () -> { out.writeChar('\u20AC'); return out.size() + log.take(); });
        say("int", () -> { out.writeInt(0x89ABCDEF); return out.size() + log.take(); });
        say("long", () -> { out.writeLong(0x89ABCDEF01234567L); return out.size() + log.take(); });
        say("float", () -> { out.writeFloat(1.5f); out.writeFloat(Float.NaN); return out.size() + log.take(); });
        say("double", () -> { out.writeDouble(-0.0); out.writeDouble(Math.PI); return out.size() + log.take(); });
        say("bytes", () -> { out.writeBytes("a\u20ACz"); return out.size() + log.take(); });
        say("chars", () -> { out.writeChars("a\u20ACz"); return out.size() + log.take(); });
        say("utf", () -> { out.writeUTF("a\0\u00E9\u20AC\uD83D\uDE00\uDC00"); out.writeUTF(""); return out.size() + log.take(); });
        say("array", () -> { out.write(new byte[] {1, 2, 3}, 1, 2); out.write(new byte[4]); return out.size() + log.take(); });
        say("flush", () -> { out.flush(); out.close(); return log.take(); });
        say("too long", () -> { out.writeUTF("start" + repeat('\u20AC', 30000) + "the end"); return ""; });
        say("longest", () -> { out.writeUTF(repeat('x', 65535)); return out.size() + log.take(); });
        say("null text", () -> { out.writeUTF(null); return ""; });
        say("null bytes", () -> { out.writeBytes(null); return ""; });
        say("overflow", () -> { Counted c = new Counted(new ByteArrayOutputStream(), Integer.MAX_VALUE - 1); c.writeInt(1); return c.size() + " " + c.written(); });

        Slow slow = new Slow(log.kept.toByteArray());
        DataInputStream in = new DataInputStream(slow);
        say("boolean", () -> in.readBoolean() + "" + in.readBoolean() + slow.take());
        say("byte", () -> in.readByte() + " " + in.readUnsignedByte() + " " + in.readByte() + slow.take());
        say("short", () -> in.readShort() + " " + in.readUnsignedShort() + slow.take());
        say("char", () -> in.readChar() + slow.take());
        say("int", () -> Integer.toHexString(in.readInt()) + slow.take());
        say("long", () -> Long.toHexString(in.readLong()) + slow.take());
        say("float", () -> in.readFloat() + " " + in.readFloat() + slow.take());
        say("double", () -> in.readDouble() + " " + in.readDouble() + slow.take());
        say("bytes", () -> { byte[] b = new byte[3]; in.readFully(b); return Arrays.toString(b) + slow.take(); });
        say("chars", () -> { StringBuilder b = new StringBuilder(); for (int i = 0; i < 3; i++) b.append(in.readChar()); return b + slow.take(); });
        say("utf", () -> { String s = in.readUTF(); StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) b.append((int) c).append(' '); return b + "|" + in.readUTF() + "|" + slow.take(); });
        say("read", () -> { byte[] b = new byte[5]; return in.read(b) + "" + in.read(b, 1, 1) + Arrays.toString(b) + slow.take(); });
        say("skipBytes", () -> in.skipBytes(10) + " " + in.skipBytes(0) + " " + in.skipBytes(-3) + slow.take());
        say("skip all", () -> in.skipBytes(1000000) + " " + in.read() + in.available());
        say("fully none", () -> { in.readFully(new byte[0]); return "ok" + slow.take().length(); });
        say("fully", () -> { in.readFully(new byte[1]); return ""; });
        say("fully wrong", () -> { in.readFully(new byte[3], 0, -1); return ""; });
        say("fully past", () -> { of(1, 2, 3, 4, 5).readFully(new byte[3], 1, 3); return ""; });
        for (int size = 0; size < 8; size++) {
            int n = size;
            byte[] zeros = new byte[size];
            say("end " + n, () -> {
                StringBuilder b = new StringBuilder();
                Act[] all = {
                    () -> new DataInputStream(new ByteArrayInputStream(zeros)).readBoolean(), () -> new DataInputStream(new ByteArrayInputStream(zeros)).readShort(),
                    () -> (int) new DataInputStream(new ByteArrayInputStream(zeros)).readChar(), () -> new DataInputStream(new ByteArrayInputStream(zeros)).readInt(),
                    () -> new DataInputStream(new ByteArrayInputStream(zeros)).readLong(), () -> new DataInputStream(new ByteArrayInputStream(zeros)).readUTF()};
                for (Act a : all) {
                    try { b.append(a.run()); } catch (EOFException e) { b.append(e); }
                    b.append(' ');
                }
                return b;
            });
        }
        say("bad first", () -> of(0, 3, 'a', 0x80, 'b').readUTF());
        say("bad four", () -> of(0, 4, 0xF0, 0x9F, 0x98, 0x80).readUTF());
        say("bad second", () -> of(0, 3, 'a', 0xC3, 'b').readUTF());
        say("cut two", () -> of(0, 2, 'a', 0xC3).readUTF());
        say("cut three", () -> of(0, 3, 'a', 0xE2, 0x82).readUTF());
        say("bad third", () -> of(0, 5, 'a', 'b', 0xE2, 0x82, 'c').readUTF());
        say("bad both", () -> of(0, 4, 'a', 0xE2, 'b', 'c').readUTF());
        say("ascii then", () -> of(0, 5, 'a', 0xC3, 0xA9, 'c', 'd').readUTF());
        say("static", () -> DataInputStream.readUTF(of(0, 1, 'q')));
        say("line", () -> {
            DataInputStream lines = new DataInputStream(new ByteArrayInputStream("one\ntwo\r\nthree\rfour\r\rfive\u00E9".getBytes("ISO-8859-1")));
            StringBuilder b = new StringBuilder();
            for (String s; (s = lines.readLine()) != null;) b.append('<').append(s).append('>');
            return b;
        });
        say("line end", () -> { DataInputStream d = of('a', '\r'); return d.readLine() + d.readLine() + d.read(); });
        DataInputStream none = new DataInputStream(null);
        Act[] all = {none::read, none::readInt, none::readShort, none::readUnsignedShort, none::readChar, none::readByte, none::readUnsignedByte, none::readBoolean, none::readLong,
            none::readFloat, none::readDouble, none::readUTF, none::readLine, none::available, () -> none.skipBytes(1), () -> none.read(new byte[1]), () -> none.read(new byte[1], 0, 1)};
        for (int i = 0; i < all.length; i++) say("null " + i, all[i]);
        say("null out", () -> { new DataOutputStream(null).writeInt(1); return ""; });
        say("null array", () -> { of(1).readFully(null); return ""; });
        say("null array range", () -> { of(1).readFully(null, 0, 1); return ""; });
        say("null array read", () -> of(1).read(null));
        // A line that ended with a CR took a byte too many.
        DataInputStream cr = new DataInputStream(new BufferedInputStream(new ByteArrayInputStream("a\rbcdefg\rhijk\r".getBytes())));
        say("after line", () -> cr.readLine() + cr.available() + cr.skip(0) + cr.skip(2) + (char) cr.read() + cr.markSupported() + cr.readLine() + cr.read(new byte[3], 0, 3) + cr.available() + cr.readLine() + cr.readLine() + cr.read());
        say("after close", () -> { DataInputStream x = of('a', '\r', 'b', 'c'); x.readLine(); x.close(); return x.read(); });
        say("range after line", () -> { DataInputStream x = of('a', '\r', 'b', 'c'); x.readLine(); return x.read(new byte[2], 1, 2); });

        // What a program writes it can read again.
        Random random = new Random(5);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream d = new DataOutputStream(new BufferedOutputStream(bytes, 64));
        for (int i = 0; i < 2000; i++) {
            d.writeInt(random.nextInt());
            d.writeLong(random.nextLong());
            d.writeDouble(random.nextGaussian());
            char[] text = new char[random.nextInt(20)];
            for (int j = 0; j < text.length; j++) text[j] = (char) random.nextInt(random.nextInt(65535) + 1);
            d.writeUTF(new String(text));
        }
        d.close();
        random = new Random(5);
        DataInputStream again = new DataInputStream(new BufferedInputStream(new ByteArrayInputStream(bytes.toByteArray()), 50));
        int same = 0;
        for (int i = 0; i < 2000; i++) {
            if (again.readInt() == random.nextInt()) same++;
            if (again.readLong() == random.nextLong()) same++;
            if (again.readDouble() == random.nextGaussian()) same++;
            char[] text = new char[random.nextInt(20)];
            for (int j = 0; j < text.length; j++) text[j] = (char) random.nextInt(random.nextInt(65535) + 1);
            if (again.readUTF().equals(new String(text))) same++;
        }
        System.out.println(same + " " + d.size() + " " + again.read());
    }
}
