package java.security.cert;

import java.util.Iterator;
import java.util.List;

/** Only a program can make one. */
public abstract class CertPath implements java.io.Serializable {
    private static final long serialVersionUID = 6068470306649138683L;

    private final String type;

    protected CertPath(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }

    public abstract Iterator<String> getEncodings();

    public abstract byte[] getEncoded() throws CertificateEncodingException;

    public abstract byte[] getEncoded(String encoding) throws CertificateEncodingException;

    public abstract List<? extends Certificate> getCertificates();

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof CertPath that && that.getType().equals(type) && getCertificates().equals(that.getCertificates());
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + getCertificates().hashCode();
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("\n" + type + " Cert Path: length = " + getCertificates().size() + ".\n[\n");
        int number = 1;
        for (Certificate one : getCertificates()) text.append("=========================================================Certificate ").append(number).append(" start.\n").append(one).append("\n=========================================================Certificate ").append(number++).append(" end.\n\n\n");
        return text + "\n]";
    }
}
