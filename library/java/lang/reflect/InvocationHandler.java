package java.lang.reflect;

/** `invokeDefault` is not here: a proxy class of zjar cannot run the default methods of its interfaces. */
public interface InvocationHandler {
    Object invoke(Object proxy, Method method, Object[] args) throws Throwable;
}
