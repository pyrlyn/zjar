package java.util.logging;

public class MemoryHandler extends Handler {
    private static final int USUAL = 1000;

    private volatile Level pushLevel;
    private final Handler target;
    private final LogRecord[] buffer;
    /** Where the oldest one is, and how many there are. */
    private int start;
    private int count;

    /** The target is there before anything else knows the handler, so the two are no circle. */
    public MemoryHandler() {
        LogManager manager = LogManager.getLogManager();
        String own = getClass().getName();
        String name = manager.getProperty(own + ".target");
        if (name == null) throw new RuntimeException("The handler " + own + " does not specify a target");
        try {
            target = Configured.handler(name);
        } catch (ReflectiveOperationException | java.io.IOException e) {
            throw new RuntimeException("MemoryHandler can't load handler target \"" + name + "\"", e);
        }
        int size = manager.number(own + ".size", USUAL);
        buffer = new LogRecord[size <= 0 ? USUAL : size];
        pushLevel = manager.level(own + ".push", Level.SEVERE);
        configure(Level.ALL, new SimpleFormatter(), null);
    }

    public MemoryHandler(Handler target, int size, Level pushLevel) {
        if (target == null || pushLevel == null) throw new NullPointerException();
        if (size <= 0) throw new IllegalArgumentException();
        this.target = target;
        this.pushLevel = pushLevel;
        buffer = new LogRecord[size];
        configure(Level.ALL, new SimpleFormatter(), null);
    }

    @Override
    public synchronized void publish(LogRecord record) {
        if (!isLoggable(record)) return;
        buffer[(start + count) % buffer.length] = record;
        if (count < buffer.length) count++;
        else start = (start + 1) % buffer.length;
        if (record.getLevel().intValue() >= pushLevel.intValue()) push();
    }

    public synchronized void push() {
        for (int i = 0; i < count; i++) target.publish(buffer[(start + i) % buffer.length]);
        start = 0;
        count = 0;
    }

    @Override
    public void flush() {
        target.flush();
    }

    @Override
    public void close() throws SecurityException {
        target.close();
        setLevel(Level.OFF);
    }

    public synchronized void setPushLevel(Level newLevel) throws SecurityException {
        if (newLevel == null) throw new NullPointerException();
        pushLevel = newLevel;
    }

    public Level getPushLevel() {
        return pushLevel;
    }

    @Override
    public boolean isLoggable(LogRecord record) {
        return super.isLoggable(record);
    }
}
