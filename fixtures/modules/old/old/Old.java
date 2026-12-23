package old;

/** Of the class path. */
public final class Old {
    public static void fail(int depth) {
        if (depth == 0) throw new IllegalStateException("old");
        fail(depth - 1);
    }

    @Override
    public String toString() {
        return "old";
    }
}
