package com.example;

/** Suppressed exceptions and causes in the report, some for the second time. */
public class Main {
    public static void main(String[] args) {
        Error cause = new Error("cause", new Error("its cause"));
        RuntimeException first = new RuntimeException("first", cause);
        Error close = new Error("close", new Error("inner"));
        close.addSuppressed(new Error("deep", first));
        close.addSuppressed(new Error());
        first.addSuppressed(close);
        first.addSuppressed(new Error("last"));
        cause.addSuppressed(new Error("of the cause"));
        cause.addSuppressed(close);
        throw first;
    }
}
