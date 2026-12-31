package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.security.DigestInputStream;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Random;

/** All digests over random bytes in random parts, and digests of our own. */
public class Main {
    interface F {
        Object f() throws Exception;
    }

    static String s(Object o) {
        return o instanceof byte[] ? Base64.getEncoder().encodeToString((byte[]) o) : String.valueOf(o);
    }

    static void p(String n, F f) {
        String r;
        try {
            r = s(f.f());
        } catch (Throwable e) {
            r = e.toString();
        }
        System.out.println(n + " " + r);
    }

    static class Own extends MessageDigest {
        int n;
        Own() {
            super("own");
        }
        protected void engineUpdate(byte b) {
            n += b;
        }
        protected void engineUpdate(byte[] b, int o, int l) {
            for (int i = 0; i < l; i++) n += b[o + i];
        }
        protected byte[] engineDigest() {
            return new byte[] {(byte) n, 1};
        }
        protected void engineReset() {
            n = 0;
        }
    }

    static class Copied extends Own implements Cloneable {
    }

    public static void main(String[] args) throws Exception {
        String[] names = {"MD2", "MD5", "SHA", "SHA-1", "SHA1", "sha-224", "SHA-256", "Sha-384", "SHA-512", "SHA-512/224", "SHA-512/256", "SHA3-224", "SHA3-256", "SHA3-384",
                "SHA3-512", "SHAKE128", "SHAKE256", "shake128-256", "2.16.840.1.101.3.4.2.11", "2.16.840.1.101.3.4.2.12"};
        for (String n : names) {
            MessageDigest m = MessageDigest.getInstance(n);
            p("m", () -> m + m.getAlgorithm() + m.getDigestLength());
            m.update((byte) 1);
            p("m", () -> m);
            p("m", () -> m.digest(new byte[80], 1, 5));
            p("m", () -> m);
            p("m", () -> m.digest(new byte[80], 1, 80));
            p("m", () -> m.digest(new byte[80], 1, 79));
            p("m", () -> m);
            p("m", () -> m.digest(null, 1, 1));
            p("m", () -> m.digest(new byte[80], -1, 70));
            p("m", () -> {
                m.update(null, 0, 1);
                return 1;
            });
            p("m", () -> {
                m.update(new byte[4], 1, 4);
                return 1;
            });
            p("m", () -> {
                m.update(new byte[4], -1, 4);
                return 1;
            });
            p("m", () -> {
                m.update(new byte[4], 1, -4);
                return 1;
            });
            p("m", () -> {
                m.update((ByteBuffer) null);
                return 1;
            });
            p("m", () -> {
                m.update((byte[]) null);
                return 1;
            });
            p("m", () -> m.digest(null));
            p("m", () -> {
                m.reset();
                return m;
            });
            p("m", () -> m.digest());
        }
        for (String n : new String[] {"", "x", "SHA224x", "SHA224", "SHA256", "SHA384", "SHA512", "SHA512/224", "SHA3", "SHA_1", "1.3.14.3.2.26", "2.16.840.1.101.3.4.2.1",
                "OID.2.16.840.1.101.3.4.2.1", "SHA-0", "MD4", "RIPEMD160", "OID.SHA", "2.16.840.1.101.3.4.2.10", "OID.2.16.840.1.101.3.4.2.12", "oid.1.3.14.3.2.26",
                null}) p("n " + n, () -> MessageDigest.getInstance(n).digest());
        for (int seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            String n = names[r.nextInt(names.length)];
            MessageDigest m = MessageDigest.getInstance(n);
            byte[] b = new byte[r.nextInt(r.nextInt(6) == 0 ? 2000 : 300)];
            r.nextBytes(b);
            p(seed + n, () -> m.digest(b));
            p(seed + n, () -> {
                for (int i = 0; i < b.length;) {
                    int c = Math.min(b.length - i, r.nextInt(200));
                    switch (r.nextInt(4)) {
                        case 0:
                            m.update(b[i]);
                            c = 1;
                            break;
                        case 1:
                            m.update(ByteBuffer.wrap(b, i, c));
                            break;
                        default:
                            m.update(b, i, c);
                    }
                    i += c;
                    if (r.nextInt(9) == 0) {
                        MessageDigest k = (MessageDigest) m.clone();
                        k.update((byte) 7);
                        p("clone", () -> k.digest());
                    }
                }
                byte[] d = new byte[80];
                int l = m.digest(d, 2, 70);
                return l + s(d);
            });
        }
        p("eq", () -> "" + MessageDigest.isEqual(new byte[3], new byte[3]) + MessageDigest.isEqual(new byte[3], new byte[2]) + MessageDigest.isEqual(new byte[0], new byte[2])
                + MessageDigest.isEqual(new byte[2], new byte[0]) + MessageDigest.isEqual(new byte[0], new byte[0]) + MessageDigest.isEqual(null, new byte[0])
                + MessageDigest.isEqual(null, null) + MessageDigest.isEqual(new byte[] {1, 2}, new byte[] {1, 3}));
        for (Own o : new Own[] {new Own(), new Copied()}) {
            p("own", () -> o.getDigestLength());
            p("own", () -> o.digest(new byte[] {1, 5}));
            p("own", () -> o.clone() == o);
            p("own", () -> o.digest(new byte[2], 0, 1));
            p("own", () -> o.digest(new byte[2], 1, 1));
            p("own", () -> {
                o.update(ByteBuffer.wrap(new byte[9], 1, 3));
                return o.digest(new byte[2], 0, 2);
            });
        }
        p("in", () -> {
            DigestInputStream i = new DigestInputStream(new ByteArrayInputStream("hello world".getBytes()), MessageDigest.getInstance("MD5"));
            int c = i.read();
            byte[] b = new byte[4];
            i.read(b);
            i.on(false);
            i.read();
            i.on(true);
            while (i.read(b, 1, 2) > 0) {
            }
            i.read();
            return i + s(i.getMessageDigest().digest()) + i;
        });
        p("out", () -> {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            DigestOutputStream i = new DigestOutputStream(o, MessageDigest.getInstance("SHA-256"));
            i.write(65);
            i.write("hello".getBytes());
            i.on(false);
            i.write(66);
            i.on(true);
            i.write("abc".getBytes(), 1, 2);
            return i + s(i.getMessageDigest().digest()) + i + o;
        });
    }
}
