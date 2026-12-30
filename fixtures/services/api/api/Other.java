package api;

import java.util.ServiceLoader;
import java.util.stream.Collectors;

public abstract class Other {
    /** This module may ask for them, and the one of the program may not. */
    public static String all() {
        return ServiceLoader.load(Other.class).stream().map(it -> it.get().toString()).sorted().collect(Collectors.joining(" "));
    }
}
