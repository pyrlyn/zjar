import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.zone.ZoneOffsetTransition;
import java.time.zone.ZoneOffsetTransitionRule;
import java.time.zone.ZoneRules;
import java.time.zone.ZoneRulesProvider;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Prints library/java/time/zone/ZoneTable.java: the time zones that the pinned
 * Java knows, as its public methods tell them.
 */
class ZoneTable {
    static StringBuilder text;

    /** Five bits in each character. Another follows if the sixth is set. */
    static void number(long value) {
        long rest = value << 1 ^ value >> 63;
        do {
            text.append((char) ('0' + (rest & 31) + (rest >>> 5 != 0 ? 32 : 0)));
            rest >>>= 5;
        } while (rest != 0);
    }

    static void offset(ZoneOffset offset) {
        number(offset.getTotalSeconds());
    }

    /** When the standard offset changes, which Java tells for each instant only. */
    static List<Long> standard(ZoneRules rules) {
        List<Long> all = new ArrayList<>();
        long day = 86400;
        long last = Instant.parse("2100-01-01T00:00:00Z").getEpochSecond();
        for (long at = Instant.parse("1800-01-01T00:00:00Z").getEpochSecond(); at < last; at += day) {
            ZoneOffset before = rules.getStandardOffset(Instant.ofEpochSecond(at));
            if (before.equals(rules.getStandardOffset(Instant.ofEpochSecond(at + day)))) continue;
            long low = at;
            long high = at + day;
            while (high - low > 1) {
                long middle = low + high >> 1;
                if (before.equals(rules.getStandardOffset(Instant.ofEpochSecond(middle)))) low = middle;
                else high = middle;
            }
            all.add(high);
        }
        return all;
    }

    static String encode(ZoneRules rules) {
        text = new StringBuilder();
        List<Long> standard = standard(rules);
        offset(rules.getStandardOffset(Instant.MIN));
        number(standard.size());
        long before = 0;
        for (long at : standard) {
            number(at - before);
            before = at;
            offset(rules.getStandardOffset(Instant.ofEpochSecond(at)));
        }
        List<ZoneOffsetTransition> transitions = rules.getTransitions();
        offset(rules.getOffset(Instant.MIN));
        number(transitions.size());
        before = 0;
        for (ZoneOffsetTransition transition : transitions) {
            number(transition.toEpochSecond() - before);
            before = transition.toEpochSecond();
            offset(transition.getOffsetAfter());
        }
        number(rules.getTransitionRules().size());
        for (ZoneOffsetTransitionRule rule : rules.getTransitionRules()) {
            number(rule.getMonth().getValue());
            number(rule.getDayOfMonthIndicator());
            number(rule.getDayOfWeek() == null ? 0 : rule.getDayOfWeek().getValue());
            number(rule.isMidnightEndOfDay() ? 86400 : rule.getLocalTime().toSecondOfDay());
            number(rule.getTimeDefinition().ordinal());
            offset(rule.getStandardOffset());
            offset(rule.getOffsetBefore());
            offset(rule.getOffsetAfter());
        }
        return text.toString();
    }

    static String literal(String text) {
        return '"' + text.replace("\\", "\\\\") + '"';
    }

    public static void main(String[] args) {
        Map<ZoneRules, Integer> numbers = new HashMap<>();
        List<String> all = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        String version = null;
        for (String id : new TreeSet<>(ZoneRulesProvider.getAvailableZoneIds())) {
            version = ZoneRulesProvider.getVersions(id).firstKey();
            ZoneRules rules = ZoneRulesProvider.getRules(id, false);
            if (rules.getDaylightSavings(Instant.MIN).compareTo(Duration.ZERO) != 0) throw new AssertionError(id);
            Integer number = numbers.get(rules);
            if (number == null) {
                number = all.size();
                numbers.put(rules, number);
                all.add(encode(rules));
            }
            names.append("            + \"").append(id).append(' ').append(number).append("\\n\"\n");
        }
        System.out.println("package java.time.zone;");
        System.out.println();
        System.out.println("/** Made by scripts/ZoneTable.java from what the pinned Java tells. */");
        System.out.println("final class ZoneTable {");
        System.out.println("    private ZoneTable() {}");
        System.out.println();
        System.out.println("    static final String VERSION = \"" + version + "\";");
        System.out.println();
        System.out.println("    /** The name of each zone and the place of its rules. */");
        System.out.println("    static final String NAMES = \"\"");
        System.out.println(names.substring(0, names.length() - 1) + ";");
        System.out.println();
        System.out.println("    /** ZoneRules.read says what is in them. */");
        System.out.println("    static final String[] RULES = {");
        for (String each : all) System.out.println("            " + literal(each) + ",");
        System.out.println("    };");
        System.out.println("}");
    }
}
