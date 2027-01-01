package java.lang.invoke;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Linked;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.List;

public class MethodHandleProxies {
    private MethodHandleProxies() {
    }

    private static final class Wrapper implements InvocationHandler {
        final Class<?> type;
        final MethodHandle target;
        private final List<Method> methods;
        private final MethodHandle[] calls;

        Wrapper(Class<?> type, MethodHandle target, List<Method> methods) {
            this.type = type;
            this.target = target;
            this.methods = methods;
            MethodHandle[] made = new MethodHandle[methods.size()];
            for (int i = 0; i < made.length; i++) made[i] = typed(target, methods.get(i));
            calls = made;
        }

        // Java's message about a handle that is null names it so.
        private static MethodHandle typed(MethodHandle mh, Method m) {
            return mh.asType(MethodType.methodType(m.getReturnType(), m.getParameterTypes()));
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            int at = methods.indexOf(method);
            if (at >= 0) return calls[at].call(args == null ? new Object[0] : args);
            if (method.isDefault()) return Defaults.call(proxy, method, args);
            switch (method.getName()) {
                case "equals":
                    return proxy == args[0];
                case "hashCode":
                    return System.identityHashCode(proxy);
                default:
                    return proxy.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(proxy));
            }
        }
    }

    public static <T> T asInterfaceInstance(Class<T> intfc, MethodHandle target) {
        if (!intfc.isInterface() || !Modifier.isPublic(intfc.getModifiers())) throw new IllegalArgumentException("not a public interface: " + intfc.getName());
        List<Method> methods = Linked.abstracts(intfc);
        boolean isSingle = !methods.isEmpty();
        for (Method one : methods) if (!one.getName().equals(methods.get(0).getName())) isSingle = false;
        if (!isSingle) throw new IllegalArgumentException("not a single-method interface: " + intfc.getName());
        return intfc.cast(Linked.proxy(intfc, new Wrapper(intfc, target, methods)));
    }

    private static Wrapper wrapper(Object x) {
        return x != null && Proxy.isProxyClass(x.getClass()) && Proxy.getInvocationHandler(x) instanceof Wrapper found ? found : null;
    }

    private static Wrapper present(Object x) {
        Wrapper found = wrapper(x);
        if (found == null) throw new IllegalArgumentException("not a wrapper instance");
        return found;
    }

    public static boolean isWrapperInstance(Object x) {
        return wrapper(x) != null;
    }

    public static MethodHandle wrapperInstanceTarget(Object x) {
        return present(x).target;
    }

    public static Class<?> wrapperInstanceType(Object x) {
        return present(x).type;
    }
}
