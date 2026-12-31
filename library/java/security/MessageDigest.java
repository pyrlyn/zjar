package java.security;

import java.nio.ByteBuffer;
import java.util.Locale;
import sun.security.provider.MD2;
import sun.security.provider.MD5;
import sun.security.provider.SHA;
import sun.security.provider.SHA2;
import sun.security.provider.SHA3;
import sun.security.provider.SHA5;

/** Without providers: the digests are those that Java has. */
public abstract class MessageDigest extends MessageDigestSpi {
    private final String algorithm;
    private boolean started;

    protected MessageDigest(String algorithm) {
        this.algorithm = algorithm;
    }

    public static MessageDigest getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        MessageDigestSpi made = make(algorithm.toUpperCase(Locale.ENGLISH));
        if (made == null) throw new NoSuchAlgorithmException(algorithm + " MessageDigest not available");
        return new Known(algorithm, made);
    }

    private static MessageDigestSpi make(String name) {
        // The numbers are the names of the algorithms in ASN.1.
        switch (name.startsWith("OID.1.3.14.") || name.startsWith("OID.2.") ? name.substring(4) : name) {
            case "MD2": return new MD2();
            case "MD5": return new MD5();
            case "SHA", "SHA-1", "SHA1", "1.3.14.3.2.26": return new SHA();
            case "SHA-224", "SHA224", "2.16.840.1.101.3.4.2.4": return new SHA2(true);
            case "SHA-256", "SHA256", "2.16.840.1.101.3.4.2.1": return new SHA2(false);
            case "SHA-384", "SHA384", "2.16.840.1.101.3.4.2.2": return new SHA5(384, false);
            case "SHA-512", "SHA512", "2.16.840.1.101.3.4.2.3": return new SHA5(512, false);
            case "SHA-512/224", "SHA512/224", "2.16.840.1.101.3.4.2.5": return new SHA5(224, true);
            case "SHA-512/256", "SHA512/256", "2.16.840.1.101.3.4.2.6": return new SHA5(256, true);
            case "SHA3-224", "2.16.840.1.101.3.4.2.7": return new SHA3(224);
            case "SHA3-256", "2.16.840.1.101.3.4.2.8": return new SHA3(256);
            case "SHA3-384", "2.16.840.1.101.3.4.2.9": return new SHA3(384);
            case "SHA3-512", "2.16.840.1.101.3.4.2.10": return new SHA3(512);
            case "SHAKE128", "SHAKE128-256", "2.16.840.1.101.3.4.2.11": return SHA3.shake(128);
            case "SHAKE256", "SHAKE256-512", "2.16.840.1.101.3.4.2.12": return SHA3.shake(256);
            default: return null;
        }
    }

    public void update(byte input) {
        engineUpdate(input);
        started = true;
    }

    public void update(byte[] input, int offset, int len) {
        if (input == null) throw new IllegalArgumentException("No input buffer given");
        if (input.length - offset < len) throw new IllegalArgumentException("Input buffer too short");
        engineUpdate(input, offset, len);
        started = true;
    }

    public void update(byte[] input) {
        engineUpdate(input, 0, input.length);
        started = true;
    }

    public final void update(ByteBuffer input) {
        if (input == null) throw new NullPointerException();
        engineUpdate(input);
        started = true;
    }

    public byte[] digest() {
        byte[] result = engineDigest();
        started = false;
        return result;
    }

    public int digest(byte[] buf, int offset, int len) throws DigestException {
        if (buf == null) throw new IllegalArgumentException("No output buffer given");
        if (buf.length - offset < len) throw new IllegalArgumentException("Output buffer too small for specified offset and length");
        int count = engineDigest(buf, offset, len);
        started = false;
        return count;
    }

    public byte[] digest(byte[] input) {
        update(input);
        return digest();
    }

    public String toString() {
        return algorithm + " Message Digest from " + from() + ", <" + (started ? "in progress" : "initialized") + ">\n";
    }

    String from() {
        return "(no provider)";
    }

    /** Looks at every byte, so that the time does not tell where the first other one is. */
    public static boolean isEqual(byte[] digesta, byte[] digestb) {
        if (digesta == digestb) return true;
        if (digesta == null || digestb == null) return false;
        if (digestb.length == 0) return digesta.length == 0;
        int other = digesta.length ^ digestb.length;
        for (int i = 0; i < digesta.length; i++) other |= digesta[i] ^ digestb[i < digestb.length ? i : 0];
        return other == 0;
    }

    public void reset() {
        engineReset();
        started = false;
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public final int getDigestLength() {
        int length = engineGetDigestLength();
        if (length != 0) return length;
        try {
            return ((MessageDigest) clone()).digest().length;
        } catch (CloneNotSupportedException e) {
            return 0;
        }
    }

    public Object clone() throws CloneNotSupportedException {
        if (this instanceof Cloneable) return super.clone();
        throw new CloneNotSupportedException();
    }

    /** One of the digests of zjar. */
    private static final class Known extends MessageDigest implements Cloneable {
        private MessageDigestSpi digest;

        Known(String algorithm, MessageDigestSpi digest) {
            super(algorithm);
            this.digest = digest;
        }

        String from() {
            return "SUN";
        }

        protected int engineGetDigestLength() {
            return digest.engineGetDigestLength();
        }

        protected void engineUpdate(byte input) {
            digest.engineUpdate(input);
        }

        protected void engineUpdate(byte[] input, int offset, int len) {
            digest.engineUpdate(input, offset, len);
        }

        protected void engineUpdate(ByteBuffer input) {
            digest.engineUpdate(input);
        }

        protected byte[] engineDigest() {
            return digest.engineDigest();
        }

        protected int engineDigest(byte[] buf, int offset, int len) throws DigestException {
            return digest.engineDigest(buf, offset, len);
        }

        protected void engineReset() {
            digest.engineReset();
        }

        public Object clone() throws CloneNotSupportedException {
            Known copy = (Known) super.clone();
            copy.digest = (MessageDigestSpi) digest.clone();
            return copy;
        }
    }
}
