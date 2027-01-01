package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SealedObject;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLException;

/** Objects that are encrypted, and keys in a stream of objects. */
public final class Main {
    private static final SecretKeySpec KEY = new SecretKeySpec(new byte[16], "AES");
    private static final SecretKeySpec OTHER = new SecretKeySpec("0123456789abcdef".getBytes(StandardCharsets.UTF_8), "AES");

    interface Task {
        Object run() throws Exception;
    }

    record Point(int x, String name) implements Serializable {}

    static final class Holder implements Serializable {
        private static final long serialVersionUID = 1;
        final Object value = new Object();
    }

    static final class Copy extends SealedObject {
        private static final long serialVersionUID = 1;

        Copy(SealedObject other) {
            super(other);
        }

        byte[] parameters() {
            return encodedParams;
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

    private static byte[] written(Object object) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(object);
        }
        return bytes.toByteArray();
    }

    private static Object read(byte[] bytes) throws Exception {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return in.readObject();
        }
    }

    /** The same stream with another text in it. */
    private static byte[] changed(byte[] bytes, String from, String to) {
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        int at = text.indexOf(from);
        return (text.substring(0, at) + to + text.substring(at + from.length())).getBytes(StandardCharsets.ISO_8859_1);
    }

    private static Cipher cipher(String name, int mode, Key key) throws Exception {
        Cipher cipher = Cipher.getInstance(name);
        if (name.contains("GCM")) cipher.init(mode, key, new GCMParameterSpec(128, new byte[12]));
        else if (name.contains("CBC")) cipher.init(mode, key, new IvParameterSpec(new byte[16]));
        else cipher.init(mode, key);
        return cipher;
    }

    private static void objects() throws Exception {
        Serializable[] objects = {"text", null, new Point(1, "b"), new ArrayList<>(List.of(1, "2")), OTHER, new Holder()};
        for (String name : new String[] {"AES", "AES/CBC/PKCS5Padding", "AES/GCM/NoPadding"}) {
            for (Serializable object : objects) {
                show(name, () -> {
                    SealedObject sealed = new SealedObject(object, cipher(name, Cipher.ENCRYPT_MODE, KEY));
                    Object back = sealed.getObject(KEY);
                    SealedObject again = (SealedObject) read(written(sealed));
                    boolean isSame = object == null ? back == null : object.equals(back) && object.equals(again.getObject(KEY, "SunJCE")) && object.equals(sealed.getObject(cipher(name, Cipher.DECRYPT_MODE, KEY)));
                    return sealed.getAlgorithm() + " " + isSame + " " + again.getAlgorithm();
                });
            }
            SealedObject sealed = new SealedObject("text", cipher(name, Cipher.ENCRYPT_MODE, KEY));
            show("stream", () -> written(sealed));
            show("copy", () -> new Copy(sealed).parameters());
            show("copy opened", () -> new Copy(sealed).getObject(KEY));
            show("other key", () -> sealed.getObject(OTHER));
            show("other provider", () -> sealed.getObject(KEY, "SunEC"));
            show("no provider", () -> sealed.getObject(KEY, ""));
            show("no key", () -> sealed.getObject((Key) null));
            show("fresh cipher", () -> sealed.getObject(Cipher.getInstance(name)));
        }
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(1024);
        KeyPair pair = generator.generateKeyPair();
        for (String name : new String[] {"RSA", "RSA/ECB/OAEPPadding"}) {
            show(name, () -> ((SealedObject) read(written(new SealedObject("text", cipher(name, Cipher.ENCRYPT_MODE, pair.getPublic()))))).getObject(pair.getPrivate()));
            show(name + " too long", () -> new SealedObject("text".repeat(50), cipher(name, Cipher.ENCRYPT_MODE, pair.getPublic())));
        }
        show("no cipher", () -> new SealedObject("text", null));
        show("cipher that decrypts", () -> new SealedObject("text", cipher("AES", Cipher.DECRYPT_MODE, KEY)));
    }

    private static void damaged() throws Exception {
        byte[] bytes = written(new SealedObject("text", cipher("AES/CBC/PKCS5Padding", Cipher.ENCRYPT_MODE, KEY)));
        String[][] changes = {{"\4\20\0\0", "\5\20\0\0"}, {"\4\20\0\0", "\4\17\0\0"}, {"t\0\3AES", "t\0\3AEX"}, {"t\0\3AES", "p"}, {"AES/CBC", "AES/ECB"}, {"AES/CBC", "AEX/CBC"}, {"PKCS5", "PKCSx"}};
        for (int i = 0; i < changes.length; i++) {
            String[] change = changes[i];
            show("damaged " + i, () -> ((SealedObject) read(changed(bytes, change[0], change[1]))).getObject(KEY));
        }
        byte[] key = written(new SecretKeySpec(new byte[] {1, 2, 3, 4}, "AES"));
        show("key", () -> key);
        show("key back", () -> ((SecretKeySpec) read(key)).equals(new SecretKeySpec(new byte[] {1, 2, 3, 4}, "AES")));
        show("key without algorithm", () -> read(changed(key, "t\0\3AES", "p")));
        show("key without bytes", () -> read(changed(key, "\0\0\0\4\1\2\3\4", "\0\0\0\0")));
    }

    private static void failures() {
        for (Exception failure : new Exception[] {new AEADBadTagException("tag"), new SSLException("closed", new IllegalStateException("why"))}) {
            failure.setStackTrace(new StackTraceElement[0]);
            show("failure", () -> {
                byte[] bytes = written(failure);
                Throwable back = (Throwable) read(bytes);
                return HexFormat.of().formatHex(bytes) + " " + back + " " + back.getCause();
            });
        }
    }

    public static void main(String[] args) throws Exception {
        objects();
        damaged();
        failures();
    }
}
