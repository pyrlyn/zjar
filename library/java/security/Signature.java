package java.security;

import com.sun.crypto.provider.Providers;
import java.nio.ByteBuffer;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.AlgorithmParameterSpec;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import sun.security.ec.EcSignature;
import sun.security.rsa.PlainSignature;
import sun.security.rsa.PssSignature;
import sun.security.util.Der;
import sun.security.x509.Algorithm;

public abstract class Signature extends SignatureSpi {
    protected static final int UNINITIALIZED = 0;
    protected static final int SIGN = 2;
    protected static final int VERIFY = 3;

    private static final List<String> DIGESTS = List.of("SHA1", "SHA224", "SHA256", "SHA384", "SHA512", "SHA3-224", "SHA3-256", "SHA3-384", "SHA3-512");

    private final String algorithm;
    protected int state = UNINITIALIZED;

    protected Signature(String algorithm) {
        this.algorithm = algorithm;
    }

    public static Signature getInstance(String algorithm) throws NoSuchAlgorithmException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String name = nameOf(algorithm);
        if (name == null) throw new NoSuchAlgorithmException(algorithm + " Signature not available");
        return new Delegate(algorithm, name, false);
    }

    public static Signature getInstance(String algorithm, String provider) throws NoSuchAlgorithmException, NoSuchProviderException {
        if (algorithm == null) throw new NullPointerException("null algorithm name");
        String name = nameOf(algorithm);
        String its = name == null ? null : name.equals("NONEwithRSA") ? "SunJCE" : name.contains("EC") ? "SunEC" : "SunRsaSign";
        Providers.check(algorithm, provider, its);
        return new Delegate(algorithm, name, true);
    }

    /** The name as "SHA256withRSA", "SHA256withECDSA", "SHA256withECDSAinP1363Format" or "RSASSA-PSS", or null if Java does not have it. */
    private static String nameOf(String algorithm) {
        String name = algorithm.toUpperCase(Locale.ENGLISH);
        String id = name.startsWith("OID.") ? name.substring(4) : name;
        if (!id.isEmpty() && id.charAt(0) <= '9') {
            name = Algorithm.nameOf(id);
            if (name.equals(id) || !name.contains("with") && !name.equals("RSASSA-PSS") && !name.startsWith("Ed") && !name.startsWith("ML-") || id.equals("1.3.14.3.2.15") || id.equals("1.2.840.10045.4.3")) return null;
            name = name.toUpperCase(Locale.ENGLISH);
        }
        if (name.equals("RSASSA-PSS") || name.equals("PSS")) return "RSASSA-PSS";
        int with = name.equals("DSAWITHSHA1") ? -1 : name.indexOf("WITH");
        if (with > 0) {
            String digest = name.substring(0, with);
            boolean isUsual = digest.equals("NONE") || DIGESTS.contains(digest);
            switch (name.substring(with + 4)) {
                case "RSA" -> {
                    if (digest.equals("MD5ANDSHA1")) throw Der.stop("the Signature " + algorithm);
                    if (isUsual || digest.equals("MD2") || digest.equals("MD5") || digest.equals("SHA512/224") || digest.equals("SHA512/256")) return digest + "withRSA";
                }
                case "ECDSA" -> {
                    if (isUsual) return digest + "withECDSA";
                }
                case "ECDSAINP1363FORMAT" -> {
                    if (isUsual) return digest + "withECDSAinP1363Format";
                }
                case "DSA", "DSAINP1363FORMAT" -> {
                    if (isUsual || digest.equals("SHA")) throw Der.stop("the Signature " + algorithm);
                }
                default -> { }
            }
            return null;
        }
        switch (name) {
            case "DSA", "DSS", "RAWDSA", "SHA/DSA", "SHA-1/DSA", "SHA1/DSA", "DSAWITHSHA1", "EDDSA", "ED25519", "ED448", "ML-DSA", "ML-DSA-44", "ML-DSA-65", "ML-DSA-87" -> throw Der.stop("the Signature " + algorithm);
            default -> {
                return null;
            }
        }
    }

    public final void initVerify(PublicKey publicKey) throws InvalidKeyException {
        engineInitVerify(publicKey);
        state = VERIFY;
    }

    public final void initVerify(Certificate certificate) throws InvalidKeyException {
        initVerify(signer(certificate));
    }

    private static PublicKey signer(Certificate cert) throws InvalidKeyException {
        // Java looks at the use of the key only if the certificate says that it matters.
        if (cert instanceof X509Certificate its) {
            Set<String> critical = its.getCriticalExtensionOIDs();
            boolean[] usage = critical == null || !critical.contains("2.5.29.15") ? null : its.getKeyUsage();
            if (usage != null && !usage[0]) throw new InvalidKeyException("Wrong key usage");
        }
        return cert.getPublicKey();
    }

    public final void initSign(PrivateKey privateKey) throws InvalidKeyException {
        engineInitSign(privateKey);
        state = SIGN;
    }

    public final void initSign(PrivateKey privateKey, SecureRandom random) throws InvalidKeyException {
        engineInitSign(privateKey, random);
        state = SIGN;
    }

    public final byte[] sign() throws SignatureException {
        if (state != SIGN) throw new SignatureException("object not initialized for signing");
        return engineSign();
    }

    public final int sign(byte[] outbuf, int offset, int len) throws SignatureException {
        if (outbuf == null) throw new IllegalArgumentException("No output buffer given");
        if (offset < 0 || len < 0) throw new IllegalArgumentException("offset or len is less than 0");
        if (outbuf.length - offset < len) throw new IllegalArgumentException("Output buffer too small for specified offset and length");
        if (state != SIGN) throw new SignatureException("object not initialized for signing");
        return engineSign(outbuf, offset, len);
    }

    public final boolean verify(byte[] signature) throws SignatureException {
        if (state != VERIFY) throw new SignatureException("object not initialized for verification");
        return engineVerify(signature);
    }

    public final boolean verify(byte[] signature, int offset, int length) throws SignatureException {
        if (state != VERIFY) throw new SignatureException("object not initialized for verification");
        if (signature == null) throw new IllegalArgumentException("signature is null");
        if (offset < 0 || length < 0) throw new IllegalArgumentException("offset or length is less than 0");
        if (signature.length - offset < length) throw new IllegalArgumentException("signature too small for specified offset and length");
        return engineVerify(signature, offset, length);
    }

    public final void update(byte b) throws SignatureException {
        checkState();
        engineUpdate(b);
    }

    public final void update(byte[] data) throws SignatureException {
        update(data, 0, data.length);
    }

    public final void update(byte[] data, int off, int len) throws SignatureException {
        if (state != SIGN && state != VERIFY) checkState();
        if (data == null) throw new IllegalArgumentException("data is null");
        if (off < 0 || len < 0) throw new IllegalArgumentException("off or len is less than 0");
        if (data.length - off < len) throw new IllegalArgumentException("data too small for specified offset and length");
        engineUpdate(data, off, len);
    }

    public final void update(ByteBuffer data) throws SignatureException {
        checkState();
        if (data == null) throw new NullPointerException();
        engineUpdate(data);
    }

    private void checkState() throws SignatureException {
        if (state != SIGN && state != VERIFY) throw new SignatureException("object not initialized for signature or verification");
    }

    public final String getAlgorithm() {
        return algorithm;
    }

    @Override
    public String toString() {
        return "Signature object: " + algorithm + switch (state) {
            case UNINITIALIZED -> "<not initialized>";
            case SIGN -> "<initialized for signing>";
            case VERIFY -> "<initialized for verifying>";
            default -> "";
        };
    }

    @Deprecated
    public final void setParameter(String param, Object value) throws InvalidParameterException {
        engineSetParameter(param, value);
    }

    public final void setParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
        engineSetParameter(params);
    }

    public final AlgorithmParameters getParameters() {
        return engineGetParameters();
    }

    @Deprecated
    public final Object getParameter(String param) throws InvalidParameterException {
        return engineGetParameter(param);
    }

    @Override
    public Object clone() throws CloneNotSupportedException {
        if (this instanceof Cloneable) return super.clone();
        throw new CloneNotSupportedException();
    }

    /**
     * Java looks for a provider at the first call that needs one. There is one for each algorithm, so if that call
     * fails, none is left.
     */
    private static class Delegate extends Signature {
        private final SignatureSpi sigSpi;
        private final String name;
        private boolean isChosen;
        private boolean isUsedUp;

        Delegate(String algorithm, String name, boolean isChosen) {
            super(algorithm);
            this.name = name;
            this.isChosen = isChosen;
            int with = name.indexOf("with");
            sigSpi = with < 0 ? new PssSignature() : name.endsWith("RSA") ? new PlainSignature(name.substring(0, with)) : new EcSignature(name.substring(0, with), name.endsWith("Format"));
        }

        /** Whether the provider of the algorithm wants to see the key. */
        private void check(Key key) throws InvalidKeyException {
            if (isChosen) return;
            boolean isWanted = key == null || (name.contains("RSA") ? key instanceof RSAPublicKey || key instanceof RSAPrivateKey : name.endsWith("Format") || key instanceof ECPublicKey || key instanceof ECPrivateKey);
            boolean isLate = isUsedUp;
            isUsedUp = true;
            if (isLate || !isWanted) throw new InvalidKeyException("No installed provider supports this key: " + (key == null ? "(null)" : key.getClass().getName()));
        }

        private void choose() {
            if (isUsedUp && !isChosen) throw new ProviderException("Could not construct SignatureSpi instance");
            isChosen = true;
        }

        @Override
        protected void engineInitVerify(PublicKey publicKey) throws InvalidKeyException {
            check(publicKey);
            sigSpi.engineInitVerify(publicKey);
            isChosen = true;
        }

        @Override
        protected void engineInitSign(PrivateKey privateKey) throws InvalidKeyException {
            check(privateKey);
            sigSpi.engineInitSign(privateKey);
            isChosen = true;
        }

        @Override
        protected void engineInitSign(PrivateKey privateKey, SecureRandom random) throws InvalidKeyException {
            check(privateKey);
            sigSpi.engineInitSign(privateKey, random);
            isChosen = true;
        }

        @Override
        protected void engineUpdate(byte b) throws SignatureException {
            sigSpi.engineUpdate(b);
        }

        @Override
        protected void engineUpdate(byte[] b, int off, int len) throws SignatureException {
            sigSpi.engineUpdate(b, off, len);
        }

        @Override
        protected void engineUpdate(ByteBuffer data) {
            sigSpi.engineUpdate(data);
        }

        @Override
        protected byte[] engineSign() throws SignatureException {
            return sigSpi.engineSign();
        }

        @Override
        protected int engineSign(byte[] outbuf, int offset, int len) throws SignatureException {
            return sigSpi.engineSign(outbuf, offset, len);
        }

        @Override
        protected boolean engineVerify(byte[] sigBytes) throws SignatureException {
            return sigSpi.engineVerify(sigBytes);
        }

        @Override
        protected boolean engineVerify(byte[] sigBytes, int offset, int length) throws SignatureException {
            return sigSpi.engineVerify(sigBytes, offset, length);
        }

        @Override
        @SuppressWarnings("deprecation")
        protected void engineSetParameter(String param, Object value) throws InvalidParameterException {
            choose();
            sigSpi.engineSetParameter(param, value);
        }

        @Override
        protected void engineSetParameter(AlgorithmParameterSpec params) throws InvalidAlgorithmParameterException {
            if (!isChosen) {
                if (isUsedUp) throw new InvalidAlgorithmParameterException(new InvalidKeyException("No installed provider supports this key: (null)"));
                isUsedUp = true;
            }
            sigSpi.engineSetParameter(params);
            isChosen = true;
        }

        @Override
        @SuppressWarnings("deprecation")
        protected Object engineGetParameter(String param) throws InvalidParameterException {
            choose();
            return sigSpi.engineGetParameter(param);
        }

        @Override
        protected AlgorithmParameters engineGetParameters() {
            choose();
            return sigSpi.engineGetParameters();
        }
    }
}
