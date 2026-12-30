package com.example;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Threads that use members at the same time, each with its own rights. */
public final class Main {
    private int count;
    private static final AtomicInteger refused = new AtomicInteger();

    private synchronized int add(int by) {
        return count += by;
    }

    private static int sum(int to) {
        int sum = 0;
        for (int i = 0; i < to; i++) sum += i;
        return sum;
    }

    public static void main(String[] args) throws Exception {
        Main shared = new Main();
        Method add = Main.class.getDeclaredMethod("add", int.class);
        Method sum = Main.class.getDeclaredMethod("sum", int.class);
        Field count = Main.class.getDeclaredField("count");
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            threads.add(new Thread(() -> {
                try {
                    for (int n = 0; n < 2000; n++) {
                        add.invoke(shared, 1);
                        if ((int) sum.invoke(null, 20) != 190) throw new AssertionError();
                        if (count.getInt(shared) <= 0) throw new AssertionError();
                    }
                } catch (ReflectiveOperationException e) {
                    System.out.println(e);
                }
            }));
            threads.add(new Thread(() -> {
                for (int n = 0; n < 2000; n++) if (!Other.can(add, shared)) refused.incrementAndGet();
            }));
        }
        for (Thread thread : threads) thread.start();
        for (Thread thread : threads) thread.join();
        System.out.println(shared.count + " " + refused);
        Constructor<Thread> make = Thread.class.getConstructor(Runnable.class);
        Thread made = make.newInstance((Runnable) () -> System.out.println("in a thread"));
        Method start = Thread.class.getMethod("start");
        start.invoke(made);
        made.join();
    }
}

final class Other {
    static boolean can(Method method, Object target) {
        try {
            method.invoke(target, 1);
            return true;
        } catch (IllegalAccessException e) {
            return false;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
