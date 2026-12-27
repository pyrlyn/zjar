package java.time;

import java.io.Serializable;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalField;
import java.time.temporal.TemporalQueries;
import java.time.temporal.TemporalQuery;
import java.time.temporal.UnsupportedTemporalTypeException;
import java.time.zone.ZoneRules;
import java.time.zone.ZoneRulesException;
import java.time.zone.ZoneRulesProvider;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public abstract class ZoneId implements Serializable {
    private static final long serialVersionUID = 1;

    public static final Map<String, String> SHORT_IDS = Map.ofEntries(
            Map.entry("ACT", "Australia/Darwin"),
            Map.entry("AET", "Australia/Sydney"),
            Map.entry("AGT", "America/Argentina/Buenos_Aires"),
            Map.entry("ART", "Africa/Cairo"),
            Map.entry("AST", "America/Anchorage"),
            Map.entry("BET", "America/Sao_Paulo"),
            Map.entry("BST", "Asia/Dhaka"),
            Map.entry("CAT", "Africa/Harare"),
            Map.entry("CNT", "America/St_Johns"),
            Map.entry("CST", "America/Chicago"),
            Map.entry("CTT", "Asia/Shanghai"),
            Map.entry("EAT", "Africa/Addis_Ababa"),
            Map.entry("ECT", "Europe/Paris"),
            Map.entry("IET", "America/Indiana/Indianapolis"),
            Map.entry("IST", "Asia/Kolkata"),
            Map.entry("JST", "Asia/Tokyo"),
            Map.entry("MIT", "Pacific/Apia"),
            Map.entry("NET", "Asia/Yerevan"),
            Map.entry("NST", "Pacific/Auckland"),
            Map.entry("PLT", "Asia/Karachi"),
            Map.entry("PNT", "America/Phoenix"),
            Map.entry("PRT", "America/Puerto_Rico"),
            Map.entry("PST", "America/Los_Angeles"),
            Map.entry("SST", "Pacific/Guadalcanal"),
            Map.entry("VST", "Asia/Ho_Chi_Minh"),
            Map.entry("EST", "-05:00"),
            Map.entry("MST", "-07:00"),
            Map.entry("HST", "-10:00"));

    ZoneId() {}

    /** The zone that the system is set to, or null; or how far its clock is from UTC now, such as "GMT+02:00". */
    private static native String systemZone(boolean offset);

    public static ZoneId systemDefault() {
        String id = System.getProperty("user.timezone");
        if (id == null || id.isEmpty()) id = systemZone(false);
        if (id != null && (SHORT_IDS.containsKey(id) || ZoneRulesProvider.getAvailableZoneIds().contains(id))) return of(id, SHORT_IDS);
        if (id != null && id.startsWith("GMT")) {
            try {
                return of(id);
            } catch (DateTimeException e) {
                // Not an offset.
            }
        }
        // A zone that is known to the system alone, such as "UTC-3" of POSIX.
        return of(systemZone(true));
    }

    public static Set<String> getAvailableZoneIds() {
        return new HashSet<>(ZoneRulesProvider.getAvailableZoneIds());
    }

    public static ZoneId of(String zoneId, Map<String, String> aliasMap) {
        Objects.requireNonNull(zoneId, "zoneId");
        Objects.requireNonNull(aliasMap, "aliasMap");
        return of(Objects.requireNonNullElse(aliasMap.get(zoneId), zoneId));
    }

    public static ZoneId of(String zoneId) {
        return of(zoneId, true);
    }

    static ZoneId of(String zoneId, boolean checkAvailable) {
        Objects.requireNonNull(zoneId, "zoneId");
        if (zoneId.length() <= 1 || zoneId.startsWith("+") || zoneId.startsWith("-")) return ZoneOffset.of(zoneId);
        int prefix = zoneId.startsWith("UTC") || zoneId.startsWith("GMT") ? 3 : zoneId.startsWith("UT") ? 2 : 0;
        if (prefix == 0) return ZoneRegion.ofId(zoneId, checkAvailable);
        if (zoneId.length() == prefix) return ofOffset(zoneId, ZoneOffset.UTC);
        if (zoneId.charAt(prefix) != '+' && zoneId.charAt(prefix) != '-') return ZoneRegion.ofId(zoneId, checkAvailable);
        try {
            return ofOffset(zoneId.substring(0, prefix), ZoneOffset.of(zoneId.substring(prefix)));
        } catch (DateTimeException e) {
            throw new DateTimeException("Invalid ID for offset-based ZoneId: " + zoneId, e);
        }
    }

    public static ZoneId ofOffset(String prefix, ZoneOffset offset) {
        Objects.requireNonNull(prefix, "prefix");
        Objects.requireNonNull(offset, "offset");
        if (prefix.isEmpty()) return offset;
        if (!prefix.equals("GMT") && !prefix.equals("UTC") && !prefix.equals("UT")) throw new IllegalArgumentException("prefix should be GMT, UTC or UT, is: " + prefix);
        return new ZoneRegion(offset.getTotalSeconds() == 0 ? prefix : prefix + offset.getId(), offset.getRules());
    }

    public static ZoneId from(TemporalAccessor temporal) {
        ZoneId zone = temporal.query(TemporalQueries.zone());
        if (zone == null) throw LocalDate.unable("ZoneId", temporal, null);
        return zone;
    }

    public abstract String getId();

    public String getDisplayName(TextStyle style, Locale locale) {
        ZoneId own = this;
        return new DateTimeFormatterBuilder().appendZoneText(style).toFormatter(locale).format(new TemporalAccessor() {
            public boolean isSupported(TemporalField field) {
                return false;
            }

            public long getLong(TemporalField field) {
                throw new UnsupportedTemporalTypeException("Unsupported field: " + field);
            }

            @SuppressWarnings("unchecked")
            public <R> R query(TemporalQuery<R> query) {
                return query == TemporalQueries.zoneId() ? (R) own : TemporalAccessor.super.query(query);
            }
        });
    }

    public abstract ZoneRules getRules();

    public ZoneId normalized() {
        try {
            ZoneRules rules = getRules();
            if (rules.isFixedOffset()) return rules.getOffset(Instant.EPOCH);
        } catch (ZoneRulesException e) {
            // A zone that the formatter read and that there is not.
        }
        return this;
    }

    public boolean equals(Object obj) {
        return obj == this || obj instanceof ZoneId && getId().equals(((ZoneId) obj).getId());
    }

    public int hashCode() {
        return getId().hashCode();
    }

    public String toString() {
        return getId();
    }
}
