package com.example;

import java.util.Arrays;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;

/** Groups of threads: what they contain, and how they end. */
@SuppressWarnings({"removal", "deprecation"})
public class Main {
    static void t(String n, Callable<?> c) {
        try {
            System.out.println(n + " " + c.call());
        } catch (Throwable e) {
            System.out.println(n + " ! " + e);
        }
    }

    static void ends() throws Exception {
        ThreadGroup m = Thread.currentThread().getThreadGroup();
        CountDownLatch go = new CountDownLatch(1);
        Runnable r = () -> {
            try {
                go.await();
            } catch (InterruptedException x) {
            }
        };
        ThreadGroup d = new ThreadGroup("d"), e1 = new ThreadGroup(d, "e1"), e = new ThreadGroup(d, "e"), e2 = new ThreadGroup(d, "e2");
        Thread w = new Thread(e, r, "w");
        w.start();
        t("destroy", () -> {
            d.destroy();
            return 1;
        });
        System.out.println(d.isDestroyed() + " " + e1.isDestroyed() + " " + e.isDestroyed() + " " + e2.isDestroyed() + " " + m.activeGroupCount() + " "
                + d.activeGroupCount() + " " + d.activeCount());
        m.list();
        d.list();
        t("again", () -> {
            d.destroy();
            return 1;
        });
        t("e2", () -> {
            e2.destroy();
            return e2.isDestroyed();
        });
        t("in d", () -> new Thread(d, r));
        t("in e", () -> new Thread(e, r).getThreadGroup());
        d.setMaxPriority(5);
        System.out.println(e.getMaxPriority() + " " + e1.getMaxPriority() + " " + d.getMaxPriority());
        System.out.println(m.enumerate(new ThreadGroup[9]) + " " + e.parentOf(e) + d.parentOf(e));
        ThreadGroup u = new ThreadGroup("u");
        u.setDaemon(true);
        Thread one = new Thread(u, () -> {
        }, "one"), two = new Thread(u, () -> {
        }, "two");
        one.start();
        one.join();
        System.out.println(u.isDestroyed());
        two.start();
        two.join();
        System.out.println(u.isDestroyed());
        ThreadGroup v = new ThreadGroup("v");
        v.setDaemon(true);
        ThreadGroup in = new ThreadGroup(v, "in");
        in.setDaemon(false);
        Thread x = new Thread(v, () -> {
        });
        x.start();
        x.join();
        System.out.println(v.isDestroyed());
        in.destroy();
        System.out.println(v.isDestroyed());
        ThreadGroup q = new ThreadGroup("q");
        Thread y = new Thread(q, () -> {
            q.setDaemon(true);
            System.out.println(q.isDestroyed());
        });
        y.start();
        y.join();
        System.out.println(q.isDestroyed());
        ThreadGroup n = new ThreadGroup("n");
        ThreadGroup n2 = new ThreadGroup(n, "n2");
        new ThreadGroup(n2, "n3");
        new ThreadGroup(n, "n4");
        n.list();
        System.out.println(n.activeGroupCount() + " " + n.enumerate(new ThreadGroup[0]));
        ThreadGroup[] l = new ThreadGroup[3];
        System.out.println(n.enumerate(l) + Arrays.toString(l));
        ThreadGroup[] l2 = new ThreadGroup[3];
        System.out.println(n.enumerate(l2, false) + Arrays.toString(l2));
        n.setMaxPriority(3);
        n2.setMaxPriority(7);
        n.list();
        n2.destroy();
        n.list();
        new ThreadGroup(n, "n5");
        n.list();
        Thread th = new Thread(n, () -> {
            Thread c = Thread.currentThread();
            System.out.println(c + " " + n.isDestroyed());
            t("self", () -> {
                n.destroy();
                return 1;
            });
            ThreadGroup k = new ThreadGroup("kid");
            System.out.println(k.getParent());
        }, "t");
        th.start();
        th.join();
        n.destroy();
        System.out.println(n.isDestroyed() + " " + th + " " + n.isDaemon());
        t("unstarted", () -> {
            ThreadGroup g = new ThreadGroup("g");
            Thread z = new Thread(g, () -> {
            });
            z.setDaemon(true);
            z.setPriority(4);
            g.destroy();
            z.setPriority(6);
            z.setName("zz");
            return z + " " + g.activeCount();
        });
        t("handler", () -> {
            ThreadGroup g = new ThreadGroup("g") {
                public void uncaughtException(Thread t, Throwable e) {
                    System.out.println(t + " " + e + isDestroyed());
                }
            };
            g.setDaemon(true);
            Thread z = new Thread(g, () -> {
                throw new IllegalStateException("x");
            }, "z");
            z.start();
            z.join();
            return g.isDestroyed();
        });
        go.countDown();
        w.join();
        System.out.println(e.isDestroyed());
        Thread.sleep(20);
        t("npe", () -> new ThreadGroup(null, "x"));
    }

    static void contents() throws Exception {
        ThreadGroup m = Thread.currentThread().getThreadGroup(), d = new ThreadGroup("d");
        d.setDaemon(true);
        ThreadGroup e = new ThreadGroup(d, "e");
        System.out.println(e.isDaemon());
        Thread[] w = new Thread[3];
        CountDownLatch go = new CountDownLatch(1);
        for (int i = 0; i < 3; i++) {
            w[i] = new Thread(i == 2 ? d : e, () -> {
                try {
                    go.await();
                } catch (InterruptedException x) {
                    System.out.println("int");
                }
            }, "w" + i);
            w[i].setDaemon(i == 1);
            w[i].setPriority(3 + i);
        }
        System.out.println(d.activeCount() + " " + d.activeGroupCount());
        d.list();
        w[0].start();
        w[1].start();
        w[2].start();
        m.list();
        t("busy", () -> {
            d.destroy();
            return 1;
        });
        t("busy", () -> {
            e.destroy();
            return 1;
        });
        System.out.println(d.isDestroyed());
        d.setMaxPriority(2);
        d.list();
        d.setMaxPriority(9);
        System.out.println(d.getMaxPriority() + " " + e.getMaxPriority());
        d.setMaxPriority(0);
        System.out.println(d.getMaxPriority());
        go.countDown();
        for (Thread x : w) x.join();
        for (int i = 0; i < 100 && !d.isDestroyed(); i++) Thread.sleep(10);
        System.out.println(d.isDestroyed() + " " + e.isDestroyed() + " " + m.activeGroupCount());
        d.list();
        System.out.println(d + " " + d.activeCount() + " " + d.activeGroupCount() + " " + d.enumerate(new Thread[3]) + d.enumerate(new ThreadGroup[3])
                + d.getParent() + e.getParent());
        ThreadGroup f = new ThreadGroup("f");
        new ThreadGroup(f, "g").destroy();
        System.out.println(f.activeGroupCount() + " " + f.isDestroyed());
        f.setDaemon(true);
        new ThreadGroup(f, "h").destroy();
        System.out.println(f.isDestroyed());
        ThreadGroup k = new ThreadGroup("k");
        Thread never = new Thread(k, () -> {
        });
        k.destroy();
        t("start", () -> {
            never.start();
            return 1;
        });
        System.out.println(never.getState() + " " + never.getThreadGroup());
        t("new", () -> new Thread(k, () -> {
        }));
        t("null", () -> new ThreadGroup(null, "x"));
        t("nn", () -> new ThreadGroup(null));
        t("sys", () -> {
            m.getParent().setDaemon(false);
            return m.getParent().getParent();
        });
        k.setMaxPriority(4);
        k.interrupt();
        k.setDaemon(true);
        System.out.println(k + " " + k.isDaemon());
        ThreadGroup z = new ThreadGroup("z");
        ThreadGroup z2 = new ThreadGroup(z, "z2");
        z2.setMaxPriority(8);
        z.setMaxPriority(5);
        z.setMaxPriority(7);
        System.out.println(z + " " + z2);
        t("sub", () -> {
            ThreadGroup s = new ThreadGroup("own") {
                public String toString() {
                    return "mine";
                }
            };
            s.list();
            return s;
        });
        t("agc", () -> m.getParent().activeGroupCount() > 0);
    }

    public static void main(String[] args) throws Exception {
        contents();
        ends();
    }
}
