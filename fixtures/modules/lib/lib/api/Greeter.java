package lib.api;

import base.Text;
import java.io.InputStream;
import lib.hidden.Deep;

public final class Greeter {
    private Greeter() {
    }

    public static String greet(String name) {
        return Deep.text() + name;
    }

    public static Text text() {
        return new Text("from base");
    }

    public static void run(Runnable what) {
        text().run(what);
    }

    public static Object secret() {
        return new Deep();
    }

    public static InputStream find(String name) {
        return Greeter.class.getResourceAsStream(name);
    }

    public static InputStream findText(String name) {
        return Text.class.getResourceAsStream(name);
    }
}
