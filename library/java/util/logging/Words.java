package java.util.logging;

import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * Where a logger or a level has its texts from. A program that gives neither a
 * bundle has none of these, and then `ResourceBundle.getBundle` is no part of it.
 */
abstract class Words {
    final String name;

    Words(String name) {
        this.name = name;
    }

    abstract ResourceBundle bundle();

    static final class Given extends Words {
        private final ResourceBundle bundle;

        Given(String name, ResourceBundle bundle) {
            super(name);
            this.bundle = bundle;
        }

        ResourceBundle bundle() {
            return bundle;
        }
    }

    /** Looks for the bundle each time, because the default locale can change. */
    static final class Named extends Words {
        Named(String name) {
            super(name);
        }

        ResourceBundle bundle() {
            try {
                return ResourceBundle.getBundle(name, Locale.getDefault());
            } catch (MissingResourceException e) {
                return null;
            }
        }
    }
}
