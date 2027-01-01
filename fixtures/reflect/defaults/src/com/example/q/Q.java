package com.example.q;

import java.lang.reflect.*;

/** Interfaces that no other package sees. */
public class Q {
    interface Hid {
        default int h() {
            return 5;
        }
    }
    protected interface Pro {
        default int h() {
            return 6;
        }
    }
    private interface Pri {
        default int h() {
            return 7;
        }
    }

    public static class N {
        interface Deep {
            default int h() {
                return 8;
            }
        }
    }

    public static Object[][] all() throws Exception {
        InvocationHandler h = (x, m, a) -> null;
        Class<?>[] c = {
            Hid.class, Pro.class, Pri.class, N.Deep.class
        };
        Object[][] r = new Object[c.length][];
        for (int i = 0; i < c.length; i++) r[i] = new Object[] {Proxy.newProxyInstance(Q.class.getClassLoader(), new Class<?>[] {c[i]}, h), c[i].getMethod("h")};
        return r;
    }

    public static Object run(Object p, Method m) throws Throwable {
        return InvocationHandler.invokeDefault(p, m);
    }
}
