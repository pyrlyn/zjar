package com.example;

import java.util.logging.LogManager;

public class Main {
    public static void main(String[] args) {
        System.out.println(LogManager.getLoggingMXBean().getLoggerNames());
    }
}
