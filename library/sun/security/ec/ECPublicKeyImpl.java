package sun.security.ec;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import sun.security.util.Der;
import sun.security.util.NamedCurve;
import sun.security.x509.Algorithm;
import sun.security.x509.X509Key;

public final class ECPublicKeyImpl extends X509Key implements ECPublicKey {
    private static final long serialVersionUID = -2462037275160462289L;

    private final byte[] point;
    private final NamedCurve curve;
    private final ECPoint w;

    private ECPublicKeyImpl(byte[] point, NamedCurve curve, byte[] encoded) {
        super(encoded);
        this.point = point;
        this.curve = curve;
        int size = point.length / 2;
        w = new ECPoint(new BigInteger(1, point, 1, size), new BigInteger(1, point, 1 + size, size));
    }

    public static X509Key of(Algorithm algorithm, byte[] value, byte[] encoded) throws IOException, InvalidKeyException {
        if (algorithm.parameters == null) throw new InvalidKeyException("EC domain parameters must be encoded in the algorithm identifier");
        NamedCurve curve = NamedCurve.of(new Der(algorithm.parameters));
        int size = (curve.getCurve().getField().getFieldSize() + 7) / 8;
        if (value.length != 2 * size + 1 || value[0] != 4) throw new InvalidKeyException("Invalid EC key", new IOException("Only uncompressed point format supported"));
        return new ECPublicKeyImpl(value, curve, encoded);
    }

    public NamedCurve curve() {
        return curve;
    }

    @Override
    public String getAlgorithm() {
        return "EC";
    }

    @Override
    public ECParameterSpec getParams() {
        return curve;
    }

    @Override
    public ECPoint getW() {
        return w;
    }

    @Override
    public byte[] point() {
        return point;
    }

    @Override
    public String toString() {
        return "Sun EC public key, " + curve.getCurve().getField().getFieldSize() + " bits\n  public x coord: " + w.getAffineX() + "\n  public y coord: " + w.getAffineY() + "\n  parameters: " + curve;
    }
}
