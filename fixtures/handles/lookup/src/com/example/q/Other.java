package com.example.q;

/** A class of another package. */
public class Other {
    public int pub = 1;
    protected int prot = 2;
    int pack = 3;
    private int priv = 4;
    public static int spub = 5;
    public static final int FIN = 6;
    public Other() {
    }
    protected Other(int i) {
    }
    Other(long l) {
    }
    private Other(char c) {
    }
    public int mpub() {
        return 1;
    }
    protected int mprot() {
        return 2;
    }
    int mpack() {
        return 3;
    }
    private int mpriv() {
        return 4;
    }

    public static int spub() {
        return 5;
    }
    protected static int sprot() {
        return 6;
    }

    static int spack() {
        return 7;
    }

    static class Hid {
        public Hid() {
        }
        public int x() {
            return 8;
        }
    }

    public static Object hid() {
        return new Hid();
    }
}
