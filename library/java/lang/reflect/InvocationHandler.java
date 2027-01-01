package java.lang.reflect;

import java.lang.invoke.Defaults;
import java.util.Objects;

public interface InvocationHandler {
    Object invoke(Object proxy, Method method, Object[] args) throws Throwable;

    static Object invokeDefault(Object proxy, Method method, Object... args) throws Throwable {
        Class<?> caller = Members.caller();
        Objects.requireNonNull(proxy);
        Objects.requireNonNull(method);
        if (!Proxy.isProxyClass(proxy.getClass())) throw new IllegalArgumentException("'proxy' is not a proxy instance");
        if (!method.isDefault()) throw new IllegalArgumentException("\"" + method + "\" is not a default method");
        Class<?> declaring = method.getDeclaringClass();
        boolean isBelow = false;
        boolean isFound = false;
        for (Class<?> one : proxy.getClass().getInterfaces()) {
            if (!declaring.isAssignableFrom(one)) continue;
            isBelow = true;
            if (one == declaring || one.getMethod(method.getName(), method.getParameterTypes()).equals(method)) isFound = true;
        }
        if (!isBelow) throw new IllegalArgumentException("\"" + method + "\" is not a method declared in the proxy class");
        if (!isFound) throw new IllegalArgumentException("\"" + method + "\" is overridden directly or indirectly by the proxy interfaces");
        Members.check(caller, declaring, null, Modifier.PUBLIC);
        return Defaults.call(proxy, method, args);
    }
}
