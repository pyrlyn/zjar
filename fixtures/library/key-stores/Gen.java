import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.spec.ECGenParameterSpec;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

/**
 * Makes key stores and chains of certificates, which `Main` reads from its JAR.
 * They are new each time, since certificates end some day.
 */
public final class Gen {
    private static final long DAY = 86_400_000;
    private static final String SERVER = "1.3.6.1.5.5.7.3.1", CLIENT = "1.3.6.1.5.5.7.3.2", SIGNS_CODE = "1.3.6.1.5.5.7.3.3", ANY = "2.5.29.37.0";
    /** Six for P-256, then one each for P-384, 2048 bits and too few bits of RSA. */
    private static final KeyPair[] KEYS = new KeyPair[9];
    private static final int P384 = 6, RSA = 7, SHORT_RSA = 8;
    private static int serial = 1;

    /** A certificate that is not signed yet. */
    private static final class One implements Cloneable {
        String subject, issuer, digest = "SHA256";
        int key, by, version = 3;
        long from = -10, to = 300;
        Boolean authority;
        int most = -1;
        boolean isDamaged;
        List<byte[]> extensions = new ArrayList<>();
        byte[] signed;

        One(String subject, String issuer, int key, int by) {
            this.subject = subject;
            this.issuer = issuer;
            this.key = key;
            this.by = by;
        }

        One authority(int most) {
            authority = true;
            this.most = most;
            return this;
        }

        One days(long from, long to) {
            this.from = from;
            this.to = to;
            return this;
        }

        One with(String id, boolean critical, byte[] value) {
            extensions.add(critical ? der(0x30, oid(id), der(1, new byte[] {-1}), der(4, value)) : der(0x30, oid(id), der(4, value)));
            return this;
        }

        /** What the key is for, with the first bit first. */
        One usage(int bits) {
            return with("2.5.29.15", true, der(3, new byte[] {0, (byte) bits}));
        }

        One purposes(String... ids) {
            byte[][] all = new byte[ids.length][];
            for (int i = 0; i < all.length; i++) all[i] = oid(ids[i]);
            return with("2.5.29.37", false, der(0x30, all));
        }

        One names(String... names) {
            return with("2.5.29.17", subject.isEmpty(), der(0x30, general(names)));
        }

        One limits(boolean permitted, String... names) {
            byte[][] all = general(names);
            for (int i = 0; i < all.length; i++) all[i] = der(0x30, all[i]);
            return with("2.5.29.30", true, der(0x30, der(permitted ? 0xA0 : 0xA1, all)));
        }

        /** The numbers of its own key and of the one that signs it. */
        One keyNumbers(int own, int above) throws Exception {
            with("2.5.29.14", false, der(4, number(own)));
            return with("2.5.29.35", false, der(0x30, der(0x80, number(above))));
        }

        private static byte[] number(int key) throws Exception {
            return MessageDigest.getInstance("SHA-1").digest(KEYS[key].getPublic().getEncoded());
        }

        One damaged() {
            isDamaged = true;
            return this;
        }

        byte[] signed() throws Exception {
            if (signed != null) return signed;
            List<byte[]> all = new ArrayList<>(extensions);
            if (authority != null) {
                One basic = new One("", "", 0, 0).with("2.5.29.19", true, der(0x30, authority ? der(1, new byte[] {-1}) : new byte[0], most < 0 ? new byte[0] : integer(most)));
                all.add(basic.extensions.get(0));
            }
            boolean isRsa = KEYS[by].getPrivate().getAlgorithm().equals("RSA");
            byte[] algorithm = switch (digest + (isRsa ? "withRSA" : "withECDSA")) {
                case "SHA256withRSA" -> der(0x30, oid("1.2.840.113549.1.1.11"), der(5));
                case "MD5withRSA" -> der(0x30, oid("1.2.840.113549.1.1.4"), der(5));
                case "SHA256withECDSA" -> der(0x30, oid("1.2.840.10045.4.3.2"));
                default -> throw new IllegalArgumentException(digest);
            };
            long now = System.currentTimeMillis();
            byte[] content = der(0x30, version == 1 ? new byte[0] : der(0xA0, integer(version - 1)), integer(serial++), algorithm, name(issuer),
                    der(0x30, time(now + from * DAY), time(now + to * DAY)), name(subject), KEYS[key].getPublic().getEncoded(),
                    version < 3 || all.isEmpty() ? new byte[0] : der(0xA3, der(0x30, all.toArray(new byte[0][]))));
            Signature signature = Signature.getInstance(digest + (isRsa ? "withRSA" : "withECDSA"));
            signature.initSign(KEYS[by].getPrivate());
            signature.update(content);
            byte[] bytes = signature.sign();
            if (isDamaged) bytes[bytes.length - 3] ^= 4;
            signed = der(0x30, content, algorithm, der(3, new byte[1], bytes));
            return signed;
        }

        Certificate certificate() throws Exception {
            return CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(signed()));
        }
    }

    /** Whether sizes take more bytes than they need, which is no DER. */
    private static boolean isLong;

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        for (byte[] part : parts) all.writeBytes(part);
        return all.toByteArray();
    }

    private static byte[] der(int tag, byte[]... parts) {
        byte[] all = join(parts);
        int size = all.length;
        byte[] head = size < 0x80 ? new byte[] {(byte) tag, (byte) size} : size < 0x100 && !isLong ? new byte[] {(byte) tag, (byte) 0x81, (byte) size} : new byte[] {(byte) tag, (byte) 0x82, (byte) (size >> 8), (byte) size};
        return join(head, all);
    }

    private static byte[] integer(long value) {
        return der(2, BigInteger.valueOf(value).toByteArray());
    }

    private static byte[] oid(String text) {
        String[] parts = text.split("\\.");
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        all.write(Integer.parseInt(parts[0]) * 40 + Integer.parseInt(parts[1]));
        for (int i = 2; i < parts.length; i++) {
            long value = Long.parseLong(parts[i]);
            int shift = 56;
            while (shift > 0 && value >> shift == 0) shift -= 7;
            for (; shift >= 0; shift -= 7) all.write((int) (value >> shift & 0x7F) | (shift > 0 ? 0x80 : 0));
        }
        return der(6, all.toByteArray());
    }

    /** An organization and a name, or nothing. */
    private static byte[] name(String name) {
        if (name.isEmpty()) return der(0x30);
        return der(0x30, der(0x31, der(0x30, oid("2.5.4.10"), der(12, "Org".getBytes(StandardCharsets.UTF_8)))),
                der(0x31, der(0x30, oid("2.5.4.3"), der(12, name.getBytes(StandardCharsets.UTF_8)))));
    }

    private static byte[] time(long time) {
        SimpleDateFormat format = new SimpleDateFormat("yyMMddHHmmss'Z'");
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return der(23, format.format(new Date(time)).getBytes(StandardCharsets.US_ASCII));
    }

    /** Names with their kind before a colon. */
    private static byte[][] general(String... names) {
        byte[][] all = new byte[names.length][];
        for (int i = 0; i < all.length; i++) {
            String kind = names[i].substring(0, names[i].indexOf(':')), text = names[i].substring(kind.length() + 1);
            byte[] bytes = text.getBytes(StandardCharsets.US_ASCII);
            all[i] = switch (kind) {
                case "dns" -> der(0x82, bytes);
                case "mail" -> der(0x81, bytes);
                case "uri" -> der(0x86, bytes);
                case "dir" -> der(0xA4, name(text));
                case "ip" -> {
                    String[] parts = text.split("[./]");
                    byte[] address = new byte[parts.length];
                    for (int j = 0; j < address.length; j++) address[j] = (byte) Integer.parseInt(parts[j]);
                    yield der(0x87, address);
                }
                default -> throw new IllegalArgumentException(kind);
            };
        }
        return all;
    }

    private static One root() {
        return new One("Root", "Root", 0, 0).authority(-1);
    }

    private static One middle() {
        return new One("Middle", "Root", 1, 0).authority(-1);
    }

    private static One leaf() {
        return new One("Leaf", "Middle", 2, 1);
    }

    private static DataOutputStream chains;

    /** A case with the certificates that are trusted, and those that a server or client sends. */
    private static void chain(String what, List<One> trusted, One... sent) throws Exception {
        chains.writeBoolean(true);
        chains.writeUTF(what);
        for (List<One> all : List.of(trusted, Arrays.asList(sent))) {
            chains.writeInt(all.size());
            for (One one : all) {
                chains.writeInt(one.signed().length);
                chains.write(one.signed());
            }
        }
    }

    private static void chains() throws Exception {
        One root = root(), middle = middle(), leaf = leaf();
        List<One> trusted = List.of(root);
        chain("good", trusted, leaf, middle);
        chain("with the root", trusted, leaf, middle, root);
        chain("other order", trusted, leaf, root, middle);
        chain("twice", trusted, leaf, middle, middle);
        chain("no middle", trusted, leaf);
        chain("nobody trusted", List.of(), leaf, middle, root);
        chain("the middle trusted", List.of(middle), leaf, middle, root);
        chain("the leaf trusted", List.of(leaf), leaf, middle);
        chain("trusted itself, but old", List.of(leaf().days(-9, -1)), leaf().days(-9, -1), middle);
        One old = leaf().days(-9, -1);
        chain("the old leaf trusted", List.of(old), old, middle);
        chain("old", trusted, old, middle);
        chain("old middle", trusted, leaf, middle().days(-9, -1));
        chain("old root", List.of(root().days(-9, -1)), leaf, middle);
        chain("early", trusted, leaf().days(5, 9), middle);
        chain("early middle", trusted, leaf, middle().days(5, 9));
        chain("damaged", trusted, leaf().damaged(), middle);
        chain("damaged middle", trusted, leaf, middle().damaged());
        chain("damaged root", List.of(root().damaged()), leaf, middle);
        chain("other key", trusted, new One("Leaf", "Middle", 2, 3), middle);
        chain("no authority", trusted, leaf, new One("Middle", "Root", 1, 0));
        One none = middle();
        none.authority = false;
        chain("says no authority", trusted, leaf, none);
        chain("version 1", trusted, version(leaf(), 1), middle);
        chain("version 1 in the middle", trusted, leaf, version(middle(), 1));
        chain("root of version 1", List.of(version(root(), 1)), leaf, middle);
        chain("length 0", trusted, leaf, middle().authority(0));
        chain("length 0 above", List.of(root().authority(0)), leaf, middle);
        One second = new One("Second", "Middle", 3, 1).authority(-1);
        chain("three", trusted, new One("Leaf", "Second", 2, 3), second, middle);
        chain("three with length 0", trusted, new One("Leaf", "Second", 2, 3), second, middle().authority(0));
        chain("three with length 1", trusted, new One("Leaf", "Second", 2, 3), second, middle().authority(1));
        chain("signs nothing", trusted, leaf, middle().usage(0x80));
        chain("signs certificates", trusted, leaf, middle().usage(0x04));
        chain("no signatures", trusted, leaf().usage(0x20), middle);
        chain("signatures", trusted, leaf().usage(0x80), middle);
        chain("for servers", trusted, leaf().purposes(SERVER), middle);
        chain("for clients", trusted, leaf().purposes(CLIENT), middle);
        chain("for code", trusted, leaf().purposes(SIGNS_CODE), middle);
        chain("for all", trusted, leaf().purposes(SIGNS_CODE, ANY), middle);
        chain("middle for clients", trusted, leaf, middle().purposes(CLIENT));
        chain("old kind", trusted, leaf().with("2.16.840.1.113730.1.1", false, der(3, new byte[] {6, 0x40})), middle);
        chain("unknown extension", trusted, leaf().with("1.2.3.4", false, integer(1)), middle);
        chain("unknown and critical", trusted, leaf().with("1.2.3.4", true, integer(1)), middle);
        chain("unknown and critical in the middle", trusted, leaf, middle().with("1.2.3.4", true, integer(1)));
        chain("too few bits", trusted, new One("Leaf", "Middle", SHORT_RSA, 1), middle);
        chain("too few bits in the middle", trusted, new One("Leaf", "Middle", 2, SHORT_RSA), new One("Middle", "Root", SHORT_RSA, 0).authority(-1));
        One weak = new One("Leaf", "Middle", 2, RSA);
        weak.digest = "MD5";
        chain("weak digest", trusted, weak, new One("Middle", "Root", RSA, 0).authority(-1));
        chain("RSA", trusted, new One("Leaf", "Middle", 2, RSA), new One("Middle", "Root", RSA, 0).authority(-1));
        chain("P-384", List.of(new One("Root", "Root", P384, P384).authority(-1)), new One("Leaf", "Root", 2, P384));
        chain("numbers of keys", trusted, leaf().keyNumbers(2, 1), middle().keyNumbers(1, 0));
        chain("wrong numbers of keys", trusted, leaf().keyNumbers(2, 4), middle().keyNumbers(1, 0));
        chain("two in the middle", trusted, leaf, new One("Middle", "Root", 4, 0).authority(-1), middle);
        chain("crossed", trusted, leaf, middle, new One("Root", "Other", 0, 5).authority(-1));
        chain("no name", trusted, new One("", "Middle", 2, 1).names("dns:a.example"), middle);
        isLong = true;
        One wide = leaf();
        wide.signed();
        isLong = false;
        chain("long sizes", trusted, wide, middle);
        byte[] policy = der(0x30, der(0x30, oid("1.2.3.4")));
        chain("policy", trusted, leaf().with("2.5.29.32", true, policy), middle().with("2.5.29.32", true, policy));
        chain("no policy but needed", trusted, leaf, middle().with("2.5.29.36", true, der(0x30, der(0x80, new byte[1]))));

        String[][] names = {{"dns:www.example.com"}, {"dns:example.com"}, {"dns:a.org", "dns:b.example.com"}, {"mail:a@b.c"}, {"uri:http://www.example.com/x"}, {"ip:10.1.2.3"}, {}};
        String[][] limits = {{"dns:example.com"}, {"dns:.example.com"}, {"mail:b.c"}, {"uri:.example.com"}, {"ip:10.0.0.0/255.0.0.0"}, {"dir:Leaf"}};
        for (String[] limit : limits) {
            for (boolean permitted : new boolean[] {true, false}) {
                for (String[] name : names) {
                    chain(Arrays.toString(name) + (permitted ? " only " : " but not ") + Arrays.toString(limit), trusted, name.length == 0 ? leaf : leaf().names(name), middle().limits(permitted, limit));
                }
            }
        }
        chains.writeBoolean(false);
    }

    private static One version(One one, int version) {
        one.version = version;
        return one;
    }

    private static Path stores;

    private static KeyStore filled(String type) throws Exception {
        One root = root(), middle = middle(), leaf = leaf();
        KeyStore store = KeyStore.getInstance(type);
        store.load(null, null);
        store.setCertificateEntry("Root One", root.certificate());
        store.setKeyEntry("My Leaf", KEYS[2].getPrivate(), Main.WORD.toCharArray(), new Certificate[] {leaf.certificate(), middle.certificate(), root.certificate()});
        store.setCertificateEntry("two", new One("L\u00e4uf \u0416", "L\u00e4uf \u0416", 5, 5).authority(-1).certificate());
        store.setCertificateEntry("old", root().days(-9, -1).certificate());
        return store;
    }

    private static void save(KeyStore store, String name, String word) throws Exception {
        try (OutputStream out = Files.newOutputStream(stores.resolve(name))) {
            store.store(out, word.toCharArray());
        }
    }

    /** One of PKCS #12 with other algorithms. */
    private static void save(String name, String certificates, String keys, String check) throws Exception {
        String[][] settings = {{"certProtectionAlgorithm", certificates}, {"keyProtectionAlgorithm", keys}, {"macAlgorithm", check}};
        for (String[] one : settings) System.setProperty("keystore.pkcs12." + one[0], one[1]);
        for (String one : new String[] {"certPbeIterationCount", "keyPbeIterationCount", "macIterationCount"}) System.setProperty("keystore.pkcs12." + one, "50");
        save(filled("PKCS12"), name, Main.WORD);
    }

    /** The names of the classes that `Main` shares with this file. */
    private static final class Main {
        static final String WORD = "changeit";
    }

    public static void main(String[] args) throws Exception {
        for (int i = 0; i < KEYS.length; i++) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(i < RSA ? "EC" : "RSA");
            if (i < RSA) generator.initialize(new ECGenParameterSpec(i == P384 ? "secp384r1" : "secp256r1"));
            else generator.initialize(i == RSA ? 2048 : 1000);
            KEYS[i] = generator.generateKeyPair();
        }
        Path to = Path.of(args[0]);
        stores = Files.createDirectories(to.resolve("stores"));
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(to.resolve("chains")))) {
            chains = out;
            chains();
        }
        save(filled("JKS"), "jks", Main.WORD);
        String aes = "PBEWithHmacSHA256AndAES_256";
        save("aes", aes, aes, "HmacPBESHA256");
        save("aes-128", "PBEWithHmacSHA1AndAES_128", aes, "HmacPBESHA512");
        save("old", "PBEWithSHA1AndRC2_40", "PBEWithSHA1AndDESede", "HmacPBESHA1");
        save("des", "PBEWithSHA1AndDESede", "PBEWithSHA1AndDESede", "HmacPBESHA1");
        save("clear", "NONE", aes, "NONE");
        KeyStore empty = KeyStore.getInstance("JKS");
        empty.load(null, null);
        save(empty, "empty", Main.WORD);
    }
}
