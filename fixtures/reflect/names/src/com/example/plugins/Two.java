package com.example.plugins;

public class Two implements Plugin {
    static {
        System.out.println("  Two starts");
    }

    public String name() {
        return "plugin Two";
    }

    static final class Part {}
}
