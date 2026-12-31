package sun.security.util;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import sun.net.www.Handlers;

/** A value in the Distinguished Encoding Rules of ASN.1, and what is left to read in it. */
public final class Der {
    public static final int INTEGER = 2;
    public static final int BITS = 3;
    public static final int BYTES = 4;
    public static final int NULL = 5;
    public static final int OBJECT = 6;
    public static final int UTF8 = 12;
    public static final int PRINTABLE = 19;
    public static final int T61 = 20;
    public static final int IA5 = 22;
    public static final int GENERAL = 27;
    public static final int UNIVERSAL = 28;
    public static final int BMP = 30;
    public static final int SEQUENCE = 0x30;
    public static final int SET = 0x31;

    public final int tag;
    private final byte[] all;
    private final int start;
    private final int from;
    private final int end;
    /** Whether a length has to be as short as it can be. */
    private final boolean isStrict;
    private int at;

    /** The first value of these bytes. */
    public Der(byte[] data) throws IOException {
        this(data, 0, data.length, false);
    }

    /** The first value of these bytes, if each length in it is as short as it can be. */
    public static Der strict(byte[] data) throws IOException {
        return new Der(data, 0, data.length, true);
    }

    private Der(byte[] all, int start, int limit, boolean isStrict) throws IOException {
        this.isStrict = isStrict;
        if (limit - start < 2) throw new IOException("Too short");
        this.all = all;
        this.start = start;
        tag = all[start] & 0xFF;
        if ((tag & 0x1F) == 0x1F) throw new IOException("Tag number over 30 at " + start + " is not supported");
        int at = start + 1;
        int size = all[at++] & 0xFF;
        if (size > 0x80) {
            int count = size - 0x80;
            if (count > 4) throw new IOException("Invalid lenByte");
            if (count > limit - at) throw new IOException("Not enough length bytes");
            if (isStrict && all[at] == 0) throw new IOException("Redundant length bytes found");
            size = 0;
            while (count-- > 0) size = size << 8 | all[at++] & 0xFF;
            if (size < 0) throw new IOException("Invalid length bytes");
            if (isStrict && size < 0x80) throw new IOException("Should use short form for length");
        } else if (size == 0x80) {
            if (isStrict) throw new IOException("Indefinite length encoding not supported with DER");
            if ((tag & 0x20) == 0) throw new IOException("Indefinite length encoding not supported with non-constructed data");
            throw stop("a value of ASN.1 without its length");
        }
        if (size > limit - at) throw new EOFException("not enough content");
        from = at;
        end = at + size;
        this.at = at;
    }

    /** The value that a whole file is, with the errors of Java. They count the bytes from the first one of its content. */
    public static Der ofFile(byte[] all) throws IOException {
        if (all.length == 0 || (all[0] & 0x1F) == 0x1F) throw new IOException("Tag number over 30 is not supported");
        if (all.length == 1) throw new IOException("Short read of DER length");
        int size = all[1] & 0xFF;
        int at = 2;
        if (size == 0x80) return new Der(all);
        if (size > 0x80) {
            int count = size & 0x7F;
            if (count > 4) throw new IOException("DerInputStream.getLength(): lengthTag=" + count + ", too big.");
            if (all.length > 2 && all[2] == 0) throw new IOException("DerInputStream.getLength(): Redundant length bytes found");
            size = 0;
            // As in Java, a byte that is not there is 0xFF.
            for (; count > 0; count--, at++) size = size << 8 | (at < all.length ? all[at] & 0xFF : 0xFF);
            if (size < 0) throw new IOException("DerInputStream.getLength(): Invalid length bytes");
            if (size < 0x80) throw new IOException("DerInputStream.getLength(): Should use short form for length");
        }
        if (size > all.length - at) throw new EOFException();
        return new Der(all[0] & 0xFF, Arrays.copyOfRange(all, at, at + size));
    }

    private Der(int tag, byte[] content) {
        this.tag = tag;
        all = content;
        start = from = at = 0;
        end = content.length;
        isStrict = false;
    }

    public boolean hasMore() {
        return at < end;
    }

    /** The tag of the next value, or -1. */
    public int peek() {
        return at < end ? all[at] & 0xFF : -1;
    }

    /** All the values in this one, before anybody looks into them. */
    public List<Der> parts() throws IOException {
        List<Der> parts = new ArrayList<>();
        while (hasMore()) parts.add(next());
        return parts;
    }

    public List<Der> parts(int tag) throws IOException {
        if (this.tag != tag) throw new IOException("DER input, tag " + this.tag + " and not " + tag);
        return parts();
    }

    /** The next value in this one. */
    public Der next() throws IOException {
        Der next = new Der(all, at, end, isStrict);
        at = next.end;
        return next;
    }

    public Der next(int tag) throws IOException {
        Der next = next();
        if (next.tag != tag) throw new IOException("DER input, tag " + next.tag + " and not " + tag);
        return next;
    }

    public int length() {
        return end - from;
    }

    /** How many bytes the value takes with its tag and its length. */
    public int size() {
        return end - start;
    }

    public byte[] content() {
        return Arrays.copyOfRange(all, from, end);
    }

    public byte[] encoded() {
        return Arrays.copyOfRange(all, start, end);
    }

    /** What follows in this one, in a sequence of its own. */
    public Der rest() throws IOException {
        return new Der(encode(SEQUENCE, Arrays.copyOfRange(all, at, end)));
    }

    /** An integer that is small enough. */
    public int number() throws IOException {
        BigInteger number = integer();
        if (number.bitLength() > 31) throw new IOException("Integer " + (number.signum() < 0 ? "below minimum" : "exceeds maximum") + " valid value");
        return number.intValue();
    }

    public BigInteger integer() throws IOException {
        if (tag != INTEGER) throw new IOException("DerValue.getBigIntegerInternal, not expected " + (byte) tag);
        if (from == end) throw new IOException("Invalid encoding: zero length Int value");
        return new BigInteger(all, from, length());
    }

    public boolean truth() throws IOException {
        if (tag != 1) throw new IOException("DerValue.getBoolean, not a BOOLEAN " + tag);
        if (length() != 1) throw new IOException("DerValue.getBoolean, invalid length " + length());
        return all[from] != 0;
    }

    public byte[] bytes() throws IOException {
        if (tag == BYTES) return content();
        if ((tag & 0x3F) != (BYTES | 0x20)) throw new IOException("DerValue.getOctetString, not an Octet String: " + (byte) tag);
        // One of several pieces.
        ByteArrayOutputStream pieces = new ByteArrayOutputStream();
        for (Der piece : parts()) pieces.writeBytes(piece.bytes());
        return pieces.toByteArray();
    }

    /** The bits of a string, without those that only fill its last byte. */
    public boolean[] bits(int tag) throws IOException {
        boolean[] bits = new boolean[8 * bitBytes(tag).length - all[from]];
        for (int i = 0; i < bits.length; i++) bits[i] = (all[from + 1 + i / 8] >> 7 - i % 8 & 1) != 0;
        return bits;
    }

    /** The bytes of a string of bits. Those that only fill the last byte are 0. */
    public byte[] bitBytes(int tag) throws IOException {
        if (this.tag != tag) throw new IOException("DerValue.getBitString, not a bit string " + (byte) this.tag);
        if (from == end) throw new IOException("Invalid encoding: zero length bit string");
        int unused = all[from];
        if (unused < 0 || unused > 7) throw new IOException("Invalid number of padding bits");
        byte[] bytes = Arrays.copyOfRange(all, from + 1, end);
        if (bytes.length == 0 && unused != 0) throw new IOException("Invalid number of padding bits");
        if (unused > 0) bytes[bytes.length - 1] &= (byte) (0xFF << unused);
        return bytes;
    }

    /** The end of the program, for what zjar does not know. */
    public static RuntimeException stop(String what) {
        Handlers.stop(what);
        return new IllegalStateException(what);
    }

    public String object() throws IOException {
        if (tag != OBJECT) throw new IOException("DerValue.getOID, not an OID " + (byte) tag);
        if (from == end || all[end - 1] < 0) throw new IOException("ObjectIdentifier() -- Invalid DER encoding, not ended");
        StringBuilder id = new StringBuilder();
        BigInteger value = BigInteger.ZERO;
        for (int i = from; i < end; i++) {
            if (value.signum() == 0 && all[i] == (byte) 0x80) throw new IOException("ObjectIdentifier() -- Invalid DER encoding, useless extra octet detected");
            value = value.shiftLeft(7).add(BigInteger.valueOf(all[i] & 0x7F));
            if (all[i] < 0) continue;
            if (id.length() == 0) {
                int first = value.bitLength() > 7 ? 2 : Math.min(value.intValue() / 40, 2);
                id.append(first).append('.').append(value.subtract(BigInteger.valueOf(40 * first)));
            } else {
                id.append('.').append(value);
            }
            value = BigInteger.ZERO;
        }
        return id.toString();
    }

    /** As Java writes it, with where the content is in all of the bytes. */
    @Override
    public String toString() {
        return "DerValue(" + (tag < 16 ? "0" : "") + Integer.toHexString(tag) + ", " + all + ", " + from + ", " + end + ")";
    }

    public static byte[] encode(int tag, byte[]... parts) {
        int size = 0;
        for (byte[] part : parts) size += part.length;
        ByteArrayOutputStream out = new ByteArrayOutputStream(size + 6);
        out.write(tag);
        if (size < 0x80) {
            out.write(size);
        } else {
            int count = 4 - Integer.numberOfLeadingZeros(size) / 8;
            out.write(0x80 | count);
            while (count-- > 0) out.write(size >> 8 * count);
        }
        for (byte[] part : parts) out.writeBytes(part);
        return out.toByteArray();
    }

    /** An object identifier, as numbers with dots between them. */
    public static byte[] object(String id) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        String[] parts = id.split("\\.", -1);
        int first = 0;
        for (int i = 0; i < parts.length; i++) {
            BigInteger part;
            try {
                part = parts[i].length() < 10 ? BigInteger.valueOf(Integer.parseInt(parts[i])) : new BigInteger(parts[i]);
            } catch (NumberFormatException e) {
                throw new IOException("ObjectIdentifier() -- Invalid format: " + e, e);
            }
            if (i == 0 && (part.signum() < 0 || part.bitLength() > 2 || part.intValue() > 2)) throw new IOException("ObjectIdentifier() -- First oid component is invalid ");
            if (i == 1 && (part.signum() < 0 || first < 2 && (part.bitLength() > 6 || part.intValue() > 39))) throw new IOException("ObjectIdentifier() -- Second oid component is invalid ");
            if (part.signum() < 0) throw new IOException("ObjectIdentifier() -- oid component #" + (i + 1) + " must be non-negative ");
            if (i == 0) {
                first = part.intValue();
                if (parts.length < 2) throw new IOException("ObjectIdentifier() -- Must be at least two oid components ");
                continue;
            }
            if (i == 1) part = part.add(BigInteger.valueOf(40 * first));
            for (int shift = part.bitLength() / 7 * 7; shift > 0; shift -= 7) if (part.shiftRight(shift).signum() != 0) out.write(part.shiftRight(shift).intValue() | 0x80);
            out.write(part.intValue() & 0x7F);
        }
        return encode(OBJECT, out.toByteArray());
    }
}
