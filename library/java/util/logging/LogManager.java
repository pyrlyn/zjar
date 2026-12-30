package java.util.logging;

import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;
import sun.net.www.Handlers;

public class LogManager {
    public static final String LOGGING_MXBEAN_NAME = "java.util.logging:type=Logging";

    /** What the file of Java says, without its handler for files. */
    private static final String[][] USUAL = {
        {"handlers", "java.util.logging.ConsoleHandler"},
        {".level", "INFO"},
        {"java.util.logging.FileHandler.pattern", "%h/java%u.log"},
        {"java.util.logging.FileHandler.limit", "50000"},
        {"java.util.logging.FileHandler.count", "1"},
        {"java.util.logging.FileHandler.maxLocks", "100"},
        {"java.util.logging.FileHandler.formatter", "java.util.logging.XMLFormatter"},
        {"java.util.logging.ConsoleHandler.level", "INFO"},
        {"java.util.logging.ConsoleHandler.formatter", "java.util.logging.SimpleFormatter"},
    };

    private static final LogManager manager = new LogManager();

    static {
        manager.start();
    }

    private volatile Properties properties = new Properties();
    /** A logger with a name stays. Java can free one that nothing refers to, and with it what was set. */
    private final ConcurrentHashMap<String, Logger> loggers = new ConcurrentHashMap<>();
    private final List<Runnable> listeners = new ArrayList<>();
    private Logger root;
    /** The handlers of the root are made when they are needed first. */
    private volatile boolean waiting;

    protected LogManager() {}

    private static final class Root extends Logger {
        Root() {
            super("", (Words) null);
            setLevel(Level.INFO);
        }

        @Override
        void prepare() {
            manager.handlersOfRoot();
        }
    }

    private static final class Cleaner extends Thread {
        @Override
        public void run() {
            manager.closeAll();
        }
    }

    private void start() {
        if (System.getProperty("java.util.logging.manager") != null) Handlers.stop("a log manager that java.util.logging.manager names");
        try {
            readConfiguration();
        } catch (Exception e) {
            // Java goes on too, without handlers.
        }
        root = new Root();
        addLogger(root);
        addLogger(Logger.shared());
        try {
            Runtime.getRuntime().addShutdownHook(new Cleaner());
        } catch (IllegalStateException e) {
            // The program ends already.
        }
    }

    public static LogManager getLogManager() {
        return manager;
    }

    public String getProperty(String name) {
        return properties.getProperty(name);
    }

    String trimmed(String name) {
        String value = getProperty(name);
        return value == null ? null : value.trim();
    }

    String text(String name, String usual) {
        String value = trimmed(name);
        return value == null ? usual : value;
    }

    int number(String name, int usual) {
        try {
            return Integer.parseInt(trimmed(name));
        } catch (NumberFormatException e) {
            return usual;
        }
    }

    long number(String name, long usual) {
        try {
            return Long.parseLong(trimmed(name));
        } catch (NumberFormatException e) {
            return usual;
        }
    }

    boolean flag(String name, boolean usual) {
        String value = getProperty(name);
        if (value == null) return usual;
        value = value.toLowerCase();
        if (value.equals("true") || value.equals("1")) return true;
        if (value.equals("false") || value.equals("0")) return false;
        return usual;
    }

    Level level(String name, Level usual) {
        String value = trimmed(name);
        Level level = value == null ? null : Level.find(value);
        return level == null ? usual : level;
    }

    private String[] names(String name) {
        String value = trimmed(name);
        if (value == null || value.isEmpty()) return new String[0];
        return value.replace(',', ' ').trim().split("\\s+");
    }

    private void addHandlers(Logger logger, String name) {
        for (String each : names(name)) {
            try {
                Handler handler = Configured.handler(each);
                String level = getProperty(each + ".level");
                if (level != null) {
                    Level found = Level.find(level.trim());
                    if (found != null) handler.setLevel(found);
                    else System.err.println("Can't set level for " + each);
                }
                logger.keep(handler);
            } catch (Exception e) {
                System.err.println("Can't load log handler \"" + each + "\"");
                System.err.println(e);
                e.printStackTrace();
            }
        }
    }

    private void handlersOfRoot() {
        if (!waiting) return;
        synchronized (this) {
            if (!waiting) return;
            waiting = false;
            addHandlers(root, "handlers");
        }
    }

    public synchronized boolean addLogger(Logger logger) {
        String name = logger.getName();
        if (name == null) throw new NullPointerException();
        if (loggers.putIfAbsent(name, logger) != null) return false;
        if (!name.isEmpty()) addHandlers(logger, name + ".handlers");
        if (!flag(name + ".useParentHandlers", true)) logger.setUseParentHandlers(false);
        Level level = level(name + ".level", null);
        if (level != null) logger.setLevel(level);
        for (int dot = name.indexOf('.', 1); dot > 0; dot = name.indexOf('.', dot + 1)) {
            String above = name.substring(0, dot);
            if (getProperty(above + ".level") != null || getProperty(above + ".handlers") != null) demand(above, null);
        }
        Logger parent = above(name);
        if (parent != null) logger.setParent(parent);
        String below = name + '.';
        for (Logger other : loggers.values()) {
            if (!name.isEmpty() && other.getName().startsWith(below) && above(other.getName()) == logger) other.setParent(logger);
        }
        return true;
    }

    /** The nearest logger with a shorter name. */
    private Logger above(String name) {
        if (name.isEmpty()) return null;
        for (int dot = name.lastIndexOf('.'); dot > 0; dot = name.lastIndexOf('.', dot - 1)) {
            Logger found = loggers.get(name.substring(0, dot));
            if (found != null) return found;
        }
        return root;
    }

    Logger root() {
        return root;
    }

    /** Makes the logger if there is none. */
    Logger demand(String name, Words words) {
        while (true) {
            Logger known = loggers.get(name);
            if (known != null) return known;
            Logger made = new Logger(name, words);
            if (addLogger(made)) return made;
        }
    }

    public Logger getLogger(String name) {
        return loggers.get(name);
    }

    public Enumeration<String> getLoggerNames() {
        return loggers.keys();
    }

    private void closeAll() {
        waiting = false;
        for (Logger logger : loggers.values()) logger.closeHandlers();
    }

    public void reset() throws SecurityException {
        synchronized (this) {
            properties = new Properties();
            closeAll();
            for (Logger logger : loggers.values()) logger.setLevel(logger == root ? Level.INFO : null);
        }
    }

    public void readConfiguration() throws IOException, SecurityException {
        if (System.getProperty("java.util.logging.config.class") != null) Handlers.stop("a class that java.util.logging.config.class names");
        String file = System.getProperty("java.util.logging.config.file");
        if (file == null) {
            Properties usual = new Properties();
            for (String[] pair : USUAL) usual.setProperty(pair[0], pair[1]);
            use(usual);
            return;
        }
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            readConfiguration(in);
        }
    }

    public void readConfiguration(InputStream ins) throws IOException, SecurityException {
        Properties read = new Properties();
        try {
            read.load(ins);
        } catch (IllegalArgumentException e) {
            reset();
            throw new IOException(e.getMessage(), e);
        } catch (IOException | RuntimeException e) {
            reset();
            throw e;
        }
        use(read);
    }

    private void use(Properties read) {
        synchronized (this) {
            reset();
            properties = read;
            for (String name : names("config")) Handlers.stop("the class " + name + " that a configuration of java.util.logging names");
            for (String key : read.stringPropertyNames()) {
                if (!key.endsWith(".level")) continue;
                Logger logger = loggers.get(key.substring(0, key.length() - ".level".length()));
                Level level = level(key, null);
                if (level == null) System.err.println("Bad level value for property: " + key);
                else if (logger != null) logger.setLevel(level);
            }
            waiting = true;
        }
        tell();
    }

    private void tell() {
        Runnable[] all;
        synchronized (listeners) {
            all = listeners.toArray(new Runnable[0]);
        }
        Throwable first = null;
        for (Runnable listener : all) {
            try {
                listener.run();
            } catch (RuntimeException | Error e) {
                if (first == null) first = e;
                else first.addSuppressed(e);
            }
        }
        if (first instanceof Error) throw (Error) first;
        if (first != null) throw (RuntimeException) first;
    }

    public LogManager addConfigurationListener(Runnable listener) {
        if (listener == null) throw new NullPointerException();
        synchronized (listeners) {
            for (Runnable known : listeners) if (known == listener) return this;
            listeners.add(listener);
        }
        return this;
    }

    public void removeConfigurationListener(Runnable listener) {
        if (listener == null) throw new NullPointerException();
        synchronized (listeners) {
            for (int i = 0; i < listeners.size(); i++) {
                if (listeners.get(i) == listener) {
                    listeners.remove(i);
                    return;
                }
            }
        }
    }

    /** There is no security manager. */
    @Deprecated
    public void checkAccess() throws SecurityException {}
}
