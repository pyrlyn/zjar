package com.example;

/** Dense and sparse switches, as statements and as expressions. */
public final class Main {
    private Main() {
    }

    static int dense(int v) {
        switch (v) {
            case -1:
                return 10;
            case 0:
                return 20;
            case 1:
            case 2:
                return 30;
            case 4:
                return 40;
            default:
                return 50;
        }
    }

    static int sparse(int v) {
        switch (v) {
            case Integer.MIN_VALUE:
                return 1;
            case -70000:
                return 2;
            case 0:
                return 3;
            case 1000000:
                return 4;
            case Integer.MAX_VALUE:
                return 5;
        }
        return 6;
    }

    static int topOfRange(int v) {
        switch (v) {
            case Integer.MAX_VALUE - 2:
                return 1;
            case Integer.MAX_VALUE - 1:
                return 2;
            case Integer.MAX_VALUE:
                return 3;
            default:
                return 4;
        }
    }

    /** Several cases reach one merge with different values, and cases fall through. */
    static int fallThrough(int v, int x) {
        int r = x;
        switch (v) {
            case 3:
                r += 1;
            case 2:
                r *= 3;
                break;
            case 7:
            case 8:
            case 9:
                r = -r;
            default:
                r ^= 5;
            case 1:
                r += 100;
        }
        return r;
    }

    /** The other operands wait on the stack while the switch runs. */
    static int onStack(int a, int b) {
        return a * 31 + switch (b & 3) {
            case 0 -> a;
            case 1, 2 -> {
                int t = a + b;
                yield t * t;
            }
            default -> switch (a) {
                case 5 -> 1;
                case 500000 -> 2;
                default -> 3;
            };
        } - b;
    }

    static int inLoop(int n) {
        int state = 0;
        int sum = 0;
        for (int i = 0; i < n; i++) {
            switch (state) {
                case 0:
                    state = (i & 1) == 0 ? 1 : 2;
                    continue;
                case 1:
                    state = 2;
                    sum += i;
                    break;
                case 2:
                    state = 0;
                    sum ^= i;
                    break;
                default:
                    return -1;
            }
            sum = sum * 7 + state;
        }
        return sum;
    }

    static int constant() {
        switch (3) {
            case 3:
                return 1;
            default:
                return 0;
        }
    }

    static int onlyDefault(int v) {
        switch (v) {
            default:
                return v + 1;
        }
    }

    static void print(int v) {
        switch ((byte) v) {
            case -128 -> System.out.println(-128);
            case 1 -> System.out.println(1);
            case 127 -> System.out.println(127);
            default -> {
            }
        }
    }

    static void all(int v) {
        System.out.println(dense(v));
        System.out.println(sparse(v));
        System.out.println(topOfRange(v));
        System.out.println(fallThrough(v, 11));
        System.out.println(onStack(v, 5));
        System.out.println(onStack(5, v));
        System.out.println(onlyDefault(v));
        print(v);
    }

    public static void main(String[] args) {
        for (int v = -3; v <= 10; v++) {
            all(v);
        }
        all(Integer.MIN_VALUE);
        all(Integer.MIN_VALUE + 1);
        all(-70000);
        all(128);
        all(500000);
        all(1000000);
        all(Integer.MAX_VALUE - 3);
        all(Integer.MAX_VALUE - 2);
        all(Integer.MAX_VALUE - 1);
        all(Integer.MAX_VALUE);
        // b & 3 must be 3 to reach the nested lookup with a key other than 5.
        System.out.println(onStack(500000, 3));
        System.out.println(onStack(7, 3));
        print(127);
        System.out.println(inLoop(1000));
        System.out.println(constant());
    }
}
