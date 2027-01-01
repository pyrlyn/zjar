package sun.security.rsa;

import java.io.IOException;
import java.math.BigInteger;
import java.security.spec.InvalidParameterSpecException;
import java.security.spec.MGF1ParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

/** The parameters of RSAES-OAEP in DER (RFC 8017, A.2.1), and as Java prints them. */
public final class OaepForm {
    private static final String LABEL = "1.2.840.113549.1.1.9";

    private OaepForm() {
    }

    /** The parameters as {@code AlgorithmParameters} has them, if they are of the kinds that have an encoding. */
    public static OAEPParameterSpec copy(OAEPParameterSpec spec) throws InvalidParameterSpecException {
        if (!spec.getMGFAlgorithm().equalsIgnoreCase("MGF1")) throw new InvalidParameterSpecException("Unsupported mgf " + spec.getMGFAlgorithm() + "; MGF1 only");
        if (!(spec.getMGFParameters() instanceof MGF1ParameterSpec mask)) throw new InvalidParameterSpecException("Inappropriate mgf parameters; non-null MGF1ParameterSpec only");
        PSource source = spec.getPSource();
        if (!source.getAlgorithm().equals("PSpecified")) throw new InvalidParameterSpecException("Unsupported pSource " + source.getAlgorithm() + "; PSpecified only");
        return new OAEPParameterSpec(spec.getDigestAlgorithm(), "MGF1", mask, new PSource.PSpecified(label(spec)));
    }

    public static byte[] label(OAEPParameterSpec spec) {
        return ((PSource.PSpecified) spec.getPSource()).getValue();
    }

    private static String mask(OAEPParameterSpec spec) {
        return ((MGF1ParameterSpec) spec.getMGFParameters()).getDigestAlgorithm();
    }

    /** Java writes all of them, those that are as usual too. */
    public static byte[] encode(OAEPParameterSpec spec) throws IOException {
        byte[] digest = Algorithm.digest(spec.getDigestAlgorithm()).encoded();
        byte[] mask = Der.encode(Der.SEQUENCE, Der.object(PssForm.MGF1), Algorithm.digest(mask(spec)).encoded());
        byte[] label = Der.encode(Der.SEQUENCE, Der.object(LABEL), Der.encode(Der.BYTES, label(spec)));
        return Der.encode(Der.SEQUENCE, Der.encode(0xA0, digest), Der.encode(0xA1, mask), Der.encode(0xA2, label));
    }

    /** With the errors of Java. The parts may come in any order, and more than once. */
    public static OAEPParameterSpec decode(Der in) throws IOException {
        String digest = "SHA-1";
        MGF1ParameterSpec mask = MGF1ParameterSpec.SHA1;
        byte[] label = new byte[0];
        for (Der one : in.parts()) {
            switch (one.tag | 0x20) {
                case 0xA0 -> digest = Algorithm.of(one.next()).name();
                case 0xA1 -> mask = PssForm.mask(one, false);
                case 0xA2 -> {
                    Algorithm its = Algorithm.of(one.next());
                    if (!its.id.equals(LABEL)) throw new IOException("Wrong OID for pSpecified");
                    if (its.parameters == null) throw new IOException("Missing pSpecified label");
                    Der value = new Der(its.parameters);
                    if (value.tag != Der.BYTES) throw new IOException("DER input not an octet string");
                    label = value.bytes();
                }
                default -> throw new IOException("Invalid encoded OAEPParameters");
            }
        }
        return new OAEPParameterSpec(digest, "MGF1", mask, new PSource.PSpecified(label));
    }

    public static String text(OAEPParameterSpec spec) {
        byte[] label = label(spec);
        return "MD: " + spec.getDigestAlgorithm() + "\nMGF: MGF1" + mask(spec) + "\nPSource: PSpecified " + (label.length == 0 ? "" : number(new BigInteger(label))) + "\n";
    }

    /** Java prints the label as a number that may be negative, four bytes in a group and eight groups in a line. */
    private static String number(BigInteger number) {
        String digits = number.abs().toString(16);
        if (digits.length() % 2 != 0) digits = "0" + digits;
        StringBuilder text = new StringBuilder(number.signum() < 0 ? "   -" : "    ");
        for (int i = 0; i < digits.length(); i += 8) {
            if (i > 0) text.append(i % 64 == 0 ? "\n    " : " ");
            text.append(digits, i, Math.min(i + 8, digits.length()));
        }
        return text.toString();
    }
}
