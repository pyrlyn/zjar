package java.util;

import java.util.Locale.FilteringMode;
import java.util.Locale.LanguageRange;

/** Which tags the ranges of a person take: the filters and the lookup of RFC 4647. */
final class LanguageRanges {
    private LanguageRanges() {}

    /** What each language is replaced with, read from the table at the first use. */
    private static final class Languages {
        static final Map<String, String[]> ALL = read();

        private static Map<String, String[]> read() {
            Map<String, String[]> all = new HashMap<>();
            for (String line : LanguageEquivalents.LANGUAGES.split(";")) {
                int space = line.indexOf(' ');
                all.put(line.substring(0, space), line.substring(space + 1).split(" "));
            }
            return all;
        }
    }

    static List<LanguageRange> parse(String ranges) {
        ranges = ranges.replace(" ", "").toLowerCase(Locale.ROOT);
        if (ranges.startsWith("accept-language:")) ranges = ranges.substring("accept-language:".length());
        List<LanguageRange> all = new ArrayList<>();
        Set<String> known = new HashSet<>();
        for (String one : ranges.split(",")) {
            int at = one.indexOf(";q=");
            String range = at < 0 ? one : one.substring(0, at);
            double weight = at < 0 ? LanguageRange.MAX_WEIGHT : weight(range, one.substring(at + 3));
            if (known.contains(range)) continue;
            int place = 0;
            while (place < all.size() && all.get(place).getWeight() >= weight) place++;
            add(all, known, place, range, weight);
            String other = otherPart(range);
            if (other != null) add(all, known, place + 1, other, weight);
            // The table has them in the order of the result, and each goes before the ones that are there.
            String[] others = otherLanguages(range);
            for (int i = others.length - 1; i >= 0; i--) {
                add(all, known, place + 1, others[i], weight);
                other = otherPart(others[i]);
                if (other != null) add(all, known, place + 1, other, weight);
            }
        }
        return all;
    }

    private static void add(List<LanguageRange> all, Set<String> known, int place, String range, double weight) {
        if (known.contains(range)) return;
        all.add(place, new LanguageRange(range, weight));
        known.add(range);
    }

    private static double weight(String range, String text) {
        double weight;
        try {
            weight = Double.parseDouble(text);
        } catch (NumberFormatException wrong) {
            throw new IllegalArgumentException("weight=\"" + text + "\" for language range \"" + range + "\"");
        }
        if (weight < LanguageRange.MIN_WEIGHT || weight > LanguageRange.MAX_WEIGHT) {
            throw new IllegalArgumentException("weight=" + weight + " for language range \"" + range + "\". It must be between "
                    + LanguageRange.MIN_WEIGHT + " and " + LanguageRange.MAX_WEIGHT + ".");
        }
        return weight;
    }

    private static String[] otherLanguages(String range) {
        for (String start = range; ; start = start.substring(0, start.lastIndexOf('-'))) {
            String[] others = Languages.ALL.get(start);
            if (others != null) {
                String[] all = new String[others.length];
                for (int i = 0; i < all.length; i++) all[i] = others[i] + range.substring(start.length());
                return all;
            }
            if (start.indexOf('-') < 0) return new String[0];
        }
    }

    /** The range with another region or variant, or null. What follows a part of one character is none. */
    private static String otherPart(String range) {
        int end = range.length();
        for (int i = range.indexOf('-'); i >= 0 && i + 2 < end; i = range.indexOf('-', i + 1)) {
            if (range.charAt(i + 2) == '-') {
                end = i;
                break;
            }
        }
        for (String part : LanguageEquivalents.PARTS) {
            int space = part.indexOf(' ');
            String from = "-" + part.substring(0, space);
            int at = range.indexOf(from);
            if (at < 0 || at >= end) continue;
            int after = at + from.length();
            if (after == range.length() || range.charAt(after) == '-') return range.substring(0, at + 1) + part.substring(space + 1) + range.substring(after);
        }
        return null;
    }

    static List<LanguageRange> mapEquivalents(List<LanguageRange> priorityList, Map<String, List<String>> map) {
        if (priorityList.isEmpty()) return new ArrayList<>();
        if (map == null || map.isEmpty()) return new ArrayList<>(priorityList);
        Map<String, List<String>> lower = new HashMap<>();
        for (String key : map.keySet()) lower.put(key.toLowerCase(Locale.ROOT), map.get(key));
        List<LanguageRange> all = new ArrayList<>();
        for (LanguageRange range : priorityList) {
            String text = range.getRange();
            String start = text;
            while (!lower.containsKey(start) && start.indexOf('-') >= 0) start = start.substring(0, start.lastIndexOf('-'));
            if (!lower.containsKey(start)) {
                all.add(range);
                continue;
            }
            List<String> others = lower.get(start);
            if (others != null) for (String other : others) all.add(new LanguageRange(other + text.substring(start.length()), range.getWeight()));
        }
        return all;
    }

    static List<String> filterTags(List<LanguageRange> priorityList, Collection<String> tags, FilteringMode mode) {
        if (priorityList.isEmpty() || tags.isEmpty()) return new ArrayList<>();
        boolean extended = mode == FilteringMode.EXTENDED_FILTERING;
        List<LanguageRange> taken = new ArrayList<>();
        for (LanguageRange lr : priorityList) {
            String range = lr.getRange();
            if (range.startsWith("*-") || range.contains("-*")) {
                if (mode == FilteringMode.AUTOSELECT_FILTERING) {
                    extended = true;
                } else if (mode == FilteringMode.MAP_EXTENDED_RANGES) {
                    range = range.charAt(0) == '*' ? "*" : range.replace("-*", "");
                    lr = new LanguageRange(range, lr.getWeight());
                } else if (mode == FilteringMode.REJECT_EXTENDED_RANGES) {
                    throw new IllegalArgumentException("An extended range \"" + range + "\" found in REJECT_EXTENDED_RANGES mode.");
                } else if (mode != FilteringMode.EXTENDED_FILTERING) {
                    continue;
                }
            }
            taken.add(lr);
        }
        List<LanguageRange> wanted = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        // Of a list that is not sorted, all behind the first refused one is refused too.
        for (LanguageRange lr : taken) {
            if (refused.isEmpty() && lr.getWeight() != 0) wanted.add(lr);
            else if (lr.getRange().equals("*")) return new ArrayList<>();
            else refused.add(lr.getRange());
        }
        List<String> all = new ArrayList<>();
        Set<String> known = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (LanguageRange lr : wanted) {
            String range = lr.getRange();
            if (range.equals("*")) return others(tags, refused, extended);
            for (String tag : tags) {
                String lower = tag.toLowerCase(Locale.ROOT);
                if (takes(range, lower, extended) && !takesAny(refused, lower, extended) && known.add(tag)) all.add(tag);
            }
        }
        return all;
    }

    /** All tags but the refused ones, each once. */
    private static List<String> others(Collection<String> tags, List<String> refused, boolean extended) {
        List<String> all = new ArrayList<>();
        Set<String> known = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (String tag : tags) {
            if ((refused.isEmpty() || !takesAny(refused, tag.toLowerCase(Locale.ROOT), extended)) && known.add(tag)) all.add(tag);
        }
        return all;
    }

    private static boolean takesAny(List<String> ranges, String tag, boolean extended) {
        for (String range : ranges) if (takes(range, tag, extended)) return true;
        return false;
    }

    private static boolean takes(String range, String tag, boolean extended) {
        if (!extended) return tag.startsWith(range) && (tag.length() == range.length() || tag.charAt(range.length()) == '-');
        String[] wanted = range.split("-");
        String[] parts = tag.split("-");
        if (!wanted[0].equals(parts[0]) && !wanted[0].equals("*")) return false;
        int i = 1;
        int j = 1;
        while (i < wanted.length && j < parts.length) {
            if (wanted[i].equals("*")) {
                i++;
            } else if (wanted[i].equals(parts[j])) {
                i++;
                j++;
            } else if (parts[j].length() == 1) {
                return false;
            } else {
                j++;
            }
        }
        return i == wanted.length;
    }

    static List<Locale> filter(List<LanguageRange> priorityList, Collection<Locale> locales, FilteringMode mode) {
        if (priorityList.isEmpty() || locales.isEmpty()) return new ArrayList<>();
        List<String> tags = new ArrayList<>();
        for (Locale locale : locales) tags.add(locale.toLanguageTag());
        List<Locale> all = new ArrayList<>();
        for (String tag : filterTags(priorityList, tags, mode)) all.add(Locale.forLanguageTag(tag));
        return all;
    }

    static String lookupTag(List<LanguageRange> priorityList, Collection<String> tags) {
        if (priorityList.isEmpty() || tags.isEmpty()) return null;
        List<LanguageRange> wanted = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        for (LanguageRange range : priorityList) {
            if (refused.isEmpty() && range.getWeight() != 0) wanted.add(range);
            else refused.add(range.getRange());
        }
        for (LanguageRange range : wanted) {
            if (range.getRange().equals("*")) continue;
            for (String part = range.getRange(); part != null; part = shorter(part)) {
                for (String tag : tags) {
                    String lower = tag.toLowerCase(Locale.ROOT);
                    if (same(part, lower) && !refuses(refused, lower)) return tag;
                }
            }
        }
        return null;
    }

    private static boolean refuses(List<String> refused, String tag) {
        for (String range : refused) {
            if (range.equals("*")) continue;
            for (String part = range; part != null; part = shorter(part)) if (same(part, tag)) return true;
        }
        return false;
    }

    /** Without the last part, and without one of a single letter or digit before it. */
    private static String shorter(String range) {
        int at = range.lastIndexOf('-');
        if (at < 0) return null;
        return range.substring(0, at >= 2 && range.charAt(at - 2) == '-' && range.charAt(at - 1) != '*' ? at - 2 : at);
    }

    /** Whether the tag is the range, in which a `*` stands for letters and digits, or for nothing. */
    private static boolean same(String range, String tag) {
        if (range.indexOf('*') < 0) return range.equals(tag);
        int at = 0;
        for (int i = 0; i < range.length(); i++) {
            if (range.charAt(i) != '*') {
                if (at == tag.length() || tag.charAt(at++) != range.charAt(i)) return false;
                continue;
            }
            while (at < tag.length() && (tag.charAt(at) >= 'a' && tag.charAt(at) <= 'z' || tag.charAt(at) >= '0' && tag.charAt(at) <= '9')) at++;
        }
        return at == tag.length();
    }

    static Locale lookup(List<LanguageRange> priorityList, Collection<Locale> locales) {
        if (priorityList.isEmpty() || locales.isEmpty()) return null;
        List<String> tags = new ArrayList<>();
        for (Locale locale : locales) tags.add(locale.toLanguageTag());
        String tag = lookupTag(priorityList, tags);
        return tag == null ? null : Locale.forLanguageTag(tag);
    }
}
