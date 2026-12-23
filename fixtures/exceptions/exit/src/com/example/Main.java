package com.example;

public class Main {
    static class Kept implements AutoCloseable {
        @Override
        public void close() {
            System.out.println("not closed");
        }
    }

    private static int stop(int status) {
        System.exit(status);
        return 1;
    }

    public static void main(String[] args) {
        System.out.print("no end of line");
        System.err.println("error");
        try (Kept kept = new Kept()) {
            Object[] left = {new Kept(), "x" + args.length};
            // The exit code has eight bits.
            System.out.println(stop(256 + 42) / left.length);
        } finally {
            System.out.println("not here");
        }
    }
}
