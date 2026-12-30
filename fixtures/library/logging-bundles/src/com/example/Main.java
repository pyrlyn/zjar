package com.example;

import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/** Loggers and levels with the names of bundles. */
public class Main {
    static class Loud extends Level {
        Loud(String bundle) {
            super("LOUD", 950, bundle);
        }
    }

    static class Own extends Logger {
        Own(String name, String bundle) {
            super(name, bundle);
        }
    }

    public static class Listed extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"hello", "Listed {0}"}};
        }
    }

    static void show(String what, Callable<?> call) {
        try {
            System.out.println(what + " -> " + call.call());
        } catch (Throwable e) {
            System.out.println(what + " !! " + e);
        }
    }

    @SuppressWarnings("deprecation")
    public static void main(String[] args) {
        System.setProperty("java.util.logging.SimpleFormatter.format", "%4$s %3$s: %5$s%n");
        SimpleFormatter formatter = new SimpleFormatter();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                System.out.print(record.getResourceBundleName() + " " + (record.getResourceBundle() == null ? null : record.getResourceBundle().getLocale()) + " " + formatter.format(record));
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        Logger texts = Logger.getLogger("texts", "com.example.Texts");
        texts.setUseParentHandlers(false);
        texts.addHandler(handler);
        System.out.println(texts.getResourceBundleName() + " " + texts.getResourceBundle().getString("plain"));
        texts.log(Level.INFO, "hello", "you");
        texts.log(new Loud("com.example.Texts"), "plain");
        texts.log(new Loud("com.example.Nope"), "missing");
        texts.log(new Loud(null), "hello", 1);
        Locale.setDefault(new Locale("de"));
        // Java has texts for the levels in German.
        texts.log(new Loud("com.example.Texts"), "hello", "du");
        System.out.println(new Loud("com.example.Texts").getLocalizedName() + " " + new Loud("com.example.Texts").getResourceBundleName());
        Locale.setDefault(Locale.US);
        System.out.println(new Loud("com.example.Texts").getLocalizedName());

        Logger child = Logger.getLogger("texts.child");
        child.log(Level.INFO, "hello", "child");
        System.out.println(child.getResourceBundleName() + " " + child.getResourceBundle());
        show("same", () -> Logger.getLogger("texts", "com.example.Texts") == texts);
        show("other", () -> Logger.getLogger("texts", "com.example.Other"));
        show("without", () -> Logger.getLogger("texts") == texts);
        show("null", () -> Logger.getLogger("texts", null));
        show("missing", () -> Logger.getLogger("missing", "com.example.Nope"));
        show("is there", () -> Logger.getLogger("missing").getResourceBundleName());
        show("later", () -> Logger.getLogger("missing", "com.example.Other").getResourceBundleName());
        show("anonymous", () -> Logger.getAnonymousLogger("com.example.Texts").getResourceBundle().getString("plain"));
        show("anonymous missing", () -> Logger.getAnonymousLogger("com.example.Nope"));
        show("anonymous null", () -> Logger.getAnonymousLogger(null).getResourceBundleName());
        show("own", () -> new Own("own", "com.example.Main$Listed").getResourceBundle().getString("hello"));
        show("own missing", () -> new Own("own", "com.example.Nope"));

        child.logrb(Level.INFO, "C", "m", "com.example.Other", "hello");
        child.logrb(Level.INFO, "C", "m", "com.example.Other", "hello", 1);
        child.logrb(Level.INFO, "C", "m", "com.example.Main$Listed", "hello", new Object[] {2});
        child.logrb(Level.INFO, "C", "m", "com.example.Nope", "hello", new Error());
        child.logrb(Level.INFO, "C", "m", (String) null, "hello");
        ResourceBundle other = ResourceBundle.getBundle("com.example.Other");
        child.logrb(Level.INFO, other, "hello", 3);
        child.setResourceBundle(other);
        child.log(Level.INFO, "hello", 4);
        child.setResourceBundle(ResourceBundle.getBundle("com.example.Other"));
        show("replace", () -> {
            child.setResourceBundle(ResourceBundle.getBundle("com.example.Texts"));
            return 1;
        });
    }
}
