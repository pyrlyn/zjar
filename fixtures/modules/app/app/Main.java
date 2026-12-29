package app;

import base.Text;
import java.io.InputStream;
import java.util.function.Function;
import lib.api.Greeter;
import lib.inner.Friend;

/** Uses classes of each module, and looks for the resources that the arguments name. */
public final class Main {
    private Main() {
    }

    private static void cast(Object object) {
        try {
            Runnable runnable = (Runnable) object;
            System.out.println(runnable);
        } catch (ClassCastException e) {
            System.out.println(e.getMessage());
        }
        try {
            Main main = (Main) object;
            System.out.println(main);
        } catch (ClassCastException e) {
            System.out.println(e.getMessage());
        }
        System.out.println(object.getClass() + (object.getClass().isArray() ? "" : " " + object));
    }

    /** A trace through a module with each kind of version, a JAR without a descriptor and the class path. */
    private static void trace() {
        try {
            Greeter.run(plain.Bridge::fail);
        } catch (IllegalArgumentException e) {
            e.printStackTrace(System.out);
            for (Throwable each = e; each != null; each = each.getCause()) {
                for (StackTraceElement at : each.getStackTrace()) System.out.println(at.getModuleName() + " " + at.getModuleVersion() + " " + at.getClassLoaderName() + " " + at.getClassName() + " " + at);
            }
        }
    }

    private static boolean has(InputStream in) {
        return in != null;
    }

    public static void main(String[] args) {
        System.out.println(Greeter.greet("modules"));
        // `lib` passes `base` on.
        Text text = Greeter.text();
        System.out.println(text.value());
        System.out.println(Friend.name());
        for (Object object : new Object[] {text, Greeter.secret(), new Friend(), plain.Bridge.old(), new plain.Bridge(), new Object[] {text}, "text", new Text[0]}) cast(object);
        cast(new Main[0]);
        trace();
        Function<String, InputStream> later = Friend.class::getResourceAsStream;
        for (String name : args) {
            System.out.println(name + ": own " + has(Main.class.getResourceAsStream(name)) + ", lib for app " + has(Friend.class.getResourceAsStream(name)) + ", lib for lib "
                + has(Greeter.find(name)) + ", hidden " + has(Greeter.secret().getClass().getResourceAsStream(name)) + ", by reference " + has(later.apply(name)) + ", base for app "
                + has(Text.class.getResourceAsStream(name)) + ", base for lib " + has(Greeter.findText(name)) + ", plain " + has(plain.Bridge.class.getResourceAsStream(name))
                + ", lib for plain " + has(plain.Bridge.find(Friend.class, name)) + ", String " + has(String.class.getResourceAsStream(name)));
        }
    }
}
