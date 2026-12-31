package sun.security.x509;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertPathValidatorException;
import java.security.cert.PKIXReason;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.security.auth.x500.X500Principal;
import sun.security.ssl.Names;
import sun.security.util.Der;

/** For which names the certificates of a chain may be (RFC 5280, section 4.2.1.10). */
final class NameTrees {
    private static final int MAIL = 1;
    private static final int DNS = 2;
    private static final int DIRECTORY = 4;
    private static final int URI = 6;
    private static final int ADDRESS = 7;
    private static final String COMMON_NAME = "2.5.4.3";
    private static final String MAIL_TYPE = "1.2.840.113549.1.9.1";

    /** One list for each certificate that allows only some names. A name must be in each that has its kind. */
    private final List<List<Der>> allowed = new ArrayList<>();
    private final List<Der> refused = new ArrayList<>();

    void check(X509Certificate one, boolean isLast) throws CertPathValidatorException, IOException {
        if ((isLast || !Paths.isSelfIssued(one)) && !isAllowed(one)) throw Paths.problem("name constraints check failed", PKIXReason.INVALID_NAME);
        Der trees = Paths.value(one, Paths.NAMES);
        if (trees == null) return;
        for (Der part : trees.parts()) {
            List<Der> names = new ArrayList<>();
            for (Der tree : part.parts()) names.add(tree.next());
            if (part.tag == 0xA0) allowed.add(names);
            else refused.addAll(names);
        }
    }

    private boolean isAllowed(X509Certificate one) throws IOException {
        if (allowed.isEmpty() && refused.isEmpty()) return true;
        X500Principal subject = one.getSubjectX500Principal();
        byte[] encoded = subject.getEncoded();
        Der others = Paths.value(one, "2.5.29.17");
        List<Der> names = others == null ? new ArrayList<>() : others.parts();
        if (encoded.length > 2 && !isAllowed(DIRECTORY, encoded)) return false;
        boolean hasHost = false;
        for (Der name : names) hasHost |= (name.tag & 0x1F) == DNS;
        String common = null;
        for (Der set : new Der(encoded).parts()) {
            for (Der pair : set.parts()) {
                String type = pair.next().object();
                Der value = pair.next();
                if (type.equals(MAIL_TYPE) && others == null && !isAllowed(MAIL, value.content())) return false;
                if (type.equals(COMMON_NAME)) common = new String(value.content(), value.tag == Der.BMP ? StandardCharsets.UTF_16BE : value.tag == Der.UTF8 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1);
            }
        }
        for (Der name : names) if (!isAllowed(name.tag & 0x1F, name.content())) return false;
        // The last common name counts too, but as that of a host or an address only if there is no other.
        if (common != null) {
            boolean hasAddress = false;
            for (Der name : names) hasAddress |= (name.tag & 0x1F) == ADDRESS;
            byte[] address = address(common);
            if (address != null) {
                // A single number is one too, but Java does not take it for a name then.
                if ((common.indexOf('.') >= 0 || common.indexOf(':') >= 0) && !hasAddress && !isAllowed(ADDRESS, address)) return false;
            } else if (!hasHost && GeneralNames.isHost(common.replace('*', 'a')) && !isAllowed(DNS, common.getBytes(StandardCharsets.US_ASCII))) {
                return false;
            }
        }
        return true;
    }

    /** Null if the name is not an address. */
    private static byte[] address(String name) {
        boolean isNumbers = true;
        for (int i = 0; i < name.length(); i++) isNumbers &= name.charAt(i) == '.' || name.charAt(i) >= '0' && name.charAt(i) <= '9';
        if (name.isEmpty() || !isNumbers && (name.indexOf(':') < 0 || name.startsWith("["))) return null;
        if (isNumbers) {
            // Another text with numbers would be looked up as the name of a host.
            String[] parts = name.split("\\.", -1);
            if (name.length() > 15 || parts.length > 4) return null;
            for (int i = 0; i < parts.length; i++) {
                long limit = i < parts.length - 1 ? 256 : 1L << 8 * (5 - parts.length);
                if (parts[i].isEmpty() || Long.parseLong(parts[i]) >= limit) return null;
            }
        }
        try {
            return InetAddress.getByName(name).getAddress();
        } catch (UnknownHostException e) {
            return null;
        }
    }

    private boolean isAllowed(int kind, byte[] name) throws IOException {
        for (Der tree : refused) if ((tree.tag & 0x1F) == kind && isIn(kind, name, tree.content(), true)) return false;
        for (List<Der> trees : allowed) {
            boolean isOfKind = false;
            boolean isIn = false;
            for (Der tree : trees) {
                if ((tree.tag & 0x1F) != kind) continue;
                isOfKind = true;
                isIn |= isIn(kind, name, tree.content(), false);
            }
            if (isOfKind && !isIn) return false;
        }
        return true;
    }

    private static boolean isIn(int kind, byte[] name, byte[] tree, boolean isRefused) throws IOException {
        return switch (kind) {
            case DIRECTORY -> isDirectoryIn(new X500Principal(name).getName(X500Principal.CANONICAL), new X500Principal(tree).getName(X500Principal.CANONICAL));
            case DNS -> isHostIn(text(name), text(tree), isRefused);
            case MAIL -> isMailIn(text(name), text(tree));
            case URI -> isAddressOfHostIn(text(name), text(tree));
            case ADDRESS -> isAddressIn(name, tree);
            default -> throw Der.stop("constraints for names of the kind " + kind + " in a certificate");
        };
    }

    private static String text(byte[] name) {
        return new String(name, StandardCharsets.US_ASCII).toLowerCase(Locale.ENGLISH);
    }

    /** The first parts of a name are at its end. */
    private static boolean isDirectoryIn(String name, String tree) {
        return tree.isEmpty() || name.equals(tree) || name.endsWith("," + tree);
    }

    private static boolean isHostIn(String name, String tree, boolean isRefused) {
        // Java looks at its first letter, and does not expect that there is none.
        if (tree.isEmpty()) throw new StringIndexOutOfBoundsException(0);
        if (name.equals(tree)) return true;
        // Names with a star are more than the one of the constraint, and Java says so for excluded ones too.
        if (isRefused && !tree.startsWith(".") && name.indexOf('*') >= 0 && Names.matches(tree, name)) return true;
        return name.endsWith(tree) && (tree.startsWith(".") || name.charAt(name.length() - tree.length() - 1) == '.');
    }

    private static boolean isMailIn(String name, String tree) {
        if (tree.isEmpty() || name.equals(tree)) return true;
        if (tree.indexOf('@') >= 0) return false;
        String host = name.substring(name.indexOf('@') + 1);
        return tree.startsWith(".") ? host.endsWith(tree) : host.equals(tree);
    }

    private static boolean isAddressOfHostIn(String name, String tree) throws IOException {
        String host;
        try {
            host = new java.net.URI(name).getHost();
        } catch (java.net.URISyntaxException e) {
            throw new IOException("invalid URI name:" + name, e);
        }
        if (host == null) return false;
        return tree.startsWith(".") ? host.endsWith(tree) : host.equals(tree);
    }

    /** The second half of a tree has the bits that count. */
    private static boolean isAddressIn(byte[] name, byte[] tree) {
        if (tree.length != 2 * name.length) return false;
        for (int i = 0; i < name.length; i++) if (((name[i] ^ tree[i]) & tree[name.length + i]) != 0) return false;
        return true;
    }
}
