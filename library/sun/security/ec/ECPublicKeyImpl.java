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
    /** That of the program, if it made the key of one. */
    private final ECParameterSpec params;

    private ECPublicKeyImpl(byte[] point, NamedCurve curve, byte[] encoded, ECPoint w, ECParameterSpec params) {
        super(encoded);
        this.point = point;
        this.curve = curve;
        this.w = w;
        this.params = params;
    }

    static ECPublicKeyImpl of(ECPoint w, ECParameterSpec params) throws InvalidKeyException {
        NamedCurve curve = EcKeys.curve(params);
        int size = curve.size();
        byte[] point = new byte[1 + 2 * size];
        point[0] = 4;
        System.arraycopy(curve.bytes(w.getAffineX()), 0, point, 1, size);
        System.arraycopy(curve.bytes(w.getAffineY()), 0, point, 1 + size, size);
        try {
            return new ECPublicKeyImpl(point, curve, Der.encode(Der.SEQUENCE, Algorithm.key(Algorithm.EC, curve.encodedId).encoded(), Der.encode(Der.BITS, new byte[1], point)), w, params);
        } catch (IOException e) {
            throw new InvalidKeyException(e);
        }
    }

    public static X509Key of(Algorithm algorithm, byte[] value, byte[] encoded) throws IOException, InvalidKeyException {
        if (!algorithm.id.equals(Algorithm.EC) || algorithm.parameters == null) throw new InvalidKeyException("EC domain parameters must be encoded in the algorithm identifier");
        NamedCurve curve = NamedCurve.of(new Der(algorithm.parameters));
        int size = curve.size();
        String error = value.length == 0 || value[0] != 4 ? "Only uncompressed point format supported" : value.length != 2 * size + 1 ? "Point does not match field size" : null;
        if (error != null) throw new InvalidKeyException("Invalid EC key", new IOException(error));
        return new ECPublicKeyImpl(value, curve, encoded, new ECPoint(new BigInteger(1, value, 1, size), new BigInteger(1, value, 1 + size, size)), curve);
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
        return params;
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
        return "Sun EC public key, " + curve.getCurve().getField().getFieldSize() + " bits\n  public x coord: " + w.getAffineX() + "\n  public y coord: " + w.getAffineY() + "\n  parameters: " + params;
    }
}
