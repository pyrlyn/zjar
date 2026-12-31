package sun.security.provider;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import sun.security.util.Der;
import sun.security.x509.X509CertImpl;

/** Reads certificates from a stream, each as it is encoded or as text between two lines with dashes. */
public final class X509Factory {
    private X509Factory() {}

    public static X509Certificate one(InputStream in) throws CertificateException {
        if (in == null) throw new CertificateException("Missing input stream");
        try {
            byte[] bytes = next(in);
            if (bytes == null) throw new IOException("Empty input");
            return new X509CertImpl(bytes);
        } catch (IOException e) {
            throw new CertificateException("Could not parse certificate: " + e, e);
        }
    }

    public static Collection<X509Certificate> all(InputStream in) throws CertificateException {
        if (in == null) throw new CertificateException("Missing input stream");
        List<X509Certificate> all = new ArrayList<>();
        try {
            Counted counted = new Counted(in);
            byte[] bytes = next(counted);
            if (bytes == null) {
                if (counted.isEmpty) return all;
                throw new CertificateException("No certificate data found");
            }
            if (isMessage(bytes)) throw Der.stop("certificates in a message of PKCS #7");
            for (; bytes != null; bytes = next(in)) all.add(new X509CertImpl(bytes));
            return all;
        } catch (IOException e) {
            throw new CertificateException(e);
        }
    }

    /** Knows whether there was anything. */
    private static final class Counted extends InputStream {
        private final InputStream in;
        boolean isEmpty = true;

        Counted(InputStream in) {
            this.in = in;
        }

        @Override
        public int read() throws IOException {
            int next = in.read();
            if (next >= 0) isEmpty = false;
            return next;
        }
    }

    /** Those begin with an identifier. */
    private static boolean isMessage(byte[] bytes) {
        try {
            return new Der(bytes).peek() == Der.OBJECT;
        } catch (IOException e) {
            return false;
        }
    }

    /** The next one, or null. */
    private static byte[] next(InputStream in) throws IOException {
        int c = in.read();
        if (c < 0) return null;
        if (c == Der.SEQUENCE) return encoded(in);
        int dashes = c == '-' ? 1 : 0;
        int before = c == '-' ? -1 : c;
        while (true) {
            c = in.read();
            if (c < 0) return null;
            if (c == '-') {
                dashes++;
            } else {
                dashes = 0;
                before = c;
            }
            if (dashes == 5 && (before == -1 || before == '\r' || before == '\n')) break;
        }
        StringBuilder line = new StringBuilder("-----");
        while (true) {
            c = in.read();
            if (c < 0) throw new IOException("Incomplete data");
            if (c == '\r' || c == '\n') break;
            line.append((char) c);
        }
        String first = line.toString().stripTrailing();
        // The other lines end as the first one.
        int end = c;
        ByteArrayOutputStream text = new ByteArrayOutputStream();
        c = in.read();
        if (end == '\r') {
            if (c == '\n') end = c;
            // Whatever follows belongs to the text.
            else if (c >= 0 && c != ' ' && c != '\t' && c != '\r') text.write(c);
            if (c >= 0) c = in.read();
        }
        for (; ; c = in.read()) {
            if (c < 0) throw new IOException("Incomplete data");
            if (c == '-') break;
            if (c != ' ' && c != '\t' && c != '\r' && c != '\n') text.write(c);
        }
        // The last one needs no end.
        line = new StringBuilder("-");
        while (true) {
            c = in.read();
            if (c < 0 || c == end || c == '\n') break;
            if (c != '\r') line.append((char) c);
        }
        String last = line.toString().stripTrailing();
        if (!first.startsWith("-----BEGIN ") || !first.endsWith("-----")) throw new IOException("Illegal header: " + first);
        if (!last.startsWith("-----END ") || !last.endsWith("-----")) throw new IOException("Illegal footer: " + last);
        if (!first.substring(11).equals(last.substring(9))) throw new IOException("Header and footer do not match: " + first + " " + last);
        try {
            return Base64.getDecoder().decode(text.toByteArray());
        } catch (IllegalArgumentException e) {
            throw new IOException(e);
        }
    }

    private static byte[] encoded(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(Der.SEQUENCE);
        int size = in.read();
        if (size < 0) throw new IOException("BER/DER length info absent");
        out.write(size);
        if (size == 0x80) throw Der.stop("a value of ASN.1 without its length");
        if (size > 0x80) {
            int count = size - 0x80;
            if (count > 4) throw new IOException("Invalid BER/DER data (too huge?)");
            size = 0;
            while (count-- > 0) {
                int next = in.read();
                if (next < 0) throw new IOException("Incomplete BER/DER length info");
                out.write(next);
                size = size << 8 | next;
            }
            if (size < 0) throw new IOException("Invalid BER/DER data (a little huge?)");
        }
        byte[] content = in.readNBytes(size);
        if (content.length < size) throw new IOException("Incomplete BER/DER data");
        out.writeBytes(content);
        return out.toByteArray();
    }
}
