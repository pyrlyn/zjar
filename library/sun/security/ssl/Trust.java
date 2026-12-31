package sun.security.ssl;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import javax.net.ssl.X509TrustManager;
import sun.net.www.Handlers;

/** The certificates that a context trusts: those of the system, of the file that `javax.net.ssl.trustStore` names, or what the program says. */
public final class Trust {
    private static final int JKS = 0xFEEDFEED;
    private static final int KEY = 1;
    private static final int DIGEST = 20;

    /** Null if the program has none. */
    final X509TrustManager manager;
    /** Null for those of the system. */
    private byte[] anchors;
    private boolean read;
    private IOException problem;

    public Trust() {
        this(null);
    }

    public Trust(X509TrustManager manager) {
        this.manager = manager;
    }

    /** Each has its size before it. Read when the first connection needs them. */
    synchronized byte[] anchors() throws IOException {
        if (!read) {
            read = true;
            String name = System.getProperty("javax.net.ssl.trustStore");
            try {
                if (name != null) anchors = name.equals("NONE") || !new File(name).isFile() ? new byte[0] : read(name);
            } catch (IOException e) {
                problem = e;
            }
        }
        if (problem != null) throw new IOException(problem.getMessage(), problem);
        return anchors;
    }

    private static byte[] read(String name) throws IOException {
        byte[] all;
        try (InputStream in = new FileInputStream(name)) {
            all = in.readAllBytes();
        }
        DataInputStream in = new DataInputStream(new java.io.ByteArrayInputStream(all));
        if (all.length < 12 + DIGEST || in.readInt() != JKS) Handlers.stop("a trust store that is not of the type JKS");
        String password = System.getProperty("javax.net.ssl.trustStorePassword", "");
        if (!password.isEmpty() && !same(all, password)) throw new IOException("Keystore was tampered with, or password was incorrect");
        int version = in.readInt();
        if (version != 1 && version != 2) throw new IOException("Invalid keystore format");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream found = new DataOutputStream(bytes);
        for (int left = in.readInt(); left > 0; left--) {
            boolean key = in.readInt() == KEY;
            in.readUTF();
            in.readLong();
            if (key) part(in);
            for (int count = key ? in.readInt() : 1; count > 0; count--) {
                if (version == 2) in.readUTF();
                byte[] one = part(in);
                // As in Java, whoever a certificate of a key comes from is not trusted for it.
                if (key) continue;
                found.writeInt(one.length);
                found.write(one);
            }
        }
        return bytes.toByteArray();
    }

    private static byte[] part(DataInputStream in) throws IOException {
        int size = in.readInt();
        if (size < 0 || size > in.available()) throw new IOException("Invalid keystore format");
        return in.readNBytes(size);
    }

    private static boolean same(byte[] all, String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(password.getBytes(StandardCharsets.UTF_16BE));
            digest.update("Mighty Aphrodite".getBytes(StandardCharsets.UTF_8));
            digest.update(all, 0, all.length - DIGEST);
            return MessageDigest.isEqual(digest.digest(), java.util.Arrays.copyOfRange(all, all.length - DIGEST, all.length));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
