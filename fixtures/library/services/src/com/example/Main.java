package com.example;

import java.util.Comparator;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.Spliterator;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Gen.java writes the files in META-INF/services. */
public class Main {
    public interface Service {
        String name();
    }

    public static class First implements Service {
        static int made;
        final int number = ++made;

        public String name() {
            return "first " + number;
        }
    }

    static class Hidden implements Service {
        public Hidden() {
            System.out.println("never");
        }

        public String name() {
            return "hidden";
        }
    }

    public static class NotPublic extends First {
        NotPublic() {}
    }

    public static class WithArgument extends First {
        public WithArgument(int number) {}
    }

    public static class Throws extends First {
        public Throws() {
            super();
            throw new IllegalStateException("no " + made, new Error("cause"));
        }
    }

    public static class Unready extends First {
        static int number = Integer.parseInt("none");
    }

    public abstract static class Abstract implements Service {
        public Abstract() {}
    }

    public static class Other {}

    /** A method like this counts only in a module. */
    public static class Factory {
        public static Service provider() {
            return new First();
        }
    }

    public class Inner extends First {}

    public static class \u00c9t\u00e9 extends First {
        public String name() {
            return "summer";
        }
    }

    public static class Task implements Runnable {
        public void run() {
            System.out.println("runs");
        }
    }

    public interface Nobody {}

    static void print(Throwable error) {
        for (; error != null; error = error.getCause()) System.out.println("  " + error);
    }

    static void go(Iterator<Service> services) {
        while (true) {
            try {
                if (!services.hasNext()) break;
            } catch (ServiceConfigurationError e) {
                System.out.println("hasNext");
                print(e);
                continue;
            }
            try {
                Service service = services.next();
                System.out.println(service.name() + " " + service.getClass().getSimpleName().length());
            } catch (ServiceConfigurationError e) {
                print(e);
            }
        }
        try {
            services.next();
        } catch (NoSuchElementException e) {
            System.out.println(e);
        }
        try {
            services.remove();
        } catch (UnsupportedOperationException e) {
            System.out.println(e);
        }
    }

    static void late(Runnable action) {
        try {
            action.run();
            System.out.println("nothing");
        } catch (ConcurrentModificationException | NullPointerException | ServiceConfigurationError e) {
            print(e);
        }
    }

    static <T> int count(Class<T> service) {
        int count = 0;
        for (T it : ServiceLoader.load(service)) count++;
        return count;
    }

    public static void main(String[] args) {
        ServiceLoader<Service> loader = ServiceLoader.load(Service.class);
        System.out.println(loader);
        Iterator<Service> one = loader.iterator(), two = loader.iterator();
        System.out.println(one.next() == two.next());
        System.out.println(two.hasNext());
        go(one);
        go(two);
        go(loader.iterator());

        Iterator<ServiceLoader.Provider<Service>> providers = loader.stream().iterator();
        while (true) {
            try {
                if (!providers.hasNext()) break;
            } catch (ServiceConfigurationError e) {
                System.out.println("no provider");
                print(e);
                continue;
            }
            ServiceLoader.Provider<Service> provider = providers.next();
            System.out.println(provider.type().getName().length());
            try {
                System.out.println(provider.get().name() + " " + (provider.get() == provider.get()));
            } catch (ServiceConfigurationError e) {
                print(e);
            }
        }
        List<ServiceLoader.Provider<Service>> all = loader.stream().collect(Collectors.toList());
        System.out.println(all.size());
        System.out.println(loader.stream().spliterator().estimateSize());
        Spliterator<ServiceLoader.Provider<Service>> split = ServiceLoader.load(Service.class).stream().spliterator();
        System.out.println(split.estimateSize() + " " + split.characteristics() + " " + split.trySplit());
        late(() -> split.tryAdvance(null));

        Iterator<Service> old = loader.iterator();
        Iterator<ServiceLoader.Provider<Service>> oldProviders = loader.stream().iterator();
        loader.reload();
        late(old::hasNext);
        late(old::next);
        late(() -> System.out.println(oldProviders.hasNext()));
        Iterator<ServiceLoader.Provider<Service>> started = loader.stream().iterator();
        started.next();
        loader.reload();
        late(started::hasNext);
        ServiceLoader.Provider<Service> again = loader.stream().findFirst().get();
        System.out.println(again.equals(all.get(0)) + " " + (again.hashCode() == all.get(0).hashCode()) + " " + again.equals(all.get(1)) + again.equals(null));
        System.out.println(loader.findFirst().map(Service::name));
        System.out.println(loader.findFirst().map(Service::name));

        Function<Class<Runnable>, ServiceLoader<Runnable>> load = ServiceLoader::load;
        load.apply(Runnable.class).forEach(Runnable::run);
        System.out.println(count(Runnable.class) + " " + count(Comparator.class) + " " + count(Nobody.class) + " " + count(int.class) + " " + count(Service[].class));
        System.out.println(ServiceLoader.load(Nobody.class).findFirst());
        late(() -> ServiceLoader.load(null));
        late(() -> loader.stream().filter(Objects::isNull).count());
    }
}

class Last extends Main.First {}
