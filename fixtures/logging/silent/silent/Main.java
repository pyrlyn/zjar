package silent;

import java.util.logging.Level;
import java.util.logging.Logger;

/** Its module does not read `java.logging`. */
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
