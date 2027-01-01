package sun.security.rsa;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PSSParameterSpec;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

/** The parameters of RSASSA-PSS in DER (RFC 8017, A.2.3). What is as usual is left out. */
public final class PssForm {
    private static final String SHA1 = "1.3.14.3.2.26";
    static final String MGF1 = "1.2.840.113549.1.1.8";

    private PssForm() {
    }

    /** The mask has to be MGF1 with its digest. */
    public static byte[] encode(PSSParameterSpec spec) throws IOException {
        ByteArrayOutputStream parts = new ByteArrayOutputStream();
        Algorithm digest = Algorithm.digest(spec.getDigestAlgorithm());
        if (!digest.id.equals(SHA1)) parts.writeBytes(Der.encode(0xA0, digest.encoded()));
        Algorithm mask = Algorithm.digest(((MGF1ParameterSpec) spec.getMGFParameters()).getDigestAlgorithm());
        if (!mask.id.equals(SHA1)) parts.writeBytes(Der.encode(0xA1, Der.encode(Der.SEQUENCE, Der.object(MGF1), mask.encoded())));
        if (spec.getSaltLength() != 20) parts.writeBytes(Der.encode(0xA2, number(spec.getSaltLength())));
        if (spec.getTrailerField() != 1) parts.writeBytes(Der.encode(0xA3, number(spec.getTrailerField())));
        return Der.encode(Der.SEQUENCE, parts.toByteArray());
    }

    private static byte[] number(int number) {
        return Der.encode(Der.INTEGER, BigInteger.valueOf(number).toByteArray());
    }

    /** With the errors of Java. The parts may come in any order, and more than once. */
    public static PSSParameterSpec decode(Der in) throws IOException {
        String digest = "SHA-1";
        MGF1ParameterSpec mask = MGF1ParameterSpec.SHA1;
        int salt = 20;
        for (Der one : in.parts()) {
            switch (one.tag | 0x20) {
                case 0xA0 -> digest = Algorithm.of(one.next()).name();
                case 0xA1 -> mask = mask(one, true);
                case 0xA2 -> {
                    salt = one.next().number();
                    if (salt < 0) throw new IOException("Negative value for saltLength");
                }
                case 0xA3 -> {
                    int trailer = one.next().number();
                    if (trailer != 1) throw new IOException("Unsupported trailerField value " + trailer);
                }
                default -> throw new IOException("Invalid encoded PSSParameters");
            }
        }
        return new PSSParameterSpec(digest, "MGF1", mask, salt, 1);
    }

    /** That of the next part. Not all errors of Java name the digest. */
    static MGF1ParameterSpec mask(Der in, boolean isNamed) throws IOException {
        Algorithm its = Algorithm.of(in.next());
        if (!its.id.equals(MGF1)) throw new IOException("Only MGF1 mgf is supported");
        if (its.parameters == null) throw new IOException("Missing MGF1 parameters");
        Algorithm digest = Algorithm.of(new Der(its.parameters));
        return switch (digest.id) {
            case SHA1 -> MGF1ParameterSpec.SHA1;
            case "2.16.840.1.101.3.4.2.1" -> MGF1ParameterSpec.SHA256;
            case "2.16.840.1.101.3.4.2.2" -> MGF1ParameterSpec.SHA384;
            case "2.16.840.1.101.3.4.2.3" -> MGF1ParameterSpec.SHA512;
            case "2.16.840.1.101.3.4.2.4" -> MGF1ParameterSpec.SHA224;
            case "2.16.840.1.101.3.4.2.5" -> MGF1ParameterSpec.SHA512_224;
            case "2.16.840.1.101.3.4.2.6" -> MGF1ParameterSpec.SHA512_256;
            default -> throw new IOException("Unrecognized message digest algorithm" + (isNamed ? " " + digest.name() : ""));
        };
    }
}
