package java.security.cert;

import java.io.InputStream;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import sun.security.provider.X509Factory;

public class CertificateFactory {
    private final String type;

    private CertificateFactory(String type) {
        this.type = type;
    }

    public static final CertificateFactory getInstance(String type) throws CertificateException {
        if (type == null) throw new NullPointerException("null type name");
        if (type.equalsIgnoreCase("X.509") || type.equalsIgnoreCase("X509")) return new CertificateFactory(type);
        throw new CertificateException(type + " not found", new NoSuchAlgorithmException(type + " CertificateFactory not available"));
    }

    public final String getType() {
        return type;
    }

    public final Certificate generateCertificate(InputStream inStream) throws CertificateException {
        return X509Factory.one(inStream);
    }

    public final Collection<? extends Certificate> generateCertificates(InputStream inStream) throws CertificateException {
        return X509Factory.all(inStream);
    }
}
