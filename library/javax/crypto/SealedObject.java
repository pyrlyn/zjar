package javax.crypto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.Key;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;

/** An object as an encrypted [stream](https://docs.oracle.com/en/java/javase/17/docs/specs/serialization/index.html). */
public class SealedObject implements Serializable {
    private static final long serialVersionUID = 4482838265551344752L;

    protected byte[] encodedParams;
    private byte[] encryptedContent;
    private final String paramsAlg;
    private final String sealAlg;

    public SealedObject(Serializable object, Cipher c) throws IOException, IllegalBlockSizeException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(object);
        }
        encryptedContent = end(c, bytes.toByteArray());
        AlgorithmParameters params = c.getParameters();
        encodedParams = params == null ? null : params.getEncoded();
        paramsAlg = params == null ? null : params.getAlgorithm();
        sealAlg = c.getAlgorithm();
    }

    protected SealedObject(SealedObject so) {
        if (so == null) throw new NullPointerException("Cannot read field \"encryptedContent\" because \"so\" is null");
        encryptedContent = so.encryptedContent.clone();
        encodedParams = so.encodedParams == null ? null : so.encodedParams.clone();
        paramsAlg = so.paramsAlg;
        sealAlg = so.sealAlg;
    }

    private static byte[] end(Cipher c, byte[] bytes) throws IllegalBlockSizeException {
        if (c == null) throw new NullPointerException("Cannot invoke \"javax.crypto.Cipher.doFinal(byte[])\" because \"c\" is null");
        try {
            return c.doFinal(bytes);
        } catch (BadPaddingException e) {
            // Only a cipher that decrypts can say so. Java gives no object then either.
            throw new IllegalBlockSizeException(e.getMessage());
        }
    }

    public final String getAlgorithm() {
        return sealAlg;
    }

    public final Object getObject(Key key) throws IOException, ClassNotFoundException, NoSuchAlgorithmException, InvalidKeyException {
        if (key == null) throw new NullPointerException("key is null");
        try {
            return open(key, null);
        } catch (NoSuchProviderException e) {
            throw new NoSuchAlgorithmException("algorithm not found");
        }
    }

    public final Object getObject(Cipher c) throws IOException, ClassNotFoundException, IllegalBlockSizeException, BadPaddingException {
        if (c == null) throw new NullPointerException("Cannot invoke \"javax.crypto.Cipher.doFinal(byte[])\" because \"c\" is null");
        return read(c.doFinal(encryptedContent));
    }

    public final Object getObject(Key key, String provider) throws IOException, ClassNotFoundException, NoSuchAlgorithmException, NoSuchProviderException, InvalidKeyException {
        if (key == null) throw new NullPointerException("key is null");
        if (provider == null || provider.isEmpty()) throw new IllegalArgumentException("missing provider");
        return open(key, provider);
    }

    private Object open(Key key, String provider) throws IOException, ClassNotFoundException, NoSuchAlgorithmException, NoSuchProviderException, InvalidKeyException {
        AlgorithmParameters params = null;
        if (encodedParams != null) {
            params = provider == null ? AlgorithmParameters.getInstance(paramsAlg) : AlgorithmParameters.getInstance(paramsAlg, provider);
            params.init(encodedParams);
        }
        byte[] content;
        try {
            Cipher c = provider == null ? Cipher.getInstance(sealAlg) : Cipher.getInstance(sealAlg, provider);
            if (params == null) c.init(Cipher.DECRYPT_MODE, key);
            else c.init(Cipher.DECRYPT_MODE, key, params);
            content = c.doFinal(encryptedContent);
        } catch (NoSuchPaddingException e) {
            throw new NoSuchAlgorithmException("Padding that was used in sealing operation not available");
        } catch (InvalidAlgorithmParameterException e) {
            throw new RuntimeException(e.getMessage());
        } catch (IllegalBlockSizeException | BadPaddingException e) {
            throw new InvalidKeyException(e.getMessage());
        }
        return read(content);
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        // Nobody else has the arrays that are in this object now.
        if (encryptedContent != null) encryptedContent = encryptedContent.clone();
        if (encodedParams != null) encodedParams = encodedParams.clone();
    }

    private static Object read(byte[] content) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(content))) {
            return in.readObject();
        }
    }
}
