package com.example;

public interface Top {
    default int name() {
        return 1;
    }

    default int size() {
        return 2;
    }
}
