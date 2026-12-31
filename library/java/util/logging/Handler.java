package java.util.logging;

import java.io.UnsupportedEncodingException;
import java.nio.charset.Charset;
import java.nio.charset.IllegalCharsetNameException;
import java.util.Objects;

public abstract class Handler {
    private volatile Filter filter;
    private volatile Level logLevel = Level.ALL;
    private volatile Formatter formatter;
    private volatile ErrorManager errorManager = new ErrorManager();
    private volatile String encoding;

    protected Handler() {}

    /** Takes from the configuration what is there for this class. `given` comes before that. */
    void configure(Level level, Formatter usual, Formatter given) {
        LogManager manager = LogManager.getLogManager();
        String name = getClass().getName();
        logLevel = manager.level(name + ".level", level);
        String found = manager.trimmed(name + ".filter");
        filter = found == null ? null : Configured.filter(found);
        Formatter other = given;
        if (other == null) {
            found = manager.trimmed(name + ".formatter");
            if (found != null) other = Configured.formatter(found);
        }
        formatter = other == null ? usual : other;
        try {
            setEncoding(manager.trimmed(name + ".encoding"));
        } catch (Exception e) {
            encoding = null;
        }
    }

    public abstract void publish(LogRecord record);

    public abstract void flush();

    public abstract void close() throws SecurityException;

    public synchronized void setFormatter(Formatter newFormatter) throws SecurityException {
        formatter = Objects.requireNonNull(newFormatter);
    }

    public Formatter getFormatter() {
        return formatter;
    }

    public synchronized void setEncoding(String encoding) throws SecurityException, UnsupportedEncodingException {
        if (encoding != null) {
            boolean there;
            try {
                there = Charset.isSupported(encoding);
            } catch (IllegalCharsetNameException e) {
                there = false;
            }
            if (!there) throw new UnsupportedEncodingException(encoding);
        }
        this.encoding = encoding;
    }

    public String getEncoding() {
        return encoding;
    }

    public synchronized void setFilter(Filter newFilter) throws SecurityException {
        filter = newFilter;
    }

    public Filter getFilter() {
        return filter;
    }

    public synchronized void setErrorManager(ErrorManager em) {
        if (em == null) throw new NullPointerException();
        errorManager = em;
    }

    public ErrorManager getErrorManager() {
        return errorManager;
    }

    protected void reportError(String msg, Exception ex, int code) {
        try {
            errorManager.error(msg, ex, code);
        } catch (Exception other) {
            System.err.println("Handler.reportError caught:");
            other.printStackTrace();
        }
    }

    public synchronized void setLevel(Level newLevel) throws SecurityException {
        if (newLevel == null) throw new NullPointerException();
        logLevel = newLevel;
    }

    public Level getLevel() {
        return logLevel;
    }

    public boolean isLoggable(LogRecord record) {
        if (record == null) return false;
        int least = logLevel.intValue();
        if (record.getLevel().intValue() < least || least == Level.OFF.intValue()) return false;
        Filter current = filter;
        return current == null || current.isLoggable(record);
    }
}
