package java.nio.charset;

import java.nio.BufferOverflowException;
import java.nio.BufferUnderflowException;

public class CoderResult {
    public static final CoderResult UNDERFLOW = new CoderResult("UNDERFLOW", 0, null);
    public static final CoderResult OVERFLOW = new CoderResult("OVERFLOW", 0, null);

    /** The errors so far: there is one for each length. */
    private static CoderResult errors;

    private final String kind;
    private final int length;
    private final CoderResult before;

    private CoderResult(String kind, int length, CoderResult before) {
        this.kind = kind;
        this.length = length;
        this.before = before;
    }

    private static synchronized CoderResult error(String kind, int length) {
        if (length <= 0) throw new IllegalArgumentException("Non-positive length");
        for (CoderResult at = errors; at != null; at = at.before) {
            if (at.length == length && at.kind == kind) return at;
        }
        return errors = new CoderResult(kind, length, errors);
    }

    public String toString() {
        return isError() ? kind + "[" + length + "]" : kind;
    }

    public boolean isUnderflow() {
        return this == UNDERFLOW;
    }

    public boolean isOverflow() {
        return this == OVERFLOW;
    }

    public boolean isError() {
        return length > 0;
    }

    public boolean isMalformed() {
        return kind == "MALFORMED";
    }

    public boolean isUnmappable() {
        return kind == "UNMAPPABLE";
    }

    public int length() {
        if (!isError()) throw new UnsupportedOperationException();
        return length;
    }

    public static CoderResult malformedForLength(int length) {
        return error("MALFORMED", length);
    }

    public static CoderResult unmappableForLength(int length) {
        return error("UNMAPPABLE", length);
    }

    public void throwException() throws CharacterCodingException {
        if (isUnderflow()) throw new BufferUnderflowException();
        if (isOverflow()) throw new BufferOverflowException();
        if (isMalformed()) throw new MalformedInputException(length);
        throw new UnmappableCharacterException(length);
    }
}
