package java.util;

import java.io.Serializable;
import sun.security.provider.MD5;
import sun.security.provider.SystemRandom;

/** RFC 4122. */
public final class UUID implements Serializable, Comparable<UUID> {
    private static final long serialVersionUID = 1;

    private final long mostSigBits;
    private final long leastSigBits;

    public UUID(long mostSigBits, long leastSigBits) {
        this.mostSigBits = mostSigBits;
        this.leastSigBits = leastSigBits;
    }

    /** Of the first 16 bytes, as one of the variant 2 and of the version. */
    private UUID(byte[] data, int version) {
        long most = 0, least = 0;
        for (int i = 0; i < 8; i++) {
            most = most << 8 | data[i] & 255;
            least = least << 8 | data[i + 8] & 255;
        }
        mostSigBits = most & ~0xF000L | version << 12;
        leastSigBits = least & (1L << 62) - 1 | Long.MIN_VALUE;
    }

    public static UUID randomUUID() {
        byte[] data = new byte[16];
        SystemRandom.fill(data);
        return new UUID(data, 4);
    }

    public static UUID nameUUIDFromBytes(byte[] name) {
        return new UUID(MD5.of(name), 3);
    }

    public static UUID fromString(String name) {
        if (name.length() > 36) throw new IllegalArgumentException("UUID string too large");
        int one = name.indexOf('-'), two = name.indexOf('-', one + 1), three = name.indexOf('-', two + 1), four = name.indexOf('-', three + 1);
        // After the last one the search begins again and finds the first one, so there are four of them if they grow.
        if (one < 0 || two < 0 || three < 0 || four < 0 || name.indexOf('-', four + 1) >= 0) throw new IllegalArgumentException("Invalid UUID string: " + name);
        long most = Long.parseLong(name, 0, one, 16) & 0xFFFFFFFFL;
        most = most << 16 | Long.parseLong(name, one + 1, two, 16) & 0xFFFF;
        most = most << 16 | Long.parseLong(name, two + 1, three, 16) & 0xFFFF;
        long least = Long.parseLong(name, three + 1, four, 16) & 0xFFFF;
        least = least << 48 | Long.parseLong(name, four + 1, name.length(), 16) & 0xFFFFFFFFFFFFL;
        return new UUID(most, least);
    }

    public long getLeastSignificantBits() {
        return leastSigBits;
    }

    public long getMostSignificantBits() {
        return mostSigBits;
    }

    public int version() {
        return (int) (mostSigBits >> 12 & 15);
    }

    /** The first bits: 0, 10, 110 or 111. */
    public int variant() {
        return leastSigBits >= 0 ? 0 : leastSigBits << 1 >= 0 ? 2 : (int) (leastSigBits >>> 61);
    }

    private void checkTime() {
        if (version() != 1) throw new UnsupportedOperationException("Not a time-based UUID");
    }

    public long timestamp() {
        checkTime();
        return (mostSigBits & 0xFFF) << 48 | (mostSigBits >>> 16 & 0xFFFF) << 32 | mostSigBits >>> 32;
    }

    public int clockSequence() {
        checkTime();
        return (int) (leastSigBits >>> 48 & 0x3FFF);
    }

    public long node() {
        checkTime();
        return leastSigBits & 0xFFFFFFFFFFFFL;
    }

    public String toString() {
        HexFormat hex = HexFormat.of();
        return hex.toHexDigits((int) (mostSigBits >> 32)) + "-" + hex.toHexDigits((short) (mostSigBits >> 16)) + "-" + hex.toHexDigits((short) mostSigBits) + "-"
            + hex.toHexDigits((short) (leastSigBits >> 48)) + "-" + hex.toHexDigits(leastSigBits, 12);
    }

    public int hashCode() {
        return Long.hashCode(mostSigBits ^ leastSigBits);
    }

    public boolean equals(Object obj) {
        return obj instanceof UUID && ((UUID) obj).mostSigBits == mostSigBits && ((UUID) obj).leastSigBits == leastSigBits;
    }

    public int compareTo(UUID val) {
        int first = Long.compare(mostSigBits, val.mostSigBits);
        return first != 0 ? first : Long.compare(leastSigBits, val.leastSigBits);
    }
}
