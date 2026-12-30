package java.nio.charset;

/** How far a decoder or encoder is, and that its methods are called in the right order. */
final class CoderState {
    static final int RESET = 0;
    static final int CODING = 1;
    static final int END = 2;
    static final int FLUSHED = 3;

    private CoderState() {}

    /** The state after a call with more input, or with the last. */
    static int coding(int state, boolean endOfInput) {
        int next = endOfInput ? END : CODING;
        if (state != RESET && state != CODING && !(endOfInput && state == END)) throw wrong(state, next);
        return next;
    }

    static IllegalStateException wrong(int from, int to) {
        return new IllegalStateException("Current state = " + name(from) + ", new state = " + name(to));
    }

    private static String name(int state) {
        return state == RESET ? "RESET" : state == CODING ? "CODING" : state == END ? "CODING_END" : "FLUSHED";
    }
}
