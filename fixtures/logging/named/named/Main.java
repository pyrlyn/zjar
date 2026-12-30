package named;

import java.util.logging.Logger;

/** Java looks for the bundle in the module that calls. */
public class Main {
    public static void main(String[] args) {
        System.out.println(Logger.getLogger("named", "named.Texts").getName());
    }
}
