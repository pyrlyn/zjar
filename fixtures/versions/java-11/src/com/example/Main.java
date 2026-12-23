package com.example;

/** Java 11: nested classes use private members directly. */
public class Main {
    interface Steps {
        private int twice(int value) {
            return 2 * value;
        }

        default int step(int value) {
            return twice(value) + 1;
        }
    }

    private static int calls;

    private static class Walker implements Steps {
        private int at;

        private Walker(int at) {
            this.at = at;
        }

        private void walk() {
            calls++;
            at = step(at);
        }
    }

    public static void main(String[] args) {
        var walker = new Walker(5);
        walker.walk();
        walker.walk();
        System.out.println("at " + walker.at + " after " + calls + " calls");
        Runnable run = walker::walk;
        run.run();
        System.out.println("at " + walker.at + " after " + calls + " calls");
    }
}
