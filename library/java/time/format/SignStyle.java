package java.time.format;

public enum SignStyle {
    NORMAL,
    ALWAYS,
    NEVER,
    NOT_NEGATIVE,
    EXCEEDS_PAD;

    /** Whether the text may have a sign. */
    boolean parse(boolean positive, boolean strict, boolean fixedWidth) {
        if (this == ALWAYS || this == EXCEEDS_PAD) return true;
        return this == NORMAL ? !positive || !strict : !strict && !fixedWidth;
    }
}
