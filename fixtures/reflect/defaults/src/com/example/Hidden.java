package com.example;

import com.example.q.Q;
import java.lang.reflect.*;

/** Default methods of interfaces of another package. */
public class Hidden {
    public static void main(String[] a) throws Throwable {
        for (Object[] o : Q.all()) for (int k = 0; k < 3; k++) {
            Method m = (Method) o[1];
            if (k == 2) m.setAccessible(true);
            try {
                System.out.println(k == 1 ? Q.run(o[0], m) : InvocationHandler.invokeDefault(o[0], m));
            } catch (Throwable x) {
                System.out.println(x);
            }
        }
        try {
            InvocationHandler.invokeDefault(Q.all()[0][0], Runnable.class.getMethod("run"));
        } catch (Throwable x) {
            System.out.println(x);
        }
        try {
            InvocationHandler.invokeDefault(Q.all()[0][0], (Method) Q.all()[1][1]);
        } catch (Throwable x) {
            System.out.println(x);
        }
        try {
            InvocationHandler.invokeDefault(Q.all()[0][0], (Method) Q.all()[0][1], 1);
        } catch (Throwable x) {
            System.out.println(x);
        }
    }
}
