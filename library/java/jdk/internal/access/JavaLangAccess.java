package jdk.internal.access;

/** What {@code java.util.concurrent} needs of {@code Thread}. A time below 0 has no end. */
public interface JavaLangAccess {
    void park(long nanos);

    void unpark(Thread thread);

    Object blocker(Thread thread);

    void setBlocker(Object blocker);
}
