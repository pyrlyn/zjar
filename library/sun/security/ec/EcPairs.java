package sun.security.ec;

import java.math.BigInteger;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.KeyPair;
import java.security.KeyPairGeneratorSpi;
import java.security.ProviderException;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import sun.security.util.NamedCurve;
import sun.security.util.SystemKeys;

/** Makes keys of curves with the system. */
public final class EcPairs extends KeyPairGeneratorSpi {
    /** The curve that Java takes for a size, and its size. */
    private static final String[] SIZES = {
        "112 secp112r1", "113 sect113r1", "128 secp128r1", "131 sect131r1", "160 secp160k1", "163 sect163r2", "191 X9.62 c2tnb191v1", "192 secp192r1", "193 sect193r1", "224 secp224r1", "233 sect233k1",
        "239 X9.62 prime239v1", "256 secp256r1", "283 sect283k1", "320 brainpoolP320r1", "359 X9.62 c2tnb359v1", "384 secp384r1", "409 sect409k1", "431 X9.62 c2tnb431r1", "512 brainpoolP512r1", "521 secp521r1", "571 sect571k1",
    };

    /** What Java writes for the curve. */
    private String text = NamedCurve.textOf("secp256r1");
    private SecureRandom random;

    @Override
    public void initialize(int keysize, SecureRandom random) {
        if (keysize < 112) throw new InvalidParameterException("Key size must be at least 112 bits");
        if (keysize > 571) throw new InvalidParameterException("Key size must be at most 571 bits");
        for (String size : SIZES) {
            if (!size.startsWith(keysize + " ")) continue;
            text = NamedCurve.textOf(size.substring(4));
            this.random = random;
            return;
        }
        throw new InvalidParameterException("No EC parameters available for key size " + keysize + " bits");
    }

    @Override
    public void initialize(AlgorithmParameterSpec params, SecureRandom random) throws InvalidAlgorithmParameterException {
        String text;
        if (params instanceof ECParameterSpec spec) {
            NamedCurve curve = NamedCurve.of(spec);
            if (curve == null) throw new InvalidAlgorithmParameterException("Curve not supported: " + params);
            text = curve.toString();
        } else if (params instanceof ECGenParameterSpec spec) {
            text = NamedCurve.textOf(spec.getName());
            if (text == null) throw new InvalidAlgorithmParameterException("Unknown curve name: " + spec.getName());
        } else {
            throw new InvalidAlgorithmParameterException("ECParameterSpec or ECGenParameterSpec required for EC");
        }
        if (curve(text) == null) throw new InvalidAlgorithmParameterException("Curve not supported: " + text);
        this.text = text;
        this.random = random;
    }

    /** Null for one that Java knows but cannot use. */
    private static NamedCurve curve(String text) {
        NamedCurve curve = NamedCurve.ofText(text);
        return curve != null && curve.isUsed() ? curve : null;
    }

    @Override
    public KeyPair generateKeyPair() {
        NamedCurve curve = curve(text);
        if (curve == null) throw new ProviderException("Curve not supported:  " + text);
        SystemKeys.check(random);
        int size = curve.size();
        byte[] key = new byte[1 + 3 * size];
        if (SystemKeys.make(false, curve.getCurve().getField().getFieldSize(), key) != key.length) throw new ProviderException("The system cannot make a key of " + text);
        try {
            ECPoint point = new ECPoint(new BigInteger(1, key, 1, size), new BigInteger(1, key, 1 + size, size));
            return new KeyPair(ECPublicKeyImpl.of(point, curve), ECPrivateKeyImpl.of(new BigInteger(1, key, 1 + 2 * size, size), curve));
        } catch (InvalidKeyException e) {
            throw new ProviderException(e);
        }
    }
}
