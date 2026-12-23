package com.example;

/** One of the versions that the call can choose has no bytecode. */
public class Main {
    int next() {
        return 1;
    }

    static final class Native extends Main {
        @Override
        native int next();
    }

    static Main make(boolean plain) {
        return plain ? new Main() : new Native();
    }

    public static void main(String[] args) {
        System.out.println(make(true).next());
    }
}
