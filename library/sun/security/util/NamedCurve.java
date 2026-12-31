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

    /** Those that Java 17 knows too. */
    private static final String OTHERS = others("1.3.132.0.", "1 2 3 4 5 6 7 8 9 15 16 17 22 23 24 25 26 27 28 29 30 31 32 33 36 37 38 39") + others("1.2.840.10045.3.0.", "5 6 7 11 12 13 18 20") + others("1.2.840.10045.3.1.", "1 2 3 4 5 6")
        + others("1.3.36.3.3.2.8.1.1.", "1 3 5 7 9 11 13");

    private final String text;

    private NamedCurve(String[] curve) {
        super(new EllipticCurve(new ECFieldFp(number(curve[2])), number(curve[3]), number(curve[4])), new ECPoint(number(curve[5]), number(curve[6])), number(curve[7]), 1);
        text = curve[1] + " (" + curve[0] + ")";
    }

    private static String others(String start, String ends) {
        return " " + start + ends.replace(" ", "  " + start) + " ";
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
        if (OTHERS.contains(" " + id + " ")) throw Der.stop("the curve " + id + " of a key");
        throw new IOException("Unknown named curve: " + id);
    }

    /** Null for one that is not here. */
    private static NamedCurve of(String id) {
        for (String[] curve : CURVES) if (curve[0].equals(id)) return new NamedCurve(curve);
        return null;
    }

    /** Whether Java can check signatures with it. */
    public boolean isUsed() {
        return text.indexOf('[') >= 0;
    }

    @Override
    public String toString() {
        return text;
    }
}
