package com.example;

import java.nio.ByteBuffer;
import java.security.InvalidKeyException;
import java.security.spec.InvalidKeySpecException;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.interfaces.PBEKey;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** Codes that prove who wrote something, keys from passwords, and new keys. */
public final class Main {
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

    private static byte[] bytes(int count) {
        byte[] result = new byte[count];
        for (int i = 0; i < count; i++) result[i] = (byte) (i * 7 + 1);
        return result;
    }

    public static void main(String[] args) throws Exception {
        // RFC 4231, test case 2.
        show("Jefe", () -> {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec("Jefe".getBytes(), "HmacSHA256"));
            return mac.doFinal("what do ya want for nothing?".getBytes());
        });
        String names = "HmacMD5 hmacsha1 HmacSHA224 HmacSHA256 HmacSHA384 HmacSHA512 HmacSHA512/224 HmacSHA512/256 HmacSHA3-224 HmacSHA3-256 HmacSHA3-384 HmacSHA3-512 "
            + "1.2.840.113549.2.9 OID.1.2.840.113549.2.7 HMAC-SHA256 nothing";
        for (String name : names.split(" ")) {
            show(name, () -> {
                Mac mac = Mac.getInstance(name);
                String text = mac.getAlgorithm() + " " + mac.getMacLength();
                // Keys that are shorter and longer than a block.
                for (int size : new int[] {1, 64, 65, 128, 129, 200}) {
                    mac.init(new SecretKeySpec(bytes(size), "any"));
                    mac.update(bytes(size));
                    text += " " + HexFormat.of().formatHex(mac.doFinal(bytes(3)), 0, 6);
                }
                return text;
            });
        }
        states();
        keySpecs();
        passwords();
        generators();
    }

    private static void states() throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        SecretKey key = new SecretKeySpec(bytes(20), "any");
        show("before init", () -> mac.doFinal());
        show("no key", () -> {
            mac.init(null);
            return "right";
        });
        show("parameters", () -> {
            mac.init(key, new IvParameterSpec(bytes(8)));
            return "right";
        });
        mac.init(key);
        show("again", () -> Arrays.equals(mac.doFinal(bytes(9)), mac.doFinal(bytes(9))));
        show("reset", () -> {
            mac.update((byte) 3);
            mac.reset();
            return mac.doFinal();
        });
        show("a buffer", () -> {
            ByteBuffer buffer = ByteBuffer.allocateDirect(20).put(bytes(20)).flip().position(3);
            mac.update(buffer);
            return buffer.position() + " " + HexFormat.of().formatHex(mac.doFinal());
        });
        show("a copy", () -> {
            mac.update(bytes(10));
            Mac copy = (Mac) mac.clone();
            copy.update(bytes(3));
            return HexFormat.of().formatHex(mac.doFinal()) + " " + HexFormat.of().formatHex(copy.doFinal());
        });
        show("in a short array", () -> {
            mac.doFinal(new byte[33], 2);
            return "right";
        });
        show("in an array", () -> {
            byte[] result = new byte[36];
            mac.doFinal(result, 2);
            return result;
        });
        show("behind an array", () -> {
            mac.update(bytes(3), 1, 3);
            return "right";
        });
        show("the provider", () -> Mac.getInstance("HmacSHA1", "SunJCE").getAlgorithm());
        show("another provider", () -> Mac.getInstance("HmacSHA1", "Another"));
    }

    private static void keySpecs() {
        show("a key", () -> {
            SecretKeySpec key = new SecretKeySpec(bytes(18), 1, 16, "AES");
            return key.getAlgorithm() + " " + key.getFormat() + " " + HexFormat.of().formatHex(key.getEncoded()) + " " + key.hashCode() + " " + key.isDestroyed();
        });
        show("equal keys", () -> {
            SecretKeySpec key = new SecretKeySpec(bytes(24), "TripleDES");
            return key.equals(new SecretKeySpec(bytes(24), "DESede")) + " " + key.equals(new SecretKeySpec(bytes(24), "AES")) + " " + key.equals(new SecretKeySpec(bytes(23), "TripleDES"))
                + " " + (key.hashCode() == new SecretKeySpec(bytes(24), "tripledes").hashCode());
        });
        show("an empty key", () -> new SecretKeySpec(new byte[0], "AES"));
        show("a key without a name", () -> new SecretKeySpec(bytes(4), null));
        show("a key behind an array", () -> new SecretKeySpec(bytes(4), 1, 4, "AES"));
    }

    private static void passwords() throws Exception {
        for (String name : new String[] {"PBKDF2WithHmacSHA1", "PBKDF2WithHmacSHA224", "pbkdf2withhmacsha256", "PBKDF2WithHmacSHA384", "PBKDF2WithHmacSHA512", "PBKDF2", "nothing"}) {
            show(name, () -> {
                SecretKeyFactory factory = SecretKeyFactory.getInstance(name);
                SecretKey key = factory.generateSecret(new PBEKeySpec("p\u00e4ssword \ud83d\ude00".toCharArray(), bytes(9), 1000, 523));
                return factory.getAlgorithm() + " " + key.getAlgorithm() + " " + key.getFormat() + " " + key.hashCode() + " " + HexFormat.of().formatHex(key.getEncoded());
            });
        }
        // RFC 6070.
        SecretKeyFactory factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1");
        SecretKey key = factory.generateSecret(new PBEKeySpec("password".toCharArray(), "salt".getBytes(), 4096, 160));
        show("4096 rounds", key::getEncoded);
        show("the password", () -> {
            PBEKey password = (PBEKey) key;
            return new String(password.getPassword()) + " " + new String(password.getSalt()) + " " + password.getIterationCount();
        });
        show("the specification", () -> {
            PBEKeySpec spec = (PBEKeySpec) factory.getKeySpec(key, PBEKeySpec.class);
            String text = spec.getKeyLength() + " " + spec.getIterationCount() + " " + new String(spec.getPassword());
            spec.clearPassword();
            return text + " " + (factory.translateKey(key) == key);
        });
        show("equal keys", () -> key.equals(factory.generateSecret(new PBEKeySpec("password".toCharArray(), "salt".getBytes(), 4096, 160))) + " " + key.equals(new SecretKeySpec(key.getEncoded(), key.getAlgorithm())));
        show("a cleared password", () -> {
            PBEKeySpec spec = new PBEKeySpec("password".toCharArray(), bytes(8), 3);
            spec.clearPassword();
            return spec.getPassword();
        });
        show("no salt", () -> factory.generateSecret(new PBEKeySpec("password".toCharArray())));
        show("no size", () -> factory.generateSecret(new PBEKeySpec("password".toCharArray(), bytes(8), 3)));
        show("no rounds", () -> new PBEKeySpec("password".toCharArray(), bytes(8), 0, 128));
        show("an empty salt", () -> new PBEKeySpec("password".toCharArray(), new byte[0], 3, 128));
        try {
            factory.translateKey(new SecretKeySpec(bytes(3), "AES"));
        } catch (InvalidKeyException e) {
            System.out.println(e);
        }
        try {
            factory.getKeySpec(key, IvParameterSpecLike.class);
        } catch (InvalidKeySpecException e) {
            System.out.println(e);
        }
    }

    interface IvParameterSpecLike extends java.security.spec.KeySpec {}

    private static void generators() {
        for (String name : "AES aes HmacMD5 HmacSHA1 HmacSHA224 HmacSHA256 HmacSHA384 HmacSHA512 HmacSHA512/256 HmacSHA3-256 nothing".split(" ")) {
            show("a new key for " + name, () -> {
                KeyGenerator generator = KeyGenerator.getInstance(name);
                SecretKey one = generator.generateKey();
                SecretKey two = generator.generateKey();
                return generator.getAlgorithm() + " " + one.getAlgorithm() + " " + one.getEncoded().length + " " + one.equals(two);
            });
            for (int size : new int[] {-1, 0, 7, 40, 128, 192, 257}) {
                show("a new key of " + size + " for " + name, () -> {
                    KeyGenerator generator = KeyGenerator.getInstance(name);
                    generator.init(size);
                    return generator.generateKey().getEncoded().length;
                });
            }
        }
        show("a new key with parameters", () -> {
            KeyGenerator.getInstance("AES").init(new IvParameterSpec(bytes(16)));
            return "right";
        });
    }
}
