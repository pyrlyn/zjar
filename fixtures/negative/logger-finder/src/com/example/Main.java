package com.example;

/** Java asks the class of the program for the loggers. */
public class Main {
    public static class Finder extends System.LoggerFinder {
        public System.Logger getLogger(String name, Module module) {
            throw new IllegalStateException(name);
        }
    }

    public static void main(String[] args) {
        System.getLogger("a").log(System.Logger.Level.INFO, "b");
    }
}
