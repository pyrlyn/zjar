package java.time.chrono;

import java.time.DateTimeException;

public enum IsoEra implements Era {
    BCE,
    CE;

    public static IsoEra of(int isoEra) {
        if (isoEra != 0 && isoEra != 1) throw new DateTimeException("Invalid era: " + isoEra);
        return isoEra == 0 ? BCE : CE;
    }

    public int getValue() {
        return ordinal();
    }
}
