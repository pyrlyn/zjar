package java.lang;

import java.util.Objects;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** What System.getLogger gives: everything goes to the logger of java.util.logging with the same name. */
final class SystemLogger implements System.Logger {
    private final Logger logger;
    /** For the messages that have none of their own. */
    private final ResourceBundle bundle;

    private SystemLogger(Logger logger, ResourceBundle bundle) {
        this.logger = logger;
        this.bundle = bundle;
    }

    static System.Logger getLogger(String name) {
        return new SystemLogger(Logger.getLogger(Objects.requireNonNull(name)), null);
    }

    static System.Logger getLogger(String name, ResourceBundle bundle) {
        Objects.requireNonNull(bundle);
        return new SystemLogger(Logger.getLogger(Objects.requireNonNull(name)), bundle);
    }

    /** The name `Level` is that of System.Logger here. */
    private static java.util.logging.Level level(Level level) {
        if (level == null) return null;
        switch (level) {
            case ALL:
                return java.util.logging.Level.ALL;
            case TRACE:
                return java.util.logging.Level.FINER;
            case DEBUG:
                return java.util.logging.Level.FINE;
            case INFO:
                return java.util.logging.Level.INFO;
            case WARNING:
                return java.util.logging.Level.WARNING;
            case ERROR:
                return java.util.logging.Level.SEVERE;
            default:
                return java.util.logging.Level.OFF;
        }
    }

    public String getName() {
        return logger.getName();
    }

    public boolean isLoggable(Level level) {
        return logger.isLoggable(level(level));
    }

    public void log(Level level, String msg) {
        if (bundle == null) logger.log(level(level), msg);
        else log(level, bundle, msg, (Object[]) null);
    }

    public void log(Level level, Supplier<String> msgSupplier) {
        Objects.requireNonNull(msgSupplier);
        logger.log(level(level), msgSupplier);
    }

    public void log(Level level, Object obj) {
        Objects.requireNonNull(obj);
        logger.log(level(level), obj::toString);
    }

    public void log(Level level, Supplier<String> msgSupplier, Throwable thrown) {
        Objects.requireNonNull(msgSupplier);
        logger.log(level(level), thrown, msgSupplier);
    }

    public void log(Level level, String msg, Throwable thrown) {
        if (bundle == null) logger.log(level(level), msg, thrown);
        else log(level, bundle, msg, thrown);
    }

    public void log(Level level, String format, Object... params) {
        if (bundle == null) logger.log(level(level), format, params);
        else log(level, bundle, format, params);
    }

    public void log(Level level, ResourceBundle bundle, String msg, Throwable thrown) {
        logger.logrb(level(level), bundle, msg, thrown);
    }

    public void log(Level level, ResourceBundle bundle, String format, Object... params) {
        logger.logrb(level(level), bundle, format, params);
    }
}
