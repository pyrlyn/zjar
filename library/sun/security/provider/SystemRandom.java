package sun.security.provider;

/** Random bytes of the system, which nobody can guess. */
public final class SystemRandom {
    private SystemRandom() {
    }

    public static native void fill(byte[] bytes);
}
