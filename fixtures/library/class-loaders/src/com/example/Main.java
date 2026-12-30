package com.example;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ServiceLoader;

/** The loaders of Java and of the program, and that of a thread. A program loads no classes with them. */
public final class Main {
    private static class Own extends ClassLoader {
        Own() {}

        Own(ClassLoader parent) {
            super(parent);
        }

        Own(String name, ClassLoader parent) {
            super(name, parent);
        }
    }

    /** Has a resource of its own. */
    private static final class Fixed extends Own {
        @Override
        public InputStream getResourceAsStream(String name) {
            return name.equals("fixed") ? new ByteArrayInputStream(new byte[] {42}) : super.getResourceAsStream(name);
        }
    }

    private interface Service {}

    private static void check(String what, Runnable run) {
        try {
            run.run();
            System.out.println(what + " works");
        } catch (RuntimeException e) {
            System.out.println(what + ": " + e);
        }
    }

    public static void main(String[] args) throws InterruptedException, IOException {
        ClassLoader app = Main.class.getClassLoader(), platform = app.getParent();
        for (ClassLoader loader : new ClassLoader[] {app, platform}) {
            String text = loader.toString();
            System.out.println(loader.getName() + " " + text.substring(0, text.indexOf('@')) + " " + loader.getClass().getName() + " " + loader.isRegisteredAsParallelCapable());
        }
        System.out.println(platform.getParent());
        System.out.println(app == ClassLoader.getSystemClassLoader() && platform == ClassLoader.getPlatformClassLoader() && app == Thread.currentThread().getContextClassLoader());
        System.out.println(String.class.getClassLoader() + " " + int.class.getClassLoader() + " " + String[].class.getClassLoader() + " " + (Main[][].class.getClassLoader() == app) + " " + int[].class.getClassLoader() + " " + (Own.class.getClassLoader() == app));

        System.out.println(new Own().getName() + " " + (new Own().getParent() == app) + " " + new Own(null).getParent() + " " + new Own("own", platform).getName() + " " + (new Own("own", platform).getParent() == platform) + " " + new Own().isRegisteredAsParallelCapable());
        check("name", () -> new Own("", null));
        check("null", () -> app.getResourceAsStream(null));
        check("null system", () -> ClassLoader.getSystemResourceAsStream(null));
        for (ClassLoader loader : new ClassLoader[] {app, platform, new Own(), new Own(null), new Fixed()}) {
            InputStream fixed = loader.getResourceAsStream("fixed");
            System.out.println(loader.getResourceAsStream("absent.txt") + " " + loader.getResourceAsStream("/fixed") + " " + (fixed == null ? "none" : fixed.read()));
        }

        Thread thread = new Thread(() -> System.out.println(Thread.currentThread().getContextClassLoader() == app));
        thread.start();
        thread.join();
        thread = new Thread(() -> System.out.println(Thread.currentThread().getContextClassLoader()));
        thread.setContextClassLoader(null);
        thread.start();
        thread.join();
        Thread.currentThread().setContextClassLoader(platform);
        System.out.println(new Thread().getContextClassLoader() == platform);

        System.out.println(ServiceLoader.load(Service.class, null) + " " + ServiceLoader.load(Service.class, app).findFirst() + " " + ServiceLoader.loadInstalled(Service.class).findFirst());
        check("null service", () -> ServiceLoader.load((Class<?>) null, app));
        check("null installed", () -> ServiceLoader.loadInstalled(null));
    }
}
