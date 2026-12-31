package java.text;

import java.util.ArrayList;
import sun.util.resources.Texts;

/** Reads the rules of a collator. */
final class CollationRules {
    private static final class Entry {
        final char strength;
        final String text;
        String more;

        Entry(char strength, String text, String more) {
            this.strength = strength;
            this.text = text;
            this.more = more;
        }

        @Override
        public String toString() {
            return strength + quoted(text) + (more.isEmpty() ? "" : "/" + quoted(more));
        }

        private static String quoted(String text) {
            char c = text.isEmpty() ? ' ' : text.charAt(0);
            // Java names the character 0x10 where it means the blank, 0x20.
            return c == 0x10 || c == '\t' || c == '\n' || c == '\f' || c == '\r' || isMark(c) || Character.isSpaceChar(c) ? "'" + text + "'" : text;
        }
    }

    final CollationOrders orders = new CollationOrders();
    private final ArrayList<Entry> entries = new ArrayList<>();
    private Entry last;
    private Entry end;

    CollationRules(String rules) throws ParseException {
        if (rules.isEmpty()) throw new ParseException("Build rules empty.", 0);
        read(apart(rules));
        number();
    }

    /** Those of a locale. */
    CollationRules(int locale) {
        try {
            read(CollationTable.rules(locale));
        } catch (ParseException e) {
            throw new AssertionError(e);
        }
        number();
    }

    /** ASCII that needs quotes in rules. The exclamation mark does not. */
    private static boolean isMark(int c) {
        return c > ' ' && c < 0x7F && c != '!' && c != '\'' && !(c >= '0' && c <= '9' || (c | 0x20) >= 'a' && (c | 0x20) <= 'z');
    }

    /** Each character apart, but not the syllables of Hangul. A mark that comes out of a character is quoted. */
    private static String apart(String rules) {
        StringBuilder all = new StringBuilder();
        for (int at = 0; at < rules.length(); at++) {
            char c = rules.charAt(at);
            // After a pair of surrogates Java 17 leaves some of what follows as it is, and half of a pair it can take for the end.
            if (Character.isSurrogate(c)) Texts.stop("a character above U+FFFF in the rules of a collator");
            String text = String.valueOf(c);
            String parts = c < 0xC0 || c >= 0xAC00 && c <= 0xD7A3 ? text : Normalizer.normalize(text, Normalizer.Form.NFD);
            if (!parts.equals(text) && isMark(parts.charAt(0))) {
                all.append('\'').append(parts.charAt(0)).append('\'').append(parts, 1, parts.length());
            } else {
                all.append(parts);
            }
        }
        return all.toString();
    }

    private void read(String rules) throws ParseException {
        char strength = 0;
        StringBuilder text = new StringBuilder();
        StringBuilder more = new StringBuilder();
        boolean inText = true;
        boolean quoted = false;
        for (int at = 0; at <= rules.length(); at++) {
            char c = at < rules.length() ? rules.charAt(at) : 0;
            StringBuilder to = inText ? text : more;
            if (quoted) {
                if (at == rules.length()) break;
                if (c == '\'') quoted = false; else to.append(c);
                continue;
            }
            if (at == rules.length()) break;
            switch (c) {
                case '=', ',', ';', '<', '&' -> {
                    if (strength != 0) {
                        if (text.length() == 0) throw new ParseException("missing chars (=,;<&): " + rules.substring(at, Math.min(at + 10, rules.length())), at);
                        add(new Entry(strength, text.toString(), more.toString()));
                        text.setLength(0);
                        more.setLength(0);
                        inText = true;
                    }
                    strength = c;
                }
                case '\'' -> {
                    quoted = true;
                    // The first after the quote counts as it is, also another quote.
                    c = rules.charAt(++at);
                    to.append(c);
                }
                case '\t', '\n', '\f', '\r', ' ' -> {}
                case '/' -> inText = false;
                default -> {
                    if (strength == 0) throw new ParseException("missing char (=,;<&) : " + rules.substring(at, Math.min(at + 10, rules.length())), at);
                    if (isMark(c) && c != '@') throw new ParseException("Unquoted punctuation character : " + Integer.toString(c, 16), at);
                    to.append(c);
                }
            }
        }
        if (strength != 0) {
            if (text.length() == 0) throw new ParseException("missing chars (=,;<&): ", rules.length());
            add(new Entry(strength, text.toString(), more.toString()));
        }
    }

    private int find(String text) {
        for (int i = entries.size() - 1; i >= 0; i--) if (entries.get(i).text.equals(text)) return i;
        return -1;
    }

    private void add(Entry entry) throws ParseException {
        boolean same = last != null && last.text.equals(entry.text) && last.more.equals(entry.more);
        if (entry.strength == '&') {
            if (!same) last = entry;
            return;
        }
        if (same) {
            if (entry.strength != '=') throw new ParseException("The entries " + last + " and " + entry + " are adjacent in the rules, but have conflicting strengths: A character can't be unequal to itself.", -1);
            return;
        }
        int old = find(entry.text);
        if (old >= 0) entries.remove(old);
        int place = 0;
        boolean goesOn = true;
        if (last != null) {
            place = find(last.text) + 1;
            if (last.strength != '&') {
                if (place == 0) throw new ParseException("couldn't find last entry: " + last, -1);
            } else {
                // The last entry that the string begins with, also if a longer one stands before it.
                place = entries.size();
                while (place > 0 && !last.text.startsWith(entries.get(place - 1).text)) place--;
                if (place == 0) throw new ParseException("couldn't find: " + last, -1);
                String rest = last.text.substring(entries.get(place - 1).text.length());
                entry.more = rest + entry.more;
                goesOn = rest.isEmpty();
            }
        }
        entries.add(place, entry);
        if (place == entries.size() - 1) end = entry;
        // After an entry with the rest of a string Java goes on after what was last put at the end, also if that has moved since.
        last = goesOn ? entry : end;
    }

    private void number() {
        int order = 0;
        ArrayList<String> more = new ArrayList<>();
        for (Entry entry : entries) {
            if (order < 0x10000) {
                if (entry.strength == ';') orders.accents++;
                if (entry.strength == ',') orders.cases++;
            }
            switch (entry.strength) {
                case '<' -> order = (order & 0xFFFF0000) + 0x10000;
                case ';' -> order = (order & 0xFFFFFF00) + 0x100;
                case ',' -> order++;
                default -> {}
            }
            String text = entry.text;
            if (text.length() > 1) {
                char c = text.charAt(text.length() - 1);
                if (c == '@' || c == '!') {
                    if (c == '@') orders.french = true; else orders.turnsVowels = true;
                    text = text.substring(0, text.length() - 1);
                }
            }
            int value = order;
            if (!entry.more.isEmpty()) {
                int[] all = new int[1 + entry.more.codePointCount(0, entry.more.length())];
                all[0] = order;
                int k = 1;
                for (int at = 0; at < entry.more.length(); at += Character.charCount(entry.more.codePointAt(at))) {
                    int c = entry.more.codePointAt(at);
                    int known = orders.single(c);
                    // What Java 17 makes of the character 0 before it has an order.
                    all[k++] = c == 0 && known == CollationOrders.NONE ? 0x70000000 : known;
                }
                value = orders.add(all);
                more.add(entry.more);
            }
            if (text.codePointCount(0, text.length()) > 1) orders.setString(text, value); else orders.setSingle(text.codePointAt(0), value);
        }
        for (int i = 0; i < more.size(); i++) {
            int[] all = orders.expansions().get(i);
            int k = 1;
            for (int at = 0; at < more.get(i).length(); at += Character.charCount(more.get(i).codePointAt(at))) {
                int c = more.get(i).codePointAt(at);
                int value = orders.single(c);
                if (all[k] == CollationOrders.NONE) all[k] = value == CollationOrders.NONE ? (char) c : value;
                k++;
            }
        }
        compose();
    }

    /** Characters with accents have the order of their parts, if the rules name all of these. */
    private void compose() {
        for (int c : Normalizer.composed()) {
            String parts = Normalizer.normalize(new String(Character.toChars(c)), Normalizer.Form.NFD);
            if (orders.of(c) != CollationOrders.NONE) continue;
            int count = parts.codePointCount(0, parts.length());
            if (count == 1) {
                int value = orders.single(parts.codePointAt(0));
                if (value != CollationOrders.NONE) orders.set(c, value);
                continue;
            }
            int whole = orders.string(parts);
            if (whole != CollationOrders.NONE) {
                orders.set(c, whole);
                continue;
            }
            int[] all = new int[count];
            int k = 0;
            for (int at = 0; at < parts.length() && k >= 0; at += Character.charCount(parts.codePointAt(at))) {
                int value = orders.single(parts.codePointAt(at));
                if (value == CollationOrders.NONE) k = -1; else all[k++] = value;
            }
            if (k > 0) orders.set(c, orders.add(all));
        }
    }
}
