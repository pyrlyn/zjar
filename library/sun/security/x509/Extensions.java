package sun.security.x509;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import sun.security.util.Der;

/** The extensions of a certificate, and what those say that have methods of their own. As in Java, a damaged one is an error only if it is critical. */
final class Extensions {
    private final Map<String, byte[]> values = new HashMap<>();
    /** Those that nobody can read. There may be several of a kind. */
    private final Map<String, byte[]> damaged = new HashMap<>();
    final Set<String> critical = new HashSet<>();
    final Set<String> others = new HashSet<>();
    boolean hasUnknown;
    boolean[] usage;
    List<String> purposes;
    /** What `getBasicConstraints` gives. */
    int path = -1;
    List<List<?>> names;
    List<List<?>> issuerNames;

    Extensions(Der all) throws IOException {
        if (all.tag != Der.SEQUENCE) throw new IOException("Not the correct tag");
        for (Der one : all.parts()) {
            if (one.tag != Der.SEQUENCE && one.tag != Der.SET) throw new IOException("toDerInputStream rejects tag type " + (byte) one.tag);
            String id = one.next().object();
            Der next = one.next();
            boolean isCritical = false;
            if (next.tag == 1) {
                isCritical = next.truth();
                next = one.next();
            }
            byte[] value = next.bytes();
            try {
                if (!read(id, value, isCritical) && isCritical) hasUnknown = true;
            } catch (IOException e) {
                if (isCritical) throw e;
                damaged.put(id, value);
                others.add(id);
                continue;
            }
            // Java does not keep what this one says.
            if (id.equals("1.3.6.1.5.5.7.48.1.5")) value = new byte[0];
            if (values.put(id, value) != null) throw new IOException("Duplicate extensions not allowed");
            (isCritical ? critical : others).add(id);
        }
    }

    byte[] value(String id) {
        byte[] value = values.get(id);
        return value != null ? value : damaged.get(id);
    }

    /** Returns false for one that Java does not know. */
    private boolean read(String id, byte[] value, boolean isCritical) throws IOException {
        switch (id) {
            case "2.5.29.14" -> whole(value).bytes();
            case "2.5.29.15" -> {
                if (value.length == 0) throw new IOException("java.lang.ArrayIndexOutOfBoundsException: Index 0 out of bounds for length 0");
                usage = whole(value[0] == Der.BYTES ? whole(value).content() : value).bits(Der.BITS);
            }
            case "2.5.29.17" -> names = GeneralNames.read(whole(value));
            case "2.5.29.18" -> issuerNames = GeneralNames.read(whole(value));
            case "2.5.29.29" -> GeneralNames.read(whole(value));
            case "2.5.29.19" -> path = path(whole(value));
            case "2.5.29.20", "2.5.29.27" -> whole(value).integer();
            case "2.5.29.21" -> {
                Der reason = whole(value);
                if (reason.tag != 10) throw new IOException("DerValue.getEnumerated, incorrect tag: " + (byte) reason.tag);
                new Der(Der.encode(Der.INTEGER, reason.content())).number();
            }
            case "2.5.29.30" -> trees(sequence(value, "Invalid encoding for NameConstraintsExtension."));
            case "2.5.29.32" -> {
                for (Der one : sequence(value, "Invalid encoding for CertificatePoliciesExtension.").parts()) {
                    if (one.tag != Der.SEQUENCE || !one.hasMore()) throw one.tag == Der.SEQUENCE ? new IOException("Too short") : new IOException("Invalid encoding of PolicyInformation");
                    one.next().object();
                    if (!one.hasMore()) continue;
                    Der more = one.next();
                    if (more.tag != Der.SEQUENCE) throw new IOException("Invalid encoding of PolicyInformation");
                    if (!more.hasMore()) throw new IOException("No data available in passed DER encoded value.");
                    for (Der qualifier : more.parts()) {
                        qualifier.next().object();
                        qualifier.next();
                    }
                }
            }
            case "2.5.29.33" -> {
                for (Der one : sequence(value, "Invalid encoding for PolicyMappingsExtension.").parts()) {
                    if (one.tag != Der.SEQUENCE) throw new IOException("Invalid encoding for CertificatePolicyMap");
                    one.next().object();
                    one.next().object();
                }
            }
            case "2.5.29.35" -> {
                int seen = 0;
                for (Der one : sequence(value, "Invalid encoding for AuthorityKeyIdentifierExtension.").parts()) {
                    if ((seen & 1 << (one.tag & 3)) != 0) throw new IOException("Duplicate " + (one.tag == 0x80 ? "KeyIdentifier" : one.tag == 0xA1 ? "GeneralNames" : "SerialNumber") + " in AuthorityKeyIdentifier.");
                    seen |= 1 << (one.tag & 3);
                    if (one.tag == 0xA1) GeneralNames.read(new Der(Der.encode(Der.SEQUENCE, one.content())));
                    else if (one.tag == 0x82) new Der(Der.encode(Der.INTEGER, one.content())).integer();
                    else if (one.tag != 0x80) throw new IOException("Invalid encoding of AuthorityKeyIdentifierExtension.");
                }
            }
            case "2.5.29.36" -> {
                int seen = 0;
                for (Der one : sequence(value, "Sequence tag missing for PolicyConstraint.").parts()) {
                    if (one.tag != 0x80 && one.tag != 0x81) throw new IOException("Invalid encoding of PolicyConstraint");
                    if ((seen & 1 << (one.tag & 1)) != 0) throw new IOException("Duplicate " + (one.tag == 0x80 ? "requireExplicitPolicy" : "inhibitPolicyMapping") + "found in the PolicyConstraintsExtension");
                    seen |= 1 << (one.tag & 1);
                    new Der(Der.encode(Der.INTEGER, one.content())).number();
                }
            }
            case "2.5.29.37" -> {
                List<String> all = new ArrayList<>();
                for (Der one : sequence(value, "Invalid encoding for ExtendedKeyUsageExtension.").parts()) all.add(one.object());
                purposes = Collections.unmodifiableList(all);
            }
            case "2.5.29.54" -> {
                if (!isCritical) throw new IOException("Criticality cannot be false for InhibitAnyPolicy");
                Der number = whole(value);
                if (number.tag != Der.INTEGER) throw new IOException("Invalid encoding of InhibitAnyPolicy: data not integer");
                if (number.number() < -1) throw new IOException("Invalid value for skipCerts");
            }
            case "2.5.29.31" -> points(sequence(value, "Invalid encoding for CRLDistributionPoints extension."));
            case "2.5.29.46" -> points(sequence(value, "Invalid encoding for FreshestCRL extension."));
            case "1.3.6.1.5.5.7.1.1" -> places(sequence(value, "Invalid encoding for AuthorityInfoAccessExtension."));
            case "1.3.6.1.5.5.7.1.11" -> places(sequence(value, "Invalid encoding for SubjectInfoAccessExtension."));
            case "2.16.840.1.113730.1.1" -> whole(value).bits(Der.BITS);
            case "1.3.6.1.5.5.7.48.1.5" -> { }
            case "2.5.29.16", "2.5.29.28" -> {
                if (isCritical) throw Der.stop("the critical extension " + id + " of a certificate");
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static Der whole(byte[] value) throws IOException {
        Der all = new Der(value);
        if (all.size() != value.length) throw new IOException("extra data at the end");
        return all;
    }

    private static Der sequence(byte[] value, String wrong) throws IOException {
        Der all = whole(value);
        if (all.tag != Der.SEQUENCE) throw new IOException(wrong);
        return all;
    }

    private static int path(Der in) throws IOException {
        if (in.tag != Der.SEQUENCE) throw new IOException("Invalid encoding of BasicConstraints");
        if (!in.hasMore()) return -1;
        Der next = in.next();
        if (next.tag != 1) return -1;
        boolean isAuthority = next.truth();
        if (!in.hasMore()) return isAuthority ? Integer.MAX_VALUE : -1;
        next = in.next();
        if (next.tag != Der.INTEGER) throw new IOException("Invalid encoding of BasicConstraints");
        int path = next.number();
        return isAuthority ? path : -1;
    }

    /** Where to ask about certificates that are not valid any more. */
    private static void points(Der in) throws IOException {
        for (Der point : in.parts()) {
            if (point.tag != Der.SEQUENCE) throw new IOException("Invalid encoding of DistributionPoint.");
            boolean hasName = false;
            for (Der part : point.parts()) {
                if (part.tag == 0xA0) {
                    Der name = part.next();
                    if (name.tag == 0xA0) GeneralNames.read(new Der(Der.encode(Der.SEQUENCE, name.content())));
                    else if (name.tag != 0xA1) throw new IOException("Invalid DistributionPointName in DistributionPoint");
                    hasName = true;
                } else if (part.tag == 0xA2) {
                    GeneralNames.read(new Der(Der.encode(Der.SEQUENCE, part.content())));
                    hasName = true;
                } else if (part.tag == 0x81) {
                    part.bits(0x81);
                } else {
                    throw new IOException("Invalid encoding of DistributionPoint.");
                }
            }
            if (!hasName) throw new IOException("One of fullName, relativeName,  and crlIssuer has to be set");
        }
    }

    private static void places(Der in) throws IOException {
        for (Der place : in.parts()) {
            place.next().object();
            GeneralNames.one(place.next());
        }
    }

    private static void trees(Der in) throws IOException {
        int seen = 0;
        for (Der one : in.parts()) {
            if (one.tag != 0xA0 && one.tag != 0xA1) throw new IOException("Invalid encoding of NameConstraintsExtension.");
            if ((seen & 1 << (one.tag & 1)) != 0) throw new IOException("Duplicate " + (one.tag == 0xA0 ? "permitted" : "excluded") + " GeneralSubtrees in NameConstraintsExtension.");
            seen |= 1 << (one.tag & 1);
            for (Der tree : one.parts()) {
                if (tree.tag != Der.SEQUENCE) throw new IOException("Invalid encoding for GeneralSubtree.");
                GeneralNames.checkTree(tree.next());
                while (tree.hasMore()) {
                    Der end = tree.next();
                    if (end.tag != 0x80 && end.tag != 0x81) throw new IOException("Invalid encoding of GeneralSubtree.");
                    new Der(Der.encode(Der.INTEGER, end.content())).integer();
                }
            }
        }
    }
}
