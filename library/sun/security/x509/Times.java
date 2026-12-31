package sun.security.x509;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Date;
import sun.security.util.Der;

/** The two formats of a time in ASN.1. */
final class Times {
    private static final int SHORT = 23;
    private static final int LONG = 24;

    private final String kind;
    private final String text;
    private int at;

    private Times(String kind, String text) {
        this.kind = kind;
        this.text = text;
    }

    static Date read(Der time) throws IOException {
        if (time.tag != SHORT && time.tag != LONG) throw new IOException("Invalid encoding for CertificateValidity");
        boolean isLong = time.tag == LONG;
        int size = time.length();
        if (isLong ? size < 13 : size < 11 || size > 17) throw new IOException("DER " + (isLong ? "Generalized" : "UTC") + " Time length error");
        return new Times(isLong ? "Generalized" : "UTC", new String(time.content(), StandardCharsets.ISO_8859_1)).read(isLong);
    }

    private IOException wrong(String what) {
        return new IOException("Parse " + kind + " time, " + what);
    }

    private int digit() throws IOException {
        char c = text.charAt(at++);
        if (c < '0' || c > '9') throw wrong("invalid format");
        return c - '0';
    }

    private int two() throws IOException {
        return 10 * digit() + digit();
    }

    private Date read(boolean isLong) throws IOException {
        int year = isLong ? 100 * two() + two() : two();
        if (!isLong) year += year < 50 ? 2000 : 1900;
        int month = two();
        int day = two();
        int hour = two();
        int minute = two();
        int second = 0;
        int millis = 0;
        int left = text.length() - at;
        if (left > 2) {
            second = two();
            if (isLong && at < text.length() && (text.charAt(at) == '.' || text.charAt(at) == ',')) {
                at++;
                int digits = 0;
                for (; at < text.length() && text.charAt(at) != 'Z' && text.charAt(at) != '+' && text.charAt(at) != '-'; digits++) {
                    int digit = digit();
                    if (digits < 3) millis = 10 * millis + digit;
                }
                if (digits == 0) throw wrong("empty fractional part");
                for (; digits < 3; digits++) millis *= 10;
            }
        }
        if (month < 1 || month > 12 || day < 1 || day > 31 || hour >= 24 || minute >= 60 || second >= 60) throw wrong("invalid format");
        long time = (LocalDate.of(year, month, 1).toEpochDay() + day - 1) * 86_400_000L + ((hour * 60 + minute) * 60 + second) * 1000L + millis;
        left = text.length() - at;
        if (left != 1 && left != 5) throw wrong("invalid offset");
        char zone = text.charAt(at++);
        if (zone == '+' || zone == '-') {
            if (left != 5) throw wrong("invalid offset");
            int hours = two();
            int minutes = two();
            if (hours >= 24 || minutes >= 60) throw wrong(zone + "hhmm");
            time -= (zone == '+' ? 1 : -1) * (hours * 60 + minutes) * 60_000L;
        } else if (zone != 'Z') {
            throw wrong("garbage offset");
        } else if (left != 1) {
            throw wrong("invalid offset");
        }
        return new Date(time);
    }
}
