package com.example;

import java.text.CharacterIterator;
import java.text.CollationElementIterator;
import java.text.CollationKey;
import java.text.Collator;
import java.text.ParseException;
import java.text.RuleBasedCollator;
import java.text.StringCharacterIterator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Sorting with collators, keys, own subclasses, iterators and errors. */
public class Main {
    /** Compares by length, for what Collator does itself. */
    private static final class ByLength extends Collator {
        @Override
        public int compare(String source, String target) {
            return Integer.compare(source.length(), target.length());
        }

        @Override
        public CollationKey getCollationKey(String source) {
            return new Length(source);
        }

        @Override
        public int hashCode() {
            return 5;
        }
    }

    private static final class Length extends CollationKey {
        Length(String source) {
            super(source);
        }

        @Override
        public int compareTo(CollationKey target) {
            return getSourceString().length() - target.getSourceString().length();
        }

        @Override
        public byte[] toByteArray() {
            return new byte[] {(byte) getSourceString().length()};
        }
    }

    private interface Action {
        Object run() throws Exception;
    }

    private static void attempt(String name, Action action) {
        try {
            System.out.println(name + ": " + action.run());
        } catch (ParseException e) {
            System.out.println(name + ": " + e.getMessage() + " at " + e.getErrorOffset());
        } catch (NullPointerException | ClassCastException e) {
            System.out.println(name + ": " + e.getClass().getName());
        } catch (Exception e) {
            System.out.println(name + ": " + e);
        }
    }

    private static String sorted(Collator collator, String... words) {
        String[] all = words.clone();
        Arrays.sort(all, collator);
        return String.join(" ", all);
    }

    private static String orders(CollationElementIterator all) {
        StringBuilder to = new StringBuilder();
        for (int order; (order = all.next()) != CollationElementIterator.NULLORDER; ) {
            to.append(CollationElementIterator.primaryOrder(order)).append('.').append(CollationElementIterator.secondaryOrder(order)).append('.').append(CollationElementIterator.tertiaryOrder(order)).append('@').append(all.getOffset()).append(' ');
        }
        return to.toString().trim();
    }

    public static void main(String[] args) throws Exception {
        String[] words = {"zebra", "\u00e9t\u00e9", "Apple", "apple", "ete", "\u00c4pfel", "Zebra", "co-op", "coop", "cot\u00e9", "c\u00f4te", "cote", "c\u00f4t\u00e9", "\u00e5ngstr\u00f6m", "aardvark", "chata", "cihla", "llama", "luz", "\u00f1and\u00fa", "nube", ""};
        for (String name : new String[] {"en", "sv", "da", "fr-CA", "fr", "cs", "es", "de", "und"}) System.out.println(name + ": " + sorted(Collator.getInstance(Locale.forLanguageTag(name)), words));
        System.out.println(Collator.getInstance().equals(Collator.getInstance(Locale.US)) + " " + Collator.getInstance(Locale.GERMAN).equals(Collator.getInstance(Locale.US)));

        Collator english = Collator.getInstance(Locale.ENGLISH);
        for (int strength = Collator.PRIMARY; strength <= Collator.IDENTICAL; strength++) {
            english.setStrength(strength);
            System.out.println(strength + " " + english.equals("a", "A") + english.equals("a", "\u00e1") + english.equals("a", "b") + english.equals("a", "a\u0001") + " " + english.compare("a", "\u00e1") + english.compare("A", "a") + " " + english.hashCode());
        }
        Collator copy = (Collator) english.clone();
        copy.setStrength(Collator.SECONDARY);
        System.out.println(english.getStrength() + " " + copy.getStrength() + " " + english.equals(copy) + " " + (copy.getClass() == english.getClass()));
        copy.setStrength(english.getStrength());
        System.out.println(english.equals(copy) + " " + english.equals(null) + " " + english.equals((Object) "a") + " " + (english.hashCode() == copy.hashCode()));

        Map<CollationKey, String> keys = new TreeMap<>();
        Map<CollationKey, Integer> counts = new HashMap<>();
        Collator plain = Collator.getInstance(Locale.ENGLISH);
        plain.setStrength(Collator.PRIMARY);
        for (String word : words) {
            keys.put(plain.getCollationKey(word), word);
            counts.merge(plain.getCollationKey(word), 1, Integer::sum);
        }
        System.out.println(keys.values());
        List<String> several = new ArrayList<>();
        for (Map.Entry<CollationKey, Integer> each : counts.entrySet()) if (each.getValue() > 1) several.add(each.getKey().getSourceString() + each.getValue());
        several.sort(plain);
        System.out.println(several);
        CollationKey key = plain.getCollationKey("Abc");
        System.out.println(key.getSourceString() + " " + Arrays.toString(key.toByteArray()) + " " + key.equals(plain.getCollationKey("abC")) + key.equals("Abc") + key.equals(null) + " " + key.compareTo(plain.getCollationKey("abd")) + " " + plain.getCollationKey(null));

        RuleBasedCollator own = new RuleBasedCollator("< c < b, B < a, A < ch ; x & b < y");
        System.out.println(own.getRules() + " " + own.hashCode() + " " + own.getStrength() + own.getDecomposition() + " " + sorted(own, "a", "A", "b", "c", "ch", "B", "x", "y", "ca", "q"));
        System.out.println(own.equals(new RuleBasedCollator(own.getRules())) + " " + own.equals(new RuleBasedCollator("< c")) + " " + own.clone().equals(own));
        System.out.println(new TreeSet<>(own) {{ add("ch"); add("a"); add("c"); add("a"); }});
        System.out.println(orders(own.getCollationElementIterator("cha\u00e1q")));

        Collator lengths = new ByLength();
        System.out.println(sorted(lengths, "ccc", "a", "bb") + " " + lengths.equals("ab", "cd") + " " + lengths.getStrength() + lengths.getDecomposition() + " " + lengths.equals(new ByLength()) + lengths.equals(english) + " " + lengths.compare((Object) "a", "bb") + " " + lengths.getCollationKey("abc").toByteArray()[0]);

        RuleBasedCollator root = (RuleBasedCollator) Collator.getInstance(Locale.ROOT);
        CharacterIterator part = new StringCharacterIterator("abcdef", 0, 3, 1);
        CollationElementIterator all = root.getCollationElementIterator(part);
        System.out.println(orders(all) + " " + part.getIndex() + " " + all.getMaxExpansion(0) + " " + all.next());
        all.setText("\u00c6b");
        System.out.println(orders(all) + " " + all.getOffset());
        all.reset();
        all.next();
        System.out.println(all.getOffset() + " " + all.previous() + " " + all.getOffset());
        all.setText(new StringCharacterIterator("xyz"));
        System.out.println(orders(all));
        all.setText("");
        System.out.println(all.getOffset() + " " + all.next() + " " + all.previous());

        attempt("strength", () -> { root.setStrength(4); return "none"; });
        attempt("strength below", () -> { root.setStrength(-1); return "none"; });
        attempt("decomposition", () -> { root.setDecomposition(3); return "none"; });
        attempt("null", () -> root.compare("a", null));
        attempt("null first", () -> root.compare(null, "a"));
        attempt("objects", () -> root.compare((Object) 1, "a"));
        attempt("no locale", () -> Collator.getInstance(null));
        attempt("no rules", () -> new RuleBasedCollator(null));
        attempt("no text", () -> root.getCollationElementIterator((String) null));
        attempt("no iterator", () -> root.getCollationElementIterator((CharacterIterator) null));
        attempt("set no text", () -> { root.getCollationElementIterator("a").setText((String) null); return "none"; });
        attempt("set no iterator", () -> { root.getCollationElementIterator("a").setText((CharacterIterator) null); return "none"; });
        attempt("set no text for none", () -> { root.getCollationElementIterator("").setText((String) null); return "none"; });
        attempt("offset", () -> { root.getCollationElementIterator("abc").setOffset(4); return "none"; });
        attempt("offset below", () -> { root.getCollationElementIterator("abc").setOffset(-1); return "none"; });
        for (String rules : new String[] {"", "a", "<", "< a <", "& q < a", "< a & b < c", "< 'a", "< a ! b", "< a / ", "< a - b", "<a<b<a", "=a", ";a", "<a,b;c=d"}) attempt('[' + rules + ']', () -> sorted(new RuleBasedCollator(rules), "b", "a", "d", "c"));
    }
}
