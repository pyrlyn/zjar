package sun.security.x509;

import java.io.IOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import sun.security.util.Der;

/** Names of all kinds in an extension of a certificate. */
final class GeneralNames {
    private GeneralNames() {}

    /** Each as its kind and its value. */
    static List<List<?>> read(Der names) throws IOException {
        if (names.tag != Der.SEQUENCE) throw new IOException("Invalid encoding for GeneralNames.");
        if (!names.hasMore()) throw new IOException("No data available in passed DER encoded value.");
        List<List<?>> all = new ArrayList<>();
        while (names.hasMore()) all.add(one(names.next()));
        return all;
    }

    /** What `getSubjectAlternativeNames` gives. Arrays are copies, and nobody can change the rest. */
    static Collection<List<?>> copy(List<List<?>> names) {
        List<List<?>> all = new ArrayList<>();
        for (List<?> name : names) {
            Object value = name.get(1);
            all.add(Collections.unmodifiableList(List.of(name.get(0), value instanceof byte[] bytes ? bytes.clone() : value)));
        }
        return Collections.unmodifiableCollection(all);
    }

    static List<?> one(Der name) throws IOException {
        int kind = name.tag & 0x1F;
        boolean isMany = (name.tag & 0x20) != 0;
        boolean isKnown = (name.tag & 0xC0) == 0x80;
        String[] wrong = {"Invalid encoding of Other-Name", "Invalid encoding of RFC822 name", "Invalid encoding of DNSName", "Invalid encoding of X400Address name", "Invalid encoding of Directory name", "Invalid encoding of EDI name", "Invalid encoding of URI", "Invalid encoding of IP address", "Invalid encoding of OID name"};
        if (kind >= wrong.length) throw new IOException("Unrecognized GeneralName tag, (" + kind + ")");
        boolean needsMany = kind == 0 || kind == 3 || kind == 4 || kind == 5;
        if (!isKnown || isMany != needsMany) throw new IOException(wrong[kind]);
        Object value = switch (kind) {
            case 0 -> other(name);
            case 1 -> {
                if (name.length() == 0) throw new IOException("RFC822Name may not be null or empty");
                yield text(name);
            }
            case 2 -> text(name);
            case 4 -> new X500Name(name).getName(X500Name.RFC2253);
            case 6 -> uri(text(name));
            case 7 -> address(name.content());
            case 8 -> new Der(Der.encode(Der.OBJECT, name.content())).object();
            default -> throw Der.stop("a name of the kind " + kind + " in a certificate");
        };
        return List.of(kind, value);
    }

    private static String text(Der name) {
        return new String(name.content(), StandardCharsets.US_ASCII);
    }

    private static byte[] other(Der name) throws IOException {
        byte[] type = Der.object(name.next().object());
        return Der.encode(Der.SEQUENCE, type, Der.encode(0xA0, name.next().encoded()));
    }

    private static String uri(String name) throws IOException {
        URI uri;
        try {
            uri = new URI(name);
        } catch (URISyntaxException e) {
            throw new IOException("invalid URI name:" + name, e);
        }
        if (uri.getScheme() == null) throw new IOException("URI name must include scheme:" + name);
        return name;
    }

    /** The name in a constraint. A URI has only the host there, or the end of one. */
    static void checkTree(Der name) throws IOException {
        if (name.tag != 0x86) {
            one(name);
            return;
        }
        String host = text(name);
        try {
            if (new URI(host).getScheme() != null) throw new IOException("invalid URI name constraint (should not include scheme):" + host);
        } catch (URISyntaxException e) {
            throw new IOException("invalid URI name constraint:" + host, e);
        }
        if (!isHost(host.startsWith(".") ? host.substring(1) : host)) throw new IOException("invalid URI name constraint:" + host);
    }

    /** Letters, digits and hyphens. */
    static boolean isHost(String name) {
        for (String part : name.split("\\.", -1)) {
            if (part.isEmpty() || part.startsWith("-") || part.endsWith("-")) return false;
            for (int i = 0; i < part.length(); i++) {
                char letter = part.charAt(i);
                if (!(letter >= 'a' && letter <= 'z' || letter >= 'A' && letter <= 'Z' || letter >= '0' && letter <= '9' || letter == '-')) return false;
            }
        }
        return true;
    }

    private static String address(byte[] bytes) throws IOException {
        int size = bytes.length;
        if (size == 4) return numbers(bytes, 0);
        if (size == 8) return numbers(bytes, 0) + "/" + numbers(bytes, 4);
        if (size == 16) return groups(bytes);
        if (size != 32) throw new IOException("Invalid IPAddressName");
        int bits = 0;
        while (bits < 128 && (bytes[16 + bits / 8] >> 7 - bits % 8 & 1) != 0) bits++;
        for (int i = bits; i < 128; i++) if ((bytes[16 + i / 8] >> 7 - i % 8 & 1) != 0) throw new IOException("Invalid IPv6 subdomain - set bit " + i + " not contiguous");
        return groups(bytes) + "/" + bits;
    }

    private static String numbers(byte[] bytes, int from) {
        return (bytes[from] & 0xFF) + "." + (bytes[from + 1] & 0xFF) + "." + (bytes[from + 2] & 0xFF) + "." + (bytes[from + 3] & 0xFF);
    }

    private static String groups(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 16; i += 2) text.append(i == 0 ? "" : ":").append(Integer.toHexString((bytes[i] & 0xFF) << 8 | bytes[i + 1] & 0xFF));
        return text.toString();
    }
}
