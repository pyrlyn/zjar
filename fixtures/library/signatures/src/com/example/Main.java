package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.security.interfaces.ECKey;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.PSSParameterSpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;

/** Signatures of RSA and EC: those that Java made, those of zjar, and what is said about mistakes. */
public final class Main {
    /** The name of a key, the public key and the private one, one after another. `Gen` wrote them. */
    private static final List<String> KEYS = lines("/keys.txt");
    private static final String[] DIGESTS = {"NONE", "MD2", "MD5", "SHA1", "SHA224", "SHA256", "SHA384", "SHA512", "SHA512/224", "SHA512/256", "SHA3-224", "SHA3-256", "SHA3-384", "SHA3-512"};

    interface Task {
        Object run() throws Exception;
    }

    private static void show(String name, Task task) {
        String text;
        try {
            Object result = task.run();
            text = result instanceof byte[] bytes ? HexFormat.of().formatHex(bytes) : String.valueOf(result);
        } catch (Exception e) {
            text = e.toString();
            for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) text += " <- " + cause;
        }
        System.out.println(name + ": " + text);
    }

    private static List<String> lines(String file) {
        try (InputStream in = Main.class.getResourceAsStream(file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static KeyFactory factory(String name) throws Exception {
        return KeyFactory.getInstance(name.startsWith("RSA") ? "RSA" : "EC");
    }

    private static PublicKey open(String name) throws Exception {
        return factory(name).generatePublic(new X509EncodedKeySpec(HexFormat.of().parseHex(KEYS.get(KEYS.indexOf(name) + 1))));
    }

    private static PrivateKey secret(String name) throws Exception {
        return factory(name).generatePrivate(new PKCS8EncodedKeySpec(HexFormat.of().parseHex(KEYS.get(KEYS.indexOf(name) + 2))));
    }

    private static byte[] bytes(int count) {
        byte[] result = new byte[count];
        for (int i = 0; i < count; i++) result[i] = (byte) (i * 7 + 1);
        return result;
    }

    private static byte[] sign(Signature signature, PrivateKey key, byte[] text) throws Exception {
        signature.initSign(key);
        signature.update(text);
        return signature.sign();
    }

    private static boolean verify(Signature signature, PublicKey key, byte[] text, byte[] sign) throws Exception {
        signature.initVerify(key);
        signature.update(text);
        return signature.verify(sign);
    }

    /** Signatures that this program makes, and which it must take and must not take after a change. */
    private static void own() {
        for (int i = 0; i < KEYS.size(); i += 3) {
            String name = KEYS.get(i);
            boolean isRsa = name.startsWith("RSA");
            for (String digest : DIGESTS) {
                for (String end : isRsa ? new String[] {"withRSA"} : new String[] {"withECDSA", "withECDSAinP1363Format"}) {
                    String algorithm = digest + end;
                    show(name + " " + algorithm, () -> {
                        byte[] text = bytes(20);
                        Signature signature = Signature.getInstance(algorithm);
                        byte[] sign = sign(signature, secret(name), text);
                        String result = verify(signature, open(name), text, sign) + " ";
                        text[3] ^= 1;
                        result += verify(signature, open(name), text, sign) + " ";
                        text[3] ^= 1;
                        sign[sign.length - 1] ^= 1;
                        result += verify(signature, open(name), text, sign);
                        sign[sign.length - 1] ^= 1;
                        // RSA always gives the same bytes. Those of ECDSA are other ones each time.
                        if (isRsa) return result + " " + HexFormat.of().formatHex(sign);
                        return result + (end.length() > 9 ? " " + sign.length : "") + " " + Arrays.equals(sign, sign(signature, secret(name), text));
                    });
                }
            }
        }
    }

    /** Signatures that Java made: `Gen` wrote them. */
    private static void others() {
        for (String line : lines("/signatures.txt")) {
            String[] parts = line.split(" ");
            byte[] text = parts[0].getBytes(StandardCharsets.UTF_8);
            byte[] sign = HexFormat.of().parseHex(parts[2]);
            show("from Java " + parts[0] + " " + parts[1], () -> {
                Signature signature = Signature.getInstance(parts[1]);
                if (parts.length > 3) {
                    int salt = Integer.parseInt(parts[4]);
                    signature.setParameter(new PSSParameterSpec(parts[3], "MGF1", new MGF1ParameterSpec(parts[5]), salt, 1));
                }
                boolean isTrue = verify(signature, open(parts[0]), text, sign);
                text[0]++;
                return isTrue + " " + verify(signature, open(parts[0]), text, sign);
            });
        }
    }

    private static void pss() throws Exception {
        PublicKey open = open("RSA1024");
        PrivateKey secret = secret("RSA1024");
        for (String digest : new String[] {"SHA-1", "SHA-224", "SHA-256", "SHA-384", "SHA-512", "SHA-512/224", "SHA-512/256", "SHA3-256", "MD5", "x"}) {
            for (int salt : new int[] {0, 20, 62, 63, 94, 95}) {
                show("PSS " + digest + " " + salt, () -> {
                    Signature signature = Signature.getInstance("RSASSA-PSS");
                    signature.setParameter(new PSSParameterSpec(digest, "MGF1", MGF1ParameterSpec.SHA256, salt, 1));
                    byte[] sign = sign(signature, secret, bytes(40));
                    boolean isTrue = verify(signature, open, bytes(40), sign);
                    AlgorithmParameters parameters = signature.getParameters();
                    return isTrue + " " + verify(signature, open, bytes(41), sign) + " " + HexFormat.of().formatHex(parameters.getEncoded()) + " " + parameters.getParameterSpec(PSSParameterSpec.class);
                });
            }
        }
        // Without a salt it is always the same.
        show("PSS bytes", () -> {
            Signature signature = Signature.getInstance("RSASSA-PSS");
            signature.setParameter(new PSSParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, 0, 1));
            return sign(signature, secret, bytes(5));
        });
        show("PSS without parameters", () -> sign(Signature.getInstance("RSASSA-PSS"), secret, bytes(5)));
        show("PSS other parameters", () -> {
            Signature.getInstance("RSASSA-PSS").setParameter(new MGF1ParameterSpec("SHA-1"));
            return "taken";
        });
        show("PSS trailer", () -> {
            Signature.getInstance("RSASSA-PSS").setParameter(new PSSParameterSpec("SHA-1", "MGF1", MGF1ParameterSpec.SHA1, 20, 2));
            return "taken";
        });
        show("PSS while it works", () -> {
            Signature signature = Signature.getInstance("RSASSA-PSS");
            signature.setParameter(PSSParameterSpec.DEFAULT);
            signature.initSign(secret);
            signature.update((byte) 1);
            try {
                signature.setParameter(PSSParameterSpec.DEFAULT);
            } catch (InvalidAlgorithmParameterException e) {
                return e;
            }
            return "taken";
        });
    }

    /** All ways to give data to it and to get the signature. */
    private static void ways() throws Exception {
        PublicKey open = open("RSA1024");
        PrivateKey secret = secret("RSA1024");
        byte[] text = bytes(300);
        Signature signature = Signature.getInstance("SHA256withRSA");
        byte[] once = sign(signature, secret, text);
        for (byte b : text) signature.update(b);
        show("bytes", () -> Arrays.equals(once, signature.sign()));
        signature.update(text, 0, 100);
        signature.update(ByteBuffer.wrap(text, 100, 50));
        ByteBuffer direct = ByteBuffer.allocateDirect(150);
        direct.put(text, 150, 150).flip();
        signature.update(direct);
        show("parts", () -> Arrays.equals(once, signature.sign()) + " " + direct.remaining());
        byte[] place = new byte[200];
        signature.update(text);
        show("place", () -> signature.sign(place, 10, 190) + " " + Arrays.equals(once, 0, 128, place, 10, 138));
        show("small place", () -> signature.sign(place, 10, 100));
        show("outside", () -> signature.sign(place, 150, 100));
        signature.initVerify(open);
        signature.update(text);
        show("verify place", () -> signature.verify(place, 10, 128));
        show("verify outside", () -> signature.verify(place, 100, 128));
        show("verify nothing", () -> signature.verify(once));
        show("text", () -> signature + " " + signature.getAlgorithm());

        // A copy goes its own way.
        Signature first = Signature.getInstance("SHA512withECDSA");
        show("copy", () -> first.clone() == first);
    }

    private static void mistakes() throws Exception {
        PublicKey open = open("RSA1024");
        PrivateKey secret = secret("RSA1024");
        for (String name : new String[] {"SHA256", "RSA", "nope", "", "SHA4withRSA", "SHA256withDSB", "sha256WITHrsa", "1.2.840.113549.1.1.11", "OID.1.2.840.10045.4.3.2", "1.2.3"}) {
            show("name " + name, () -> Signature.getInstance(name).getAlgorithm());
        }
        for (String provider : new String[] {"SunRsaSign", "SunEC", "SUN", "nope", "", null}) show("provider " + provider, () -> Signature.getInstance("SHA256withRSA", provider).getAlgorithm());
        for (String name : new String[] {"SHA256withRSA", "NONEwithRSA", "SHA256withECDSA", "NONEwithECDSA", "SHA256withECDSAinP1363Format"}) {
            boolean isRsa = name.endsWith("RSA");
            show(name + " nothing", () -> Signature.getInstance(name).sign());
            show(name + " nothing to check", () -> Signature.getInstance(name).verify(bytes(5)));
            show(name + " no update", () -> {
                Signature.getInstance(name).update((byte) 1);
                return "taken";
            });
            show(name + " no key", () -> {
                Signature.getInstance(name).initSign(null);
                return "taken";
            });
            show(name + " other key", () -> {
                Signature.getInstance(name).initVerify(open(isRsa ? "secp256r1" : "RSA1024"));
                return "taken";
            });
            for (int size : new int[] {0, 1, 64, 127, 128, 129}) {
                show(name + " signature of " + size, () -> verify(Signature.getInstance(name), open(isRsa ? "RSA1024" : "secp256r1"), bytes(3), bytes(size)));
            }
            show(name + " signature null", () -> verify(Signature.getInstance(name), open(isRsa ? "RSA1024" : "secp256r1"), bytes(3), null));
            show(name + " much data", () -> sign(Signature.getInstance(name), secret(isRsa ? "RSA1024" : "secp256r1"), bytes(118)).length > 60);
        }
        // The key is too short for the digest, but the object keeps it.
        Signature small = Signature.getInstance("SHA512withRSA");
        show("short key", () -> {
            small.initSign(secret("RSA512"));
            return "taken";
        });
        show("short key signs", small::sign);
        // Too much data for RSA stays too much until the next key.
        Signature plain = Signature.getInstance("NONEwithRSA");
        show("too much", () -> sign(plain, secret, bytes(118)));
        plain.update((byte) 1);
        show("after too much", plain::sign);
        show("again", () -> verify(plain, open, bytes(9), sign(plain, secret, bytes(9))));
        show("parameters", () -> {
            Signature.getInstance("SHA256withRSA").setParameter(PSSParameterSpec.DEFAULT);
            return "taken";
        });
        // Values of ECDSA that no signature can have, and other forms of a good one.
        Signature curve = Signature.getInstance("SHA256withECDSA");
        PublicKey point = open("secp256r1");
        BigInteger order = ((ECKey) point).getParams().getOrder();
        String[] forms = {"3006020100020100", "3006020101020100", "3006020101020101", "30060201ff020101", "3007020101020200ff", "300702010102020001", "30080201010201010500", "3006020101020101" + "00", "30800201010201010000", "308106020101020101", "300302010100", "3106020101020101", "30", "00",
            "302602010102210" + "0" + order.toString(16), "3026022100" + order.toString(16) + "020101"};
        for (String form : forms) show("form " + form, () -> verify(curve, point, bytes(3), HexFormat.of().parseHex(form)));
    }

    /** A signature of the program itself. */
    static final class Sum extends Signature {
        private int sum;

        Sum() {
            super("sum");
        }

        @Override
        protected void engineInitVerify(PublicKey key) {
            sum = 0;
        }

        @Override
        protected void engineInitSign(PrivateKey key) {
            sum = 0;
        }

        @Override
        protected void engineUpdate(byte b) {
            sum += b;
        }

        @Override
        protected void engineUpdate(byte[] b, int off, int len) {
            for (int i = off; i < off + len; i++) sum += b[i];
        }

        @Override
        protected byte[] engineSign() {
            return new byte[] {(byte) sum};
        }

        @Override
        protected boolean engineVerify(byte[] sign) throws SignatureException {
            if (sign.length != 1) throw new SignatureException("size " + sign.length);
            return sign[0] == (byte) sum;
        }

        @Override
        @Deprecated
        protected void engineSetParameter(String name, Object value) {
            sum = (Integer) value;
        }

        @Override
        @Deprecated
        protected Object engineGetParameter(String name) {
            return name + sum;
        }
    }

    private static void program() throws Exception {
        Sum sum = new Sum();
        sum.initSign(null);
        sum.update(bytes(10));
        sum.update(ByteBuffer.wrap(bytes(3)));
        byte[] sign = sum.sign();
        show("own", () -> sign);
        show("own text", sum::toString);
        sum.initVerify((PublicKey) null);
        sum.update(bytes(13));
        show("own check", () -> sum.verify(sign));
        show("own size", () -> sum.verify(bytes(2)));
        show("own provider", () -> sum.verify(bytes(20), 3, 4));
    }

    public static void main(String[] args) throws Exception {
        own();
        others();
        pss();
        ways();
        mistakes();
        program();
    }
}
