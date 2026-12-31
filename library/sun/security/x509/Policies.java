package sun.security.x509;

import java.io.IOException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.PKIXReason;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import sun.security.util.Der;

/** The policies of a chain (RFC 5280, section 6.1). Nobody asks which are left, only whether there are any. */
final class Policies {
    private static final String ANY = "2.5.29.32.0";

    /** Those that the next certificate may have, for each that the last one had. Null if there are none. */
    private List<Set<String>> left = List.of(Set.of(ANY));
    private int explicit;
    private int mapping;
    private int any;

    Policies(int length) {
        explicit = length + 1;
        mapping = length + 1;
        any = length + 1;
    }

    void check(X509Certificate one, boolean isLast) throws CertPathValidatorException, IOException {
        boolean isSelfIssued = Paths.isSelfIssued(one);
        List<String> own = read(one);
        left = left == null || own == null ? null : next(own, any > 0 || !isLast && isSelfIssued);
        if (explicit <= 0 && left == null) throw missing();
        if (!isLast && left != null) map(one);
        if (!isSelfIssued) {
            explicit = Math.max(explicit - 1, 0);
            mapping = Math.max(mapping - 1, 0);
            any = Math.max(any - 1, 0);
        }
        Der limits = Paths.value(one, Paths.LIMITS_OF_POLICIES);
        if (limits != null) {
            for (Der limit : limits.parts()) {
                int number = new Der(Der.encode(Der.INTEGER, limit.content())).number();
                if (limit.tag == 0x80) {
                    if (!isLast || number == 0) explicit = Math.min(explicit, number);
                } else {
                    mapping = Math.min(mapping, number);
                }
            }
        }
        Der inhibit = Paths.value(one, Paths.NO_ANY_POLICY);
        if (inhibit != null) any = Math.min(any, inhibit.number());
        if (isLast && explicit <= 0 && left == null) throw missing();
    }

    private static CertPathValidatorException missing() {
        return Paths.problem("non-null policy tree required and policy tree is null", PKIXReason.INVALID_POLICY);
    }

    private static List<String> read(X509Certificate one) throws IOException {
        Der value = Paths.value(one, Paths.POLICIES);
        if (value == null) return null;
        List<String> all = new ArrayList<>();
        for (Der policy : value.parts()) all.add(policy.next().object());
        return all;
    }

    private List<Set<String>> next(List<String> own, boolean mayBeAny) {
        List<Set<String>> next = new ArrayList<>();
        for (String policy : own) {
            if (policy.equals(ANY)) continue;
            boolean isExpected = false;
            for (Set<String> expected : left) isExpected |= expected.contains(policy);
            if (isExpected || left.contains(Set.of(ANY))) next.add(Set.of(policy));
        }
        if (own.contains(ANY) && mayBeAny) {
            Set<String> seen = new HashSet<>(own);
            for (Set<String> expected : left) for (String policy : expected) if (policy.equals(ANY) || seen.add(policy)) next.add(Set.of(policy));
        }
        return next.isEmpty() ? null : next;
    }

    private void map(X509Certificate one) throws CertPathValidatorException, IOException {
        Der value = Paths.value(one, Paths.MAPPINGS);
        if (value == null) return;
        Map<String, Set<String>> all = new HashMap<>();
        for (Der pair : value.parts()) {
            String from = pair.next().object();
            String to = pair.next().object();
            if (from.equals(ANY)) throw Paths.problem("encountered an issuerDomainPolicy of ANY_POLICY", PKIXReason.INVALID_POLICY);
            if (to.equals(ANY)) throw Paths.problem("encountered a subjectDomainPolicy of ANY_POLICY", PKIXReason.INVALID_POLICY);
            all.computeIfAbsent(from, key -> new HashSet<>()).add(to);
        }
        List<Set<String>> mapped = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Set<String> policy : left) {
            String name = policy.iterator().next();
            seen.add(name);
            Set<String> to = all.get(name);
            if (to == null) mapped.add(policy);
            else if (mapping > 0) mapped.add(to);
        }
        if (mapping > 0 && left.contains(Set.of(ANY))) for (Map.Entry<String, Set<String>> pair : all.entrySet()) if (seen.add(pair.getKey())) mapped.add(pair.getValue());
        left = mapped.isEmpty() ? null : mapped;
    }
}
