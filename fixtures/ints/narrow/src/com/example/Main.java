package com.example;

/** Values narrower than int, results that are dropped, and chained assignments. */
public final class Main {
    private Main() {
    }

    static byte toByte(int v) {
        return (byte) v;
    }

    static char toChar(int v) {
        return (char) v;
    }

    static short toShort(int v) {
        return (short) v;
    }

    static int mix(byte b, char c, short s, boolean z) {
        int r = b * 31 + c;
        r = r * 31 + s;
        return z ? r : -r;
    }

    static int show(int v) {
        System.out.println(v);
        return v + 1;
    }

    static void narrow(int v) {
        System.out.println((byte) v);
        System.out.println((int) (char) v);
        System.out.println((short) v);
        System.out.println(toByte(v));
        System.out.println((int) toChar(v));
        System.out.println(toShort(v));
        System.out.println(mix((byte) v, (char) v, (short) v, (v & 1) != 0));
    }

    static void compound() {
        byte b = 127;
        b++;
        System.out.println(b);
        b += 1000;
        System.out.println(b);
        char c = 0;
        c--;
        System.out.println((int) c);
        short s = 32767;
        s += 2;
        System.out.println(s);
        s >>>= 1;
        System.out.println(s);
    }

    static void stack() {
        int a;
        int b;
        int c;
        a = b = c = show(7);
        System.out.println(a + b * 10 + c * 100);
        // The results are not used.
        show(1);
        show(show(2));
        int i = 5;
        System.out.println(i++ + ++i * 10);
        i += 1000;
        i -= 32768;
        System.out.println(i);
    }

    public static void main(String[] args) {
        narrow(0);
        narrow(-1);
        narrow(127);
        narrow(128);
        narrow(255);
        narrow(256);
        narrow(32767);
        narrow(32768);
        narrow(65535);
        narrow(65536);
        narrow(0x12345678);
        narrow(0x89abcdef);
        narrow(Integer.MAX_VALUE);
        narrow(Integer.MIN_VALUE);
        compound();
        stack();
    }
}
