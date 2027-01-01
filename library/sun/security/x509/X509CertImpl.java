package sun.security.x509;

import java.io.IOException;
import java.math.BigInteger;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.security.NoSuchProviderException;
import java.security.Principal;
import java.security.PublicKey;
import java.security.SignatureException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;
import java.security.cert.CertificateParsingException;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.security.auth.x500.X500Principal;
import sun.security.util.Der;

/** A certificate, read when it is made. */
public final class X509CertImpl extends X509Certificate {
    private static final long serialVersionUID = -3457612960190864406L;

    private final byte[] encoded;
    private final byte[] signed;
    private final Algorithm algorithm;
    private final byte[] signature;
    private int version;
    private BigInteger serial;
    private X500Name issuer;
    private X500Name subject;
    private X500Principal issuerPrincipal;
    private X500Principal subjectPrincipal;
    private Date from;
    private Date to;
    /** Null if zjar does not know its algorithm. */
    private X509Key key;
    private boolean[] issuerId;
    private boolean[] subjectId;
    /** Null if there is no place for them. */
    private Extensions extensions;

    public X509CertImpl(byte[] bytes) throws CertificateException {
        try {
            Der all = new Der(bytes);
            if (all.size() != bytes.length) throw new IOException("extra data at the end");
            encoded = all.encoded();
            if (all.tag != Der.SEQUENCE) throw new CertificateParsingException("invalid DER-encoded certificate data");
            Der info = all.next();
            Der by = all.next();
            Der bits = all.next();
            if (all.hasMore()) throw new CertificateParsingException("signed overrun, bytes = " + (all.length() - info.size() - by.size() - bits.size()));
            if (info.tag != Der.SEQUENCE) throw new CertificateParsingException("signed fields invalid");
            // As in Java, with its size written as DER wants it.
            signed = Der.encode(Der.SEQUENCE, info.content());
            algorithm = Algorithm.of(by);
            signature = bits.bitBytes(Der.BITS);
            Algorithm inside;
            try {
                inside = read(info);
            } catch (IOException e) {
                throw new CertificateParsingException(e.toString(), e);
            }
            if (!algorithm.isLike(inside)) throw new CertificateException("Signature algorithm mismatch");
        } catch (IOException e) {
            throw new CertificateException("Unable to initialize, " + e, e);
        }
    }

    /** Returns the algorithm in it. */
    private Algorithm read(Der in) throws IOException, CertificateParsingException {
        Der next = in.next();
        if ((next.tag & 0xDF) == 0x80) {
            // Java passes over one that says that it has no parts.
            if (next.tag == 0xA0) version = next.next().number();
            next = in.next();
        }
        serial = next.integer();
        Algorithm algorithm = Algorithm.of(in.next());
        issuer = new X500Name(in);
        if (issuer.isEmpty()) throw new CertificateParsingException("Empty issuer DN not allowed in X509Certificates");
        Der validity = in.next();
        if (validity.tag != Der.SEQUENCE) throw new IOException("Invalid encoded CertificateValidity, starting sequence tag missing.");
        List<Der> dates = validity.parts();
        if (dates.isEmpty()) throw new IOException("No data encoded for CertificateValidity");
        if (dates.size() != 2) throw new IOException("Invalid encoding for CertificateValidity");
        from = Times.read(dates.get(0));
        to = Times.read(dates.get(1));
        subject = new X500Name(in);
        if (version == 0 && subject.isEmpty()) throw new CertificateParsingException("Empty subject DN not allowed in v1 certificate");
        key = X509Key.of(in.next());
        if (!in.hasMore()) return algorithm;
        if (version == 0) throw new CertificateParsingException("no more data allowed for version 1 certificate");
        next = in.next();
        if ((next.tag & 0xDF) == 0x81) {
            issuerId = next.bits(next.tag);
            if (!in.hasMore()) return algorithm;
            next = in.next();
        }
        if ((next.tag & 0xDF) == 0x82) {
            subjectId = next.bits(next.tag);
            if (!in.hasMore()) return algorithm;
            next = in.next();
        }
        if (version != 2) throw new CertificateParsingException("Extensions not allowed in v2 certificate");
        if (next.tag == 0xA3) extensions = new Extensions(next.next());
        if (subject.isEmpty()) {
            if (extensions == null) throw new CertificateParsingException("X.509 Certificate is incomplete: subject field is empty, and certificate has no extensions");
            if (extensions.names == null && !extensions.critical.contains("2.5.29.17")) throw new CertificateParsingException("X.509 Certificate is incomplete: subject field is empty, and SubjectAlternativeName extension is absent");
            if (!extensions.critical.contains("2.5.29.17")) throw new CertificateParsingException("X.509 Certificate is incomplete: SubjectAlternativeName extension MUST be marked critical when subject field is empty");
        }
        return algorithm;
    }

    @Override
    public byte[] getEncoded() {
        return encoded.clone();
    }

    @Override
    public void verify(PublicKey key) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException {
        verify(key, "");
    }

    @Override
    public void verify(PublicKey key, String sigProvider) throws CertificateException, NoSuchAlgorithmException, InvalidKeyException, NoSuchProviderException, SignatureException {
        if (sigProvider != null && !sigProvider.isEmpty()) throw Der.stop("a provider for the signature of a certificate");
        Signatures.verify(signed, signature, algorithm, key);
    }

    @Override
    public String toString() {
        throw Der.stop("a certificate as text");
    }

    @Override
    public PublicKey getPublicKey() {
        if (key == null) throw Der.stop("a public key that is not of RSA or EC");
        return key;
    }

    @Override
    public void checkValidity() throws CertificateExpiredException, CertificateNotYetValidException {
        checkValidity(new Date());
    }

    @Override
    public void checkValidity(Date date) throws CertificateExpiredException, CertificateNotYetValidException {
        long now = date.getTime();
        if (from.getTime() > now) throw new CertificateNotYetValidException("NotBefore: " + from);
        if (to.getTime() < now) throw new CertificateExpiredException("NotAfter: " + to);
    }

    @Override
    public int getVersion() {
        return version + 1;
    }

    @Override
    public BigInteger getSerialNumber() {
        return serial;
    }

    @Override
    @Deprecated(since = "16")
    public Principal getIssuerDN() {
        return issuer;
    }

    @Override
    public X500Principal getIssuerX500Principal() {
        if (issuerPrincipal == null) issuerPrincipal = new X500Principal(issuer.getEncoded());
        return issuerPrincipal;
    }

    @Override
    @Deprecated(since = "16")
    public Principal getSubjectDN() {
        return subject;
    }

    @Override
    public X500Principal getSubjectX500Principal() {
        if (subjectPrincipal == null) subjectPrincipal = new X500Principal(subject.getEncoded());
        return subjectPrincipal;
    }

    @Override
    public Date getNotBefore() {
        return new Date(from.getTime());
    }

    @Override
    public Date getNotAfter() {
        return new Date(to.getTime());
    }

    @Override
    public byte[] getTBSCertificate() {
        return signed.clone();
    }

    @Override
    public byte[] getSignature() {
        return signature.clone();
    }

    @Override
    public String getSigAlgName() {
        return algorithm.name();
    }

    @Override
    public String getSigAlgOID() {
        return algorithm.id;
    }

    @Override
    public byte[] getSigAlgParams() {
        return algorithm.parameters == null ? null : algorithm.parameters.clone();
    }

    @Override
    public boolean[] getIssuerUniqueID() {
        return issuerId == null ? null : issuerId.clone();
    }

    @Override
    public boolean[] getSubjectUniqueID() {
        return subjectId == null ? null : subjectId.clone();
    }

    @Override
    public boolean[] getKeyUsage() {
        if (extensions == null || extensions.usage == null) return null;
        return java.util.Arrays.copyOf(extensions.usage, Math.max(9, extensions.usage.length));
    }

    @Override
    public List<String> getExtendedKeyUsage() {
        return extensions == null ? null : extensions.purposes;
    }

    @Override
    public int getBasicConstraints() {
        return extensions == null ? -1 : extensions.path;
    }

    @Override
    public Collection<List<?>> getSubjectAlternativeNames() {
        return extensions == null || extensions.names == null ? null : GeneralNames.copy(extensions.names);
    }

    @Override
    public Collection<List<?>> getIssuerAlternativeNames() {
        return extensions == null || extensions.issuerNames == null ? null : GeneralNames.copy(extensions.issuerNames);
    }

    @Override
    public boolean hasUnsupportedCriticalExtension() {
        return extensions != null && extensions.hasUnknown;
    }

    @Override
    public Set<String> getCriticalExtensionOIDs() {
        return extensions == null ? null : new TreeSet<>(extensions.critical);
    }

    @Override
    public Set<String> getNonCriticalExtensionOIDs() {
        return extensions == null ? null : new TreeSet<>(extensions.others);
    }

    @Override
    public byte[] getExtensionValue(String oid) {
        byte[] value = extensions == null || oid == null ? null : extensions.value(oid);
        return value == null ? null : Der.encode(Der.BYTES, value);
    }
}
