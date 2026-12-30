package com.example;

import com.example.plugins.Plugin;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.Collection;
import java.util.concurrent.Callable;

/** Classes that the program finds by their names, in its strings and in the file `reflect`. */
public final class Main {
    static class Lazy {
        static int value = tell();

        static int tell() {
            System.out.println("  Lazy starts");
            return 3;
        }
    }

    static class Broken {
        static final int VALUE = Integer.parseInt("no number");
    }

    static class Own extends ClassLoader {
        Own(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            System.out.println("  asked for " + name);
            return name.equals("mine") ? Lazy.class : super.findClass(name);
        }
    }

    static class Nothing extends ClassLoader {
        @Override
        public Class<?> loadClass(String name) {
            return null;
        }
    }

    static void show(String what, Callable<?> body) {
        try {
            System.out.println(what + ": " + body.call());
        } catch (Throwable e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " / " + e.getCause()));
        }
    }

    public static void main(String[] args) throws Exception {
        ClassLoader app = Main.class.getClassLoader();
        show("without a start", () -> Class.forName("com.example.Main$Lazy", false, app));
        show("load", () -> app.loadClass("com.example.Main$Lazy"));
        show("array", () -> Class.forName("[Lcom.example.Main$Lazy;"));
        show("start", () -> Class.forName("com.example.Main$Lazy"));
        show("again", () -> Class.forName("com.example.Main$Lazy") == Lazy.class);
        show("broken", () -> Class.forName("com.example.Main$Broken"));
        show("broken again", () -> Class.forName("com.example.Main$Broken"));
        show("broken, no start", () -> Class.forName("com.example.Main$Broken", false, app));
        show("main", () -> Class.forName("com.example.Main"));
        show("java", () -> Class.forName("java.lang.String"));
        show("java by null", () -> Class.forName("java.lang.String", true, null));
        show("program by null", () -> Class.forName("com.example.Main$Lazy", true, null));
        show("program by platform", () -> ClassLoader.getPlatformClassLoader().loadClass("com.example.Main$Lazy"));
        show("arrays", () -> Class.forName("[I") + " " + Class.forName("[[Ljava.lang.String;").getComponentType());

        for (String wrong : new String[] {"", " ", "com/example/Main", "com.example.main", "com.example.Gone", "com.example.gone.Main", "int", "void", "[", "[X", "[V", "[Lcom.example.Gone;", "[Lcom.example.Main", "Lcom.example.Main;", "com.example.Main[]", ".com.example.Main", "com.example.Main.Lazy", "com..example.Main"}) {
            show("'" + wrong + "'", () -> Class.forName(wrong));
            show("'" + wrong + "' by the loader", () -> app.loadClass(wrong));
        }

        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        for (String line; (line = in.readLine()) != null;) {
            String name = line;
            show(line, () -> ((Plugin) Class.forName("com.example.plugins." + name).getDeclaredConstructor().newInstance()).name());
        }
        String far = "Far";
        show("part", () -> Class.forName("com.example.plugins." + "One".concat("$Part")));
        show("far", () -> Class.forName("com.example." + far).getDeclaredConstructor().newInstance());
        show("far array", () -> Class.forName("[Lcom.example." + far + ";"));
        show("numbers", () -> Class.forName("[".repeat(2) + "J"));
        show("deque", () -> {
            @SuppressWarnings("unchecked")
            Collection<Object> made = (Collection<Object>) Class.forName("java.util." + "Array".concat("Deque")).getConstructor().newInstance();
            made.add("a");
            return made;
        });

        Own own = new Own(app);
        show("own, java", () -> own.loadClass("java.lang.String"));
        show("own, program", () -> own.loadClass("com.example.Main$Lazy"));
        show("own, mine", () -> own.loadClass("mine"));
        show("own, for name", () -> Class.forName("mine", true, own));
        show("own, gone", () -> own.loadClass("com.example.Gone"));
        show("own, gone for name", () -> Class.forName("com.example.Gone", true, own));
        show("own, no parent", () -> new Own(null).loadClass("com.example.Main$Lazy"));
        show("nothing", () -> Class.forName("com.example.Main$Lazy", true, new Nothing()));
    }
}
