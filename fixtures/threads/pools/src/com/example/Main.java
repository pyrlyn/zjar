package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public class Main {
    interface Act {
        Object run() throws Exception;
    }
    static String s(Object o) {
        return String.valueOf(o).replaceAll("@[0-9a-f]+", "@").replaceAll("Lambda[^@]*@", "Lambda@");
    }
    static void say(String n, Act a) {
        try {
            System.out.println(n + " " + s(a.run()));
        } catch (Throwable e) {
            System.out.println(n + " " + s(e) + " / " + s(e.getCause()));
        }
    }
    static class Job implements Runnable {
        public void run() { }
        public String toString() { return "job"; }
    }
    static class Pool extends ThreadPoolExecutor {
        final StringBuffer log = new StringBuffer();
        Pool() { super(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2)); }
        protected void beforeExecute(Thread t, Runnable r) { log.append("b "); }
        protected void afterExecute(Runnable r, Throwable t) {
            log.append("a" + (t == null ? "" : t.getMessage()) + " ");
        }
        protected void terminated() { log.append("t"); }
    }
    static int fib(int n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
    static class Holder {
        ExecutorService ex;
        Future<?> f;
    }
    public static void main(String[] a) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(3);
        List<Future<Integer>> fs = new ArrayList<>();
        for (int i = 0; i < 12; i++) { int k = i; fs.add(ex.submit(() -> fib(k))); }
        int sum = 0;
        for (Future<Integer> f : fs) sum += f.get();
        System.out.println(sum + " " + fs.get(3).isDone() + s(fs.get(3)));
        say("err", () -> ex.submit(() -> { throw new IllegalStateException("bad"); }).get());
        say("run", () -> ex.submit(new Job()).get());
        say("run r", () -> ex.submit(new Job(), "r").get());
        say("null", () -> ex.submit((Runnable) null));
        say("exnull", () -> { ex.execute(null); return 0; });
        say("all", () -> {
            StringBuilder b = new StringBuilder();
            for (Future<String> f : ex.invokeAll(List.<Callable<String>>of(() -> "x", () -> {
                throw new Exception("e");
            }, () -> "z"))) try {
                b.append(f.get());
            } catch (ExecutionException e) {
                b.append(e.getMessage());
            }
            return b;
        });
        say("any", () -> ex.invokeAny(List.of(() -> { throw new Exception("1"); }, () -> "two")));
        say("any none", () -> ex.invokeAny(List.of(() -> { throw new Exception("1"); })));
        say("any empty", () -> ex.invokeAny(List.<Callable<String>>of()));
        say("any time", () -> ex.invokeAny(List.of(() -> {
            Thread.sleep(100000);
            return 1;
        }), 5, TimeUnit.MILLISECONDS));
        say("all time", () -> {
            List<Future<Integer>> l = ex.invokeAll(List.<Callable<Integer>>of(() -> 1, () -> {
                Thread.sleep(100000);
                return 1;
            }), 1000, TimeUnit.MILLISECONDS);
            return l.get(0).get() + " " + l.get(1).isCancelled();
        });
        say("timeout", () -> {
            Future<?> f = ex.submit(() -> { Thread.sleep(5000); return 0; });
            try {
                return f.get(3, TimeUnit.MILLISECONDS);
            } finally {
                System.out.println(f.cancel(true) + "" + f.isCancelled() + f.isDone() + f.cancel(false) + s(f));
            }
        });
        Holder h = new Holder();
        h.ex = ex;
        CountDownLatch go = new CountDownLatch(1);
        h.f = ex.submit(() -> {
            try { go.await(); } catch (InterruptedException e) { }
            h.f.cancel(false);
            return h.ex.isShutdown();
        });
        go.countDown();
        say("self", () -> h.f.get());
        AtomicInteger deep = new AtomicInteger();
        class R implements Runnable {
            final int n;
            R(int n) { this.n = n; }
            public void run() {
                deep.incrementAndGet();
                if (n > 0) { ex.execute(new R(n - 1)); ex.execute(new R(n - 1)); }
            }
        }
        ex.execute(new R(6));
        while (deep.get() < 127) Thread.sleep(1);
        System.out.println(deep);
        ex.shutdown();
        System.out.println(ex.awaitTermination(5, TimeUnit.SECONDS) + " " + ex.isShutdown() + ex.isTerminated() + " " + s(ex));
        say("rejected", () -> { ex.execute(new Job()); return 0; });
        Pool p = new Pool();
        CountDownLatch hold = new CountDownLatch(1), in = new CountDownLatch(1), asked = new CountDownLatch(1);
        p.execute(() -> {
            in.countDown();
            try { hold.await(); } catch (InterruptedException e) { p.log.append("int "); }
            // The pool must not end before it was asked whether it does.
            try { asked.await(); } catch (InterruptedException e) { p.log.append("again "); }
        });
        in.await();
        p.execute(new Job());
        p.execute(new Job());
        System.out.println(s(p) + p.getTaskCount());
        say("full", () -> { p.execute(new Job()); return 0; });
        p.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        p.execute(() -> System.out.println("caller " + Thread.currentThread().getName()));
        p.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy());
        p.execute(new Job());
        p.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardOldestPolicy());
        p.execute(new Job());
        System.out.println(p.getQueue() + " " + p.remove(new Job()) + p.getActiveCount() + p.getPoolSize() + p.getLargestPoolSize());
        System.out.println(p.shutdownNow() + "" + p.isTerminating());
        asked.countDown();
        p.awaitTermination(5, TimeUnit.SECONDS);
        System.out.println(p.log + s(p));
        ThreadPoolExecutor t = new ThreadPoolExecutor(0, 4, 2, TimeUnit.MILLISECONDS, new SynchronousQueue<>(), r -> {
            Thread x = new Thread(r, "mine");
            x.setDaemon(true);
            return x;
        });
        CountDownLatch seen = new CountDownLatch(1);
        for (int i = 0; i < 4; i++) t.execute(() -> {
            try { seen.await(); } catch (InterruptedException e) { }
        });
        System.out.println(t.getPoolSize());
        seen.countDown();
        while (t.getPoolSize() > 0) Thread.sleep(1);
        System.out.println(t.getLargestPoolSize() + " " + t.getCompletedTaskCount() + t.getKeepAliveTime(TimeUnit.MICROSECONDS));
        t.setCorePoolSize(2);
        System.out.println(t.prestartAllCoreThreads() + " " + t.prestartCoreThread());
        t.setCorePoolSize(0);
        while (t.getPoolSize() > 0) Thread.sleep(1);
        t.shutdown();
        System.out.println(t.isTerminated());
        say("args", () -> new ThreadPoolExecutor(2, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>()));
        ExecutorService one = Executors.newSingleThreadExecutor();
        System.out.println(s(one) + one.submit(() -> Thread.currentThread().getName()).get());
        one.submit(() -> { throw new Error("quiet"); });
        one.execute(() -> { throw new RuntimeException("loud"); });
        System.out.println(one.submit(() -> Thread.currentThread().getName()).get());
        one.shutdown();
        one.awaitTermination(1, TimeUnit.SECONDS);
        ScheduledExecutorService sc = Executors.newScheduledThreadPool(2);
        StringBuffer order = new StringBuffer();
        sc.schedule(() -> order.append("c"), 300, TimeUnit.MILLISECONDS);
        sc.schedule(() -> order.append("a"), 100, TimeUnit.MILLISECONDS);
        ScheduledFuture<?> last = sc.schedule(() -> {
            order.append("b");
            return 7;
        }, 200, TimeUnit.MILLISECONDS);
        System.out.println(last.get() + " " + (last.getDelay(TimeUnit.NANOSECONDS) <= 0));
        AtomicInteger n = new AtomicInteger();
        CountDownLatch five = new CountDownLatch(5);
        ScheduledFuture<?> r = sc.scheduleAtFixedRate(() -> {
            n.incrementAndGet();
            five.countDown();
        }, 0, 2, TimeUnit.MILLISECONDS);
        five.await();
        r.cancel(false);
        int c = n.get();
        Thread.sleep(10);
        System.out.println((n.get() <= c + 1) + " " + r.isCancelled());
        ScheduledFuture<?> bad = sc.scheduleWithFixedDelay(() -> {
            if (n.incrementAndGet() > 0) throw new RuntimeException("stop");
        }, 1, 1, TimeUnit.MILLISECONDS);
        say("periodic", () -> bad.get());
        say("rate", () -> sc.scheduleAtFixedRate(() -> { }, 0, 0, TimeUnit.SECONDS));
        ScheduledFuture<?> never = sc.scheduleAtFixedRate(() -> { }, 1, 1, TimeUnit.HOURS);
        sc.shutdown();
        System.out.println(never.isCancelled() + " " + sc.awaitTermination(5, TimeUnit.SECONDS) + order);
        try { sc.schedule(new Job(), 1, TimeUnit.SECONDS); } catch (RejectedExecutionException e) { System.out.println("late " + e.getClass()); }
        ScheduledThreadPoolExecutor st = new ScheduledThreadPoolExecutor(1);
        st.setRemoveOnCancelPolicy(true);
        ScheduledFuture<?> x = st.schedule(new Job(), 1, TimeUnit.HOURS), y = st.schedule(new Job(), 2, TimeUnit.HOURS);
        System.out.println(st.getQueue().size() + s(x) + x.compareTo(y));
        x.cancel(false);
        System.out.println(st.getQueue().size() + s(st));
        System.out.println(st.shutdownNow().size() + " " + st.awaitTermination(1, TimeUnit.SECONDS) + st.isTerminated());
        ExecutorService ce = Executors.newCachedThreadPool();
        CompletionService<Integer> cs = new ExecutorCompletionService<>(ce);
        CountDownLatch[] may = {new CountDownLatch(1), new CountDownLatch(1), new CountDownLatch(1)};
        for (int i = 3; i > 0; i--) {
            int k = i;
            cs.submit(() -> { may[k - 1].await(); return k; });
        }
        // They end in another order than they came, whatever the machine is busy with.
        System.out.print(cs.poll() + " ");
        may[0].countDown();
        System.out.print(cs.take().get());
        may[1].countDown();
        System.out.print(cs.take().get());
        may[2].countDown();
        System.out.println(cs.poll(5, TimeUnit.SECONDS).get());
        ce.shutdown();
        say("fut", () -> {
            FutureTask<String> f = new FutureTask<>(() -> "v") {
                protected void done() { System.out.println("done " + isDone()); }
            };
            String was = s(f);
            f.run();
            f.run();
            return was + f.get() + f;
        });
    }
}
