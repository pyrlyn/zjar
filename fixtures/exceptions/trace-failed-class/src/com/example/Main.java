package com.example;

/** What a class says when its initializer has failed before. Java leaves out the messages that it writes itself for null. */
public class Main {
    static String none;

    static final class Text extends RuntimeException {
        @Override
        public String getMessage() {
            return "its own text";
        }
    }

    static class ByNull {
        static int value = none.length();
    }

    static class ByOwnNull {
        static int value = fail(new NullPointerException("given"));
    }

    static class ByEmptyNull {
        static int value = fail(new NullPointerException());
    }

    static class ByIndex {
        static int value = new int[2].clone()[which(5)];
        static int next = 8;
    }

    static class ByText {
        static int value = fail(new Text());
    }

    static class ByCause {
        static int value = fail(new IllegalStateException(new ArithmeticException("deep")));
    }

    static class ByError {
        static int value = fail(new AssertionError(7));
    }

    static class ByLibrary {
        static String value = "text".concat(none);
    }

    static class BySet {
        static int value = fail(placed(new IllegalStateException("set")));
    }

    static class Below extends ByNull {
        static int own = 3;
    }

    static Throwable placed(Throwable thrown) {
        thrown.setStackTrace(new StackTraceElement[] {new StackTraceElement("some.Where", "else", "Where.java", 3)});
        return thrown;
    }

    static int which(int which) {
        return which;
    }

    static int fail(Throwable thrown) {
        if (thrown instanceof Error e) throw e;
        throw (RuntimeException) thrown;
    }

    static int use(int which) {
        return switch (which) {
            case 0 -> ByNull.value;
            case 1 -> ByOwnNull.value;
            case 2 -> ByEmptyNull.value;
            case 3 -> ByIndex.next;
            case 4 -> ByText.value;
            case 5 -> ByCause.value;
            case 6 -> ByError.value;
            case 7 -> ByLibrary.value.length();
            case 8 -> BySet.value;
            default -> Below.own;
        };
    }

    public static void main(String[] args) {
        for (int round = 0; round < 3; round++) {
            for (int which = 0; which < 10; which++) {
                try {
                    System.out.println(use(which));
                } catch (Throwable e) {
                    e.printStackTrace(System.out);
                    System.out.println(e.getCause() == null ? "no cause" : e.getCause().getMessage());
                }
            }
        }
        use(0);
    }
}
