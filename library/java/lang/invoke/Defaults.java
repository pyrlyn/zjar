package java.lang.invoke;

import java.lang.reflect.Linked;
import java.lang.reflect.Method;

/** Calls of default methods for the handlers of proxies. Java has no such class. */
public final class Defaults {
    private Defaults() {
    }

    public static Object call(Object proxy, Method method, Object[] args) throws Throwable {
        Linked member = Linked.of(method);
        Direct direct = new Direct(MethodHandleInfo.REF_invokeSpecial, member.declaring(), member, Direct.type(MethodHandleInfo.REF_invokeSpecial, member).insertParameterTypes(0, member.declaring()));
        int count = method.getParameterCount();
        if ((args == null ? 0 : args.length) != count) throw new IllegalArgumentException("array is not of length " + count);
        Object[] all = new Object[count + 1];
        all[0] = proxy;
        for (int i = 0; i < count; i++) all[i + 1] = args[i];
        try {
            all = Conversions.all(all, MethodType.genericMethodType(count + 1), direct.type());
        } catch (ClassCastException | NullPointerException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        return direct.call(all);
    }
}
