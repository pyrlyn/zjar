package java.nio;

/** Numbers in an array of bytes. */
final class Numbers {
    private Numbers() {}

    static short getShort(byte[] b, int at, boolean big) {
        return (short) (big ? b[at] << 8 | b[at + 1] & 0xFF : b[at + 1] << 8 | b[at] & 0xFF);
    }

    static void putShort(byte[] b, int at, short value, boolean big) {
        b[at] = (byte) (big ? value >> 8 : value);
        b[at + 1] = (byte) (big ? value : value >> 8);
    }

    static char getChar(byte[] b, int at, boolean big) {
        return (char) getShort(b, at, big);
    }

    static void putChar(byte[] b, int at, char value, boolean big) {
        putShort(b, at, (short) value, big);
    }

    static int getInt(byte[] b, int at, boolean big) {
        int value = b[at] << 24 | (b[at + 1] & 0xFF) << 16 | (b[at + 2] & 0xFF) << 8 | b[at + 3] & 0xFF;
        return big ? value : Integer.reverseBytes(value);
    }

    static void putInt(byte[] b, int at, int value, boolean big) {
        if (!big) value = Integer.reverseBytes(value);
        b[at] = (byte) (value >> 24);
        b[at + 1] = (byte) (value >> 16);
        b[at + 2] = (byte) (value >> 8);
        b[at + 3] = (byte) value;
    }

    static long getLong(byte[] b, int at, boolean big) {
        long high = getInt(b, big ? at : at + 4, big);
        return high << 32 | getInt(b, big ? at + 4 : at, big) & 0xFFFFFFFFL;
    }

    static void putLong(byte[] b, int at, long value, boolean big) {
        putInt(b, big ? at : at + 4, (int) (value >> 32), big);
        putInt(b, big ? at + 4 : at, (int) value, big);
    }

    static float getFloat(byte[] b, int at, boolean big) {
        return Float.intBitsToFloat(getInt(b, at, big));
    }

    static void putFloat(byte[] b, int at, float value, boolean big) {
        putInt(b, at, Float.floatToRawIntBits(value), big);
    }

    static double getDouble(byte[] b, int at, boolean big) {
        return Double.longBitsToDouble(getLong(b, at, big));
    }

    static void putDouble(byte[] b, int at, double value, boolean big) {
        putLong(b, at, Double.doubleToRawLongBits(value), big);
    }
}
