package java.security;

import com.sun.crypto.provider.Providers;
import java.io.IOException;
import java.math.BigInteger;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.util.List;
import java.util.Locale;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import sun.security.util.Der;

/** Without providers: the algorithms are AES, whose parameter is what comes before the first block, and GCM. */
public class AlgorithmParameters {
    private static final List<String> OTHERS = List.of("BLOWFISH", "CHACHA20-POLY1305", "DES", "DESEDE", "TRIPLEDES", "DH", "DIFFIEHELLMAN", "DSA", "EC", "ELLIPTICCURVE", "OAEP", "PBES2", "PSS", "RSASSA-PSS", "RC2", "1.2.840.10040.4.1", "1.2.840.10045.2.1", "1.2.840.113549.1.1.10", "1.2.840.113549.1.3.1", "1.2.840.113549.1.5.13", "1.2.840.113549.1.9.16.3.18", "1.3.14.3.2.12");

    private final String algorithm;
    private final boolean isGcm;
    private boolean isReady;
    private byte[] iv;
    /** In bytes. */
    private int tagSize;

    private AlgorithmParameters(String algorithm, boolean isGcm) {
        this.algorithm = algorithm;
        this.isGcm = isGcm;
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public static AlgorithmParameters getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        if (!isKnown(algorithm)) throw new NoSuchAlgorithmException(algorithm + " AlgorithmParameters not available");
        return new AlgorithmParameters(algorithm, algorithm.equalsIgnoreCase("GCM"));
    }

    public static AlgorithmParameters getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        Providers.check(algorithm, provider, isKnown(algorithm));
        return new AlgorithmParameters(algorithm, algorithm.equalsIgnoreCase("GCM"));
    }

    private static boolean isKnown(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        if (name.startsWith("OID.")) name = name.substring(4);
        if (name.equals("AES") || name.equals("GCM") || name.equals("2.16.840.1.101.3.4.1")) return true;
        if (OTHERS.contains(name) || Providers.isPassword(name)) throw Der.stop("the AlgorithmParameters " + algorithm);
        return false;
    }

    public final void init(AlgorithmParameterSpec paramSpec) throws InvalidParameterSpecException {
        if (isReady) throw new InvalidParameterSpecException("already initialized");
        if (isGcm && paramSpec instanceof GCMParameterSpec gcm) {
            // Java looks at the length of the check only in the encoded form.
            tagSize = gcm.getTLen() / 8;
            iv = gcm.getIV();
        } else if (!isGcm && paramSpec instanceof IvParameterSpec spec) {
            byte[] bytes = spec.getIV();
            if (bytes.length != 16) throw new InvalidParameterSpecException("IV length not 16[4, 8] bytes long");
            iv = bytes;
        } else {
            throw new InvalidParameterSpecException("Inappropriate parameter specification");
        }
        isReady = true;
    }

    public final void init(byte[] params) throws IOException {
        if (isReady) throw new IOException("already initialized");
        Der value = new Der(params);
        if (isGcm) {
            if (value.size() != params.length) throw new IOException("extra data at the end");
            if (value.tag != Der.SEQUENCE) throw new IOException("GCM parameter parsing error: no SEQ tag");
            Der first = value.next();
            if (first.tag != Der.BYTES) throw new IOException("DER input not an octet string");
            byte[] bytes = first.bytes();
            int size = 12;
            if (value.hasMore()) {
                size = value.next().number();
                if (size < 12 || size > 16) throw new IOException("GCM parameter parsing error: unsupported tag len: " + size);
                if (value.hasMore()) throw new IOException("GCM parameter parsing error: extra data");
            }
            iv = bytes;
            tagSize = size;
        } else {
            if (value.tag != Der.BYTES) throw new IOException("DER input not an octet string");
            byte[] bytes = value.bytes();
            if (value.size() != params.length) throw new IOException("IV parsing error: extra data");
            if (bytes.length != 16) throw new IOException("IV not 16[4, 8] bytes long");
            iv = bytes;
        }
        isReady = true;
    }

    public final void init(byte[] params, String format) throws IOException {
        if (format != null && !format.equalsIgnoreCase("ASN.1")) throw new IllegalArgumentException("Only support ASN.1 format");
        init(params);
    }

    public final <T extends AlgorithmParameterSpec> T getParameterSpec(Class<T> paramSpec) throws InvalidParameterSpecException {
        if (!isReady) throw new InvalidParameterSpecException("not initialized");
        if (paramSpec == null && !isGcm) throw new NullPointerException();
        if (!paramSpec.isAssignableFrom(isGcm ? GCMParameterSpec.class : IvParameterSpec.class)) throw new InvalidParameterSpecException("Inappropriate parameter specification");
        return paramSpec.cast(isGcm ? new GCMParameterSpec(8 * tagSize, iv) : new IvParameterSpec(iv));
    }

    public final byte[] getEncoded() throws IOException {
        if (!isReady) throw new IOException("not initialized");
        byte[] bytes = Der.encode(Der.BYTES, iv);
        return isGcm ? Der.encode(Der.SEQUENCE, bytes, Der.encode(Der.INTEGER, BigInteger.valueOf(tagSize).toByteArray())) : bytes;
    }

    public final byte[] getEncoded(String format) throws IOException {
        return getEncoded();
    }

    public final String toString() {
        if (!isReady) return null;
        return "\n    iv:\n[" + dump() + "]\n" + (isGcm ? "tLen(bits):\n" + 8 * tagSize + "\n" : "");
    }

    /** Sixteen bytes in a line, as numbers and as letters. */
    private String dump() {
        StringBuilder lines = new StringBuilder();
        for (int from = 0; from < iv.length; from += 16) {
            lines.append(String.format("%04X: ", from));
            for (int i = 0; i < 16; i++) {
                if (i == 8) lines.append("  ");
                lines.append(from + i < iv.length ? String.format("%02X ", iv[from + i]) : "   ");
            }
            lines.append(' ');
            for (int i = from; i < Math.min(from + 16, iv.length); i++) lines.append(iv[i] < ' ' || iv[i] > '~' ? '.' : (char) iv[i]);
            lines.append('\n');
        }
        return lines.toString();
    }
}
