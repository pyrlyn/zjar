package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.Key;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.AlgorithmParameterSpec;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/** Ciphers with RSA: what Java encrypted, what zjar encrypts, and what is said about mistakes. */
public final class Main {
    /** The name of a key, the public key and the private one, one after another. `Gen` wrote them. */
    private static final List<String> KEYS = lines("/keys.txt");
    private static final OAEPParameterSpec OWN = new OAEPParameterSpec("SHA-1", "MGF1", MGF1ParameterSpec.SHA384, new PSource.PSpecified(new byte[] {1, 2, 3}));
    private static final String[] PADDINGS = {"NoPadding", "PKCS1Padding", "OAEPPadding", "OAEPWithMD5AndMGF1Padding", "OAEPWithSHA1AndMGF1Padding", "OAEPWithSHA-1AndMGF1Padding", "OAEPWithSHA-224AndMGF1Padding", "OAEPWithSHA-256AndMGF1Padding", "OAEPWithSHA-384AndMGF1Padding", "OAEPWithSHA-512AndMGF1Padding", "OAEPWithSHA-512/224AndMGF1Padding", "OAEPWithSHA-512/256AndMGF1Padding"};

    interface Task {
        Object run() throws Exception;
    }

    /** Always gives the same numbers, so that the result is always the same. */
    static final class Numbers extends SecureRandom {
        private static final long serialVersionUID = 1;
        private int next;

        @Override
        public void nextBytes(byte[] bytes) {
            for (int i = 0; i < bytes.length; i++) bytes[i] = (byte) (next++ % 5 == 0 ? 0 : next);
        }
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

    private static PublicKey open(String name) throws Exception {
        return KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(HexFormat.of().parseHex(KEYS.get(KEYS.indexOf(name) + 1))));
    }

    private static PrivateKey secret(String name) throws Exception {
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(HexFormat.of().parseHex(KEYS.get(KEYS.indexOf(name) + 2))));
    }

    private static byte[] bytes(int count) {
        byte[] result = new byte[count];
        for (int i = 0; i < count; i++) result[i] = (byte) (i * 7 + 1);
        return result;
    }

    private static Cipher cipher(String padding, int mode, Key key, AlgorithmParameterSpec spec) throws Exception {
        Cipher cipher = Cipher.getInstance("RSA/ECB/" + padding);
        if (spec == null) cipher.init(mode, key, new Numbers());
        else cipher.init(mode, key, spec, new Numbers());
        return cipher;
    }

    /** Texts that Java encrypted: `Gen` wrote them. */
    private static void others() {
        for (String line : lines("/texts.txt")) {
            String[] parts = line.split(" ");
            boolean isOwn = parts[1].equals("own");
            show("from Java " + parts[0] + " " + parts[1] + " " + parts[2], () -> cipher(isOwn ? "OAEPPadding" : parts[1], Cipher.DECRYPT_MODE, secret(parts[0]), isOwn ? OWN : null).doFinal(HexFormat.of().parseHex(parts[3])));
        }
    }

    /** From one key of a pair to the other one, with all lengths near the limits. */
    private static void own() {
        for (int k = 0; k < KEYS.size(); k += 3) {
            String name = KEYS.get(k);
            int size = (Integer.parseInt(name.substring(3)) + 7) / 8;
            for (String padding : PADDINGS) {
                for (int length : new int[] {0, 1, 16, size - 42, size - 41, size - 11, size - 10, size, size + 1}) {
                    show(name + " " + padding + " " + length, () -> {
                        byte[] hidden = cipher(padding, Cipher.ENCRYPT_MODE, open(name), null).doFinal(bytes(length));
                        byte[] text = cipher(padding, Cipher.DECRYPT_MODE, secret(name), null).doFinal(hidden);
                        return HexFormat.of().formatHex(hidden) + " " + HexFormat.of().formatHex(text);
                    });
                }
            }
            show(name + " by the private key", () -> {
                byte[] hidden = cipher("PKCS1Padding", Cipher.ENCRYPT_MODE, secret(name), null).doFinal(bytes(9));
                return HexFormat.of().formatHex(hidden) + " " + HexFormat.of().formatHex(cipher("PKCS1Padding", Cipher.DECRYPT_MODE, open(name), null).doFinal(hidden));
            });
        }
    }

    private static void damaged() throws Exception {
        PrivateKey secret = secret("RSA1024");
        for (String padding : new String[] {"PKCS1Padding", "OAEPPadding", "OAEPWithSHA-256AndMGF1Padding"}) {
            // These are padded texts with a mistake, so it is known what is wrong with them.
            byte[] block = new byte[128];
            for (int first = 0; first < 4; first++) {
                block[1] = (byte) first;
                for (int i = 2; i < block.length; i++) block[i] = (byte) (first == 3 ? i | 1 : i == 60 ? 0 : i | 1);
                byte[] hidden = cipher("NoPadding", Cipher.ENCRYPT_MODE, open("RSA1024"), null).doFinal(block);
                show("damaged " + padding + " " + first, () -> cipher(padding, Cipher.DECRYPT_MODE, secret, null).doFinal(hidden));
            }
            show("short " + padding, () -> cipher(padding, Cipher.DECRYPT_MODE, secret, null).doFinal(new byte[127]));
            show("long " + padding, () -> cipher(padding, Cipher.DECRYPT_MODE, secret, null).doFinal(new byte[129]));
            byte[] all = new byte[128];
            java.util.Arrays.fill(all, (byte) -1);
            show("above the modulus " + padding, () -> cipher(padding, Cipher.DECRYPT_MODE, secret, null).doFinal(all));
        }
        show("another label", () -> cipher("OAEPPadding", Cipher.DECRYPT_MODE, secret, null).doFinal(cipher("OAEPPadding", Cipher.ENCRYPT_MODE, open("RSA1024"), OWN).doFinal(bytes(3))));
    }

    /** All ways to give data to it, and what is left after a mistake. */
    private static void ways() throws Exception {
        Cipher cipher = cipher("PKCS1Padding", Cipher.ENCRYPT_MODE, open("RSA1024"), null);
        show("names", () -> cipher.getAlgorithm() + " " + cipher.getBlockSize() + " " + cipher.getOutputSize(5) + " " + cipher.getIV() + " " + cipher.getParameters());
        show("update", () -> cipher.update(bytes(4)));
        show("update part", () -> cipher.update(bytes(9), 4, 5));
        show("end", () -> cipher.doFinal());
        byte[] place = new byte[140];
        show("place", () -> cipher.doFinal(bytes(9), 0, 9, place, 5) + " " + HexFormat.of().formatHex(place));
        show("small place", () -> cipher.doFinal(bytes(9), 0, 9, new byte[127], 0));
        show("buffer", () -> {
            ByteBuffer out = ByteBuffer.allocateDirect(200);
            return cipher.doFinal(ByteBuffer.wrap(bytes(7)), out) + " " + out.position();
        });
        show("too much", () -> cipher.doFinal(bytes(118)));
        show("after too much", () -> cipher.doFinal(bytes(1)));
        show("additional data", () -> {
            cipher.updateAAD(bytes(1));
            return "taken";
        });
        Cipher fresh = Cipher.getInstance("rsa");
        show("fresh", () -> fresh.getAlgorithm() + " " + fresh.getBlockSize());
        show("fresh update", () -> fresh.update(bytes(1)));
        show("fresh size", () -> fresh.getOutputSize(1));
        show("with parameters", () -> cipher("PKCS1Padding", Cipher.ENCRYPT_MODE, open("RSA1024"), new IvParameterSpec(new byte[16])));
        show("with OAEP parameters", () -> cipher("NoPadding", Cipher.ENCRYPT_MODE, open("RSA1024"), OWN));
        show("secret key", () -> cipher("PKCS1Padding", Cipher.ENCRYPT_MODE, new SecretKeySpec(new byte[16], "AES"), null));
        show("no key", () -> cipher("PKCS1Padding", Cipher.ENCRYPT_MODE, null, null));
        show("OAEP by the private key", () -> cipher("OAEPPadding", Cipher.ENCRYPT_MODE, secret("RSA1024"), null));
        show("OAEP too small", () -> cipher("OAEPWithSHA-512AndMGF1Padding", Cipher.ENCRYPT_MODE, open("RSA1024"), null));
        for (String name : new String[] {"RSA", "RSA/ECB", "RSA/CBC/PKCS1Padding", "RSA/None/PKCS1Padding", "RSA//PKCS1Padding", "RSA/ECB/PKCS5Padding", "RSA/ECB/OAEPWithSHA3-256AndMGF1Padding", "RSA/ECB/oaepwithsha-256andmgf1padding", " RSA / ECB / NoPadding "}) {
            show("get " + name, () -> Cipher.getInstance(name).getAlgorithm());
        }
        show("provider", () -> Cipher.getInstance("RSA/ECB/PKCS1Padding", "SunJCE").getAlgorithm());
        show("other provider", () -> Cipher.getInstance("RSA/ECB/PKCS1Padding", "SunRsaSign").getAlgorithm());
    }

    /** Keys as text. */
    private static void wrapped() throws Exception {
        Key[] keys = {new SecretKeySpec(bytes(16), "AES"), open("RSA512"), secret("RSA512")};
        int[] types = {Cipher.SECRET_KEY, Cipher.PUBLIC_KEY, Cipher.PRIVATE_KEY};
        for (String padding : new String[] {"PKCS1Padding", "OAEPPadding", "OAEPWithSHA-256AndMGF1Padding"}) {
            for (int i = 0; i < keys.length; i++) {
                Key key = keys[i];
                int type = types[i];
                show("wrap " + padding + " " + key.getAlgorithm() + " " + type, () -> {
                    byte[] hidden = cipher(padding, Cipher.WRAP_MODE, open("RSA2048"), null).wrap(key);
                    Key back = cipher(padding, Cipher.UNWRAP_MODE, secret("RSA2048"), null).unwrap(hidden, key.getAlgorithm(), type);
                    return hidden.length + " " + back.equals(key) + " " + back.getAlgorithm();
                });
            }
        }
        show("unwrap damaged", () -> cipher("OAEPPadding", Cipher.UNWRAP_MODE, secret("RSA1024"), null).unwrap(new byte[128], "AES", Cipher.SECRET_KEY));
        show("unwrap something else", () -> cipher("PKCS1Padding", Cipher.UNWRAP_MODE, secret("RSA1024"), null).unwrap(cipher("PKCS1Padding", Cipher.ENCRYPT_MODE, open("RSA1024"), null).doFinal(bytes(9)), "RSA", Cipher.PUBLIC_KEY));
        show("public key with AES", () -> {
            Cipher cipher = Cipher.getInstance("AES/ECB/PKCS5Padding");
            cipher.init(Cipher.WRAP_MODE, keys[0]);
            byte[] hidden = cipher.wrap(keys[1]);
            cipher.init(Cipher.UNWRAP_MODE, keys[0]);
            return cipher.unwrap(hidden, "RSA", Cipher.PUBLIC_KEY).equals(keys[1]);
        });
    }

    private static void parameters() {
        for (OAEPParameterSpec spec : new OAEPParameterSpec[] {OAEPParameterSpec.DEFAULT, OWN, new OAEPParameterSpec("SHA-512/256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)}) {
            show("parameters " + spec.getDigestAlgorithm(), () -> {
                AlgorithmParameters parameters = AlgorithmParameters.getInstance("OAEP");
                parameters.init(spec);
                AlgorithmParameters back = AlgorithmParameters.getInstance("OAEP");
                back.init(parameters.getEncoded());
                OAEPParameterSpec read = back.getParameterSpec(OAEPParameterSpec.class);
                return HexFormat.of().formatHex(parameters.getEncoded()) + " " + read.getDigestAlgorithm() + " " + read.getMGFAlgorithm() + " " + ((MGF1ParameterSpec) read.getMGFParameters()).getDigestAlgorithm() + " " + HexFormat.of().formatHex(((PSource.PSpecified) read.getPSource()).getValue()) + " " + back.toString().replace("\n", "|");
            });
            show("cipher with " + spec.getDigestAlgorithm(), () -> cipher("OAEPPadding", Cipher.ENCRYPT_MODE, open("RSA2048"), spec).getParameters().getEncoded());
        }
        show("digest that does not fit", () -> cipher("OAEPWithSHA-256AndMGF1Padding", Cipher.ENCRYPT_MODE, open("RSA1024"), OWN));
        show("other mask", () -> cipher("OAEPPadding", Cipher.ENCRYPT_MODE, open("RSA1024"), new OAEPParameterSpec("SHA-1", "MGF2", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)));
        show("damaged parameters", () -> {
            AlgorithmParameters.getInstance("OAEP").init(new byte[] {0x30, 1, 0});
            return "taken";
        });
    }

    public static void main(String[] args) throws Exception {
        others();
        own();
        damaged();
        ways();
        wrapped();
        parameters();
    }
}
