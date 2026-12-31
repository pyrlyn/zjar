package com.example.plugins;

public class One implements Plugin {
    static {
        System.out.println("  One starts");
    }

    public String name() {
        return "plugin One";
    }

    static final class Part {}
}
