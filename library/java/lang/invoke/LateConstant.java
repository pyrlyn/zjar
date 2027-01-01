package java.lang.invoke;

/**
 * What an instruction finds out when it first runs: the target of an {@code invokedynamic}, or a
 * constant that is a handle, a type of a method or what a bootstrap method gives (JVMS 5.4.3.5 and
 * 5.4.3.6). The classes that {@code dynamic.zig} writes have one of these each. Java has no such class.
 */
final class LateConstant {
    private final Class<?> host;
    private boolean isLinked;
    private Object value;
    private LinkageError error;

    LateConstant(Class<?> host) {
        this.host = host;
    }

    /** Throws what the first attempt did if that was a {@code LinkageError}. Other errors are not kept. */
    boolean isLinked() {
        if (error != null) throw again(error);
        return isLinked;
    }

    Object get() {
        return value;
    }

    MethodHandle target() {
        return ((CallSite) value).getTarget();
    }

    private static LinkageError again(LinkageError first) {
        String message = first.getMessage();
        Class<?> of = first.getClass();
        LinkageError next = of == BootstrapMethodError.class ? new BootstrapMethodError(message)
                : of == IllegalAccessError.class ? new IllegalAccessError(message)
                : of == NoSuchMethodError.class ? new NoSuchMethodError(message)
                : of == NoSuchFieldError.class ? new NoSuchFieldError(message)
                : of == IncompatibleClassChangeError.class ? new IncompatibleClassChangeError(message) : null;
        if (next == null) return first;
        if (first.getCause() != null) next.initCause(first.getCause());
        return next;
    }

    /** Of two threads, the first one that has a value or an error sets it for both. */
    private void link(Object found) {
        if (isLinked()) return;
        value = found;
        isLinked = true;
    }

    private <E extends Error> E failed(E e, boolean keepsCause) {
        if (!isLinked() && e instanceof LinkageError it) {
            // For a call, Java does not remember the cause.
            error = !keepsCause && it instanceof BootstrapMethodError ? new BootstrapMethodError(it.getMessage()) : it;
        }
        return e;
    }

    void type(MethodType type) {
        link(type);
    }

    void handle(int kind, Class<?> refc, String name, Class<?> result, Class<?>[] parameters) {
        try {
            link(find(kind, refc, name, MethodType.methodType(result, parameters)));
        } catch (ReflectiveOperationException e) {
            throw failed(error(e), true);
        }
    }

    /** What the JVM throws where a lookup throws this one. */
    static LinkageError error(ReflectiveOperationException e) {
        if (e.getCause() instanceof LinkageError cause) return cause;
        IllegalAccessError denied = new IllegalAccessError(e.getMessage());
        denied.initCause(e);
        return denied;
    }

    /** {@code dynamic.zig} calls it for calls as {@code super} does, for which the access methods need more. */
    void linkSpecial(int kind, Class<?> refc, String name, Class<?> result, Class<?>[] parameters) {
        handle(kind, refc, name, result, parameters);
    }

    private MethodHandles.Lookup lookup() {
        return new MethodHandles.Lookup(host, null, MethodHandles.Lookup.FULL | MethodHandles.Lookup.ORIGINAL);
    }

    private MethodHandle find(int kind, Class<?> refc, String name, MethodType type) throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = lookup();
        Class<?> field = type.returnType();
        return switch (kind) {
            case MethodHandleInfo.REF_getField -> lookup.findGetter(refc, name, field);
            case MethodHandleInfo.REF_getStatic -> lookup.findStaticGetter(refc, name, field);
            case MethodHandleInfo.REF_putField -> lookup.findSetter(refc, name, field);
            case MethodHandleInfo.REF_putStatic -> lookup.findStaticSetter(refc, name, field);
            case MethodHandleInfo.REF_invokeStatic -> lookup.findStatic(refc, name, type);
            case MethodHandleInfo.REF_invokeSpecial -> lookup.findSpecial(refc, name, type, host);
            case MethodHandleInfo.REF_newInvokeSpecial -> lookup.findConstructor(refc, type);
            default -> lookup.findVirtual(refc, name, type);
        };
    }

    private Object run(MethodHandle bootstrap, String name, Object type, Class<?> of, Object[] arguments) throws Throwable {
        Object[] all = new Object[arguments.length + 3];
        Class<?>[] types = new Class<?>[all.length];
        all[0] = lookup();
        all[1] = name;
        all[2] = type;
        types[0] = MethodHandles.Lookup.class;
        types[1] = String.class;
        types[2] = of;
        for (int i = 0; i < arguments.length; i++) {
            all[i + 3] = arguments[i];
            types[i + 3] = Object.class;
        }
        return bootstrap.plain(MethodType.methodType(Object.class, types), all);
    }

    void constant(MethodHandle bootstrap, String name, Object[] arguments, Class<?> type) {
        Object found;
        try {
            found = run(bootstrap, name, type, Class.class, arguments);
            found = type.isPrimitive() ? Conversions.as(found, Object.class, type) : type.cast(found);
        } catch (Error e) {
            throw failed(e, true);
        } catch (Throwable e) {
            throw failed(new BootstrapMethodError("bootstrap method initialization exception", e), true);
        }
        link(found);
    }

    void site(MethodHandle bootstrap, String name, Object[] arguments, MethodType type) {
        CallSite site;
        try {
            site = CallSite.class.cast(run(bootstrap, name, type, MethodType.class, arguments));
        } catch (Error e) {
            throw failed(e, false);
        } catch (Throwable e) {
            throw failed(new BootstrapMethodError("bootstrap method initialization exception", e), false);
        }
        try {
            if (site == null) throw new ClassCastException("CallSite bootstrap method failed to produce an instance of CallSite");
            MethodHandle target = site.getTarget();
            if (target.type() != type) throw new WrongMethodTypeException(target + " should be of type " + type);
        } catch (Error e) {
            throw failed(e, false);
        } catch (Throwable e) {
            throw failed(new BootstrapMethodError("CallSite bootstrap method initialization exception", e), false);
        }
        link(site);
    }
}
