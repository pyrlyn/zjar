package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.Key;
import java.security.MessageDigest;
import java.security.spec.AlgorithmParameterSpec;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Random;
import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** AES in all modes that zjar has: bytes, arrays, buffers, streams, keys, and what is said about mistakes. */
public final class Main {
    private static final String[] MODES = {
        "AES/ECB/PKCS5Padding", "AES/ECB/NoPadding", "AES/CBC/PKCS5Padding", "AES/CBC/NoPadding", "AES/CTR/NoPadding", "AES/GCM/NoPadding",
    };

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
        // Objects without a text of their own have a number that is new each time.
        System.out.println(name + ": " + text.replaceAll("Spec@[0-9a-f]+", "Spec"));
    }

    private static byte[] bytes(int count) {
        byte[] result = new byte[count];
        for (int i = 0; i < count; i++) result[i] = (byte) (i * 7 + 1);
        return result;
    }

    private static byte[] hex(String text) {
        return HexFormat.of().parseHex(text);
    }

    private static SecretKey key(int size) {
        return new SecretKeySpec(bytes(size), "AES");
    }

    private static AlgorithmParameterSpec spec(String mode, int number) {
        byte[] first = bytes(mode.contains("GCM") ? 12 : 16);
        first[0] = (byte) number;
        return mode.contains("ECB") ? null : mode.contains("GCM") ? new GCMParameterSpec(128, first) : new IvParameterSpec(first);
    }

    private static Cipher cipher(String mode, int what) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance(mode);
        cipher.init(what, key(16), spec(mode, 1));
        return cipher;
    }

    public static void main(String[] args) throws Exception {
        known();
        sizes();
        names();
        beginnings();
        galois();
        parameters();
        buffers();
        keys();
        streams();
        for (int seed = 0; seed < 400; seed++) sequence(seed);
    }

    /** Examples of FIPS 197, NIST SP 800-38A and the specification of GCM. */
    private static void known() {
        show("FIPS 197 C.1", () -> {
            Cipher cipher = Cipher.getInstance("AES/ECB/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(hex("000102030405060708090a0b0c0d0e0f"), "AES"));
            return HexFormat.of().formatHex(cipher.doFinal(hex("00112233445566778899aabbccddeeff"))).equals("69c4e0d86a7b0430d8cdb78070b4c55a");
        });
        show("SP 800-38A F.5.1", () -> {
            Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(hex("2b7e151628aed2a6abf7158809cf4f3c"), "AES"), new IvParameterSpec(hex("f0f1f2f3f4f5f6f7f8f9fafbfcfdfeff")));
            return HexFormat.of().formatHex(cipher.doFinal(hex("6bc1bee22e409f96e93d7e117393172a"))).equals("874d6191b620e3261bef6864990db6ce");
        });
        show("GCM 4", () -> {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(hex("feffe9928665731c6d6a8f9467308308"), "AES"), new GCMParameterSpec(128, hex("cafebabefacedbaddecaf888")));
            cipher.updateAAD(hex("feedfacedeadbeeffeedfacedeadbeefabaddad2"));
            byte[] result = cipher.doFinal(hex("d9313225f88406e5a55909c5aff5269a86a7a9531534f7da2e4c303d8a318a721c3c0c95956809532fcf0e2449a6b525b16aedf5aa0de657ba637b39"));
            return HexFormat.of().formatHex(result, result.length - 16, result.length).equals("5bc94fbc3221a5db94fae95ae7121a47");
        });
        show("the counter overflows", () -> {
            Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(16), new IvParameterSpec(hex("fffffffffffffffffffffffffffffffe")));
            return cipher.doFinal(new byte[70]);
        });
    }

    private static void sizes() throws Exception {
        for (String mode : MODES) {
            for (int size : new int[] {16, 24, 32}) {
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                int same = 0;
                for (int count = 0; count < 300; count += mode.endsWith("B/NoPadding") || mode.endsWith("C/NoPadding") ? 16 : 7) {
                    Cipher cipher = Cipher.getInstance(mode);
                    cipher.init(Cipher.ENCRYPT_MODE, key(size), spec(mode, count));
                    byte[] secret = cipher.doFinal(bytes(count));
                    digest.update(secret);
                    cipher.init(Cipher.DECRYPT_MODE, key(size), spec(mode, count));
                    if (Arrays.equals(cipher.doFinal(secret), bytes(count))) same++;
                }
                System.out.println(mode + " " + size + " " + same + " " + HexFormat.of().formatHex(digest.digest()));
            }
            show(mode + " in long parts", () -> {
                Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                for (int i = 0; i < 40; i++) {
                    byte[] part = cipher.update(bytes(4096 * 5));
                    if (part != null) digest.update(part);
                }
                digest.update(cipher.doFinal());
                return digest.digest();
            });
        }
    }

    private static void names() {
        String names = "AES aes/gcm/nopadding AES/ECB/NOPADDING AES_128/CBC/NoPadding AES_256/GCM/NoPadding AES_256/ECB/NoPadding 2.16.840.1.101.3.4.1.2 OID.2.16.840.1.101.3.4.1.42 "
            + "AES//NoPadding AES/ECB AES/CBC/ / // AES_129/ECB/NoPadding AES/CBC/PKCS1Padding AES/GCM/PKCS5Padding AES/CTR/PKCS5Padding AES/XYZ/NoPadding nothing";
        for (String name : names.split(" ")) {
            show(name, () -> {
                Cipher cipher = Cipher.getInstance(name);
                cipher.init(Cipher.ENCRYPT_MODE, key(name.contains("256") || name.endsWith("42") ? 32 : 16));
                return cipher.getAlgorithm() + " " + cipher.getBlockSize() + " " + cipher.getOutputSize(3) + " " + cipher;
            });
        }
        show("no name", () -> Cipher.getInstance(null));
        show("the provider", () -> Cipher.getInstance("AES", "SunJCE").getAlgorithm());
        show("another provider", () -> Cipher.getInstance("AES", "Another"));
        show("the longest key", () -> Cipher.getMaxAllowedKeyLength("AES") + " " + Cipher.getMaxAllowedParameterSpec("AES"));
    }

    private static void beginnings() {
        for (String mode : MODES) {
            show(mode + " before init", () -> Cipher.getInstance(mode).update(bytes(3)));
            show(mode + " with a random beginning", () -> {
                Cipher cipher = Cipher.getInstance(mode);
                cipher.init(Cipher.ENCRYPT_MODE, key(16));
                byte[] first = cipher.getIV();
                if (first == null) return cipher.getParameters();
                byte[] secret = cipher.doFinal(bytes(32));
                AlgorithmParameters parameters = cipher.getParameters();
                cipher.init(Cipher.DECRYPT_MODE, key(16), parameters);
                return first.length + " " + parameters.getAlgorithm() + " " + Arrays.equals(cipher.doFinal(secret), bytes(32));
            });
            show(mode + " to decrypt without parameters", () -> {
                Cipher cipher = Cipher.getInstance(mode);
                cipher.init(Cipher.DECRYPT_MODE, key(16));
                return cipher.getIV();
            });
            for (Key key : new Key[] {null, key(15), new SecretKeySpec(bytes(16), "DES")}) {
                show(mode + " with a wrong key", () -> {
                    Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
                    try {
                        cipher.init(Cipher.ENCRYPT_MODE, key, spec(mode, 9));
                    } catch (GeneralSecurityException e) {
                        byte[] first = cipher.getIV();
                        return e + " " + (first == null ? "none" : first[0]) + " " + cipher;
                    }
                    return "right";
                });
            }
            show(mode + " with wrong parameters", () -> {
                Cipher cipher = Cipher.getInstance(mode);
                cipher.init(Cipher.ENCRYPT_MODE, key(16), mode.contains("GCM") ? new IvParameterSpec(bytes(16)) : new GCMParameterSpec(128, bytes(12)));
                return "right";
            });
            show(mode + " with a short beginning", () -> {
                Cipher cipher = Cipher.getInstance(mode);
                cipher.init(Cipher.ENCRYPT_MODE, key(16), mode.contains("GCM") ? new GCMParameterSpec(100, bytes(12)) : new IvParameterSpec(bytes(15)));
                return "right";
            });
            show(mode + " with more data", () -> {
                Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
                cipher.updateAAD(bytes(4));
                return cipher.doFinal(bytes(16));
            });
        }
        show("mode 7", () -> {
            Cipher.getInstance("AES").init(7, key(16));
            return "right";
        });
        show("a key for another size", () -> {
            Cipher.getInstance("AES_256/ECB/NoPadding").init(Cipher.ENCRYPT_MODE, key(16));
            return "right";
        });
    }

    private static void galois() {
        String mode = "AES/GCM/NoPadding";
        for (int size : new int[] {96, 104, 112, 120, 128}) {
            for (int first : new int[] {1, 12, 16, 40}) {
                show("a tag of " + size + " after " + first, () -> {
                    Cipher cipher = Cipher.getInstance(mode);
                    cipher.init(Cipher.ENCRYPT_MODE, key(32), new GCMParameterSpec(size, bytes(first)));
                    cipher.updateAAD(bytes(5));
                    cipher.updateAAD(ByteBuffer.wrap(bytes(20)));
                    return cipher.doFinal(bytes(21));
                });
            }
        }
        for (int wrong = 0; wrong < 3; wrong++) {
            int which = wrong;
            show("a wrong bit " + which, () -> {
                Cipher cipher = Cipher.getInstance(mode);
                cipher.init(Cipher.ENCRYPT_MODE, key(16), spec(mode, 1));
                cipher.updateAAD(bytes(5));
                byte[] secret = cipher.doFinal(bytes(40));
                if (which == 1) secret[3] ^= 4;
                if (which == 2) secret[50] ^= 4;
                cipher.init(Cipher.DECRYPT_MODE, key(16), spec(mode, 1));
                cipher.updateAAD(bytes(which == 0 ? 6 : 5));
                // Nothing comes out before the tag was checked.
                System.out.print(cipher.update(secret, 0, 40).length + " ");
                return cipher.doFinal(secret, 40, 16);
            });
        }
        show("the same beginning twice", () -> {
            Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
            cipher.doFinal(bytes(3));
            cipher.init(Cipher.ENCRYPT_MODE, key(16), spec(mode, 1));
            return "right";
        });
        show("the next text without init", () -> {
            Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
            cipher.doFinal(bytes(3));
            return cipher.doFinal(bytes(3));
        });
        show("a refused key counts, too", () -> {
            Cipher cipher = Cipher.getInstance(mode);
            try {
                cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(bytes(16), "DES"), spec(mode, 1));
            } catch (GeneralSecurityException e) {
                System.out.print(e.getMessage() + ", ");
            }
            cipher.init(Cipher.ENCRYPT_MODE, key(16), spec(mode, 1));
            return "right";
        });
        show("more data after the text", () -> {
            Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
            cipher.update(bytes(3));
            cipher.updateAAD(bytes(3));
            return "right";
        });
        show("without a tag", () -> cipher(mode, Cipher.DECRYPT_MODE).doFinal(bytes(15)));
    }

    private static void parameters() {
        for (String text : new String[] {"0410000102030405060708090a0b0c0d0e0f", "0410000102030405060708090a0b0c0d0e0f00", "0401aa", "0210000102030405060708090a0b0c0d0e0f"}) {
            show("AES " + text, () -> {
                AlgorithmParameters parameters = AlgorithmParameters.getInstance("AES");
                parameters.init(hex(text));
                return HexFormat.of().formatHex(parameters.getParameterSpec(IvParameterSpec.class).getIV()) + " " + parameters.getEncoded().length + parameters;
            });
        }
        for (String text : new String[] {"300604012202010d", "3003040122", "300604012202010b", "300904012202010d020101", "02010d"}) {
            show("GCM " + text, () -> {
                AlgorithmParameters parameters = AlgorithmParameters.getInstance("GCM");
                parameters.init(hex(text));
                GCMParameterSpec spec = parameters.getParameterSpec(GCMParameterSpec.class);
                return spec.getTLen() + " " + HexFormat.of().formatHex(spec.getIV()) + " " + HexFormat.of().formatHex(parameters.getEncoded()) + parameters;
            });
        }
        show("parameters of nothing", () -> AlgorithmParameters.getInstance("nothing"));
        show("parameters of another mode", () -> {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("GCM");
            parameters.init(new GCMParameterSpec(128, bytes(12)));
            Cipher.getInstance("AES/CBC/PKCS5Padding").init(Cipher.ENCRYPT_MODE, key(16), parameters);
            return "right";
        });
        show("part of an array", () -> new IvParameterSpec(bytes(20), 2, 16).getIV());
        show("too much of an array", () -> new IvParameterSpec(bytes(4), 2, 3));
        show("a negative tag", () -> new GCMParameterSpec(-1, bytes(12)));
    }

    private static void buffers() {
        for (String mode : MODES) {
            for (int room : new int[] {0, 16, 47, 48, 80}) {
                for (boolean isDirect : new boolean[] {false, true}) {
                    show(mode + " in a buffer of " + room + (isDirect ? ", direct" : ""), () -> {
                        Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
                        ByteBuffer in = ByteBuffer.wrap(bytes(33)).position(1);
                        ByteBuffer out = isDirect ? ByteBuffer.allocateDirect(room) : ByteBuffer.allocate(room);
                        String text = "";
                        for (int i = 0; i < 2; i++) {
                            try {
                                text += i == 0 ? cipher.update(in, out) : cipher.doFinal(in, out);
                            } catch (GeneralSecurityException e) {
                                text += e;
                            }
                            text += " " + in.position() + " " + out.position() + " ";
                        }
                        byte[] result = new byte[out.flip().remaining()];
                        out.get(result);
                        return text + HexFormat.of().formatHex(result);
                    });
                }
            }
            show(mode + " in its own array", () -> {
                Cipher cipher = cipher(mode, Cipher.ENCRYPT_MODE);
                byte[] all = Arrays.copyOf(bytes(32), 64);
                int count = cipher.doFinal(all, 0, 32, all);
                return count + " " + HexFormat.of().formatHex(all);
            });
            show(mode + " in a short array", () -> cipher(mode, Cipher.ENCRYPT_MODE).doFinal(bytes(32), 0, 32, new byte[31]));
            show(mode + " behind an array", () -> cipher(mode, Cipher.ENCRYPT_MODE).update(bytes(32), 20, 13));
        }
        show("one buffer for both", () -> {
            ByteBuffer buffer = ByteBuffer.allocate(16);
            return cipher("AES/CTR/NoPadding", Cipher.ENCRYPT_MODE).update(buffer, buffer);
        });
        show("a buffer to read", () -> cipher("AES/CTR/NoPadding", Cipher.ENCRYPT_MODE).update(ByteBuffer.allocate(3), ByteBuffer.allocate(3).asReadOnlyBuffer()));
    }

    /** A key can be encrypted with another one. */
    private static void keys() {
        for (String mode : MODES) {
            show(mode + " around a key", () -> {
                Cipher cipher = cipher(mode, Cipher.WRAP_MODE);
                byte[] secret = cipher.wrap(new SecretKeySpec(bytes(32), "Blowfish"));
                cipher.init(Cipher.UNWRAP_MODE, key(16), spec(mode, 1));
                Key key = cipher.unwrap(secret, "Blowfish", Cipher.SECRET_KEY);
                return HexFormat.of().formatHex(secret) + " " + key.getAlgorithm() + " " + key.equals(new SecretKeySpec(bytes(32), "Blowfish"));
            });
            show(mode + " around a wrong key", () -> cipher(mode, Cipher.UNWRAP_MODE).unwrap(bytes(33), "AES", Cipher.SECRET_KEY));
            show(mode + " around a private key", () -> {
                byte[] secret = cipher(mode, Cipher.WRAP_MODE).wrap(key(32));
                return cipher(mode, Cipher.UNWRAP_MODE).unwrap(secret, "RSA", Cipher.PRIVATE_KEY);
            });
        }
        show("bytes for keys", () -> cipher("AES", Cipher.WRAP_MODE).update(bytes(3)));
        show("a key for bytes", () -> cipher("AES/ECB/PKCS5Padding", Cipher.ENCRYPT_MODE).wrap(key(16)));
    }

    private static void streams() {
        for (String mode : MODES) {
            for (int count : new int[] {0, 16, 512, 1600}) {
                show(mode + " in a stream of " + count, () -> {
                    ByteArrayOutputStream to = new ByteArrayOutputStream();
                    try (CipherOutputStream out = new CipherOutputStream(to, cipher(mode, Cipher.ENCRYPT_MODE))) {
                        byte[] text = bytes(count);
                        if (count > 0) out.write(text[0]);
                        if (count > 0) out.write(text, 1, count - 1);
                        out.flush();
                    }
                    byte[] secret = to.toByteArray();
                    boolean isSame = Arrays.equals(secret, cipher(mode, Cipher.ENCRYPT_MODE).doFinal(bytes(count)));
                    CipherInputStream in = new CipherInputStream(new ByteArrayInputStream(secret), cipher(mode, Cipher.DECRYPT_MODE));
                    boolean isText = Arrays.equals(in.readAllBytes(), bytes(count));
                    in.close();
                    return secret.length + " " + isSame + " " + isText + " " + in.available() + " " + in.markSupported();
                });
            }
            show(mode + " in a damaged stream", () -> {
                byte[] secret = cipher(mode, Cipher.ENCRYPT_MODE).doFinal(bytes(64));
                secret[secret.length - 1] ^= 1;
                try (CipherInputStream in = new CipherInputStream(new ByteArrayInputStream(secret), cipher(mode, Cipher.DECRYPT_MODE))) {
                    int count = 0;
                    while (in.read() >= 0) count++;
                    return count;
                }
            });
        }
        show("a write after the end", () -> {
            ByteArrayOutputStream to = new ByteArrayOutputStream();
            CipherOutputStream out = new CipherOutputStream(to, cipher("AES/CBC/PKCS5Padding", Cipher.ENCRYPT_MODE));
            out.close();
            out.write(3);
            out.flush();
            return to.size();
        });
        show("a stream without init", () -> {
            try (CipherInputStream in = new CipherInputStream(new ByteArrayInputStream(bytes(3)), Cipher.getInstance("AES"))) {
                return in.read();
            } catch (IOException e) {
                return e.getMessage();
            }
        });
    }

    /** One cipher does many things after another, some of them wrong. */
    private static void sequence(int seed) throws Exception {
        // Beginnings of small seeds are alike.
        Random random = new Random(seed * 7919L + 5000);
        String mode = MODES[random.nextInt(MODES.length)];
        boolean isGalois = mode.contains("GCM");
        Cipher cipher = Cipher.getInstance(mode);
        StringBuilder text = new StringBuilder(seed + " " + mode);
        byte[] last = bytes(32);
        int number = 0;
        for (int i = 0; i < 14; i++) {
            int count = random.nextInt(50);
            int room = random.nextInt(80);
            try {
                switch (i == 0 ? 0 : random.nextInt(11)) {
                    case 0, 1 -> {
                        AlgorithmParameterSpec spec = isGalois ? new GCMParameterSpec(96 + 8 * random.nextInt(5), Arrays.copyOf(bytes(20), 1 + random.nextInt(20))) : spec(mode, number++);
                        cipher.init(1 + random.nextInt(2), key(16 + 8 * random.nextInt(3)), spec);
                    }
                    case 2, 3, 4 -> {
                        byte[] part = cipher.update(bytes(count));
                        text.append(' ').append(part == null ? "null" : HexFormat.of().formatHex(part));
                    }
                    case 5 -> {
                        byte[] part = new byte[room];
                        text.append(' ').append(cipher.update(bytes(count), 0, count, part)).append(HexFormat.of().formatHex(part));
                    }
                    case 6, 7 -> {
                        last = cipher.doFinal(bytes(random.nextBoolean() ? count / 16 * 16 : count));
                        text.append(' ').append(HexFormat.of().formatHex(last));
                    }
                    case 8 -> text.append(' ').append(HexFormat.of().formatHex(cipher.doFinal(last)));
                    case 9 -> {
                        byte[] part = new byte[room];
                        text.append(' ').append(cipher.doFinal(bytes(count), 0, count, part)).append(HexFormat.of().formatHex(part));
                    }
                    default -> {
                        text.append(' ').append(cipher.getOutputSize(count));
                        if (isGalois) cipher.updateAAD(bytes(count));
                    }
                }
            } catch (GeneralSecurityException | RuntimeException e) {
                text.append(" [").append(e).append(e.getCause() == null ? "" : " <- " + e.getCause()).append(']');
            }
        }
        System.out.println(text);
    }
}
