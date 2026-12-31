package sun.security.ec;

import java.math.BigInteger;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.PrivateKey;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECFieldFp;
import java.security.spec.ECParameterSpec;
import java.security.spec.EllipticCurve;
import sun.security.util.Der;
import sun.security.util.NamedCurve;
import sun.security.util.SystemKeys;

/** The secret of two keys of a curve (SEC 1, 3.3.2). The system computes it. */
public final class EcAgreement {
    private ECPrivateKey privateKey;
    private NamedCurve curve;
    private ECPublicKey publicKey;
    /** Java computes something with such keys too, although it refuses them first. */
    private boolean isRefused;
    /** Of the secret, in bytes. That of the last public key, even if there is none now. */
    private int size;

    public void init(Key key) throws InvalidKeyException {
        if (!(key instanceof PrivateKey)) throw new InvalidKeyException("Key must be instance of PrivateKey");
        String keyAlg = key.getAlgorithm();
        if (keyAlg == null) throw new NullPointerException("Cannot invoke \"String.equals(Object)\" because \"keyAlg\" is null");
        if (!keyAlg.equals("EC")) throw new InvalidKeyException("Not an EC key: " + keyAlg);
        privateKey = key instanceof ECPrivateKey its ? its : (ECPrivateKey) EcKeys.of(key);
        publicKey = null;
        curve = null;
        curve = curve(privateKey.getParams());
    }

    /** For Java only the field, a and the order matter. */
    private static NamedCurve curve(ECParameterSpec params) throws InvalidKeyException {
        if (params == null) throw new NullPointerException("Cannot invoke \"java.security.spec.ECParameterSpec.getCurve()\" because \"params\" is null");
        NamedCurve curve = NamedCurve.ofOrder(params.getOrder());
        if (curve != null && curve.getCurve().getField().equals(params.getCurve().getField()) && curve.getCurve().getA().equals(params.getCurve().getA())) {
            if (!curve.getCurve().getB().equals(params.getCurve().getB())) throw Der.stop("a curve of the program");
            return curve;
        }
        curve = NamedCurve.of(params);
        throw new InvalidKeyException(new InvalidAlgorithmParameterException("Curve not supported: " + (curve == null ? "unknown" : curve.toString())));
    }

    public void phase(Key key, boolean lastPhase) throws InvalidKeyException {
        if (privateKey == null) throw new IllegalStateException("Not initialized");
        if (publicKey != null) throw new IllegalStateException("Phase already executed");
        if (!lastPhase) throw new IllegalStateException("Only two party agreement supported, lastPhase must be true");
        if (!(key instanceof ECPublicKey its)) throw new InvalidKeyException("Key must be a PublicKey with algorithm EC");
        if (curve == null) throw Der.stop("a private key that was refused");
        publicKey = its;
        isRefused = true;
        ECParameterSpec params = its.getParams();
        if (params == null) throw new NullPointerException("Cannot invoke \"java.security.spec.ECParameterSpec.getCurve()\" because the return value of \"java.security.interfaces.ECPublicKey.getParams()\" is null");
        size = (params.getCurve().getField().getFieldSize() + 7) / 8;
        BigInteger p = ((ECFieldFp) curve.getCurve().getField()).getP();
        BigInteger x = coordinate(its.getW().getAffineX(), p);
        BigInteger y = coordinate(its.getW().getAffineY(), p);
        EllipticCurve other = params.getCurve();
        if (!x.multiply(x).add(other.getA()).multiply(x).add(other.getB()).subtract(y.multiply(y)).mod(p).equals(BigInteger.ZERO)) throw new InvalidKeyException("Point is not on curve");
        if (!other.getA().mod(p).equals(curve.getCurve().getA()) || !other.getB().mod(p).equals(curve.getCurve().getB())) throw Der.stop("a public key of another curve that is on it");
        // The order of all points of these curves is that of the curve.
        if (!params.getOrder().mod(curve.getOrder()).equals(BigInteger.ZERO)) throw new InvalidKeyException("Point has incorrect order");
        isRefused = false;
    }

    private static BigInteger coordinate(BigInteger c, BigInteger p) throws InvalidKeyException {
        if (c == null) throw new NullPointerException("Cannot invoke \"java.math.BigInteger.compareTo(java.math.BigInteger)\" because \"c\" is null");
        if (c.signum() < 0 || c.compareTo(p) >= 0) throw new InvalidKeyException("Invalid coordinate");
        return c;
    }

    public int size() {
        return size;
    }

    public byte[] secret() {
        if (privateKey == null || publicKey == null) throw new IllegalStateException("Not initialized correctly");
        if (isRefused) throw Der.stop("the secret of a public key that was refused");
        BigInteger s = privateKey.getS();
        if (s == null) throw new IllegalStateException(new NullPointerException("Cannot invoke \"java.math.BigInteger.mod(java.math.BigInteger)\" because \"v\" is null"));
        BigInteger order = curve.getOrder();
        if (s.signum() < 0 || s.bitLength() > order.bitLength()) throw Der.stop("a private key that is longer than the order of its curve, or negative");
        s = s.multiply(BigInteger.valueOf(privateKey.getParams().getCofactor())).mod(order);
        if (s.signum() == 0) throw new IllegalStateException(new InvalidKeyException("Product is zero"));
        int size = curve.size();
        byte[] point = new byte[1 + 2 * size];
        point[0] = 4;
        System.arraycopy(curve.bytes(publicKey.getW().getAffineX()), 0, point, 1, size);
        System.arraycopy(curve.bytes(publicKey.getW().getAffineY()), 0, point, 1 + size, size);
        byte[] secret = new byte[size];
        if (SystemKeys.agree(curve.key(s), point, secret) != size) throw new IllegalStateException("The system cannot use these keys");
        publicKey = null;
        return secret;
    }
}
