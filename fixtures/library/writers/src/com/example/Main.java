package com.example;

/**
 * What writers and print streams call on the streams and writers of a program:
 * which method, with which part, and in which order, also when one fails.
 */
public final class Main {
    private Main() {
    }

    interface Action {
        Object run() throws Exception;
    }

    interface Statement {
        void run() throws Exception;
    }

    static void title(String text) {
        System.out.println("== " + text);
    }

    static void see(String name, Action action) {
        System.out.print(name + ": ");
        try {
            Object result = action.run();
            System.out.println("-> " + result);
        } catch (Throwable e) {
            System.out.print("! " + e);
            for (Throwable more : e.getSuppressed()) System.out.print(" with " + more);
            System.out.println();
        }
    }

    static void call(String name, Statement statement) {
        see(name, () -> {
            statement.run();
            return "done";
        });
    }

    public static void main(String[] args) {
        Outputs.run();
        Writers.run();
        PrintWriters.run();
        PrintStreams.run();
        Halves.run();
    }
}
