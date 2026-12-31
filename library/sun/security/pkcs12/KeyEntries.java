package sun.security.pkcs12;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.UnrecoverableKeyException;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.security.auth.x500.X500Principal;
import sun.security.util.Der;

/** Reads the files of key stores: JKS and PKCS #12. The keys in them stay encrypted. */
public final class KeyEntries {
    /** One of a key store. A certificate that the owner trusts, or a key and its certificates, the own one first. */
    public static final class Entry {
        public final boolean isKey;
        public final Certificate[] chain;
        public final Date date;

        public Entry(boolean isKey, Certificate[] chain, Date date) {
            this.isKey = isKey;
            this.chain = chain;
            this.date = date;
        }
    }

    /** A key whose certificates are not known before the end of the file. */
    private record KeyOf(String name, String number, Entry entry) {}

    private static final int MAGIC = 0xFEEDFEED;
    private static final int KEY = 1;
    private static final int TRUSTED = 2;
    private static final int DIGEST = 20;
    private static final String DATA = "1.2.840.113549.1.7.1";
    private static final String ENCRYPTED = "1.2.840.113549.1.7.6";
    private static final String BAG = "1.2.840.113549.1.12.10.1.";
    private static final String NAME = "1.2.840.113549.1.9.20";
    private static final String NUMBER = "1.2.840.113549.1.9.21";
    private static final String TRUST = "2.16.840.1.113894.746875.1.1";

    private final Map<String, Entry> entries;
    private final char[] password;
    private int unnamed;
    /** Certificates of PKCS #12 by their number and by their name. */
    private final Map<String, X509Certificate> byNumber = new HashMap<>();
    private final Map<X500Principal, X509Certificate> bySubject = new HashMap<>();
    private final List<KeyOf> keys = new ArrayList<>();

    private KeyEntries(Map<String, Entry> entries, char[] password) {
        this.entries = entries;
        this.password = password;
    }

    /** What is in the file. As in Java, it can be of the other type too. The password can be null. */
    public static Map<String, Entry> read(byte[] all, boolean isOld, char[] password) throws IOException, CertificateException, NoSuchAlgorithmException {
        try {
            return readOne(all, isOld, password);
        } catch (IOException e) {
            if (e.getCause() instanceof UnrecoverableKeyException) throw e;
            try {
                return readOne(all, !isOld, password);
            } catch (IOException | CertificateException | NoSuchAlgorithmException other) {
                throw other.getCause() instanceof UnrecoverableKeyException ? (IOException) other : e;
            }
        }
    }

    private static Map<String, Entry> readOne(byte[] all, boolean isOld, char[] password) throws IOException, CertificateException, NoSuchAlgorithmException {
        KeyEntries reader = new KeyEntries(isOld ? new Hashtable<>() : new LinkedHashMap<>(), password);
        if (isOld) reader.readOld(all);
        else reader.readNew(all);
        return reader.entries;
    }

    private void readOld(byte[] all) throws IOException, CertificateException, NoSuchAlgorithmException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(all));
        int magic = in.readInt();
        int version = in.readInt();
        if (magic != MAGIC || version != 1 && version != 2) throw new IOException("Invalid keystore format");
        CertificateFactory factory = CertificateFactory.getInstance("X509");
        for (int left = in.readInt(); left > 0; left--) {
            int kind = in.readInt();
            if (kind != KEY && kind != TRUSTED) throw new IOException("Unrecognized keystore entry: " + kind);
            String name = in.readUTF();
            Date date = new Date(in.readLong());
            if (kind == KEY) part(in);
            List<Certificate> chain = new ArrayList<>();
            for (int count = kind == KEY ? in.readInt() : 1; count > 0; count--) {
                if (version == 2) {
                    String type = in.readUTF();
                    if (!type.equals("X.509") && !type.equals("X509")) factory = CertificateFactory.getInstance(type);
                }
                chain.add(factory.generateCertificate(new ByteArrayInputStream(part(in))));
            }
            entries.put(name, new Entry(kind == KEY, chain.toArray(new Certificate[0]), date));
        }
        if (password == null) return;
        int end = all.length - in.available();
        MessageDigest digest = MessageDigest.getInstance("SHA");
        for (char letter : password) {
            digest.update((byte) (letter >> 8));
            digest.update((byte) letter);
        }
        digest.update("Mighty Aphrodite".getBytes(StandardCharsets.UTF_8));
        digest.update(all, 0, end);
        byte[] own = digest.digest();
        if (in.available() < DIGEST) throw new EOFException();
        if (MessageDigest.isEqual(own, Arrays.copyOfRange(all, end, end + DIGEST))) return;
        throw new IOException("Keystore was tampered with, or password was incorrect", new UnrecoverableKeyException("Password verification failed"));
    }

    private static byte[] part(DataInputStream in) throws IOException {
        int size = in.readInt();
        if (size < 0) throw new IOException("Invalid keystore format");
        if (size > in.available()) throw new EOFException();
        return in.readNBytes(size);
    }

    private void readNew(byte[] all) throws IOException, CertificateException {
        checkStart(all);
        Der file = new Der(all);
        if (file.tag != Der.SEQUENCE) throw new IOException("toDerInputStream rejects tag type " + file.tag);
        if (file.next().number() != 3) throw new IOException("PKCS12 keystore not in version 3 format");
        Der content = file.next(Der.SEQUENCE);
        String type = content.next().object();
        if (!type.equals(DATA)) throw new IOException("public key protected PKCS12 not supported");
        byte[] safe = content.next().next().bytes();
        for (Der one : sequence(safe)) {
            String kind = one.next().object();
            Der value = one.next();
            if (kind.equals(DATA)) {
                bags(value.next().bytes());
            } else if (kind.equals(ENCRYPTED)) {
                Der encrypted = value.next(Der.SEQUENCE);
                if (password == null) continue;
                encrypted.next();
                Der what = encrypted.next(Der.SEQUENCE);
                what.next(Der.OBJECT);
                Der algorithm = what.next(Der.SEQUENCE);
                Der bytes = what.next();
                Secrets secrets;
                try {
                    secrets = new Secrets(algorithm);
                } catch (IOException e) {
                    throw new IOException("parseAlgParameters failed: " + e.getMessage(), e);
                }
                byte[] secret = bytes.tag == 0x80 ? bytes.content() : bytes.bytes();
                try {
                    try {
                        bags(secrets.decrypt(secret, password));
                    } catch (IOException | GeneralSecurityException e) {
                        // Some write an empty password as no letters, and some as the zero after them.
                        if (password.length > 0) throw e;
                        bags(secrets.decrypt(secret, new char[1]));
                    }
                } catch (IOException | GeneralSecurityException e) {
                    throw new IOException("keystore password was incorrect", new UnrecoverableKeyException("failed to decrypt safe contents entry: " + e));
                }
            } else {
                throw new IOException("public key protected PKCS12 not supported");
            }
        }
        if (password != null && file.hasMore()) checkMac(file.next(Der.SEQUENCE), safe);
        for (KeyOf key : keys) if (entries.get(key.name) == key.entry) entries.put(key.name, new Entry(true, chain(key.number), key.entry.date));
    }

    /** The tag and the length of the whole file, with the errors of Java. */
    private static void checkStart(byte[] all) throws IOException {
        if (all.length == 0 || (all[0] & 0x1F) == 0x1F) throw new IOException("Tag number over 30 is not supported");
        if (all.length == 1) throw new EOFException();
        int size = all[1] & 0xFF;
        int at = 2;
        if (size > 0x80) {
            int count = size & 0x7F;
            if (count > 4) throw new IOException("DerInputStream.getLength(): lengthTag=" + count + ", too big.");
            if (all.length < 2 + count) throw new EOFException();
            size = 0;
            while (count-- > 0) size = size << 8 | all[at++] & 0xFF;
        }
        if (size > all.length - at) throw new EOFException();
    }

    private static List<Der> sequence(byte[] bytes) throws IOException {
        Der all = new Der(bytes);
        if (all.tag != Der.SEQUENCE) throw new IOException("Not the correct tag");
        return all.parts(Der.SEQUENCE);
    }

    private void checkMac(Der mac, byte[] safe) throws IOException {
        Der info = mac.next(Der.SEQUENCE);
        String digest = info.next(Der.SEQUENCE).next().object();
        byte[] value = info.next().bytes();
        byte[] salt = mac.next().bytes();
        int rounds = mac.hasMore() ? mac.next().number() : 1;
        try {
            if (Secrets.isMac(digest, password, salt, rounds, safe, value) || password.length == 0 && Secrets.isMac(digest, new char[1], salt, rounds, safe, value)) return;
            throw new UnrecoverableKeyException("Failed PKCS12 integrity checking");
        } catch (IOException | GeneralSecurityException e) {
            throw new IOException("Integrity check failed: " + e, e);
        }
    }

    private void bags(byte[] bytes) throws IOException, CertificateException {
        for (Der bag : sequence(bytes)) {
            String kind = bag.next().object();
            Der value = bag.next().next();
            String name = null;
            String number = null;
            boolean isTrusted = false;
            if (bag.hasMore()) {
                for (Der attribute : bag.next(Der.SET).parts()) {
                    String id = attribute.next().object();
                    Der values = attribute.next(Der.SET);
                    if (id.equals(NAME)) name = new String(values.next(Der.BMP).content(), StandardCharsets.UTF_16BE);
                    else if (id.equals(NUMBER)) number = new String(values.next().bytes(), StandardCharsets.ISO_8859_1);
                    else if (id.equals(TRUST)) isTrusted = true;
                }
            }
            if (kind.equals(BAG + "3")) {
                String type = value.next().object();
                if (!type.equals("1.2.840.113549.1.9.22.1")) continue;
                add((X509Certificate) CertificateFactory.getInstance("X509").generateCertificate(new ByteArrayInputStream(value.next().next().bytes())), name, number, isTrusted);
            } else if (kind.equals(BAG + "2") || kind.equals(BAG + "5")) {
                // Java leaves out a key that is not encrypted, 1.
                if (name == null) name = String.valueOf(++unnamed);
                // As in Java, the first one without a number belongs to the first certificate without one.
                if (number == null) number = keys.isEmpty() ? "01" : null;
                KeyOf key = new KeyOf(name.toLowerCase(Locale.ENGLISH), number, new Entry(true, null, new Date(time(number))));
                keys.add(key);
                entries.put(key.name, key.entry);
            }
        }
    }

    private void add(X509Certificate one, String name, String number, boolean isTrusted) {
        if (isTrusted) {
            if (name == null) name = String.valueOf(++unnamed);
            entries.put(name.toLowerCase(Locale.ENGLISH), new Entry(false, new Certificate[] {one}, new Date()));
        }
        if (!isTrusted && number == null && !keys.isEmpty() && !byNumber.containsKey("01")) {
            number = "01";
        }
        if (number != null) byNumber.putIfAbsent(number, one);
        bySubject.putIfAbsent(one.getSubjectX500Principal(), one);
    }

    /** From the certificate with that number to the last one whose issuer is here. */
    private Certificate[] chain(String number) {
        List<Certificate> chain = new ArrayList<>();
        X509Certificate one = number == null ? null : byNumber.get(number);
        while (one != null && !chain.contains(one)) {
            chain.add(one);
            X500Principal issuer = one.getIssuerX500Principal();
            one = issuer.equals(one.getSubjectX500Principal()) ? null : bySubject.get(issuer);
        }
        return chain.isEmpty() ? null : chain.toArray(new Certificate[0]);
    }

    /** Java writes the time into the number of a key. */
    private static long time(String number) {
        if (number != null && number.startsWith("Time ")) {
            try {
                return Long.parseLong(number.substring(5));
            } catch (NumberFormatException e) {
                // Not by Java.
            }
        }
        return System.currentTimeMillis();
    }
}
