package java.text;

import java.math.BigInteger;
import java.util.ArrayList;

/** Which numbers have which plural: rules as `one:i = 1 and v = 0;few:n % 10 = 2..4`. */
final class Plurals {
    private static final String[] NAMES = {"zero", "one", "two", "few", "many", "other"};

    /** One comparison of a rule. */
    private static final class Relation {
        /** 'n' for the number and 'i' for its whole part, which are the same here. All others are 0. */
        final char of;
        final BigInteger rest;
        final boolean equal;
        /** The first and the last of each range. */
        final BigInteger[] ranges;
        /** Whether no other one must hold, too. */
        final boolean last;

        Relation(char of, BigInteger rest, boolean equal, BigInteger[] ranges, boolean last) {
            this.of = of;
            this.rest = rest;
            this.equal = equal;
            this.ranges = ranges;
            this.last = last;
        }

        boolean holds(int number) {
            BigInteger value = BigInteger.valueOf(of == 'n' || of == 'i' ? number : 0);
            if (rest != null && rest.signum() == 0) return !equal;
            if (rest != null) value = value.remainder(rest);
            for (int i = 0; i < ranges.length; i += 2) if (ranges[i].compareTo(value) <= 0 && ranges[i + 1].compareTo(value) >= 0) return equal;
            return !equal;
        }
    }

    private final String text;
    private int at;
    private final ArrayList<String> names = new ArrayList<>();
    private final ArrayList<String> conditions = new ArrayList<>();
    private final ArrayList<Relation[]> rules = new ArrayList<>();

    Plurals(String text) {
        this.text = text;
        space();
        while (at < text.length()) {
            if (take(";")) continue;
            String name = name(text, at);
            if (name == null || name.equals("other")) throw wrong();
            at += name.length() + 1;
            space();
            int first = at;
            ArrayList<Relation> all = new ArrayList<>();
            do all.add(relation());
            while (!all.get(all.size() - 1).last || take("or"));
            String condition = text.substring(first, at).trim();
            if (at < text.length() && !take(";")) throw wrong();
            int before = names.indexOf(name);
            if (before >= 0) throw new IllegalArgumentException(new IllegalStateException("Duplicate key " + name + " (attempted merging values " + conditions.get(before) + " and " + condition + ")"));
            names.add(name);
            conditions.add(condition);
            rules.add(all.toArray(new Relation[0]));
        }
    }

    /** The one that stands here before a colon, or null. */
    static String name(String text, int at) {
        for (String name : NAMES) if (text.startsWith(name, at) && text.startsWith(":", at + name.length())) return name;
        return null;
    }

    private IllegalArgumentException wrong() {
        return new IllegalArgumentException("Invalid plural rules syntax: " + text);
    }

    private void space() {
        while (at < text.length() && (text.charAt(at) == ' ' || text.charAt(at) >= '\t' && text.charAt(at) <= '\r')) at++;
    }

    private boolean take(String what) {
        space();
        if (!text.startsWith(what, at)) return false;
        at += what.length();
        space();
        return true;
    }

    private String word() {
        int start = at;
        while (at < text.length() && text.charAt(at) >= 'a' && text.charAt(at) <= 'z') at++;
        return text.substring(start, at);
    }

    private BigInteger number() {
        int start = at;
        while (at < text.length() && text.charAt(at) >= '0' && text.charAt(at) <= '9') at++;
        if (at == start) throw wrong();
        return new BigInteger(text.substring(start, at));
    }

    private Relation relation() {
        String of = word();
        if (of.length() != 1 || "niftvwe".indexOf(of) < 0) throw wrong();
        BigInteger rest = take("%") ? number() : null;
        boolean equal = !take("!=");
        if (equal && !take("=")) throw wrong();
        ArrayList<BigInteger> ranges = new ArrayList<>();
        do {
            BigInteger first = number();
            ranges.add(first);
            boolean range = text.startsWith("..", at);
            if (range) at += 2;
            ranges.add(range ? number() : first);
        } while (take(","));
        boolean and = take("and");
        return new Relation(of.charAt(0), rest, equal, ranges.toArray(new BigInteger[0]), !and);
    }

    /** The name for a number. */
    String of(int number) {
        for (int i = 0; i < rules.size(); i++) {
            boolean holds = true;
            for (Relation relation : rules.get(i)) {
                holds &= relation.holds(number);
                if (relation.last && holds) return names.get(i);
                if (relation.last) holds = true;
            }
        }
        return "other";
    }
}
