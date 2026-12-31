package java.time;

import java.io.InvalidObjectException;
import java.io.ObjectInputStream;
import java.time.zone.ZoneRules;
import java.time.zone.ZoneRulesException;
import java.time.zone.ZoneRulesProvider;

final class ZoneRegion extends ZoneId {
    private static final long serialVersionUID = 1;

    private final String id;
    /** Null if there was no such zone. */
    private final ZoneRules rules;

    ZoneRegion(String id, ZoneRules rules) {
        this.id = id;
        this.rules = rules;
    }

    static ZoneRegion ofId(String zoneId, boolean checkAvailable) {
        boolean good = zoneId.length() > 1;
        for (int i = 0; i < zoneId.length() && good; i++) {
            char c = zoneId.charAt(i);
            good = c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || i > 0 && (c >= '0' && c <= '9' || c == '/' || c == '~' || c == '.' || c == '_' || c == '+' || c == '-');
        }
        if (!good) throw new DateTimeException("Invalid ID for region-based ZoneId, invalid format: " + zoneId);
        ZoneRules rules = null;
        try {
            rules = ZoneRulesProvider.getRules(zoneId, true);
        } catch (ZoneRulesException e) {
            if (checkAvailable) throw e;
        }
        return new ZoneRegion(zoneId, rules);
    }

    public String getId() {
        return id;
    }

    public ZoneRules getRules() {
        return rules == null ? ZoneRulesProvider.getRules(id, false) : rules;
    }

    private Object writeReplace() {
        return new Ser(Ser.ZONE_REGION, this);
    }

    private void readObject(ObjectInputStream s) throws InvalidObjectException {
        throw new InvalidObjectException("Deserialization via serialization delegate");
    }
}
