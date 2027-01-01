package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.cert.Certificate;
import java.security.cert.CertificateEncodingException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.ECField;
import java.security.spec.ECFieldFp;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.EllipticCurve;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import javax.security.auth.x500.X500Principal;

/** Reads certificates, asks them for everything, and checks who signed them. */
public final class Main {
    /** Of an authority with a key on the curve secp256r1 and a name with letters that are not of ASCII. */
    private static final String AUTHORITY = """
            -----BEGIN CERTIFICATE-----
            MIICZDCCAgqgAwIBAgIJf/////////8BMAoGCCqGSM49BAMCMHsxCzAJBgNVBAYT
            AkZJMR8wHQYDVQQKDBZFeGFtcGxlLCBRdW90ZWQgKyBtb3JlMREwDwYDVQQLDAhV
            bml0IG9uZTEZMBcGA1UEAwwQxb1vZmllIEF1dGhvcml0eTEdMBsGCSqGSIb3DQEJ
            ARYOaXRAZXhhbXBsZS5vcmcwIBcNMjQwMTAxMDAwMDAwWhgPMjA2MDAxMDEwMDAw
            MDBaMHsxCzAJBgNVBAYTAkZJMR8wHQYDVQQKDBZFeGFtcGxlLCBRdW90ZWQgKyBt
            b3JlMREwDwYDVQQLDAhVbml0IG9uZTEZMBcGA1UEAwwQxb1vZmllIEF1dGhvcml0
            eTEdMBsGCSqGSIb3DQEJARYOaXRAZXhhbXBsZS5vcmcwWTATBgcqhkjOPQIBBggq
            hkjOPQMBBwNCAASgrdZJs7T4M6qYCWNxxu6AVleenDVvaEMSM6CjDIACggAC3TOS
            CG6h9Je+c/n232L6v1gpylWu3kjJsc7qG4KAo3UwczASBgNVHRMBAf8ECDAGAQH/
            AgEBMA4GA1UdDwEB/wQEAwIBBjAdBgNVHQ4EFgQU5xWYuoZx45UzGynU6D9O33vt
            Q6AwLgYDVR0SBCcwJYEOaXRAZXhhbXBsZS5vcmeGE2h0dHA6Ly9leGFtcGxlLm9y
            Zy8wCgYIKoZIzj0EAwIDSAAwRQIgU9f579lYqFr7QCD0tDRWClBCE/F0E4hrDtOq
            N2ZZPEoCIQC55DmKY6ZQeTqu/Tk1nXf6xtHKNlcxqpYPkk9C2f9DfA==
            -----END CERTIFICATE-----
            """;
    /** Signed by it, with a key on secp384r1 and extensions of many kinds. */
    private static final String LEAF = """
            -----BEGIN CERTIFICATE-----
            MIIDIzCCAsmgAwIBAgIBAjAKBggqhkjOPQQDAzB7MQswCQYDVQQGEwJGSTEfMB0G
            A1UECgwWRXhhbXBsZSwgUXVvdGVkICsgbW9yZTERMA8GA1UECwwIVW5pdCBvbmUx
            GTAXBgNVBAMMEMW9b2ZpZSBBdXRob3JpdHkxHTAbBgkqhkiG9w0BCQEWDml0QGV4
            YW1wbGUub3JnMB4XDTI0MDYwMTEyMDAwMFoXDTQ5MTIzMTIzNTk1OVowWzETMBEG
            CgmSJomT8ixkARkWA29yZzEXMBUGCgmSJomT8ixkARkWB2V4YW1wbGUxHzALBgNV
            BAMMBGxlYWYwEAYKCZImiZPyLGQBAQwCNDIxCjAIBgNVBAUTATcwdjAQBgcqhkjO
            PQIBBgUrgQQAIgNiAARPw/qeUyS2SnMise1s3cZNderYcgKD6e3D7gTnrLSsdOgJ
            dqVPGXXbR+EY5+ppBh8qYH3vfzacgbtpuc48+HWSFbE6zcip91Qp+ty8XOPM0Dku
            L3EcSswwq6Fs6y/zC1ejggE/MIIBOzAMBgNVHRMBAf8EAjAAMAsGA1UdDwQEAwID
            iDAjBgNVHSUEHDAaBggrBgEFBQcDAQYIKwYBBQUHAwIGBCoDBAUwgYwGA1UdEQSB
            hDCBgYIJbG9jYWxob3N0gg0qLmV4YW1wbGUub3JnhwR/AAABhxAAAAAAAAAAAAAA
            AAAAAAABgQ1hQGV4YW1wbGUub3JnhhVodHRwczovL2V4YW1wbGUub3JnL3iIAioD
            pCMwITELMAkGA1UEBhMCRkkxEjAQBgNVBAMMCWluIGEgbmFtZTAQBgNVHSAECTAH
            MAUGAyoDBDAnBgNVHR8EIDAeMBygGqAYhhZodHRwOi8vZXhhbXBsZS5vcmcvY3Js
            MA4GBCoDBAkBAf8EAwQBAjAfBgNVHSMEGDAWgBTnFZi6hnHjlTMbKdToP07fe+1D
            oDAKBggqhkjOPQQDAwNIADBFAiBtQwYVCvB5erNLe+cHwoSMiwPcibj6ms4mPMjj
            FxPEDQIhAIPb7cmZeCuav1/Rm9BQl2TV4XpQ02NRNe0L7wyRNrLP
            -----END CERTIFICATE-----
            """;
    /** Signs itself, with SHA-1. */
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
    /** Signed by that one in the newer way. */
    private static final String PSS = """
            -----BEGIN CERTIFICATE-----
            MIICPjCCAXOgAwIBAgIBAzBBBgkqhkiG9w0BAQowNKAPMA0GCWCGSAFlAwQCAQUA
            oRwwGgYJKoZIhvcNAQEIMA0GCWCGSAFlAwQCAQUAogMCASAwDjEMMAoGA1UEAwwD
            cnNhMCAXDTI2MTIzMTEwMjYxMloYDzIwNTEwODIyMTAyNjEyWjAOMQwwCgYDVQQD
            DANwc3MwgZ8wDQYJKoZIhvcNAQEBBQADgY0AMIGJAoGBAMj8BVzFuRBvnVfuJ8Te
            Y+VM1fsUN0IyGENOdU2CY8uUPNkF7eRrK1l84Nq3dTbQXDgB6D7yWf9TO9jyR84y
            zKgRR7R9HO1ZQ6O0/UzJTmn6hq5EjFMD8o2xtIb0uKVQIjOoYbbcPYS7ORAwNAw2
            Ml+ys9adxViUowtVr7lMwclHAgMBAAGjQjBAMB0GA1UdDgQWBBQc08zYQ/giP+fG
            auDx5o1q68G5pjAfBgNVHSMEGDAWgBQc08zYQ/giP+fGauDx5o1q68G5pjBBBgkq
            hkiG9w0BAQowNKAPMA0GCWCGSAFlAwQCAQUAoRwwGgYJKoZIhvcNAQEIMA0GCWCG
            SAFlAwQCAQUAogMCASADgYEAoJF3+Z/xTLuy9Xj75pWJ8n6vhf9QoPr3LKIMkI8Z
            aWZ0RyDptX1vJStCMxmT0HCygZsYoUaAQ4wR27ozKEi7KXDMo2xzLDRhhuUL1278
            KDmq0wI91n3Plq5OfeM8YD75m7XYitBuPffXVM7ZOQ6NQQ2P9hack3XY5rS+Dw0L
            hEs=
            -----END CERTIFICATE-----
            """;

    interface Try {
        Object run() throws Exception;
    }

    private Main() {}

    static String plain(Object o) {
        if (o instanceof byte[] bytes) return Base64.getEncoder().encodeToString(bytes);
        if (o instanceof boolean[] bits) return Arrays.toString(bits);
        if (o instanceof Object[] all) return Arrays.toString(all);
        if (o instanceof Date date) return "" + date.getTime();
        return String.valueOf(o);
    }

    static void show(String what, Try it) {
        try {
            System.out.println(what + ": " + plain(it.run()));
        } catch (Exception e) {
            System.out.println(what + ": " + e);
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) System.out.println("  by " + cause);
        }
    }

    static X509Certificate read(String text) throws CertificateException {
        return (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(text.getBytes(StandardCharsets.US_ASCII)));
    }

    static String names(Collection<List<?>> all) {
        if (all == null) return "null";
        StringBuilder text = new StringBuilder();
        for (List<?> one : all) text.append(one.get(0)).append('=').append(plain(one.get(1))).append(' ');
        return text.toString();
    }

    static void all(String name, X509Certificate one) {
        System.out.println(name);
        show("class", () -> one.getType() + " " + (one instanceof X509Certificate) + " " + one.getVersion());
        show("number", one::getSerialNumber);
        show("from", () -> plain(one.getNotBefore()) + " " + plain(one.getNotAfter()));
        show("subject", one::getSubjectX500Principal);
        show("issuer", one::getIssuerX500Principal);
        show("older subject", () -> one.getSubjectDN().getName());
        show("older issuer", () -> one.getIssuerDN().getName());
        show("algorithm", () -> one.getSigAlgName() + " " + one.getSigAlgOID() + " " + plain(one.getSigAlgParams()));
        show("signature", one::getSignature);
        show("signed", () -> MessageDigest.getInstance("SHA-256").digest(one.getTBSCertificate()));
        show("encoded", () -> MessageDigest.getInstance("SHA-256").digest(one.getEncoded()));
        show("may sign", one::getBasicConstraints);
        show("usage", one::getKeyUsage);
        show("other usage", one::getExtendedKeyUsage);
        show("other names", () -> names(one.getSubjectAlternativeNames()));
        show("names of the issuer", () -> names(one.getIssuerAlternativeNames()));
        show("critical", () -> one.getCriticalExtensionOIDs() == null ? null : new TreeSet<>(one.getCriticalExtensionOIDs()));
        show("not critical", () -> one.getNonCriticalExtensionOIDs() == null ? null : new TreeSet<>(one.getNonCriticalExtensionOIDs()));
        show("unknown ones", one::hasUnsupportedCriticalExtension);
        for (String id : new String[] {"2.5.29.15", "2.5.29.17", "2.5.29.19", "1.2.3.4.9", "1.2.3", "2.5.29.14"}) show(id, () -> one.getExtensionValue(id));
        show("unique", () -> plain(one.getSubjectUniqueID()) + plain(one.getIssuerUniqueID()));
        show("too early", () -> {
            one.checkValidity(new Date(0));
            return "valid";
        });
        show("in time", () -> {
            one.checkValidity(new Date(1_800_000_000_000L));
            return "valid";
        });
        show("key", () -> {
            PublicKey key = one.getPublicKey();
            String text = key.getAlgorithm() + " " + key.getFormat() + " " + plain(key.getEncoded()) + " " + key.equals(read(PSS).getPublicKey());
            if (key instanceof RSAPublicKey rsa) return text + " " + rsa.getModulus() + " " + rsa.getPublicExponent() + " " + rsa.getParams();
            ECPublicKey ec = (ECPublicKey) key;
            ECParameterSpec curve = ec.getParams();
            return text + " " + ec.getW().getAffineX() + " " + ec.getW().getAffineY() + " " + curve.getOrder() + " " + curve.getCofactor() + " " + curve.getGenerator().getAffineX() + " " + curve.getCurve().getA() + " " + curve.getCurve().getB() + " " + curve.getCurve().getField().getFieldSize();
        });
        show("hash", one::hashCode);
    }

    static void verify(X509Certificate... all) {
        for (X509Certificate one : all) for (X509Certificate by : all) {
            show(one.getSerialNumber() + " by " + by.getSerialNumber(), () -> {
                one.verify(by.getPublicKey());
                return "yes";
            });
        }
        show("by nobody", () -> {
            all[0].verify(null);
            return "yes";
        });
        // Another byte of the signature, which is at the end.
        Random random = new Random(1);
        for (int i = 0; i < 40; i++) {
            int number = i % all.length;
            int back = 1 + random.nextInt(number < 2 ? 60 : 120);
            int bit = 1 << random.nextInt(8);
            show("damaged " + i, () -> {
                byte[] bytes = all[number].getEncoded();
                bytes[bytes.length - back] ^= bit;
                CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(bytes)).verify(all[number / 2 * 2].getPublicKey());
                return "yes";
            });
        }
    }

    static void files(X509Certificate one) {
        CertificateFactory[] factory = new CertificateFactory[1];
        for (String name : new String[] {"X.509", "x509", "X509", "PGP", ""}) show("factory " + name, () -> (factory[0] = CertificateFactory.getInstance(name)).getType());
        show("no factory", () -> CertificateFactory.getInstance(null));
        show("both ways", () -> {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bytes.write("some words before\n".getBytes());
            bytes.write(AUTHORITY.getBytes());
            bytes.write(LEAF.replace("\n", "\r\n").getBytes());
            List<String> found = new ArrayList<>();
            for (Certificate each : CertificateFactory.getInstance("X.509").generateCertificates(new ByteArrayInputStream(bytes.toByteArray()))) found.add(((X509Certificate) each).getSerialNumber().toString());
            return found;
        });
        show("one after the other", () -> {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            bytes.write(one.getEncoded());
            bytes.write(read(RSA).getEncoded());
            InputStream in = new ByteArrayInputStream(bytes.toByteArray());
            CertificateFactory x509 = CertificateFactory.getInstance("X.509");
            return x509.generateCertificate(in).equals(one) + " " + ((X509Certificate) x509.generateCertificate(in)).getSerialNumber() + " " + in.available();
        });
        show("nothing in it", () -> CertificateFactory.getInstance("X.509").generateCertificates(InputStream.nullInputStream()).size());
        show("nothing", () -> read(""));
        show("no stream", () -> CertificateFactory.getInstance("X.509").generateCertificate(null));
        show("other words", () -> read("these are other words"));
        show("cut", () -> read(LEAF.substring(0, 200)));
        show("not one", () -> read("-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n"));
        show("equal", () -> one.equals(read(LEAF)) + " " + one.equals(read(RSA)) + " " + one.equals("") + " " + (one.hashCode() == read(LEAF).hashCode()));
    }

    static void principals() {
        String[] all = {"CN=one", "cn=one, O = Two ,C=FI", "CN=\"a, b\"", "CN=a\\, b", "CN=a+OU=b", "CN=#0c0161", "1.2.3=x", "OID.2.5.4.3=y", "", "CN", "=x", "CN=a,", "CN=  a  b  ", "X=1", "CN=\\41\\62", "DC=org,EMAILADDRESS=a@b", "CN=\u017dofie", "T=t,ST=s,L=l,STREET=r,S=q,DNQ=d,SURNAME=n,GIVENNAME=g,INITIALS=i,GENERATION=e,UID=u"};
        for (String name : all) show("principal " + name, () -> {
            X500Principal one = new X500Principal(name);
            return one + " | " + one.getName() + " | " + one.getName(X500Principal.RFC1779) + " | " + one.getName(X500Principal.CANONICAL) + " | " + plain(one.getEncoded()) + " " + one.hashCode() + " " + one.equals(new X500Principal(one.getEncoded()));
        });
        show("same", () -> new X500Principal("CN=A  b,O=c").equals(new X500Principal("cn=a B, o=C")) + " " + new X500Principal("CN=a,O=c").equals(new X500Principal("O=c,CN=a")));
        show("with other names", () -> new X500Principal("CN=a,MINE=b", Map.of("MINE", "1.2.3.4")).getName("RFC2253", Map.of("1.2.3.4", "yours")));
        show("no name", () -> new X500Principal((String) null));
        show("no bytes", () -> new X500Principal((byte[]) null));
        show("other bytes", () -> new X500Principal(new byte[] {1, 2, 3}));
        show("other form", () -> new X500Principal("CN=a").getName("RFC1"));
        show("from a stream", () -> {
            InputStream in = new ByteArrayInputStream((new String(new X500Principal("CN=a").getEncoded(), StandardCharsets.ISO_8859_1) + "rest").getBytes(StandardCharsets.ISO_8859_1));
            return new X500Principal(in) + " " + new String(in.readAllBytes());
        });
    }

    private static BigInteger n(long value) {
        return BigInteger.valueOf(value);
    }

    /** One of the program. */
    private static final class Own extends Certificate {
        private static final long serialVersionUID = 1;

        Own() {
            super("own");
        }

        @Override
        public byte[] getEncoded() throws CertificateEncodingException {
            return new byte[] {1, 2};
        }

        @Override
        public void verify(PublicKey key) {}

        @Override
        public void verify(PublicKey key, String provider) {}

        @Override
        public String toString() {
            return "one of the program";
        }

        @Override
        public PublicKey getPublicKey() {
            return null;
        }
    }

    static void curves() {
        ECFieldFp field = new ECFieldFp(n(23));
        EllipticCurve curve = new EllipticCurve(field, n(1), n(2));
        ECPoint point = new ECPoint(n(1), n(1));
        ECField odd = () -> 3;
        show("point without x", () -> new ECPoint(null, n(1)));
        show("points", () -> new ECPoint(n(1000), n(77)).hashCode() + " " + ECPoint.POINT_INFINITY.getAffineX() + " " + ECPoint.POINT_INFINITY.hashCode() + " " + ECPoint.POINT_INFINITY.equals(point) + " " + point.equals(new ECPoint(n(1), n(1))));
        show("no field", () -> new ECFieldFp(null));
        show("small field", () -> new ECFieldFp(n(0)));
        show("field", () -> field.getFieldSize() + " " + field.getP() + " " + field.hashCode() + " " + field.equals(new ECFieldFp(n(23))));
        show("no curve", () -> new EllipticCurve(null, n(1), n(1)));
        show("too large", () -> new EllipticCurve(field, n(23), n(1)));
        show("negative", () -> new EllipticCurve(field, n(1), n(-1)));
        show("curve", () -> curve.hashCode() + " " + plain(curve.getSeed()) + " " + curve.equals(new EllipticCurve(field, n(1), n(2), new byte[] {1})));
        show("curve of another field", () -> new EllipticCurve(odd, n(100), n(-2)).getA());
        show("parameters", () -> new ECParameterSpec(curve, ECPoint.POINT_INFINITY, n(1), 1).getCofactor());
        show("parameters without a point", () -> new ECParameterSpec(curve, null, n(1), 1));
        show("no order", () -> new ECParameterSpec(curve, point, n(0), 1));
        show("no cofactor", () -> new ECParameterSpec(curve, point, n(1), 0));
        Own own = new Own();
        show("own", () -> own + " " + own.getType() + " " + own.hashCode() + " " + own.equals(new Own()) + " " + own.equals(""));
    }

    public static void main(String[] args) throws Exception {
        X509Certificate[] all = {read(AUTHORITY), read(LEAF), read(RSA), read(PSS)};
        String[] names = {"authority", "leaf", "rsa", "pss"};
        for (int i = 0; i < all.length; i++) all(names[i], all[i]);
        verify(all);
        files(all[1]);
        principals();
        curves();
    }
}
