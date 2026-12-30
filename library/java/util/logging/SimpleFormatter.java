package java.util.logging;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class SimpleFormatter extends Formatter {
    private static final String KEY = "java.util.logging.SimpleFormatter.format";
    private static final String USUAL = "%1$tb %1$td, %1$tY %1$tl:%1$tM:%1$tS %1$Tp %2$s%n%4$s: %5$s%6$s%n";

    private final String format = choose();

    public SimpleFormatter() {}

    private static String choose() {
        String wanted = System.getProperty(KEY);
        if (wanted == null) wanted = LogManager.getLogManager().getProperty(KEY);
        if (wanted == null) return USUAL;
        try {
            String.format(wanted, ZonedDateTime.now(), "", "", "", "", "");
            return wanted;
        } catch (IllegalArgumentException e) {
            return USUAL;
        }
    }

    @Override
    public String format(LogRecord record) {
        ZonedDateTime when = ZonedDateTime.ofInstant(record.getInstant(), ZoneId.systemDefault());
        String source = record.getSourceClassName();
        if (source == null) source = record.getLoggerName();
        else if (record.getSourceMethodName() != null) source += " " + record.getSourceMethodName();
        String message = formatMessage(record);
        String thrown = "";
        if (record.getThrown() != null) {
            StringWriter text = new StringWriter();
            PrintWriter to = new PrintWriter(text);
            to.println();
            record.getThrown().printStackTrace(to);
            to.close();
            thrown = text.toString();
        }
        return String.format(format, when, source, record.getLoggerName(), record.getLevel().getLocalizedName(), message, thrown);
    }
}
