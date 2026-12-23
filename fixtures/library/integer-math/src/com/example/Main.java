package com.example;

/** The methods of Math and StrictMath for int and long, at the edges of the types. */
public class Main {
    static final int[] INTS = {0, 1, -1, 2, -2, 7, -7, 46340, 46341, -46341, 1 << 30, Integer.MAX_VALUE, Integer.MAX_VALUE - 1, Integer.MIN_VALUE, Integer.MIN_VALUE + 1};
    static final long[] LONGS = {0, 1, -1, 2, -2, 10, -10, 3037000499L, 3037000500L, -3037000500L, 1L << 31, -(1L << 31) - 1, Integer.MAX_VALUE, Integer.MIN_VALUE, 1L << 62, Long.MAX_VALUE, Long.MAX_VALUE - 1, Long.MIN_VALUE, Long.MIN_VALUE + 1};

    static long mathIntOne(int method, int a) {
        return switch (method) {
            case 0 -> Math.incrementExact(a);
            case 1 -> Math.decrementExact(a);
            case 2 -> Math.negateExact(a);
            case 3 -> Math.abs(a);
            default -> Math.absExact(a);
        };
    }

    static long mathIntTwo(int method, int a, int b) {
        return switch (method) {
            case 0 -> Math.addExact(a, b);
            case 1 -> Math.subtractExact(a, b);
            case 2 -> Math.multiplyExact(a, b);
            case 3 -> Math.floorDiv(a, b);
            case 4 -> Math.floorMod(a, b);
            case 5 -> Math.max(a, b);
            case 6 -> Math.min(a, b);
            default -> Math.multiplyFull(a, b);
        };
    }

    static long mathLongOne(int method, long a) {
        return switch (method) {
            case 0 -> Math.incrementExact(a);
            case 1 -> Math.decrementExact(a);
            case 2 -> Math.negateExact(a);
            case 3 -> Math.abs(a);
            case 4 -> Math.absExact(a);
            default -> Math.toIntExact(a);
        };
    }

    static long mathLongTwo(int method, long a, long b) {
        return switch (method) {
            case 0 -> Math.addExact(a, b);
            case 1 -> Math.subtractExact(a, b);
            case 2 -> Math.multiplyExact(a, b);
            case 3 -> Math.floorDiv(a, b);
            case 4 -> Math.floorMod(a, b);
            case 5 -> Math.max(a, b);
            case 6 -> Math.min(a, b);
            default -> Math.multiplyHigh(a, b);
        };
    }

    static long mathMixed(int method, long a, int b) {
        return switch (method) {
            case 0 -> Math.multiplyExact(a, b);
            case 1 -> Math.floorDiv(a, b);
            default -> Math.floorMod(a, b);
        };
    }

    static long strictmathIntOne(int method, int a) {
        return switch (method) {
            case 0 -> StrictMath.incrementExact(a);
            case 1 -> StrictMath.decrementExact(a);
            case 2 -> StrictMath.negateExact(a);
            case 3 -> StrictMath.abs(a);
            default -> StrictMath.absExact(a);
        };
    }

    static long strictmathIntTwo(int method, int a, int b) {
        return switch (method) {
            case 0 -> StrictMath.addExact(a, b);
            case 1 -> StrictMath.subtractExact(a, b);
            case 2 -> StrictMath.multiplyExact(a, b);
            case 3 -> StrictMath.floorDiv(a, b);
            case 4 -> StrictMath.floorMod(a, b);
            case 5 -> StrictMath.max(a, b);
            case 6 -> StrictMath.min(a, b);
            default -> StrictMath.multiplyFull(a, b);
        };
    }

    static long strictmathLongOne(int method, long a) {
        return switch (method) {
            case 0 -> StrictMath.incrementExact(a);
            case 1 -> StrictMath.decrementExact(a);
            case 2 -> StrictMath.negateExact(a);
            case 3 -> StrictMath.abs(a);
            case 4 -> StrictMath.absExact(a);
            default -> StrictMath.toIntExact(a);
        };
    }

    static long strictmathLongTwo(int method, long a, long b) {
        return switch (method) {
            case 0 -> StrictMath.addExact(a, b);
            case 1 -> StrictMath.subtractExact(a, b);
            case 2 -> StrictMath.multiplyExact(a, b);
            case 3 -> StrictMath.floorDiv(a, b);
            case 4 -> StrictMath.floorMod(a, b);
            case 5 -> StrictMath.max(a, b);
            case 6 -> StrictMath.min(a, b);
            default -> StrictMath.multiplyHigh(a, b);
        };
    }

    static long strictmathMixed(int method, long a, int b) {
        return switch (method) {
            case 0 -> StrictMath.multiplyExact(a, b);
            case 1 -> StrictMath.floorDiv(a, b);
            default -> StrictMath.floorMod(a, b);
        };
    }

    public static void main(String[] args) {
        mathIntOneAll();
        mathIntTwoAll();
        mathLongOneAll();
        mathLongTwoAll();
        mathMixedAll();
        strictmathIntOneAll();
        strictmathIntTwoAll();
        strictmathLongOneAll();
        strictmathLongTwoAll();
        strictmathMixedAll();
    }

    static void mathIntOneAll() {
        for (int method = 0; method < 5; method++) {
            System.out.println("mathIntOne " + method);
            for (int a : INTS) {
                try {
                    System.out.print(mathIntOne(method, a));
                } catch (ArithmeticException failure) {
                    System.out.print(failure.getMessage());
                }
                System.out.print(' ');
                System.out.println();
            }
        }
    }

    static void mathIntTwoAll() {
        for (int method = 0; method < 8; method++) {
            System.out.println("mathIntTwo " + method);
            for (int a : INTS) {
                for (int b : INTS) {
                    try {
                        System.out.print(mathIntTwo(method, a, b));
                    } catch (ArithmeticException failure) {
                        System.out.print(failure.getMessage());
                    }
                    System.out.print(' ');
                }
                System.out.println();
            }
        }
    }

    static void mathLongOneAll() {
        for (int method = 0; method < 6; method++) {
            System.out.println("mathLongOne " + method);
            for (long a : LONGS) {
                try {
                    System.out.print(mathLongOne(method, a));
                } catch (ArithmeticException failure) {
                    System.out.print(failure.getMessage());
                }
                System.out.print(' ');
                System.out.println();
            }
        }
    }

    static void mathLongTwoAll() {
        for (int method = 0; method < 8; method++) {
            System.out.println("mathLongTwo " + method);
            for (long a : LONGS) {
                for (long b : LONGS) {
                    try {
                        System.out.print(mathLongTwo(method, a, b));
                    } catch (ArithmeticException failure) {
                        System.out.print(failure.getMessage());
                    }
                    System.out.print(' ');
                }
                System.out.println();
            }
        }
    }

    static void mathMixedAll() {
        for (int method = 0; method < 3; method++) {
            System.out.println("mathMixed " + method);
            for (long a : LONGS) {
                for (int b : INTS) {
                    try {
                        System.out.print(mathMixed(method, a, b));
                    } catch (ArithmeticException failure) {
                        System.out.print(failure.getMessage());
                    }
                    System.out.print(' ');
                }
                System.out.println();
            }
        }
    }

    static void strictmathIntOneAll() {
        for (int method = 0; method < 5; method++) {
            System.out.println("strictmathIntOne " + method);
            for (int a : INTS) {
                try {
                    System.out.print(strictmathIntOne(method, a));
                } catch (ArithmeticException failure) {
                    System.out.print(failure.getMessage());
                }
                System.out.print(' ');
                System.out.println();
            }
        }
    }

    static void strictmathIntTwoAll() {
        for (int method = 0; method < 8; method++) {
            System.out.println("strictmathIntTwo " + method);
            for (int a : INTS) {
                for (int b : INTS) {
                    try {
                        System.out.print(strictmathIntTwo(method, a, b));
                    } catch (ArithmeticException failure) {
                        System.out.print(failure.getMessage());
                    }
                    System.out.print(' ');
                }
                System.out.println();
            }
        }
    }

    static void strictmathLongOneAll() {
        for (int method = 0; method < 6; method++) {
            System.out.println("strictmathLongOne " + method);
            for (long a : LONGS) {
                try {
                    System.out.print(strictmathLongOne(method, a));
                } catch (ArithmeticException failure) {
                    System.out.print(failure.getMessage());
                }
                System.out.print(' ');
                System.out.println();
            }
        }
    }

    static void strictmathLongTwoAll() {
        for (int method = 0; method < 8; method++) {
            System.out.println("strictmathLongTwo " + method);
            for (long a : LONGS) {
                for (long b : LONGS) {
                    try {
                        System.out.print(strictmathLongTwo(method, a, b));
                    } catch (ArithmeticException failure) {
                        System.out.print(failure.getMessage());
                    }
                    System.out.print(' ');
                }
                System.out.println();
            }
        }
    }

    static void strictmathMixedAll() {
        for (int method = 0; method < 3; method++) {
            System.out.println("strictmathMixed " + method);
            for (long a : LONGS) {
                for (int b : INTS) {
                    try {
                        System.out.print(strictmathMixed(method, a, b));
                    } catch (ArithmeticException failure) {
                        System.out.print(failure.getMessage());
                    }
                    System.out.print(' ');
                }
                System.out.println();
            }
        }
    }
}
