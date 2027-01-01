package sun.security.util;

import java.io.IOException;
import java.math.BigInteger;
import java.security.spec.ECFieldFp;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.EllipticCurve;

/** The curves of the standard SEC 2 that certificates use. */
public final class NamedCurve extends ECParameterSpec {
    /** The identifier, the name, then p, a, b, the point and its order. */
    private static final String[][] CURVES = {
        {"1.2.840.10045.3.1.7", "secp256r1 [NIST P-256,X9.62 prime256v1]",
            "FFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF",
            "FFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFC",
            "5AC635D8AA3A93E7B3EBBD55769886BC651D06B0CC53B0F63BCE3C3E27D2604B",
            "6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296",
            "4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5",
            "FFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551"},
        {"1.3.132.0.34", "secp384r1 [NIST P-384]",
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFFFF0000000000000000FFFFFFFF",
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFFFF0000000000000000FFFFFFFC",
            "B3312FA7E23EE7E4988E056BE3F82D19181D9C6EFE8141120314088F5013875AC656398D8A2ED19D2A85C8EDD3EC2AEF",
            "AA87CA22BE8B05378EB1C71EF320AD746E1D3B628BA79B9859F741E082542A385502F25DBF55296C3A545E3872760AB7",
            "3617DE4A96262C6F5D9E98BF9292DC29F8F41DBD289A147CE9DA3113B5F0B8C00A60B1CE1D7E819D7A431D7C90EA0E5F",
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFC7634D81F4372DDF581A0DB248B0A77AECEC196ACCC52973"},
        {"1.3.132.0.35", "secp521r1 [NIST P-521]",
            "1FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFF",
            "1FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFC",
            "51953EB9618E1C9A1F929A21A0B68540EEA2DA725B99B315F3B8B489918EF109E156193951EC7E937B1652C0BD3BB1BF073573DF883D2C34F1EF451FD46B503F00",
            "C6858E06B70404E9CD9E3ECB662395B4429C648139053FB521F828AF606B4D3DBAA14B5E77EFE75928FE1DC127A2FFA8DE3348B3C1856A429BF97E7E31C2E5BD66",
            "11839296A789A3BC0045C8A5FB42C7D1BD998F54449579B446817AFBD17273E662C97EE72995EF42640C550B9013FAD0761353C7086A272C24088BE94769FD16650",
            "1FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFA51868783BF2F966B7FCC0148F709A5D03BB5C9B8899C47AEBB6FB71E91386409"},
        {"1.3.132.0.10", "secp256k1",
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F",
            "00",
            "07",
            "79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798",
            "483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8",
            "FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141"},
    };

    private static final NamedCurve[] MADE = new NamedCurve[CURVES.length];

    /** Those that Java 17 knows too, each with the hash of its order. */
    private static final String[] OTHERS = {
        "sect163k1 [NIST K-163] (1.3.132.0.1)|1636474118",
        "sect163r1 (1.3.132.0.2)|-1004634970",
        "sect239k1 (1.3.132.0.3)|636284392",
        "sect113r1 (1.3.132.0.4)|418952707",
        "sect113r2 (1.3.132.0.5)|-1191425448",
        "secp112r1 (1.3.132.0.6)|-118739475",
        "secp112r2 (1.3.132.0.7)|1342495555",
        "secp160r1 (1.3.132.0.8)|-11531957",
        "secp160k1 (1.3.132.0.9)|-1755793038",
        "sect163r2 [NIST B-163] (1.3.132.0.15)|966455387",
        "sect283k1 [NIST K-283] (1.3.132.0.16)|-2103627535",
        "sect283r1 [NIST B-283] (1.3.132.0.17)|1018355701",
        "sect131r1 (1.3.132.0.22)|-2014565159",
        "sect131r2 (1.3.132.0.23)|-971788415",
        "sect193r1 (1.3.132.0.24)|-1199399691",
        "sect193r2 (1.3.132.0.25)|1899096708",
        "sect233k1 [NIST K-233] (1.3.132.0.26)|516805571",
        "sect233r1 [NIST B-233] (1.3.132.0.27)|-369095258",
        "secp128r1 (1.3.132.0.28)|-822718820",
        "secp128r2 (1.3.132.0.29)|1209509713",
        "secp160r2 (1.3.132.0.30)|-9684336",
        "secp192k1 (1.3.132.0.31)|-2030109220",
        "secp224k1 (1.3.132.0.32)|331976225",
        "secp224r1 [NIST P-224] (1.3.132.0.33)|-1180457709",
        "sect409k1 [NIST K-409] (1.3.132.0.36)|-898463592",
        "sect409r1 [NIST B-409] (1.3.132.0.37)|1946447473",
        "sect571k1 [NIST K-571] (1.3.132.0.38)|-410578823",
        "sect571r1 [NIST B-571] (1.3.132.0.39)|-605016066",
        "X9.62 c2tnb191v1 (1.2.840.10045.3.0.5)|1720776045",
        "X9.62 c2tnb191v2 (1.2.840.10045.3.0.6)|-1945396089",
        "X9.62 c2tnb191v3 (1.2.840.10045.3.0.7)|1349429169",
        "X9.62 c2tnb239v1 (1.2.840.10045.3.0.11)|1716536805",
        "X9.62 c2tnb239v2 (1.2.840.10045.3.0.12)|-1678256447",
        "X9.62 c2tnb239v3 (1.2.840.10045.3.0.13)|1130850834",
        "X9.62 c2tnb359v1 (1.2.840.10045.3.0.18)|-594627128",
        "X9.62 c2tnb431r1 (1.2.840.10045.3.0.20)|2146378022",
        "secp192r1 [NIST P-192,X9.62 prime192v1] (1.2.840.10045.3.1.1)|-904006953",
        "X9.62 prime192v2 (1.2.840.10045.3.1.2)|880894385",
        "X9.62 prime192v3 (1.2.840.10045.3.1.3)|-1592385679",
        "X9.62 prime239v1 (1.2.840.10045.3.1.4)|-806595908",
        "X9.62 prime239v2 (1.2.840.10045.3.1.5)|-1489310321",
        "X9.62 prime239v3 (1.2.840.10045.3.1.6)|1356840202",
        "brainpoolP160r1 (1.3.36.3.3.2.8.1.1.1)|-598589539",
        "brainpoolP192r1 (1.3.36.3.3.2.8.1.1.3)|-1355271061",
        "brainpoolP224r1 (1.3.36.3.3.2.8.1.1.5)|-1349231016",
        "brainpoolP256r1 (1.3.36.3.3.2.8.1.1.7)|792940795",
        "brainpoolP320r1 (1.3.36.3.3.2.8.1.1.9)|1017713748",
        "brainpoolP384r1 (1.3.36.3.3.2.8.1.1.11)|2057963696",
        "brainpoolP512r1 (1.3.36.3.3.2.8.1.1.13)|-2081931274",
    };

    /** The identifier in DER. */
    public final byte[] encodedId;
    private final String text;

    private NamedCurve(String[] curve) {
        super(new EllipticCurve(new ECFieldFp(number(curve[2])), number(curve[3]), number(curve[4])), new ECPoint(number(curve[5]), number(curve[6])), number(curve[7]), 1);
        text = textOf(curve);
        try {
            encodedId = Der.object(curve[0]);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String textOf(String[] curve) {
        return curve[1] + " (" + curve[0] + ")";
    }

    private static BigInteger number(String digits) {
        return new BigInteger(digits, 16);
    }

    public static NamedCurve of(Der parameters) throws IOException {
        if (parameters.tag != Der.OBJECT) throw Der.stop("a curve without a name in a certificate");
        String id = parameters.object();
        NamedCurve curve = of(id);
        if (curve == null) throw Der.stop("the curve " + id + " in a certificate");
        return curve;
    }

    /** For a private key, with the errors of Java. */
    public static NamedCurve ofKey(Der parameters) throws IOException {
        if (parameters.tag != Der.OBJECT) throw new IOException("Only named ECParameters supported");
        String id = parameters.object();
        NamedCurve curve = of(id);
        if (curve != null) return curve;
        if (textOf(id) != null) throw Der.stop("the curve " + id + " of a key");
        throw new IOException("Unknown named curve: " + id);
    }

    /** Null for one that is not here. */
    private static NamedCurve of(String id) {
        for (int i = 0; i < CURVES.length; i++) if (CURVES[i][0].equals(id)) return made(i);
        return null;
    }

    private static NamedCurve made(int i) {
        if (MADE[i] == null) MADE[i] = new NamedCurve(CURVES[i]);
        return MADE[i];
    }

    /** The one with these numbers, or null if Java knows none. */
    public static NamedCurve of(ECParameterSpec curve) {
        if (curve instanceof NamedCurve named) return named;
        for (int i = 0; i < CURVES.length; i++) {
            NamedCurve named = made(i);
            if (named.isLike(curve)) return named;
        }
        for (String other : OTHERS) if (other.endsWith("|" + curve.getOrder().hashCode())) throw Der.stop("the curve " + other.substring(0, other.indexOf('|')));
        return null;
    }

    /** Whether the numbers are the same. */
    public boolean isLike(ECParameterSpec curve) {
        return getCurve().equals(curve.getCurve()) && getGenerator().equals(curve.getGenerator()) && getOrder().equals(curve.getOrder()) && getCofactor() == curve.getCofactor();
    }

    /** The one with this text, which is what Java writes for a curve, or null if it is only known. */
    public static NamedCurve ofText(String text) {
        for (int i = 0; i < CURVES.length; i++) if (textOf(CURVES[i]).equals(text)) return made(i);
        return null;
    }

    /** What Java writes for the curve with this name or identifier, or null if it knows none. */
    public static String textOf(String name) {
        for (String[] curve : CURVES) if (isCalled(textOf(curve), name)) return textOf(curve);
        for (String other : OTHERS) {
            String text = other.substring(0, other.indexOf('|'));
            if (isCalled(text, name)) return text;
        }
        return null;
    }

    /** Whether it is one of the names in a text as "secp256r1 [NIST P-256,X9.62 prime256v1] (1.2.840.10045.3.1.7)". */
    private static boolean isCalled(String text, String name) {
        int id = text.lastIndexOf('(');
        int others = text.indexOf('[');
        if (text.substring(id + 1, text.length() - 1).equals(name) || text.substring(0, others < 0 ? id - 1 : others - 1).equalsIgnoreCase(name)) return true;
        if (others < 0) return false;
        for (String other : text.substring(others + 1, text.indexOf(']')).split(",")) if (other.equalsIgnoreCase(name)) return true;
        return false;
    }

    public String id() {
        return text.substring(text.lastIndexOf('(') + 1, text.length() - 1);
    }

    /** How many bytes a number of its field has. */
    public int size() {
        return (getCurve().getField().getFieldSize() + 7) / 8;
    }

    /** A number of the field in as many bytes as all have. A negative one is written as Java does. */
    public byte[] bytes(BigInteger number) {
        byte[] bytes = number.toByteArray();
        int from = 0;
        while (from < bytes.length - 1 && bytes[from] == 0) from++;
        int count = bytes.length - from;
        if (count > size()) throw new RuntimeException("Point coordinates do not match field size");
        byte[] all = new byte[size()];
        System.arraycopy(bytes, from, all, all.length - count, count);
        return all;
    }

    /** One with which Java can sign, and with the order that is asked for, or null. */
    public static NamedCurve ofOrder(BigInteger order) {
        for (int i = 0; i < CURVES.length; i++) if (made(i).isUsed() && made(i).getOrder().equals(order)) return made(i);
        return null;
    }

    /** A private key as the system wants it. It wants a public point too, but does not look whether it is that of the number. */
    public byte[] key(BigInteger s) {
        byte[] key = new byte[1 + 3 * size()];
        key[0] = 4;
        System.arraycopy(bytes(getGenerator().getAffineX()), 0, key, 1, size());
        System.arraycopy(bytes(getGenerator().getAffineY()), 0, key, 1 + size(), size());
        System.arraycopy(bytes(s), 0, key, 1 + 2 * size(), size());
        return key;
    }

    /** Whether Java can sign with it. */
    public boolean isUsed() {
        return text.indexOf('[') >= 0;
    }

    @Override
    public String toString() {
        return text;
    }
}
