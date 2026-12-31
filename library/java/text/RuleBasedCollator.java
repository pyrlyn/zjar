package java.text;

import java.util.Objects;
import sun.util.resources.Texts;

public class RuleBasedCollator extends Collator {
    private final CollationOrders orders;
    /** Not for a collator of a locale. */
    private final String rules;
    /** That of the locale. */
    private final int number;

    RuleBasedCollator(int number) {
        orders = Built.of(number);
        rules = null;
        this.number = number;
        setDecomposition(NO_DECOMPOSITION);
    }

    public RuleBasedCollator(String rules) throws ParseException {
        orders = new CollationRules(rules).orders;
        this.rules = rules;
        number = -1;
    }

    /** The orders of locales. Nothing changes them later. */
    private static final class Built {
        private static final CollationOrders[] ALL = new CollationOrders[CollationTable.LOCALES.length];

        static synchronized CollationOrders of(int number) {
            if (ALL[number] == null) ALL[number] = new CollationRules(number).orders;
            return ALL[number];
        }
    }

    public String getRules() {
        // Our rules for a locale give the same order, but are another text.
        if (rules == null) Texts.stop("the rules of the collator of a locale");
        return rules;
    }

    public CollationElementIterator getCollationElementIterator(String source) {
        return new CollationElementIterator(source, this, orders);
    }

    public CollationElementIterator getCollationElementIterator(CharacterIterator source) {
        return new CollationElementIterator(source, this, orders);
    }

    @Override
    public synchronized int compare(String source, String target) {
        if (source == null || target == null) throw new NullPointerException();
        int strength = getStrength();
        CollationElementIterator left = getCollationElementIterator(source);
        CollationElementIterator right = getCollationElementIterator(target);
        // What the later levels say counts only if the earlier ones are equal.
        int second = 0;
        int third = 0;
        // The first difference of the second level counts. In French it is the first after the last letter that is the same in both.
        boolean open = true;
        int a = left.next();
        int b = right.next();
        while (a != CollationElementIterator.NULLORDER && b != CollationElementIterator.NULLORDER) {
            int first = a >>> 16;
            int other = b >>> 16;
            if (first != other) {
                // An element without a first level counts only in the second one, also if it only has a third, and the other text waits.
                if (first == 0) {
                    if (a != 0 && open) {
                        second = 1;
                        open = false;
                    }
                    a = left.next();
                    continue;
                }
                if (other == 0) {
                    if (b != 0 && open) {
                        second = -1;
                        open = false;
                    }
                    b = right.next();
                    continue;
                }
                return first < other ? -1 : 1;
            }
            int secondLeft = a >> 8 & 0xFF;
            int secondRight = b >> 8 & 0xFF;
            if (secondLeft != secondRight) {
                if (open) second = secondLeft < secondRight ? -1 : 1;
                open = false;
            } else if (third == 0 && a != b) {
                third = (a & 0xFF) < (b & 0xFF) ? -1 : 1;
            }
            if (orders.french && a == b && first != 0) open = true;
            a = left.next();
            b = right.next();
        }
        for (; a != CollationElementIterator.NULLORDER; a = left.next()) {
            if (a >>> 16 != 0) return 1;
            if (a >>> 8 != 0 && open) {
                second = 1;
                open = false;
            }
        }
        for (; b != CollationElementIterator.NULLORDER; b = right.next()) {
            if (b >>> 16 != 0) return -1;
            if (b >>> 8 != 0 && open) {
                second = -1;
                open = false;
            }
        }
        if (strength >= SECONDARY && second != 0) return second;
        if (strength >= TERTIARY && third != 0) return third;
        if (strength < IDENTICAL) return 0;
        return CollationElementIterator.apart(source, getDecomposition()).compareTo(CollationElementIterator.apart(target, getDecomposition()));
    }

    @Override
    public synchronized CollationKey getCollationKey(String source) {
        if (source == null) return null;
        int strength = getStrength();
        StringBuilder first = new StringBuilder();
        StringBuilder second = new StringBuilder();
        StringBuilder third = new StringBuilder();
        CollationElementIterator all = getCollationElementIterator(source);
        // The accents without a letter stay in their order in French, everything else is turned around.
        int from = 0;
        for (int order = all.next(); order != CollationElementIterator.NULLORDER; order = all.next()) {
            int its = order >>> 16;
            char accent = (char) ((order >> 8 & 0xFF) + 1);
            if (its != 0) {
                first.append((char) (its + 1));
                if (orders.french) turn(second, from);
                second.append(accent);
                from = second.length();
                third.append((char) ((order & 0xFF) + 1));
            } else {
                if (accent != 1) second.append((char) (accent + orders.accents));
                if ((order & 0xFF) != 0) third.append((char) ((order & 0xFF) + 1 + orders.cases));
            }
        }
        if (orders.french) {
            turn(second, from);
            second.reverse();
        }
        StringBuilder key = first.append('\0');
        if (strength >= SECONDARY) key.append(second);
        key.append('\0');
        if (strength >= TERTIARY) key.append(third);
        if (strength == IDENTICAL) key.append('\0').append(CollationElementIterator.apart(source, getDecomposition()));
        return new OrderKey(source, key.toString());
    }

    private static void turn(StringBuilder text, int from) {
        for (int i = from, k = text.length() - 1; i < k; i++, k--) {
            char c = text.charAt(i);
            text.setCharAt(i, text.charAt(k));
            text.setCharAt(k, c);
        }
    }

    @Override
    public Object clone() {
        return super.clone();
    }

    @Override
    public boolean equals(Object obj) {
        return super.equals(obj) && number == ((RuleBasedCollator) obj).number && Objects.equals(rules, ((RuleBasedCollator) obj).rules);
    }

    @Override
    public int hashCode() {
        return rules == null ? CollationTable.HASHES[number] : rules.hashCode();
    }
}
