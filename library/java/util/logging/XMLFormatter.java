package java.util.logging;

import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.nio.charset.UnsupportedCharsetException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ResourceBundle;

public class XMLFormatter extends Formatter {
    private final boolean useInstant;

    public XMLFormatter() {
        useInstant = LogManager.getLogManager().flag(getClass().getName() + ".useInstant", true);
    }

    private static void put(StringBuilder to, String text) {
        if (text == null) text = "<null>";
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '<') to.append("&lt;");
            else if (c == '>') to.append("&gt;");
            else if (c == '&') to.append("&amp;");
            else to.append(c);
        }
    }

    private static void element(StringBuilder to, String indent, String name, String text) {
        to.append(indent).append('<').append(name).append('>');
        put(to, text);
        to.append("</").append(name).append(">\n");
    }

    @Override
    public String format(LogRecord record) {
        StringBuilder to = new StringBuilder(500);
        to.append("<record>\n");
        Instant instant = record.getInstant();
        String when = useInstant ? DateTimeFormatter.ISO_INSTANT.format(instant)
            : ZonedDateTime.ofInstant(instant, ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"));
        element(to, "  ", "date", when);
        element(to, "  ", "millis", Long.toString(instant.toEpochMilli()));
        int nanos = instant.getNano() % 1000000;
        if (useInstant && nanos != 0) element(to, "  ", "nanos", Integer.toString(nanos));
        element(to, "  ", "sequence", Long.toString(record.getSequenceNumber()));
        if (record.getLoggerName() != null) element(to, "  ", "logger", record.getLoggerName());
        element(to, "  ", "level", record.getLevel().toString());
        if (record.getSourceClassName() != null) element(to, "  ", "class", record.getSourceClassName());
        if (record.getSourceMethodName() != null) element(to, "  ", "method", record.getSourceMethodName());
        element(to, "  ", "thread", Long.toString(record.getLongThreadID()));
        if (record.getMessage() != null) element(to, "  ", "message", formatMessage(record));
        ResourceBundle bundle = record.getResourceBundle();
        if (bundle != null && bundle.containsKey(record.getMessage())) {
            element(to, "  ", "key", record.getMessage());
            element(to, "  ", "catalog", record.getResourceBundleName());
        }
        Object[] parameters = record.getParameters();
        if (parameters != null && parameters.length != 0 && record.getMessage().indexOf('{') < 0) {
            for (Object parameter : parameters) {
                String text;
                try {
                    text = parameter.toString();
                } catch (Exception e) {
                    text = "???";
                }
                element(to, "  ", "param", text);
            }
        }
        Throwable thrown = record.getThrown();
        if (thrown != null) {
            to.append("  <exception>\n");
            element(to, "    ", "message", thrown.toString());
            for (StackTraceElement frame : thrown.getStackTrace()) {
                to.append("    <frame>\n");
                element(to, "      ", "class", frame.getClassName());
                element(to, "      ", "method", frame.getMethodName());
                if (frame.getLineNumber() >= 0) element(to, "      ", "line", Integer.toString(frame.getLineNumber()));
                to.append("    </frame>\n");
            }
            to.append("  </exception>\n");
        }
        return to.append("</record>\n").toString();
    }

    @Override
    public String getHead(Handler h) {
        String encoding = h == null ? null : h.getEncoding();
        if (encoding == null) encoding = Charset.defaultCharset().name();
        try {
            encoding = Charset.forName(encoding).name();
        } catch (IllegalCharsetNameException | UnsupportedCharsetException e) {
            // The name stays as it is.
        }
        return "<?xml version=\"1.0\" encoding=\"" + encoding + "\" standalone=\"no\"?>\n<!DOCTYPE log SYSTEM \"logger.dtd\">\n<log>\n";
    }

    @Override
    public String getTail(Handler h) {
        return "</log>\n";
    }
}
