package lib;

import java.util.function.Function;

public class Holder {
    public static class Failure extends RuntimeException {
        Failure(String message) {
            super(message);
        }
    }

    public static OnlyField field;

    static {
        System.out.println("Holder starts, " + Answer.who());
    }

    public static More make() {
        return new More();
    }

    public static int count(String text, OnlyMethod value) {
        return value == null ? 0 : 1;
    }

    public static int rows() {
        return new OnlyRow[3][].length;
    }

    public static String twice(Answer a) {
        Function<Answer, String> f = x -> x + " " + x;
        return f.apply(a);
    }

    public static void fail() {
        throw new Failure("failed");
    }

    /** The main class may be in a library. */
    public static void main(String[] args) {
        System.out.println(make());
    }
}
