package com.example;

import java.io.*;
import java.util.*;

public class Main {
    interface Act { Object run() throws Exception; }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + a.run()); } catch (Exception e) { System.out.println(n + " " + e); }
    }

    /** Its reads count those that the other methods make. */
    static final class Counted extends RandomAccessFile {
        int reads, writes, seeks;
        Counted(File f, String mode) throws IOException { super(f, mode); }
        public int read() throws IOException { reads++; return super.read(); }
        public int read(byte[] b, int off, int len) throws IOException { reads += 100; return super.read(b, off, len); }
        public void write(int b) throws IOException { writes++; super.write(b); }
        public void write(byte[] b, int off, int len) throws IOException { writes += 100; super.write(b, off, len); }
        public void seek(long pos) throws IOException { seeks++; super.seek(pos); }
        String take() { String s = " " + reads + "/" + writes + "/" + seeks; reads = writes = seeks = 0; return s; }
    }

    public static void main(String[] args) throws Exception {
        File file = new File("random-access.bin");
        file.delete();
        say("missing", () -> new RandomAccessFile(file, "r"));
        say("mode", () -> new RandomAccessFile(file, "w"));
        say("null mode", () -> new RandomAccessFile(file, null));
        say("null file", () -> new RandomAccessFile((File) null, "r"));
        say("null name", () -> new RandomAccessFile((String) null, "r"));
        say("bad name", () -> new RandomAccessFile("a\0b", "r"));
        say("directory", () -> new RandomAccessFile(".", "rw"));
        say("directory r", () -> new RandomAccessFile(".", "r"));
        say("no directory", () -> new RandomAccessFile("no-such-directory/x", "rw"));
        try (Counted f = new Counted(file, "rw")) {
            say("empty", () -> f.length() + " " + f.getFilePointer() + " " + f.read() + " " + f.read(new byte[4]) + " " + f.read(new byte[0]) + f.take());
            say("write", () -> { f.writeInt(0x01020304); f.writeLong(-5); f.writeDouble(2.5); f.writeFloat(-1); f.writeShort(-7); f.writeChar('\u20AC'); f.writeByte(200); f.writeBoolean(true); return f.getFilePointer() + f.take(); });
            say("texts", () -> { f.writeUTF("h\u00E9"); f.writeBytes("xy\n"); f.writeChars("z\u20AC"); f.write(new byte[] {'1', '\r', '2', '\r', '\n', '3'}); return f.length() + f.take(); });
            f.seek(0);
            say("read", () -> f.readInt() + " " + f.readLong() + " " + f.readDouble() + " " + f.readFloat() + " " + f.readShort() + " " + f.readChar() + " " + f.readUnsignedByte() + " " + f.readBoolean() + f.take());
            say("read texts", () -> f.readUTF() + " " + f.readLine() + " " + f.readChar() + f.readChar() + " " + f.readLine() + " " + f.readLine() + " " + f.readLine() + " " + f.readLine() + f.take());
            say("skip", () -> { f.seek(2); return f.skipBytes(3) + " " + f.getFilePointer() + " " + f.skipBytes(-1) + " " + f.skipBytes(1000) + " " + f.getFilePointer() + f.take(); });
            say("fully", () -> { f.seek(0); byte[] b = new byte[6]; f.readFully(b, 1, 4); return Arrays.toString(b) + f.take(); });
            say("fully wrong", () -> { f.readFully(new byte[2], 0, -1); return ""; });
            say("fully past", () -> { f.readFully(new byte[2], 1, 2); return ""; });
            say("fully none", () -> { f.readFully(new byte[0]); return ""; });
            say("fully end", () -> { f.seek(f.length() - 2); f.readFully(new byte[3]); return ""; });
            say("int end", () -> { f.seek(f.length() - 2); return f.readInt(); });
            say("seek", () -> { f.seek(-1); return ""; });
            say("past", () -> { long n = f.length(); f.seek(n + 3); f.write(9); return f.length() - n + " " + f.getFilePointer(); });
            say("shorter", () -> { f.setLength(5); return f.length() + " " + f.getFilePointer() + " " + f.read() + f.take(); });
            say("longer", () -> { f.setLength(8); return f.length() + " " + f.getFilePointer() + " " + f.read() + f.take(); });
            say("wrong length", () -> { f.setLength(-1); return ""; });
            say("range", () -> f.read(new byte[2], 1, 2));
            say("range write", () -> { f.write(new byte[2], -1, 2); return ""; });
            say("null", () -> f.read(null));
            say("fd", () -> { f.getFD().sync(); return f.getFD().valid(); });
        }
        RandomAccessFile closed = new RandomAccessFile(file.getPath(), "rws");
        closed.writeInt(77);
        closed.close();
        closed.close();
        say("closed read", closed::read);
        say("closed length", closed::length);
        say("closed at", closed::getFilePointer);
        say("closed seek", () -> { closed.seek(1); return ""; });
        say("closed seek -1", () -> { closed.seek(-1); return ""; });
        say("closed write", () -> { closed.write(1); return ""; });
        say("closed setLength", () -> { closed.setLength(1); return ""; });
        say("closed fd", () -> closed.getFD().valid());
        try (RandomAccessFile r = new RandomAccessFile(file, "r")) {
            System.out.println(r.readInt() + " " + r.length());
            say("read only", () -> { r.write(1); return ""; });
            say("read only length", () -> { r.setLength(1); return ""; });
        }
        try (RandomAccessFile r = new RandomAccessFile(file, "rwd"); FileInputStream in = new FileInputStream(r.getFD())) {
            r.seek(3);
            System.out.println(in.read() + " " + r.getFilePointer());
        }
        // Records of 16 bytes in any order.
        try (RandomAccessFile r = new RandomAccessFile(file, "rw")) {
            Random random = new Random(3);
            long[] want = new long[200];
            r.setLength(want.length * 16L);
            for (int i = 0; i < 2000; i++) {
                int at = random.nextInt(want.length);
                r.seek(at * 16L);
                if (r.readLong() != want[at] || r.readLong() != ~want[at] && want[at] != 0) System.out.println("wrong " + at);
                want[at] = random.nextLong();
                r.seek(at * 16L);
                r.writeLong(want[at]);
                r.writeLong(~want[at]);
            }
            System.out.println(r.length());
        }
        System.out.println(file.delete());
    }
}
