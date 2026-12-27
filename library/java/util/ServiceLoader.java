package java.util;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public final class ServiceLoader<S> implements Iterable<S> {
    public static interface Provider<S> extends Supplier<S> {
        Class<? extends S> type();

        S get();
    }

    private static final class Known<S> implements Provider<S> {
        private final Class<S> service;
        private final Class<? extends S> type;
        private final int number;

        Known(Class<S> service, Class<? extends S> type, int number) {
            this.service = service;
            this.type = type;
            this.number = number;
        }

        public Class<? extends S> type() {
            return type;
        }

        @SuppressWarnings("unchecked")
        public S get() {
            Object made;
            try {
                made = ServiceTable.find(service, number, ServiceTable.MAKE);
            } catch (Throwable e) {
                String method = method();
                throw failure(service, method == null ? "Provider " + type.getName() + " could not be instantiated" : method + " failed", e);
            }
            if (made == null) throw failure(service, method() + " returned null");
            return (S) made;
        }

        private String method() {
            return (String) ServiceTable.find(service, number, ServiceTable.METHOD);
        }

        public int hashCode() {
            return 31 * service.hashCode() + type.hashCode();
        }

        public boolean equals(Object other) {
            return other instanceof Known<?> known && known.service == service && known.type == type;
        }
    }

    /** Goes through the providers of a service once. */
    private static final class Search<S> {
        private final Class<S> service;
        private int number;
        private Provider<S> found;
        private ServiceConfigurationError wrong;

        Search(Class<S> service, boolean finds) {
            this.service = service;
            number = finds ? 0 : -1;
        }

        /** Also true for a provider that is wrong. */
        @SuppressWarnings("unchecked")
        boolean hasNext() {
            if (found != null || wrong != null) return true;
            if (number < 0) return false;
            try {
                Object type = ServiceTable.find(service, number, ServiceTable.TYPE);
                if (type == null) return false;
                found = new Known<>(service, (Class<? extends S>) type, number);
            } catch (ServiceConfigurationError e) {
                wrong = e;
            }
            number++;
            return true;
        }

        Provider<S> next() {
            if (!hasNext()) throw new NoSuchElementException();
            Provider<S> next = found;
            ServiceConfigurationError error = wrong;
            found = null;
            wrong = null;
            if (error != null) throw error;
            return next;
        }
    }

    private final Class<S> service;
    /** Whether the loader finds the classes of the program. */
    private final boolean finds;
    private final ArrayList<S> objects = new ArrayList<>();
    private Search<S> objectSearch;
    private final ArrayList<Provider<S>> providers = new ArrayList<>();
    private Search<S> providerSearch;
    private boolean hasAllProviders;
    private int reloads;

    private ServiceLoader(Class<S> service, ClassLoader loader) {
        this.service = Objects.requireNonNull(service);
        ClassLoader app = ClassLoader.getSystemClassLoader();
        while (loader != null && loader != app) loader = loader.getParent();
        finds = loader != null;
        reload();
    }

    public static <S> ServiceLoader<S> load(Class<S> service) {
        return load(service, Thread.currentThread().getContextClassLoader());
    }

    public static <S> ServiceLoader<S> load(Class<S> service, ClassLoader loader) {
        return new ServiceLoader<>(service, loader == null ? ClassLoader.getSystemClassLoader() : loader);
    }

    public static <S> ServiceLoader<S> loadInstalled(Class<S> service) {
        return new ServiceLoader<>(service, ClassLoader.getPlatformClassLoader());
    }

    /** What a module calls first, with its name and the services that it uses, each between spaces. */
    private static void check(Class<?> service, String module, String uses) {
        if (!uses.contains(" " + Objects.requireNonNull(service).getName() + " ")) throw failure(service, "module " + module + " does not declare `uses`");
    }

    private static ServiceConfigurationError failure(Class<?> service, String text) {
        return new ServiceConfigurationError(service.getName() + ": " + text);
    }

    private static ServiceConfigurationError failure(Class<?> service, String text, Throwable cause) {
        return new ServiceConfigurationError(service.getName() + ": " + text, cause);
    }

    private static ServiceConfigurationError noConstructor(Class<?> service, String provider) {
        return failure(service, provider + " Unable to get public no-arg constructor", new NoSuchMethodException(provider + ".<init>()"));
    }

    private void check(int expected) {
        if (expected != reloads) throw new ConcurrentModificationException();
    }

    public Iterator<S> iterator() {
        return new Iterator<>() {
            private final int started = reloads;
            private int index;

            public boolean hasNext() {
                check(started);
                return index < objects.size() || objectSearch.hasNext();
            }

            public S next() {
                check(started);
                if (index == objects.size()) objects.add(objectSearch.next().get());
                return objects.get(index++);
            }
        };
    }

    public Stream<Provider<S>> stream() {
        if (hasAllProviders) return providers.stream();
        int started = reloads;
        return StreamSupport.stream(new Spliterator<>() {
            private int index;

            public boolean tryAdvance(Consumer<? super Provider<S>> action) {
                check(started);
                if (index == providers.size()) {
                    if (!providerSearch.hasNext()) {
                        hasAllProviders = true;
                        return false;
                    }
                    providers.add(providerSearch.next());
                }
                action.accept(providers.get(index++));
                return true;
            }

            public Spliterator<Provider<S>> trySplit() {
                return null;
            }

            public long estimateSize() {
                return Long.MAX_VALUE;
            }

            public int characteristics() {
                return ORDERED;
            }
        }, false);
    }

    public Optional<S> findFirst() {
        Iterator<S> all = iterator();
        return all.hasNext() ? Optional.of(all.next()) : Optional.empty();
    }

    public void reload() {
        objects.clear();
        objectSearch = new Search<>(service, finds);
        providers.clear();
        providerSearch = new Search<>(service, finds);
        hasAllProviders = false;
        reloads++;
    }

    public String toString() {
        return "java.util.ServiceLoader[" + service.getName() + "]";
    }
}
