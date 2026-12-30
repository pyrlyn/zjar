package com.example;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.ListResourceBundle;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.Callable;
import java.util.logging.Filter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** Levels, records and loggers. */
public class Main {
    static class Own extends Level {
        Own(String name, int value) {
            super(name, value);
        }
    }

    static class Named extends Logger {
        Named(String name) {
            super(name, null);
        }

        @Override
        public void log(LogRecord record) {
            System.out.print("(" + getName() + ") ");
            super.log(record);
        }
    }

    static class Texts extends ListResourceBundle {
        @Override
        protected Object[][] getContents() {
            return new Object[][] {{"k", "v"}};
        }
    }

    /** Prints all that a record has but its time. */
    static class Shows extends Handler {
        private final String name;

        Shows(String name) {
            this.name = name;
        }

        @Override
        public void publish(LogRecord record) {
            if (!isLoggable(record)) return;
            Object[] all = record.getParameters();
            System.out.println(name + ": " + record.getLevel() + " " + record.getLoggerName() + " " + record.getSourceClassName() + "." + record.getSourceMethodName()
                + " " + record.getMessage() + " " + (all == null ? null : List.of(all)) + " " + record.getThrown() + " " + record.getResourceBundleName());
        }

        @Override
        public void flush() {}

        @Override
        public void close() {
            System.out.println(name + " closed");
        }
    }

    static void show(String what, Callable<?> call) {
        try {
            System.out.println(what + " -> " + call.call());
        } catch (Throwable e) {
            System.out.println(what + " !! " + e);
        }
    }

    static void levels() {
        Level[] all = {Level.OFF, Level.SEVERE, Level.WARNING, Level.INFO, Level.CONFIG, Level.FINE, Level.FINER, Level.FINEST, Level.ALL};
        for (Locale locale : new Locale[] {new Locale("pt"), new Locale("ru", "RU"), Locale.UK, Locale.ROOT, Locale.US}) {
            Locale.setDefault(locale);
            System.out.print(locale + ":");
            for (Level level : all) System.out.print(" " + level.getLocalizedName());
            System.out.println();
        }
        for (Level level : all) System.out.print(level + "=" + level.intValue() + " ");
        System.out.println();
        show("number", () -> Level.parse("123").getName() + " " + (Level.parse("123") == Level.parse("123")) + " " + (Level.parse("800") == Level.INFO) + " " + Level.parse("0900").getName());
        Own own = new Own("XX", 123);
        show("own", () -> Level.parse("XX").intValue() + " " + (Level.parse("XX") == Level.parse("XX")) + own);
        show("bad", () -> Level.parse("nope"));
        show("null", () -> Level.parse(null));
        show("empty", () -> Level.parse(""));
        show("no name", () -> new Own(null, 1));
        show("bundle", () -> Level.INFO.getResourceBundleName());
        show("equal", () -> Level.INFO.equals(new Own("Q", 800)) + " " + Level.INFO.equals(null) + " " + Level.INFO.hashCode());
    }

    static void records() {
        LogRecord record = new LogRecord(Level.INFO, "m");
        for (long id : new long[] {1, 5, Integer.MAX_VALUE, 1L << 31, 5000000000L, -1, Long.MAX_VALUE}) {
            record.setLongThreadID(id);
            System.out.println("thread " + id + ": " + record.getThreadID() + " " + record.getLongThreadID());
        }
        record.setThreadID(-7);
        System.out.println(record.getThreadID() + " " + record.getLongThreadID());
        long first = record.getSequenceNumber();
        System.out.println(new LogRecord(Level.INFO, "m").getSequenceNumber() - first);
        record.setInstant(Instant.ofEpochSecond(12, 3456789));
        System.out.println(record.getMillis() + " " + record.getInstant() + " " + record.getSourceClassName() + " " + record.getSourceMethodName() + " " + record.getLoggerName());
        show("latest", () -> {
            record.setInstant(Instant.MAX);
            return record.getInstant();
        });
        show("no time", () -> {
            record.setInstant(null);
            return 1;
        });
        show("no level", () -> new LogRecord(null, "x"));
        show("no level later", () -> {
            record.setLevel(null);
            return 1;
        });
    }

    static void tree() {
        LogManager manager = LogManager.getLogManager();
        show("names", () -> Collections.list(manager.getLoggerNames()).size());
        Logger global = Logger.getGlobal();
        System.out.println(global.getName() + " " + global.getLevel() + " [" + global.getParent().getName() + "] " + global.getParent().getLevel() + " " + global.getParent().getHandlers().length);
        System.out.println(global == Logger.getLogger(Logger.GLOBAL_LOGGER_NAME));
        for (String name : new String[] {"handlers", ".level", "java.util.logging.FileHandler.limit", "java.util.logging.FileHandler.count", "nope"}) System.out.println(name + "=" + manager.getProperty(name));
        show("no property", () -> manager.getProperty(null));
        show("no logger", () -> manager.getLogger(null));
        show("unknown logger", () -> manager.getLogger("nope"));
        show("null", () -> Logger.getLogger(null));
        Logger deep = Logger.getLogger("a.b.c");
        System.out.println("[" + deep.getParent().getName() + "]");
        Logger.getLogger("a");
        System.out.println(deep.getParent().getName());
        Logger middle = Logger.getLogger("a.b");
        System.out.println(deep.getParent().getName() + " " + middle.getParent().getName() + " " + (middle == Logger.getLogger("a.b")));
        Logger odd = Logger.getLogger(".x..y.");
        System.out.println("[" + odd.getName() + "] [" + odd.getParent().getName() + "]");
        System.out.println(Logger.getAnonymousLogger().getName() + " [" + Logger.getAnonymousLogger().getParent().getName() + "]");
        show("add", () -> manager.addLogger(new Named("n.m")) + " " + manager.addLogger(new Named("n.m")) + " " + manager.getLogger("n.m").getLevel());
        show("add without a name", () -> manager.addLogger(new Named(null)));
        show("no parent", () -> {
            deep.setParent(null);
            return 1;
        });
        show("no handler", () -> {
            deep.addHandler(null);
            return 1;
        });
        deep.removeHandler(null);
        show("log without a level", () -> {
            deep.log(null, "x");
            return 1;
        });
        show("bundle without a name", () -> {
            deep.setResourceBundle(new Texts());
            return 1;
        });
        show("no bundle", () -> {
            deep.setResourceBundle(null);
            return 1;
        });
    }

    static void messages() {
        Logger outer = Logger.getLogger("a");
        Logger inner = Logger.getLogger("a.b.c");
        Shows one = new Shows("one");
        Shows two = new Shows("two");
        outer.setUseParentHandlers(false);
        outer.addHandler(one);
        inner.addHandler(two);
        inner.addHandler(two);
        inner.info("twice");
        inner.removeHandler(two);
        inner.fine("not seen");
        outer.setLevel(Level.FINER);
        inner.severe("s");
        inner.warning("w");
        inner.info(() -> "i");
        inner.config("c");
        inner.fine(() -> "f");
        inner.finer("f");
        inner.finest(() -> {
            throw new IllegalStateException();
        });
        one.setLevel(Level.WARNING);
        inner.log(Level.INFO, "only one of them");
        one.setLevel(Level.ALL);
        inner.setLevel(Level.OFF);
        inner.log(Level.OFF, "off");
        inner.setLevel(null);
        inner.log(Level.OFF, "a message with the level off");
        inner.log(Level.INFO, "{0}", 5);
        inner.log(Level.INFO, "{0} {1}", new Object[] {"x", 'y'});
        inner.log(Level.INFO, "thrown", new RuntimeException("t"));
        inner.log(Level.INFO, new RuntimeException("t"), () -> "thrown too");
        inner.logp(Level.INFO, "C", "m", "p");
        inner.logp(Level.INFO, "C", "m", () -> "p");
        inner.logp(Level.INFO, "C", "m", "p", 1);
        inner.logp(Level.INFO, "C", "m", "p", new Object[] {2});
        inner.logp(Level.INFO, "C", null, "p", new Error("e"));
        inner.logp(Level.INFO, null, "m", new Error("e"), () -> "p");
        inner.logrb(Level.INFO, new Texts(), "k", 1, 2);
        inner.logrb(Level.INFO, "C", "m", new Texts(), "k");
        inner.logrb(Level.INFO, "C", "m", (ResourceBundle) null, "k", new Error("e"));
        inner.logrb(Level.INFO, new Texts(), "k", new Error("e"));
        inner.entering("C", "m");
        inner.entering("C", "m", "p");
        inner.entering("C", "m", new Object[] {"p", "q"});
        inner.entering("C", "m", (Object[]) null);
        inner.exiting("C", "m");
        inner.exiting("C", "m", "r");
        inner.throwing("C", "m", new Error("e"));
        Filter filter = record -> record.getMessage().length() > 3;
        inner.setFilter(filter);
        inner.info("abc");
        inner.info("abcd");
        System.out.println(inner.getFilter() == filter);
        inner.setFilter(null);
        inner.log(new LogRecord(Level.INFO, "own record"));
        Runnable task = () -> inner.info("in a lambda");
        task.run();
        new Object() {
            void method() {
                inner.info("in a class without a name");
            }
        }.method();
        Named named = new Named("own");
        named.setParent(outer);
        named.info("through a subclass");
        named.setUseParentHandlers(false);
        named.info("for no one");
        System.out.println(named.getUseParentHandlers() + " " + named.isLoggable(Level.FINER) + " " + named.isLoggable(Level.FINEST));
        outer.removeHandler(one);
    }

    public static void main(String[] args) {
        levels();
        records();
        tree();
        messages();
    }
}
