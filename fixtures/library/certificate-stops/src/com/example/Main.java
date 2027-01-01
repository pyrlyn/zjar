package com.example;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.PublicKey;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.Set;

/** What zjar does not do with certificates. `expected.stops` has what it says for each argument. */
public final class Main {
    private static final String RSA = """
            -----BEGIN CERTIFICATE-----
            MIIBszCCARygAwIBAgIBATANBgkqhkiG9w0BAQUFADAOMQwwCgYDVQQDDANyc2Ew
            HhcNMjAwMTAxMDAwMDAwWhcNMjEwMTAxMDAwMDAwWjAOMQwwCgYDVQQDDANyc2Ew
            gZ8wDQYJKoZIhvcNAQEBBQADgY0AMIGJAoGBAMj8BVzFuRBvnVfuJ8TeY+VM1fsU
            N0IyGENOdU2CY8uUPNkF7eRrK1l84Nq3dTbQXDgB6D7yWf9TO9jyR84yzKgRR7R9
            HO1ZQ6O0/UzJTmn6hq5EjFMD8o2xtIb0uKVQIjOoYbbcPYS7ORAwNAw2Ml+ys9ad
            xViUowtVr7lMwclHAgMBAAGjITAfMB0GA1UdDgQWBBQc08zYQ/giP+fGauDx5o1q
            68G5pjANBgkqhkiG9w0BAQUFAAOBgQBb2BL3TppbKKT6Hd28ClhfJEjIn/6BfjN/
            XeiO8we2Dpm4mTPofEbsTxCzRfjD27BmQjC8hDJk5yxulWZOpXTzJGkhjrDuaGgA
            wRGv4wbJw5fFJ2VuJam6IGm/LJuHdrwMYxC6fNU0IHqBr/WUC4GZxsAdMvKcfFJc
            EzTG6xG7rA==
            -----END CERTIFICATE-----
            """;

    /** One that says as little as it can. */
    private static final class Own extends X509Certificate {
        private static final long serialVersionUID = 1;

        @Override public byte[] getEncoded() { return new byte[0]; }
        @Override public void verify(PublicKey key) {}
        @Override public void verify(PublicKey key, String provider) {}
        @Override public String toString() { return "own"; }
        @Override public PublicKey getPublicKey() { return new Key(); }
        @Override public void checkValidity() {}
        @Override public void checkValidity(Date date) {}
        @Override public int getVersion() { return 3; }
        @Override public BigInteger getSerialNumber() { return BigInteger.ONE; }
        @Override public Principal getIssuerDN() { return null; }
        @Override public Principal getSubjectDN() { return null; }
        @Override public Date getNotBefore() { return null; }
        @Override public Date getNotAfter() { return null; }
        @Override public byte[] getTBSCertificate() { return new byte[0]; }
        @Override public byte[] getSignature() { return new byte[0]; }
        @Override public String getSigAlgName() { return "own"; }
        @Override public String getSigAlgOID() { return "1.2"; }
        @Override public byte[] getSigAlgParams() { return null; }
        @Override public boolean[] getIssuerUniqueID() { return null; }
        @Override public boolean[] getSubjectUniqueID() { return null; }
        @Override public boolean[] getKeyUsage() { return null; }
        @Override public int getBasicConstraints() { return -1; }
        @Override public Set<String> getCriticalExtensionOIDs() { return null; }
        @Override public Set<String> getNonCriticalExtensionOIDs() { return null; }
        @Override public byte[] getExtensionValue(String oid) { return null; }
        @Override public boolean hasUnsupportedCriticalExtension() { return false; }
    }

    private static final class Key implements PublicKey {
        private static final long serialVersionUID = 1;

        @Override public String getAlgorithm() { return "RSA"; }
        @Override public String getFormat() { return "own"; }
        @Override public byte[] getEncoded() { return new byte[0]; }
    }

    private Main() {}

    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        X509Certificate one = (X509Certificate) factory.generateCertificate(new ByteArrayInputStream(RSA.getBytes(StandardCharsets.US_ASCII)));
        X509Certificate own = new Own();
        switch (args[0]) {
            case "text" -> System.out.println(one);
            case "key" -> one.verify(own.getPublicKey());
            case "provider" -> one.verify(one.getPublicKey(), "SunRsaSign");
            case "message" -> factory.generateCertificates(new ByteArrayInputStream("-----BEGIN PKCS7-----\nMA0GCSqGSIb3DQEHAqAAAA==\n-----END PKCS7-----\n".getBytes(StandardCharsets.US_ASCII)));
            case "issuer" -> own.getIssuerX500Principal();
            case "subject" -> own.getSubjectX500Principal();
            case "usage" -> own.getExtendedKeyUsage();
            case "names" -> own.getSubjectAlternativeNames();
            case "issuer-names" -> own.getIssuerAlternativeNames();
            default -> System.out.println("unknown");
        }
        System.out.println("after");
    }
}
