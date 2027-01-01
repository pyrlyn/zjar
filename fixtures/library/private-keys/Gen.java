import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.ECGenParameterSpec;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Makes key stores with private keys, which `Main` reads from its JAR. They are new each time, since certificates end some day. */
public final class Gen {
    private static final char[] WORD = "changeit".toCharArray();
    private static final String SERVER = "1.3.6.1.5.5.7.3.1", CLIENT = "1.3.6.1.5.5.7.3.2";
    private static int serial = 1;

    private static byte[] der(int tag, byte[]... parts) {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] part : parts) all.writeBytes(part);
        int size = all.size();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        if (size >= 0x100) out.writeBytes(new byte[] {(byte) 0x82, (byte) (size >> 8)});
        else if (size >= 0x80) out.write(0x81);
        out.write(size);
        out.writeBytes(all.toByteArray());
        return out.toByteArray();
    }

    private static byte[] oid(String text) {
        String[] parts = text.split("\\.");
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        all.write(Integer.parseInt(parts[0]) * 40 + Integer.parseInt(parts[1]));
        for (int i = 2; i < parts.length; i++) {
            int value = Integer.parseInt(parts[i]), shift = 28;
            while (shift > 0 && value >> shift == 0) shift -= 7;
            for (; shift >= 0; shift -= 7) all.write(value >> shift & 0x7F | (shift > 0 ? 0x80 : 0));
        }
        return der(6, all.toByteArray());
    }

    private static byte[] name(String name) {
        return der(0x30, der(0x31, der(0x30, oid("2.5.4.3"), der(12, name.getBytes(StandardCharsets.UTF_8)))));
    }

    private static byte[] time(long days) {
        return der(23, DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'").withZone(ZoneOffset.UTC).format(Instant.now().plusSeconds(days * 86400)).getBytes(StandardCharsets.US_ASCII));
    }

    private static Certificate certificate(String subject, KeyPair key, String issuer, KeyPair by, long from, long to, String purpose) throws Exception {
        boolean isRsa = by.getPrivate().getAlgorithm().equals("RSA");
        byte[] algorithm = isRsa ? der(0x30, oid("1.2.840.113549.1.1.11"), der(5)) : der(0x30, oid("1.2.840.10045.4.3.2"));
        byte[] extension = purpose == null ? der(0x30, oid("2.5.29.19"), der(4, der(0x30, der(1, new byte[] {-1})))) : der(0x30, oid("2.5.29.37"), der(4, der(0x30, oid(purpose))));
        byte[] content = der(0x30, der(0xA0, der(2, new byte[] {2})), der(2, BigInteger.valueOf(serial++).toByteArray()), algorithm, name(issuer), der(0x30, time(from), time(to)), name(subject), key.getPublic().getEncoded(), der(0xA3, der(0x30, extension)));
        Signature signature = Signature.getInstance(isRsa ? "SHA256withRSA" : "SHA256withECDSA");
        signature.initSign(by.getPrivate());
        signature.update(content);
        return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(der(0x30, content, algorithm, der(3, new byte[1], signature.sign()))));
    }

    private static KeyPair pair(String kind) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance(kind.equals("RSA") ? "RSA" : "EC");
        if (kind.equals("RSA")) generator.initialize(2048);
        else generator.initialize(new ECGenParameterSpec(kind));
        return generator.generateKeyPair();
    }

    public static void main(String[] args) throws Exception {
        Path to = Path.of(args[0]);
        KeyPair authority = pair("secp256r1"), rsa = pair("RSA");
        Certificate above = certificate("Authority", authority, "Authority", authority, -10, 300, null);
        for (String type : new String[] {"JKS", "PKCS12"}) {
            KeyStore store = KeyStore.getInstance(type);
            store.load(null, null);
            store.setCertificateEntry("authority", above);
            // Those that TLS prefers are not the first.
            String[][] all = {{"early", "secp256r1", "1", "9", CLIENT}, {"late", "RSA", "-9", "-1", CLIENT}, {"server", "RSA", "-9", "9", SERVER}, {"Client", "RSA", "-9", "9", CLIENT}, {"p256", "secp256r1", "-9", "9", CLIENT}, {"p384", "secp384r1", "-9", "9", null}, {"p521", "secp521r1", "-9", "9", CLIENT}};
            for (String[] one : all) {
                KeyPair key = one[1].equals("RSA") ? rsa : pair(one[1]);
                store.setKeyEntry(one[0], key.getPrivate(), WORD, new Certificate[] {certificate(one[0], key, "Authority", authority, Long.parseLong(one[2]), Long.parseLong(one[3]), one[4]), above});
            }
            store.setKeyEntry("alone", rsa.getPrivate(), WORD, new Certificate[] {certificate("alone", rsa, "alone", rsa, -9, 9, null)});
            try (OutputStream out = Files.newOutputStream(to.resolve(type))) {
                store.store(out, WORD);
            }
        }
        for (String one : new String[] {"RSA", "secp256r1"}) Files.write(to.resolve(one + ".key"), pair(one).getPrivate().getEncoded());
    }
}
