package java.util.logging;

import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

public class Logger {
    public static final String GLOBAL_LOGGER_NAME = "global";

    /** It has no parent until something uses the manager. */
    @Deprecated
    public static final Logger global = new Logger(GLOBAL_LOGGER_NAME, (Words) null);

    private final String name;
    private final CopyOnWriteArrayList<Handler> handlers = new CopyOnWriteArrayList<>();
    private volatile Words words;
    private volatile boolean useParentHandlers = true;
    private volatile Filter filter;
    private volatile Level level;
    private volatile Logger parent;

    protected Logger(String name, String resourceBundleName) {
        this(name, (Words) null);
        if (resourceBundleName != null) name(resourceBundleName);
    }

    Logger(String name, Words words) {
        this.name = name;
        this.words = words;
    }

    @SuppressWarnings("deprecation")
    static Logger shared() {
        return global;
    }

    public static final Logger getGlobal() {
        LogManager.getLogManager();
        return shared();
    }

    public static Logger getLogger(String name) {
        return LogManager.getLogManager().demand(name, null);
    }

    public static Logger getLogger(String name, String resourceBundleName) {
        Logger logger = getLogger(name);
        logger.name(resourceBundleName);
        return logger;
    }

    public static Logger getAnonymousLogger() {
        Logger logger = new Logger(null, (Words) null);
        logger.setParent(LogManager.getLogManager().root());
        return logger;
    }

    public static Logger getAnonymousLogger(String resourceBundleName) {
        Logger logger = getAnonymousLogger();
        logger.name(resourceBundleName);
        return logger;
    }

    /** Takes the bundle with the name, which must be there and not another than before. */
    private synchronized void name(String wanted) {
        if (words != null) {
            if (words.name.equals(wanted)) return;
            throw new IllegalArgumentException(words.name + " != " + wanted);
        }
        if (wanted == null) return;
        Words named = new Words.Named(wanted);
        if (named.bundle() == null) throw new MissingResourceException("Can't find " + wanted + " bundle from ", wanted, "");
        words = named;
    }

    public ResourceBundle getResourceBundle() {
        return words == null ? null : words.bundle();
    }

    public String getResourceBundleName() {
        return words == null ? null : words.name;
    }

    public void setResourceBundle(ResourceBundle bundle) {
        String base = bundle.getBaseBundleName();
        if (base == null || base.isEmpty()) throw new IllegalArgumentException("resource bundle must have a name");
        synchronized (this) {
            if (words != null && !words.name.equals(base)) throw new IllegalArgumentException("can't replace resource bundle");
            words = new Words.Given(base, bundle);
        }
    }

    public void setFilter(Filter newFilter) throws SecurityException {
        filter = newFilter;
    }

    public Filter getFilter() {
        return filter;
    }

    /** Does what the logger puts off until it needs its handlers. */
    void prepare() {}

    /** Every message ends here, unless it is for no one. */
    public void log(LogRecord record) {
        if (!isLoggable(record.getLevel())) return;
        Filter current = filter;
        if (current != null && !current.isLoggable(record)) return;
        Throwable before = LogRecord.enter();
        try {
            for (Logger logger = this; logger != null; logger = logger.parent) {
                logger.prepare();
                for (Handler handler : logger.handlers) handler.publish(record);
                if (!logger.useParentHandlers) break;
            }
        } finally {
            LogRecord.leave(before);
        }
    }

    private void pass(LogRecord record) {
        record.setLoggerName(name);
        Words from = null;
        for (Logger logger = this; logger != null && from == null; logger = logger.parent) from = logger.words;
        if (from != null) {
            ResourceBundle bundle = from.bundle();
            if (bundle != null) {
                record.setResourceBundleName(from.name);
                record.setResourceBundle(bundle);
            }
        }
        log(record);
    }

    private void pass(LogRecord record, String sourceClass, String sourceMethod) {
        record.setSourceClassName(sourceClass);
        record.setSourceMethodName(sourceMethod);
        pass(record);
    }

    /** With a bundle that the call names. */
    private void passNamed(LogRecord record, String sourceClass, String sourceMethod, String bundleName) {
        record.setSourceClassName(sourceClass);
        record.setSourceMethodName(sourceMethod);
        record.setLoggerName(name);
        if (bundleName != null) {
            record.setResourceBundleName(bundleName);
            record.setResourceBundle(new Words.Named(bundleName).bundle());
        }
        log(record);
    }

    private void passGiven(LogRecord record, ResourceBundle bundle) {
        record.setLoggerName(name);
        if (bundle != null) {
            record.setResourceBundleName(bundle.getBaseBundleName());
            record.setResourceBundle(bundle);
        }
        log(record);
    }

    public void log(Level level, String msg) {
        if (isLoggable(level)) pass(new LogRecord(level, msg));
    }

    public void log(Level level, Supplier<String> msgSupplier) {
        if (isLoggable(level)) pass(new LogRecord(level, msgSupplier.get()));
    }

    public void log(Level level, String msg, Object param1) {
        if (isLoggable(level)) pass(with(level, msg, param1));
    }

    public void log(Level level, String msg, Object[] params) {
        if (isLoggable(level)) pass(with(level, msg, params));
    }

    public void log(Level level, String msg, Throwable thrown) {
        if (isLoggable(level)) pass(with(level, msg, thrown));
    }

    public void log(Level level, Throwable thrown, Supplier<String> msgSupplier) {
        if (isLoggable(level)) pass(with(level, msgSupplier.get(), thrown));
    }

    private static LogRecord with(Level level, String msg, Object param) {
        return with(level, msg, new Object[] {param});
    }

    private static LogRecord with(Level level, String msg, Object[] params) {
        LogRecord record = new LogRecord(level, msg);
        record.setParameters(params);
        return record;
    }

    private static LogRecord with(Level level, String msg, Throwable thrown) {
        LogRecord record = new LogRecord(level, msg);
        record.setThrown(thrown);
        return record;
    }

    public void logp(Level level, String sourceClass, String sourceMethod, String msg) {
        if (isLoggable(level)) pass(new LogRecord(level, msg), sourceClass, sourceMethod);
    }

    public void logp(Level level, String sourceClass, String sourceMethod, Supplier<String> msgSupplier) {
        if (isLoggable(level)) pass(new LogRecord(level, msgSupplier.get()), sourceClass, sourceMethod);
    }

    public void logp(Level level, String sourceClass, String sourceMethod, String msg, Object param1) {
        if (isLoggable(level)) pass(with(level, msg, param1), sourceClass, sourceMethod);
    }

    public void logp(Level level, String sourceClass, String sourceMethod, String msg, Object[] params) {
        if (isLoggable(level)) pass(with(level, msg, params), sourceClass, sourceMethod);
    }

    public void logp(Level level, String sourceClass, String sourceMethod, String msg, Throwable thrown) {
        if (isLoggable(level)) pass(with(level, msg, thrown), sourceClass, sourceMethod);
    }

    public void logp(Level level, String sourceClass, String sourceMethod, Throwable thrown, Supplier<String> msgSupplier) {
        if (isLoggable(level)) pass(with(level, msgSupplier.get(), thrown), sourceClass, sourceMethod);
    }

    @Deprecated
    public void logrb(Level level, String sourceClass, String sourceMethod, String bundleName, String msg) {
        if (isLoggable(level)) passNamed(new LogRecord(level, msg), sourceClass, sourceMethod, bundleName);
    }

    @Deprecated
    public void logrb(Level level, String sourceClass, String sourceMethod, String bundleName, String msg, Object param1) {
        if (isLoggable(level)) passNamed(with(level, msg, param1), sourceClass, sourceMethod, bundleName);
    }

    @Deprecated
    public void logrb(Level level, String sourceClass, String sourceMethod, String bundleName, String msg, Object[] params) {
        if (isLoggable(level)) passNamed(with(level, msg, params), sourceClass, sourceMethod, bundleName);
    }

    @Deprecated
    public void logrb(Level level, String sourceClass, String sourceMethod, String bundleName, String msg, Throwable thrown) {
        if (isLoggable(level)) passNamed(with(level, msg, thrown), sourceClass, sourceMethod, bundleName);
    }

    public void logrb(Level level, String sourceClass, String sourceMethod, ResourceBundle bundle, String msg, Object... params) {
        if (!isLoggable(level)) return;
        LogRecord record = params != null && params.length != 0 ? with(level, msg, params) : new LogRecord(level, msg);
        record.setSourceClassName(sourceClass);
        record.setSourceMethodName(sourceMethod);
        passGiven(record, bundle);
    }

    public void logrb(Level level, ResourceBundle bundle, String msg, Object... params) {
        if (isLoggable(level)) passGiven(params != null && params.length != 0 ? with(level, msg, params) : new LogRecord(level, msg), bundle);
    }

    public void logrb(Level level, String sourceClass, String sourceMethod, ResourceBundle bundle, String msg, Throwable thrown) {
        if (!isLoggable(level)) return;
        LogRecord record = with(level, msg, thrown);
        record.setSourceClassName(sourceClass);
        record.setSourceMethodName(sourceMethod);
        passGiven(record, bundle);
    }

    public void logrb(Level level, ResourceBundle bundle, String msg, Throwable thrown) {
        if (isLoggable(level)) passGiven(with(level, msg, thrown), bundle);
    }

    public void entering(String sourceClass, String sourceMethod) {
        logp(Level.FINER, sourceClass, sourceMethod, "ENTRY");
    }

    public void entering(String sourceClass, String sourceMethod, Object param1) {
        logp(Level.FINER, sourceClass, sourceMethod, "ENTRY {0}", param1);
    }

    public void entering(String sourceClass, String sourceMethod, Object[] params) {
        if (!isLoggable(Level.FINER)) return;
        if (params == null) {
            logp(Level.FINER, sourceClass, sourceMethod, "ENTRY");
            return;
        }
        StringBuilder msg = new StringBuilder("ENTRY");
        for (int i = 0; i < params.length; i++) msg.append(" {").append(i).append('}');
        logp(Level.FINER, sourceClass, sourceMethod, msg.toString(), params);
    }

    public void exiting(String sourceClass, String sourceMethod) {
        logp(Level.FINER, sourceClass, sourceMethod, "RETURN");
    }

    public void exiting(String sourceClass, String sourceMethod, Object result) {
        logp(Level.FINER, sourceClass, sourceMethod, "RETURN {0}", result);
    }

    public void throwing(String sourceClass, String sourceMethod, Throwable thrown) {
        if (isLoggable(Level.FINER)) pass(with(Level.FINER, "THROW", thrown), sourceClass, sourceMethod);
    }

    public void severe(String msg) {
        log(Level.SEVERE, msg);
    }

    public void severe(Supplier<String> msgSupplier) {
        log(Level.SEVERE, msgSupplier);
    }

    public void warning(String msg) {
        log(Level.WARNING, msg);
    }

    public void warning(Supplier<String> msgSupplier) {
        log(Level.WARNING, msgSupplier);
    }

    public void info(String msg) {
        log(Level.INFO, msg);
    }

    public void info(Supplier<String> msgSupplier) {
        log(Level.INFO, msgSupplier);
    }

    public void config(String msg) {
        log(Level.CONFIG, msg);
    }

    public void config(Supplier<String> msgSupplier) {
        log(Level.CONFIG, msgSupplier);
    }

    public void fine(String msg) {
        log(Level.FINE, msg);
    }

    public void fine(Supplier<String> msgSupplier) {
        log(Level.FINE, msgSupplier);
    }

    public void finer(String msg) {
        log(Level.FINER, msg);
    }

    public void finer(Supplier<String> msgSupplier) {
        log(Level.FINER, msgSupplier);
    }

    public void finest(String msg) {
        log(Level.FINEST, msg);
    }

    public void finest(Supplier<String> msgSupplier) {
        log(Level.FINEST, msgSupplier);
    }

    public void setLevel(Level newLevel) throws SecurityException {
        level = newLevel;
    }

    public Level getLevel() {
        return level;
    }

    public boolean isLoggable(Level level) {
        int value = level.intValue();
        int least = Level.INFO.intValue();
        for (Logger logger = this; logger != null; logger = logger.parent) {
            Level own = logger.level;
            if (own != null) {
                least = own.intValue();
                break;
            }
        }
        return value >= least && least != Level.OFF.intValue();
    }

    public String getName() {
        return name;
    }

    /** Adds one that the configuration names. */
    void keep(Handler handler) {
        handlers.add(handler);
    }

    void closeHandlers() {
        for (Handler handler : handlers) {
            handlers.remove(handler);
            try {
                handler.close();
            } catch (Exception e) {
                // The others are closed too.
            }
        }
    }

    public void addHandler(Handler handler) throws SecurityException {
        if (handler == null) throw new NullPointerException();
        prepare();
        handlers.add(handler);
    }

    public void removeHandler(Handler handler) throws SecurityException {
        if (handler == null) return;
        prepare();
        handlers.remove(handler);
    }

    public Handler[] getHandlers() {
        prepare();
        return handlers.toArray(new Handler[0]);
    }

    public void setUseParentHandlers(boolean useParentHandlers) {
        this.useParentHandlers = useParentHandlers;
    }

    public boolean getUseParentHandlers() {
        return useParentHandlers;
    }

    public Logger getParent() {
        return parent;
    }

    public void setParent(Logger parent) {
        if (parent == null) throw new NullPointerException();
        this.parent = parent;
    }
}
