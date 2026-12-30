package com.example;

import java.util.*;
import java.util.concurrent.*;

public class Main {
    interface Act {
        Object run() throws Exception;
    }
    static String s(Object o) { return String.valueOf(o).replaceAll("@[0-9a-f]+", "@"); }
    /** Another thread of the pool can have failed. Then Java makes one more exception for each `join`. */
    static Throwable root(Throwable e) { return e.getCause() == null ? e : root(e.getCause()); }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + s(a.run())); } catch (Throwable e) { System.out.println(n + " " + e.getClass() + " " + s(root(e))); }
    }
    static class Fib extends RecursiveTask<Integer> {
        final int n;
        Fib(int n) { this.n = n; }
        protected Integer compute() {
            if (n < 2) return n;
            Fib a = new Fib(n - 1);
            a.fork();
            return new Fib(n - 2).compute() + a.join();
        }
    }
    static class Sort extends RecursiveAction {
        final int[] a;
        final int from, to;
        Sort(int[] a, int from, int to) { this.a = a; this.from = from; this.to = to; }
        protected void compute() {
            if (to - from < 16) { Arrays.sort(a, from, to); return; }
            int m = from + to >>> 1;
            invokeAll(new Sort(a, from, m), new Sort(a, m, to));
            int[] l = Arrays.copyOfRange(a, from, m);
            for (int i = 0, j = m, k = from; i < l.length; k++) a[k] = j == to || l[i] <= a[j] ? l[i++] : a[j++];
        }
    }
    static class Bad extends RecursiveAction {
        final int n;
        Bad(int n) { this.n = n; }
        protected void compute() {
            if (n == 0) throw new IllegalStateException("deep");
            Bad b = new Bad(n - 1);
            b.fork();
            b.join();
        }
    }
    static class Own extends RuntimeException {
        Own(String m) { super(m); }
    }
    static class Count extends CountedCompleter<Long> {
        final int from, to;
        long sum;
        synchronized void add(long x) { sum += x; }
        Count(CountedCompleter<?> p, int from, int to) { super(p); this.from = from; this.to = to; }
        public void compute() {
            if (to - from > 10) {
                int m = from + to >>> 1;
                setPendingCount(2);
                new Count(this, from, m).fork();
                new Count(this, m, to).fork();
            } else for (int i = from; i < to; i++) sum += i;
            tryComplete();
        }
        public void onCompletion(CountedCompleter<?> c) {
            if (getCompleter() != null) ((Count) getCompleter()).add(sum);
        }
        public Long getRawResult() { return sum; }
    }
    static class Fail extends CountedCompleter<Void> {
        final int n;
        Fail(CountedCompleter<?> p, int n) { super(p, 0); this.n = n; }
        public void compute() {
            if (n == 0) throw new Own("cc");
            setPendingCount(1);
            new Fail(this, n - 1).fork();
            tryComplete();
        }
    }
    public static void main(String[] a) throws Exception {
        ForkJoinPool p = new ForkJoinPool(4);
        System.out.println(p.invoke(new Fib(18)) + " " + new Fib(12).invoke() + " " + ForkJoinPool.commonPool().invoke(new Fib(10)) + new Fib(11).fork().join());
        int[] v = new Random(5).ints(3000, 0, 1000).toArray();
        int[] w = v.clone();
        Arrays.sort(w);
        p.invoke(new Sort(v, 0, v.length));
        System.out.println(Arrays.equals(v, w));
        say("bad", () -> p.invoke(new Bad(3)));
        say("bad0", () -> p.submit(new Bad(0)).get());
        say("badhere", () -> new Bad(0).invoke());
        say("call", () -> p.submit(() -> { throw new Exception("checked"); }).get());
        say("callr", () -> p.submit(() -> { throw new Own("own"); }).get());
        say("ok", () -> p.submit(() -> "ok").get() + s(p.submit(() -> { }).get()) + p.submit(() -> { }, 5).join());
        System.out.println(p.invoke(new Count(null, 0, 1000)) + " " + new Count(null, 0, 500).invoke());
        say("cc", () -> p.invoke(new Fail(null, 3)));
        say("state", () -> {
            Fib f = new Fib(5);
            String o = f.isDone() + "" + f.isCompletedNormally();
            f.invoke();
            o += f.isDone() + "" + f.isCompletedNormally() + f.getRawResult() + f.getException();
            f.reinitialize();
            o += f.isDone() + "" + f.cancel(true) + f.isCancelled() + f.isCompletedAbnormally() + f.getException();
            return o + f.join();
        });
        say("cancelled", () -> { Fib f = new Fib(5); f.cancel(false); return f.get(); });
        say("complete", () -> {
            Fib f = new Fib(5);
            f.complete(99);
            f.completeExceptionally(new Exception("late"));
            return f.join();
        });
        say("cex", () -> {
            Fib f = new Fib(5);
            f.completeExceptionally(new Exception("cex"));
            return f.join();
        });
        say("tag", () -> {
            Fib f = new Fib(1);
            return f.setForkJoinTaskTag((short) 5) + "" + f.compareAndSetForkJoinTaskTag((short) 5, (short) 7) + f.getForkJoinTaskTag();
        });
        say("adapt", () -> s(ForkJoinTask.adapt(new Thread("q") {
            public void run() { System.out.println("adapted"); }
        })) + ForkJoinTask.adapt(() -> 7).invoke());
        say("in", () -> p.submit(() -> ForkJoinTask.inForkJoinPool() + "" + (ForkJoinTask.getPool() == p) + Thread.currentThread().isDaemon() + Thread.currentThread().getName().startsWith("ForkJoinPool-1-worker-") + ForkJoinTask.getQueuedTaskCount()).get() + ForkJoinTask.inForkJoinPool());
        say("common", () -> ForkJoinPool.commonPool().submit(() -> 6 * 7).get());
        say("ctor", () -> new ForkJoinPool(0));
        say("null", () -> { p.execute((Runnable) null); return 0; });
        say("nullt", () -> p.invoke(null));
        say("block", () -> {
            CountDownLatch l = new CountDownLatch(1);
            ForkJoinPool one = new ForkJoinPool(1);
            ForkJoinTask<String> w1 = one.submit(() -> {
                ForkJoinPool.managedBlock(new ForkJoinPool.ManagedBlocker() {
                    public boolean block() throws InterruptedException { l.await(); return true; }
                    public boolean isReleasable() { return l.getCount() == 0; }
                });
                return "released";
            });
            one.submit(l::countDown);
            String r = w1.get();
            one.shutdown();
            return r + one.awaitTermination(5, TimeUnit.SECONDS) + one.isTerminated() + s(one).replaceAll("steals = \\d+", "");
        });
        say("cfin", () -> {
            ForkJoinPool one = new ForkJoinPool(1);
            String r = one.submit(() -> CompletableFuture.supplyAsync(() -> "inner", one).join()).get();
            one.shutdownNow();
            one.awaitTermination(5, TimeUnit.SECONDS);
            return r + one.isTerminated();
        });
        say("all", () -> {
            StringBuilder b = new StringBuilder();
            for (Future<Integer> f : p.invokeAll(List.<Callable<Integer>>of(() -> 1, () -> 2, () -> 3))) b.append(f.get());
            return b + p.invokeAny(List.<Callable<String>>of(() -> "any"));
        });
        say("quiet", () -> {
            p.execute(() -> { });
            return p.awaitQuiescence(5, TimeUnit.SECONDS) + "" + p.isQuiescent() + p.getQueuedTaskCount() + p.hasQueuedSubmissions() + p.getParallelism() + p.getAsyncMode();
        });
        p.shutdown();
        System.out.println(p.awaitTermination(5, TimeUnit.SECONDS) + s(p).replaceAll("steals = \\d+", ""));
        say("rejected", () -> p.submit(() -> 1));
        ForkJoinPool.commonPool().shutdown();
        System.out.println(ForkJoinPool.commonPool().isShutdown() + " " + ForkJoinPool.commonPool().awaitTermination(1, TimeUnit.SECONDS));
    }
}
