package java.util.logging;

import java.text.MessageFormat;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

public abstract class Formatter {
    protected Formatter() {}

    public abstract String format(LogRecord record);

    public String getHead(Handler h) {
        return "";
    }

    public String getTail(Handler h) {
        return "";
    }

    public String formatMessage(LogRecord record) {
        String text = record.getMessage();
        ResourceBundle bundle = record.getResourceBundle();
        if (bundle != null) {
            try {
                text = bundle.getString(text);
            } catch (MissingResourceException e) {
                // The message is no key.
            }
        }
        try {
            Object[] parameters = record.getParameters();
            if (parameters == null || parameters.length == 0) return text;
            for (int i = 0; i + 1 < text.length(); i++) {
                char digit = text.charAt(i + 1);
                if (text.charAt(i) == '{' && digit >= '0' && digit <= '9') return MessageFormat.format(text, parameters);
            }
            return text;
        } catch (Exception e) {
            return text;
        }
    }
}
