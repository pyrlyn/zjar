package java.security;

import com.sun.crypto.provider.Providers;
import java.io.IOException;
import java.math.BigInteger;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import java.util.List;
import java.util.Locale;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import sun.security.rsa.OaepForm;
import sun.security.rsa.PssForm;
import sun.security.util.Der;
import sun.security.util.NamedCurve;
import sun.security.x509.Algorithm;

/** Without providers: the algorithms are AES, whose parameter is what comes before the first block, GCM, the curves, RSASSA-PSS and OAEP. */
public class AlgorithmParameters {
    private static final List<String> OTHERS = List.of("BLOWFISH", "CHACHA20-POLY1305", "DES", "DESEDE", "TRIPLEDES", "DH", "DIFFIEHELLMAN", "DSA", "PBES2", "RC2", "1.2.840.10040.4.1", "1.2.840.113549.1.3.1", "1.2.840.113549.1.5.13", "1.2.840.113549.1.9.16.3.18", "1.3.14.3.2.12");

    private final String algorithm;
    /** "AES", "GCM", "EC", "PSS" or "OAEP". */
    private final String kind;
    private boolean isReady;
    private NamedCurve curve;
    private PSSParameterSpec pss;
    private OAEPParameterSpec oaep;
    private byte[] iv;
    /** In bytes. */
    private int tagSize;

    private AlgorithmParameters(String algorithm, String kind) {
        this.algorithm = algorithm;
        this.kind = kind;
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    public static AlgorithmParameters getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String kind = kind(algorithm);
        if (kind == null) throw new NoSuchAlgorithmException(algorithm + " AlgorithmParameters not available");
        return new AlgorithmParameters(algorithm, kind);
    }

    public static AlgorithmParameters getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String kind = kind(algorithm);
        Providers.check(algorithm, provider, kind == null ? null : kind.equals("EC") ? "SunEC" : kind.equals("PSS") ? "SunRsaSign" : "SunJCE");
        return new AlgorithmParameters(algorithm, kind);
    }

    private static String kind(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        if (name.startsWith("OID.")) name = name.substring(4);
        if (OTHERS.contains(name) || Providers.isPassword(name)) throw Der.stop("the AlgorithmParameters " + algorithm);
        return switch (name) {
            case "AES", "2.16.840.1.101.3.4.1" -> "AES";
            case "GCM" -> "GCM";
            case "OAEP" -> "OAEP";
            case "EC", "ELLIPTICCURVE", Algorithm.EC -> "EC";
            case "PSS", "RSASSA-PSS", "1.2.840.113549.1.1.10" -> "PSS";
            default -> null;
        };
    }

    public final void init(AlgorithmParameterSpec paramSpec) throws InvalidParameterSpecException {
        if (isReady) throw new InvalidParameterSpecException("already initialized");
        if (kind.equals("EC")) {
            curve = curve(paramSpec);
        } else if (kind.equals("PSS")) {
            if (!(paramSpec instanceof PSSParameterSpec spec)) throw new InvalidParameterSpecException("Inappropriate parameter specification");
            if (!spec.getMGFAlgorithm().equalsIgnoreCase("MGF1")) throw new InvalidParameterSpecException("Unsupported mgf " + spec.getMGFAlgorithm() + "; MGF1 only");
            if (!(spec.getMGFParameters() instanceof MGF1ParameterSpec)) throw new InvalidParameterSpecException("Inappropriate mgf parameters; non-null MGF1ParameterSpec only");
            pss = spec;
        } else if (kind.equals("OAEP") && paramSpec instanceof OAEPParameterSpec spec) {
            oaep = OaepForm.copy(spec);
        } else if (kind.equals("GCM") && paramSpec instanceof GCMParameterSpec gcm) {
            // Java looks at the length of the check only in the encoded form.
            tagSize = gcm.getTLen() / 8;
            iv = gcm.getIV();
        } else if (kind.equals("AES") && paramSpec instanceof IvParameterSpec spec) {
            byte[] bytes = spec.getIV();
            if (bytes.length != 16) throw new InvalidParameterSpecException("IV length not 16[4, 8] bytes long");
            iv = bytes;
        } else {
            throw new InvalidParameterSpecException("Inappropriate parameter specification");
        }
        isReady = true;
    }

    private static NamedCurve curve(AlgorithmParameterSpec spec) throws InvalidParameterSpecException {
        if (spec == null) throw new InvalidParameterSpecException("paramSpec must not be null");
        NamedCurve curve;
        if (spec instanceof ECParameterSpec its) {
            curve = NamedCurve.of(its);
        } else if (spec instanceof ECGenParameterSpec its) {
            String text = NamedCurve.textOf(its.getName());
            curve = text == null ? null : NamedCurve.ofText(text);
            if (curve == null && text != null) throw Der.stop("the curve " + text);
        } else {
            throw new InvalidParameterSpecException("Only ECParameterSpec and ECGenParameterSpec supported");
        }
        if (curve == null) throw new InvalidParameterSpecException("Not a supported curve: " + spec);
        return curve;
    }

    public final void init(byte[] params) throws IOException {
        if (isReady) throw new IOException("already initialized");
        Der value = new Der(params);
        if (kind.equals("EC")) {
            if (value.size() != params.length) throw new IOException("extra data at the end");
            curve = NamedCurve.ofKey(value);
        } else if (kind.equals("PSS")) {
            if (value.tag != Der.SEQUENCE) throw new IOException("Not the correct tag");
            if (value.size() != params.length) throw new IOException("extra data at the end");
            pss = PssForm.decode(value);
        } else if (kind.equals("OAEP")) {
            // Bytes after it are no error here.
            if (value.tag != Der.SEQUENCE) throw new IOException("Not the correct tag");
            oaep = OaepForm.decode(value);
        } else if (kind.equals("GCM")) {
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
        if (format != null && !kind.equals("EC") && !format.equalsIgnoreCase("ASN.1")) throw new IllegalArgumentException("Only support ASN.1 format");
        init(params);
    }

    public final <T extends AlgorithmParameterSpec> T getParameterSpec(Class<T> paramSpec) throws InvalidParameterSpecException {
        if (!isReady) throw new InvalidParameterSpecException("not initialized");
        if (kind.equals("EC")) {
            if (paramSpec.isAssignableFrom(ECParameterSpec.class)) return paramSpec.cast(curve);
            if (paramSpec.isAssignableFrom(ECGenParameterSpec.class)) return paramSpec.cast(new ECGenParameterSpec(curve.id()));
            throw new InvalidParameterSpecException("Only ECParameterSpec and ECGenParameterSpec supported");
        }
        if (kind.equals("PSS")) {
            if (paramSpec.isAssignableFrom(PSSParameterSpec.class)) return paramSpec.cast(pss);
            throw new InvalidParameterSpecException("Inappropriate parameter specification");
        }
        if (kind.equals("OAEP")) {
            if (paramSpec.isAssignableFrom(OAEPParameterSpec.class)) return paramSpec.cast(new OAEPParameterSpec(oaep.getDigestAlgorithm(), "MGF1", oaep.getMGFParameters(), oaep.getPSource()));
            throw new InvalidParameterSpecException("Inappropriate parameter specification");
        }
        boolean isGcm = kind.equals("GCM");
        if (paramSpec == null && !isGcm) throw new NullPointerException();
        if (!paramSpec.isAssignableFrom(isGcm ? GCMParameterSpec.class : IvParameterSpec.class)) throw new InvalidParameterSpecException("Inappropriate parameter specification");
        return paramSpec.cast(isGcm ? new GCMParameterSpec(8 * tagSize, iv) : new IvParameterSpec(iv));
    }

    public final byte[] getEncoded() throws IOException {
        if (!isReady) throw new IOException("not initialized");
        if (kind.equals("EC")) return curve.encodedId.clone();
        if (kind.equals("PSS")) return PssForm.encode(pss);
        if (kind.equals("OAEP")) return OaepForm.encode(oaep);
        byte[] bytes = Der.encode(Der.BYTES, iv);
        return kind.equals("GCM") ? Der.encode(Der.SEQUENCE, bytes, Der.encode(Der.INTEGER, BigInteger.valueOf(tagSize).toByteArray())) : bytes;
    }

    public final byte[] getEncoded(String format) throws IOException {
        if (isReady && format != null && (kind.equals("PSS") || kind.equals("OAEP")) && !format.equalsIgnoreCase("ASN.1")) throw new IllegalArgumentException("Only support ASN.1 format");
        return getEncoded();
    }

    public final String toString() {
        if (!isReady) return null;
        if (kind.equals("EC")) return curve.toString();
        if (kind.equals("PSS")) return pss.toString();
        if (kind.equals("OAEP")) return OaepForm.text(oaep);
        return "\n    iv:\n[" + dump() + "]\n" + (kind.equals("GCM") ? "tLen(bits):\n" + 8 * tagSize + "\n" : "");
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
