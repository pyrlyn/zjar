package com.example;

/** Calls the methods that Gen.java writes. */
public final class Main {
    private Main() {
    }

    static void all(int a, int b, int c, int d) {
        System.out.println(Ops.pop(a, b, c, d));
        System.out.println(Ops.pop2(a, b, c, d));
        System.out.println(Ops.dup(a, b, c, d));
        System.out.println(Ops.dupX1(a, b, c, d));
        System.out.println(Ops.dupX2(a, b, c, d));
        System.out.println(Ops.dup2(a, b, c, d));
        System.out.println(Ops.dup2X1(a, b, c, d));
        System.out.println(Ops.dup2X2(a, b, c, d));
        System.out.println(Ops.swap(a, b, c, d));
    }

    static void longs(long a, long b, int c, int d) {
        System.out.println(Ops.pop2Long(a, b));
        System.out.println(Ops.dup2Long(a));
        System.out.println(Ops.dupX2Long(a, c));
        System.out.println(Ops.dup2X1Long(c, a));
        System.out.println(Ops.dup2X2IntInt(a, c, d));
        System.out.println(Ops.dup2X2IntLong(c, d, a));
        System.out.println(Ops.dup2X2Long(a, b));
    }

    static void raw(int v) {
        System.out.println(Ops.rawByte(v));
        System.out.println((int) Ops.rawChar(v));
        System.out.println(Ops.rawShort(v));
        if (Ops.rawBoolean(v)) {
            System.out.println(1);
        } else {
            System.out.println(0);
        }
    }

    public static void main(String[] args) {
        // Keep the exact comparison results first for the fixture control.
        System.out.println(Ops.rawLcmp(Long.MIN_VALUE, Long.MAX_VALUE));
        System.out.println(Ops.rawLcmp(Long.MIN_VALUE, Long.MIN_VALUE));
        System.out.println(Ops.rawLcmp(Long.MAX_VALUE, Long.MIN_VALUE));
        System.out.println(Ops.rawLcmp(0xffffffffL, 0x100000000L));
        System.out.println(Ops.rawLcmp(0x100000000L, 0xffffffffL));
        System.out.println(Ops.jumps(23));
        System.out.println(Ops.longSlots(0x12345678abcdef01L));
        Ops.increments(Integer.MIN_VALUE);
        Ops.increments(Integer.MAX_VALUE);
        Ops.highIncrements(Integer.MIN_VALUE);
        Ops.highIncrements(Integer.MAX_VALUE);
        System.out.println(Ops.constants(Integer.MAX_VALUE));
        all(1, 2, 3, 4);
        all(-7, 1000003, Integer.MIN_VALUE, Integer.MAX_VALUE);
        longs(1, 2, 3, 4);
        longs(Long.MIN_VALUE, 1L << 40, -7, Integer.MAX_VALUE);
        raw(0x12348180);
        raw(0x7fff7f7f);
        raw(2);
        raw(-1);
        Ops.printTwice(41);
        Ops.printTwice(Integer.MIN_VALUE);
        for (int i = 1; i <= 50; i++) {
            System.out.println(Ops.stackLoop(i));
        }
    }
}
