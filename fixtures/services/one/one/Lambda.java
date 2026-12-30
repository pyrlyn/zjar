package one;

import api.Service;

/** Implements no service. */
public final class Lambda {
    private Lambda() {}

    public static Service provider() {
        class Local implements Service {
            public String name() {
                return "local";
            }
        }
        return new Local();
    }
}
