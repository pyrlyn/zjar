package main;

import api.Other;
import api.Service;
import java.util.Iterator;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.TreeSet;
import java.util.function.Function;

/** Java looks at the modules in any order, so the lines are sorted. */
public class Main {
    static String text(Throwable error) {
        StringBuilder text = new StringBuilder();
        for (; error != null; error = error.getCause()) text.append("\n    ").append(error);
        return text.toString();
    }

    static <S> void show(String title, ServiceLoader<S> loader, Function<S, String> name) {
        TreeSet<String> lines = new TreeSet<>();
        Iterator<S> objects = loader.iterator();
        while (objects.hasNext()) {
            try {
                S object = objects.next();
                lines.add(name.apply(object) + " of " + object.getClass());
            } catch (ServiceConfigurationError e) {
                lines.add("object" + text(e));
            }
        }
        Iterator<ServiceLoader.Provider<S>> providers = loader.stream().iterator();
        while (true) {
            try {
                if (!providers.hasNext()) break;
                ServiceLoader.Provider<S> provider = providers.next();
                lines.add("provider of " + provider.type());
                provider.get();
            } catch (ServiceConfigurationError e) {
                lines.add("provider" + text(e));
            }
        }
        System.out.println(title);
        for (String line : lines) System.out.println("  " + line);
    }

    static void load(Class<?> service) {
        try {
            ServiceLoader<?> loader = ServiceLoader.load(service);
            show(loader.toString(), loader, Object::toString);
        } catch (ServiceConfigurationError | NullPointerException e) {
            System.out.println(text(e).strip());
        }
    }

    public static void main(String[] args) {
        show("services", ServiceLoader.load(Service.class), Service::name);
        load(Other.class);
        load(Runnable.class);
        load(String.class);
        load(null);
        System.out.println(Other.all());
        ClassLoader app = Main.class.getClassLoader();
        for (ClassLoader loader : new ClassLoader[] {app, null, new ClassLoader() {}, app.getParent(), new ClassLoader(null) {}}) {
            show("with a loader", ServiceLoader.load(Service.class, loader), Service::name);
            try {
                System.out.println(ServiceLoader.load(Other.class, loader));
            } catch (ServiceConfigurationError e) {
                System.out.println(text(e).strip());
            }
        }
        show("installed", ServiceLoader.loadInstalled(Service.class), Service::name);
        try {
            System.out.println(ServiceLoader.loadInstalled(Other.class));
        } catch (ServiceConfigurationError e) {
            System.out.println(text(e).strip());
        }
        Thread.currentThread().setContextClassLoader(app.getParent());
        show("without the program", ServiceLoader.load(Service.class), Service::name);
        System.out.println(Other.all());
    }
}
