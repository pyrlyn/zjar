package com.example;

/** The report has the trace that the program sets. */
public class Main {
    public static void main(String[] args) {
        RuntimeException cause = new RuntimeException("cause");
        RuntimeException e = new RuntimeException("set", cause);
        cause.setStackTrace(new StackTraceElement[] {
            new StackTraceElement("a.B", "own", "D.java", 7),
            new StackTraceElement("a.B", "shared", "D.java", 8),
        });
        e.setStackTrace(new StackTraceElement[] {
            new StackTraceElement("a.B", "other", "D.java", 7),
            new StackTraceElement("a.B", "shared", "D.java", 8),
        });
        throw e;
    }
}
