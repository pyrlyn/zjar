package java.util.logging;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicLong;

public class LogRecord implements Serializable {
    private static final long serialVersionUID = 5372048053134512534L;

    private static final AtomicLong next = new AtomicLong();
    /**
     * Has the trace of who called the logger that this thread is in. Java looks for the logger in the
     * trace of the thread, but the traces of zjar have no methods of the library.
     */
    private static final ThreadLocal<Throwable> caller = new ThreadLocal<>();

    private Level level;
    private long sequenceNumber;
    private String sourceClassName;
    private String sourceMethodName;
    private String message;
    private int threadID;
    private long longThreadID;
    private Throwable thrown;
    private String loggerName;
    private String resourceBundleName;
    private Instant instant;
    private transient boolean asks;
    private transient Object[] parameters;
    private transient ResourceBundle resourceBundle;

    public LogRecord(Level level, String msg) {
        this.level = Objects.requireNonNull(level);
        message = msg;
        sequenceNumber = next.getAndIncrement();
        longThreadID = Thread.currentThread().getId();
        threadID = small(longThreadID);
        instant = Instant.now();
        asks = true;
    }

    /** A thread is in a logger now. Returns what `leave` needs. */
    static Throwable enter() {
        Throwable before = caller.get();
        caller.set(new Throwable());
        return before;
    }

    static void leave(Throwable before) {
        if (before == null) caller.remove();
        else caller.set(before);
    }

    private static int small(long id) {
        if (id >= 0 && id <= Integer.MAX_VALUE) return (int) id;
        int hash = Long.hashCode(id);
        return hash < 0 ? hash : -1 - hash;
    }

    public String getLoggerName() {
        return loggerName;
    }

    public void setLoggerName(String name) {
        loggerName = name;
    }

    public ResourceBundle getResourceBundle() {
        return resourceBundle;
    }

    public void setResourceBundle(ResourceBundle bundle) {
        resourceBundle = bundle;
    }

    public String getResourceBundleName() {
        return resourceBundleName;
    }

    public void setResourceBundleName(String name) {
        resourceBundleName = name;
    }

    public Level getLevel() {
        return level;
    }

    public void setLevel(Level level) {
        if (level == null) throw new NullPointerException();
        this.level = level;
    }

    public long getSequenceNumber() {
        return sequenceNumber;
    }

    public void setSequenceNumber(long seq) {
        sequenceNumber = seq;
    }

    private void ask() {
        asks = false;
        Throwable trace = caller.get();
        if (trace == null) return;
        StackTraceElement[] all = trace.getStackTrace();
        if (all.length == 0) return;
        sourceClassName = all[0].getClassName();
        sourceMethodName = all[0].getMethodName();
    }

    public String getSourceClassName() {
        if (asks) ask();
        return sourceClassName;
    }

    public void setSourceClassName(String sourceClassName) {
        this.sourceClassName = sourceClassName;
        asks = false;
    }

    public String getSourceMethodName() {
        if (asks) ask();
        return sourceMethodName;
    }

    public void setSourceMethodName(String sourceMethodName) {
        this.sourceMethodName = sourceMethodName;
        asks = false;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Object[] getParameters() {
        return parameters;
    }

    public void setParameters(Object[] parameters) {
        this.parameters = parameters;
    }

    public int getThreadID() {
        return threadID;
    }

    public void setThreadID(int threadID) {
        this.threadID = threadID;
        longThreadID = threadID;
    }

    public long getLongThreadID() {
        return longThreadID;
    }

    public LogRecord setLongThreadID(long longThreadID) {
        threadID = small(longThreadID);
        this.longThreadID = longThreadID;
        return this;
    }

    public long getMillis() {
        return instant.toEpochMilli();
    }

    @Deprecated
    public void setMillis(long millis) {
        instant = Instant.ofEpochMilli(millis);
    }

    public Instant getInstant() {
        return instant;
    }

    public void setInstant(Instant instant) {
        instant.toEpochMilli();
        this.instant = instant;
    }

    public Throwable getThrown() {
        return thrown;
    }

    public void setThrown(Throwable thrown) {
        this.thrown = thrown;
    }
}
