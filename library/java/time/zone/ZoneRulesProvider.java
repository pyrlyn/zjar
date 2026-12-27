package java.time.zone;

import java.util.HashMap;
import java.util.HashSet;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public abstract class ZoneRulesProvider {
    private static final CopyOnWriteArrayList<ZoneRulesProvider> PROVIDERS = new CopyOnWriteArrayList<>();
    private static final ConcurrentHashMap<String, ZoneRulesProvider> ZONES = new ConcurrentHashMap<>(512, 0.75f, 2);

    static {
        registerProvider(new Own());
    }

    protected ZoneRulesProvider() {}

    public static Set<String> getAvailableZoneIds() {
        return new HashSet<>(ZONES.keySet());
    }

    public static ZoneRules getRules(String zoneId, boolean forCaching) {
        Objects.requireNonNull(zoneId, "zoneId");
        return provider(zoneId).provideRules(zoneId, forCaching);
    }

    public static NavigableMap<String, ZoneRules> getVersions(String zoneId) {
        Objects.requireNonNull(zoneId, "zoneId");
        return provider(zoneId).provideVersions(zoneId);
    }

    private static ZoneRulesProvider provider(String zoneId) {
        ZoneRulesProvider provider = ZONES.get(zoneId);
        if (provider == null) throw new ZoneRulesException("Unknown time-zone ID: " + zoneId);
        return provider;
    }

    public static void registerProvider(ZoneRulesProvider provider) {
        Objects.requireNonNull(provider, "provider");
        for (String zoneId : provider.provideZoneIds()) {
            Objects.requireNonNull(zoneId, "zoneId");
            if (ZONES.putIfAbsent(zoneId, provider) != null) throw new ZoneRulesException("Unable to register zone as one already registered with that ID: " + zoneId + ", currently loading from provider: " + provider);
        }
        PROVIDERS.add(provider);
    }

    public static boolean refresh() {
        boolean changed = false;
        for (ZoneRulesProvider provider : PROVIDERS) changed |= provider.provideRefresh();
        return changed;
    }

    protected abstract Set<String> provideZoneIds();

    protected abstract ZoneRules provideRules(String zoneId, boolean forCaching);

    protected abstract NavigableMap<String, ZoneRules> provideVersions(String zoneId);

    protected boolean provideRefresh() {
        return false;
    }

    /** The zones in ZoneTable. */
    private static final class Own extends ZoneRulesProvider {
        private static final HashMap<String, Integer> PLACES = new HashMap<>(1024);
        private static final ConcurrentHashMap<Integer, ZoneRules> READ = new ConcurrentHashMap<>();

        static {
            String names = ZoneTable.NAMES;
            for (int at = 0; at < names.length(); ) {
                int space = names.indexOf(' ', at);
                int end = names.indexOf('\n', space);
                PLACES.put(names.substring(at, space), Integer.valueOf(names.substring(space + 1, end)));
                at = end + 1;
            }
        }

        protected Set<String> provideZoneIds() {
            return new HashSet<>(PLACES.keySet());
        }

        protected ZoneRules provideRules(String zoneId, boolean forCaching) {
            Integer place = PLACES.get(zoneId);
            if (place == null) throw new ZoneRulesException("Unknown time-zone ID: " + zoneId);
            ZoneRules rules = READ.get(place);
            if (rules != null) return rules;
            rules = ZoneRules.read(ZoneTable.RULES[place]);
            ZoneRules other = READ.putIfAbsent(place, rules);
            return other == null ? rules : other;
        }

        protected NavigableMap<String, ZoneRules> provideVersions(String zoneId) {
            TreeMap<String, ZoneRules> versions = new TreeMap<>();
            versions.put(ZoneTable.VERSION, provideRules(zoneId, false));
            return versions;
        }
    }
}
