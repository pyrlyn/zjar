package main;

import java.util.logging.Level;
import java.util.logging.Logger;

/** Reads `java.logging` through `java.sql`, which hands it on. */
public class Main {
    public static void main(String[] args) {
        Object level = Logger.getLogger("main").getParent().getLevel();
        System.out.println(level == Level.INFO);
        try {
            System.out.println((String) level);
        } catch (ClassCastException e) {
            System.out.println(e.getMessage());
        }
    }
}
