package java.util;

import java.io.Serializable;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.TextStyle;
import java.time.zone.ZoneRulesProvider;
import sun.util.calendar.ZoneInfo;
import sun.util.resources.Texts;

public abstract class TimeZone implements Serializable, Cloneable {
    static final long serialVersionUID = 3581463369166924961L;

    public static final int SHORT = 0;
    public static final int LONG = 1;

    private static TimeZone zone;

    private String ID;

    public TimeZone() {}

    public abstract int getOffset(int era, int year, int month, int day, int dayOfWeek, int milliseconds);

    public int getOffset(long date) {
        return inDaylightTime(new Date(date)) ? getRawOffset() + getDSTSavings() : getRawOffset();
    }

    public abstract void setRawOffset(int offsetMillis);

    public abstract int getRawOffset();

    public String getID() {
        return ID;
    }

    public void setID(String ID) {
        if (ID == null) throw new NullPointerException();
        this.ID = ID;
    }

    public final String getDisplayName() {
        return getDisplayName(false, LONG);
    }

    public final String getDisplayName(Locale locale) {
        return getDisplayName(false, LONG, locale);
    }

    public final String getDisplayName(boolean daylight, int style) {
        return getDisplayName(daylight, style, Locale.getDefault(Locale.Category.DISPLAY));
    }

    public String getDisplayName(boolean daylight, int style, Locale locale) {
        if (style != SHORT && style != LONG) throw new IllegalArgumentException("Illegal style: " + style);
        Objects.requireNonNull(ID);
        TextStyle text = style == LONG ? TextStyle.FULL : TextStyle.SHORT;
        Texts.Zones zones = Texts.Zones.of(locale);
        String name = zones.name(ID, text, daylight ? 2 : 1);
        if (name != null) return name;
        if (ID.length() > 4 && ID.startsWith("GMT") && (ID.charAt(3) == '+' || ID.charAt(3) == '-')) return ID;
        return custom(getRawOffset() + (daylight ? getDSTSavings() : 0));
    }

    private static String custom(int offset) {
        int minutes = Math.abs(offset / 60000);
        return "GMT" + (offset < 0 ? '-' : '+') + two(minutes / 60) + ':' + two(minutes % 60);
    }

    private static String two(int number) {
        return number < 10 ? "0" + number : Integer.toString(number);
    }

    public int getDSTSavings() {
        return useDaylightTime() ? 3600000 : 0;
    }

    public abstract boolean useDaylightTime();

    public boolean observesDaylightTime() {
        return useDaylightTime() || inDaylightTime(new Date());
    }

    public abstract boolean inDaylightTime(Date date);

    public static synchronized TimeZone getTimeZone(String ID) {
        TimeZone known = known(ID);
        return known != null ? known : new ZoneInfo("GMT", 0);
    }

    public static TimeZone getTimeZone(ZoneId zoneId) {
        String id = zoneId.getId();
        if (id.charAt(0) == '+' || id.charAt(0) == '-') id = "GMT" + id;
        return getTimeZone(id.equals("Z") ? "UTC" : id);
    }

    /** Null for a name that means nothing. */
    private static TimeZone known(String id) {
        if (id.length() > 0 && ZoneRulesProvider.getAvailableZoneIds().contains(id)) return new ZoneInfo(id, ZoneRulesProvider.getRules(id, true));
        String other = ZoneId.SHORT_IDS.get(id);
        if (other != null) return other.charAt(0) == '-' ? new ZoneInfo(id, ZoneOffset.of(other).getTotalSeconds() * 1000) : new ZoneInfo(id, ZoneRulesProvider.getRules(other, true));
        return offset(id);
    }

    /** Of a name such as `GMT+5`, `GMT-05:30` or `GMT+0530`. */
    private static TimeZone offset(String id) {
        int length = id.length();
        if (length < 5 || !id.startsWith("GMT") || id.charAt(3) != '+' && id.charAt(3) != '-') return null;
        int hours = 0;
        int number = 0;
        int digits = 0;
        int colon = 0;
        for (int i = 4; i < length; i++) {
            char c = id.charAt(i);
            if (c == ':') {
                if (colon > 0 || digits == 0 || digits > 2) return null;
                colon = i;
                hours = number;
                number = 0;
                digits = 0;
            } else if (c < '0' || c > '9' || digits == 4) {
                return null;
            } else {
                number = number * 10 + c - '0';
                digits++;
            }
        }
        if (colon > 0) {
            if (digits != 2) return null;
        } else if (digits < 3) {
            hours = number;
            number = 0;
        } else {
            hours = number / 100;
            number %= 100;
        }
        if (hours > 23 || number > 59) return null;
        int millis = (hours * 60 + number) * 60000;
        return new ZoneInfo("GMT" + id.charAt(3) + two(hours) + ':' + two(number), id.charAt(3) == '-' ? -millis : millis);
    }

    public ZoneId toZoneId() {
        String id = getID();
        if (id.equals("GMT")) return ZoneId.of(id);
        return ZoneId.of(id, ZoneId.SHORT_IDS);
    }

    public static synchronized String[] getAvailableIDs(int rawOffset) {
        List<String> ids = new ArrayList<>();
        for (String id : ids()) if (known(id).getRawOffset() == rawOffset) ids.add(id);
        Collections.sort(ids);
        return ids.toArray(new String[0]);
    }

    public static synchronized String[] getAvailableIDs() {
        return ids().toArray(new String[0]);
    }

    /** The regions, the short names of an offset and the short names of a region. */
    private static List<String> ids() {
        List<String> ids = new ArrayList<>(new TreeSet<>(ZoneRulesProvider.getAvailableZoneIds()));
        Set<String> others = new TreeSet<>(ZoneId.SHORT_IDS.keySet());
        for (String id : others) if (ZoneId.SHORT_IDS.get(id).charAt(0) == '-') ids.add(id);
        for (String id : others) if (ZoneId.SHORT_IDS.get(id).charAt(0) != '-') ids.add(id);
        return ids;
    }

    public static TimeZone getDefault() {
        return (TimeZone) current().clone();
    }

    static synchronized TimeZone current() {
        if (zone == null) zone = system();
        return zone;
    }

    private static TimeZone system() {
        String id = System.getProperty("user.timezone");
        if (id == null || id.isEmpty()) id = systemZone(false);
        TimeZone known = id == null ? null : known(id);
        // A zone that is known to the system alone, such as "UTC-3" of POSIX.
        return known != null ? known : getTimeZone(systemZone(true));
    }

    /** The name of the zone, or null if it has none, or the offset of its clock now, such as "GMT+03:00". */
    private static native String systemZone(boolean offset);

    public static void setDefault(TimeZone zone) {
        TimeZone own = zone == null ? null : (TimeZone) zone.clone();
        synchronized (TimeZone.class) {
            TimeZone.zone = own;
        }
    }

    public boolean hasSameRules(TimeZone other) {
        return other != null && getRawOffset() == other.getRawOffset() && useDaylightTime() == other.useDaylightTime();
    }

    public Object clone() {
        try {
            return super.clone();
        } catch (CloneNotSupportedException e) {
            throw new Error(e);
        }
    }
}
