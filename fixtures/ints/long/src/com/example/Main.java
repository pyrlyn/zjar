package com.example;

/** long arithmetic, shifts, comparisons, conversions and calls; no division. */
public final class Main {
    private Main() {
    }

    static void arithmetic(long a, long b) {
        System.out.println(a + b);
        System.out.println(a - b);
        System.out.println(a * b);
        System.out.println(-a);
        System.out.println(~a);
        System.out.println(a & b);
        System.out.println(a | b);
        System.out.println(a ^ b);
    }

    static void shifts(long v, int n) {
        System.out.println(v << n);
        System.out.println(v >> n);
        System.out.println(v >>> n);
        System.out.println(v << (long) n);
    }

    static int compare(long a, long b) {
        int r = 0;
        if (a < b) {
            r |= 1;
        }
        if (a <= b) {
            r |= 2;
        }
        if (a > b) {
            r |= 4;
        }
        if (a >= b) {
            r |= 8;
        }
        if (a == b) {
            r |= 16;
        }
        if (a != b) {
            r |= 32;
        }
        return r;
    }

    static void narrow(long v) {
        System.out.println((int) v);
        System.out.println((short) v);
        System.out.println((int) (char) v);
        System.out.println((byte) v);
    }

    /** Mixed one- and two-slot parameters. */
    static long mixed(int a, long b, byte c, long d, boolean e) {
        long r = a * 31L + b;
        r = r * 31 + c;
        r = r * 31 + d;
        return e ? r : -r;
    }

    static long factorial(int n) {
        return n <= 1 ? 1L : n * factorial(n - 1);
    }

    static long loop(int n) {
        long x = 1;
        long sum = 0;
        for (long i = 0; i < n; i++) {
            x = x * 6364136223846793005L + 1442695040888963407L;
            sum += (x >>> 33) ^ i;
            if ((x & 1) == 0) {
                continue;
            }
            sum = sum << 1 | sum >>> 63;
        }
        return sum;
    }

    /** The slots of finished blocks are used again with another type. */
    static long slots(int n) {
        long total = 0;
        for (int i = 0; i < n; i++) {
            if ((i & 1) == 0) {
                int a = i;
                int b = i + 1;
                total += a * b;
            } else {
                long c = i;
                total -= c * c;
            }
        }
        return total;
    }

    static long select(int i, long d) {
        return i > 0 ? d : i;
    }

    static void stack() {
        long a;
        long b;
        long c;
        a = b = c = loop(3);
        System.out.println(a + b + c);
        // The result is not used.
        loop(2);
        long d = 5;
        System.out.println(d++ + ++d * 10);
        d += 1L << 40;
        d -= 3;
        System.out.println(d);
        int i = 7;
        i += 1L << 32 | 5;
        System.out.println(i);
        System.out.println(select(i, d));
        System.out.println(select(0, d));
        System.out.println(select(Integer.MIN_VALUE, d));
    }

    public static void main(String[] args) {
        arithmetic(0, 0);
        arithmetic(1, -1);
        arithmetic(Long.MAX_VALUE, 1);
        arithmetic(Long.MIN_VALUE, -1);
        arithmetic(Long.MIN_VALUE, Long.MIN_VALUE);
        arithmetic(0x123456789abcdefL, 0x7edcba9876543210L);
        for (int n = -65; n <= 129; n += 13) {
            shifts(0x8123456789abcdefL, n);
            shifts(1, n);
        }
        shifts(-1, 63);
        shifts(-1, 64);
        shifts(Long.MIN_VALUE, Integer.MIN_VALUE);
        System.out.println(compare(0, 0));
        System.out.println(compare(-1, 1));
        System.out.println(compare(1, -1));
        System.out.println(compare(Long.MIN_VALUE, Long.MAX_VALUE));
        System.out.println(compare(Long.MAX_VALUE, Long.MIN_VALUE));
        System.out.println(compare(1L << 32, 0));
        System.out.println(compare(0xffffffffL, -1));
        narrow(0x123456789abcdef0L);
        narrow(0xffffffff7fff8080L);
        narrow(Long.MIN_VALUE);
        System.out.println(mixed(-3, 1L << 40, (byte) -128, Long.MAX_VALUE, true));
        System.out.println(mixed(Integer.MIN_VALUE, -1, (byte) 127, 0, false));
        for (int n = 0; n <= 22; n++) {
            System.out.println(factorial(n));
        }
        System.out.println(loop(0));
        System.out.println(loop(1));
        System.out.println(loop(1000));
        System.out.println(slots(0));
        System.out.println(slots(1));
        System.out.println(slots(9));
        stack();
    }
}
