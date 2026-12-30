package com.example;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/** Classes that only a text names, and texts that zjar has not. `expected.stops` has what it says for each argument. */
public final class Main {
    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        if (args[0].equals("locale")) {
            Locale.setDefault(Locale.GERMANY);
            System.out.println(Level.INFO.getLocalizedName());
        } else if (args[0].indexOf('=') < 0) {
            System.setProperty(args[0], "com.example.Main");
            LogManager.getLogManager().readConfiguration();
        } else {
            LogManager.getLogManager().readConfiguration(new ByteArrayInputStream(args[0].getBytes()));
            Logger.getLogger("").getHandlers();
            Logger.getLogger("x").getHandlers();
        }
        System.out.println("after");
    }
}
