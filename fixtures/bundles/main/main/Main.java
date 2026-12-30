package main;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.TreeSet;

/** Asks for bundles in the other files of the class path, which it names only in texts. */
public class Main {
    public static void main(String[] args) {
        for (String name : new String[] {"lib.Texts", "lib.Words", "lib.Late", "lib.Broken", "lib.Renamed", "lib.Middle", "words"}) {
            for (Locale locale : new Locale[] {Locale.ROOT, Locale.GERMANY}) {
                try {
                    ResourceBundle bundle = ResourceBundle.getBundle(name, locale);
                    System.out.print(name + " " + bundle.getClass().getName() + " <" + bundle.getLocale() + ">");
                    for (String key : new TreeSet<>(bundle.keySet())) System.out.print(" " + key + "=" + bundle.getObject(key));
                    System.out.println();
                } catch (MissingResourceException e) {
                    System.out.println(e.getMessage());
                }
            }
        }
    }
}
