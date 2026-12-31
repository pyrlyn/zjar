package java.util.logging;

import java.io.IOException;
import sun.net.www.Handlers;

/** The classes that a configuration names. A program has only those of Java by their names. */
final class Configured {
    private static final String PACKAGE = "java.util.logging.";

    private Configured() {}

    /** Ends the program if the name may be that of one of its classes. */
    private static void check(String name) {
        if (!name.startsWith("java.")) Handlers.stop("the class " + name + " that a configuration of java.util.logging names");
    }

    static Handler handler(String name) throws ClassNotFoundException, IOException {
        switch (name) {
            case PACKAGE + "ConsoleHandler": return new ConsoleHandler();
            case PACKAGE + "FileHandler": return new FileHandler();
            case PACKAGE + "MemoryHandler": return new MemoryHandler();
            case PACKAGE + "SocketHandler": return new SocketHandler();
            case PACKAGE + "StreamHandler": return new StreamHandler();
        }
        check(name);
        throw new ClassNotFoundException(name);
    }

    static Formatter formatter(String name) {
        if (name.equals(PACKAGE + "SimpleFormatter")) return new SimpleFormatter();
        if (name.equals(PACKAGE + "XMLFormatter")) return new XMLFormatter();
        check(name);
        return null;
    }

    static Filter filter(String name) {
        check(name);
        return null;
    }
}
