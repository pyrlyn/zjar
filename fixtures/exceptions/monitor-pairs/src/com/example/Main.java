package com.example;

public final class Main {
    static void run(int which, Object a, Object b) {
        System.out.print(which + " ");
        try {
            switch (which) {
                case 0: Ops.unlocked(a, b); break;
                case 1: Ops.crossed(a, b); break;
                case 2: Ops.nested(a, b); break;
                case 3: Ops.twice(a, b); break;
                case 4: Ops.often(a, b); break;
                case 5: Ops.fresh(); break;
                default: Ops.manyTimes(a, b); break;
            }
            System.out.println("done");
        } catch (IllegalMonitorStateException | NullPointerException e) {
            e.printStackTrace(System.out);
        }
    }

    public static void main(String[] args) {
        for (int i = 0; i < 7; i++) {
            run(i, new Main(), "b");
            Object same = new int[1];
            run(i, same, same);
        }
        run(0, null, "b");
        run(1, null, "b");
        System.out.println(Ops.early() != null);
    }
}
