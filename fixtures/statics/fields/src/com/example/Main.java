package com.example;

// Static fields of every primitive type. Ops.class comes from Gen.java.
public class Main {
    static boolean z;
    static byte b;
    static char c;
    static short s;
    static int i;
    static long j;
    static float f;
    static double d;
    static volatile int v;

    static void defaults() {
        System.out.println(z ? 1 : 0);
        System.out.println((int) b);
        System.out.println((int) c);
        System.out.println((int) s);
        System.out.println(i);
        System.out.println(j);
        System.out.println(f);
        System.out.println(d);
    }

    static void set(int x) {
        z = x > 0;
        b = (byte) x;
        c = (char) x;
        s = (short) x;
        i = x;
        j = x * 4294967297L;
        f = x / 3f;
        d = -x / 3d;
    }

    static int loop(int n) {
        i = 0;
        j = 1;
        while (i < n) {
            i++;
            j *= i;
            v += i;
        }
        return i;
    }

    static int recurse(int n) {
        int before = i++;
        if (n > 0) recurse(n - 1);
        return i - before;
    }

    public static void main(String[] args) {
        defaults();
        set(-129);
        defaults();
        set(70000);
        defaults();
        d = -0.0;
        System.out.println(1 / d);
        System.out.println(loop(20));
        System.out.println(j);
        System.out.println(v);
        System.out.println(recurse(50));
        Base.shared = 5; // through the class and its subclass: one variable
        Ops.shared += 2;
        System.out.println(Base.shared);

        // ConstantValue, on fields that are not final too.
        System.out.println(Ops.getZ() ? 1 : 0);
        System.out.println(Ops.getB());
        System.out.println((int) Ops.getC());
        System.out.println(Ops.getS());
        System.out.println(Ops.getI());
        System.out.println(Ops.getJ());
        System.out.println(Ops.getF());
        System.out.println(Ops.getD());
        // putstatic without a conversion before it.
        for (int x = -70000; x <= 70000; x += 17500) {
            Ops.putZ(x);
            Ops.putB(x);
            Ops.putC(x);
            Ops.putS(x);
            System.out.println(Ops.getZ() ? 1 : 0);
            System.out.println(Ops.getB());
            System.out.println((int) Ops.getC());
            System.out.println(Ops.getS());
        }
        System.out.println(Ops.interfaceFirst());
        System.out.println(Ops.byDescriptor());
    }
}

class Base {
    static int shared;
    static int both = 1;
    static int typed = 3;
}

interface Face {
    int both = Main.loop(2);
    long typed = 4 + Main.loop(3);
}
