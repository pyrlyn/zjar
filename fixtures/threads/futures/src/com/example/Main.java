package com.example;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

public class Main {
    interface Act {
        Object run() throws Exception;
    }
    static String s(Object o) { return String.valueOf(o).replaceAll("@[0-9a-f]+", "@"); }
    static void say(String n, Act a) {
        try {
            System.out.println(n + " " + s(a.run()));
        } catch (Throwable e) {
            System.out.println(n + " " + s(e) + " / " + s(e.getCause()) + Arrays.toString(e.getSuppressed()));
        }
    }
    static <T> T bad(String m) { throw new IllegalStateException(m); }
    static CompletableFuture<String> cf() { return new CompletableFuture<>(); }
    static class Mine<T> extends CompletableFuture<T> {
        public <U> CompletableFuture<U> newIncompleteFuture() { return new Mine<>(); }
        public Executor defaultExecutor() { return Runnable::run; }
    }
    public static void main(String[] a) throws Exception {
        StringBuffer b = new StringBuffer();
        CompletableFuture<String> f = cf();
        CompletableFuture<Void> x1 = f.thenRun(() -> b.append("1")), x2 = f.thenRun(() -> b.append("2"));
        x1.thenRun(() -> b.append("1a"));
        x1.thenRun(() -> b.append("1b"));
        x1.thenRun(() -> b.append("1c")).thenRun(() -> b.append("1c1"));
        x2.thenRun(() -> b.append("2a"));
        x2.thenRun(() -> b.append("2b")).thenRun(() -> b.append("2b1"));
        f.thenAccept(b::append);
        System.out.println(s(f) + f.getNumberOfDependents() + f.complete("v") + f.complete("w") + b + s(f) + f.join() + f.get() + f.getNow("z"));
        say("map", () -> CompletableFuture.supplyAsync(() -> 20).thenApply(x -> x + 1).thenCombine(CompletableFuture.supplyAsync(() -> 2), (x, y) -> x * y).thenCompose(x -> CompletableFuture.supplyAsync(() -> "r" + x)).get());
        say("ex", () -> CompletableFuture.supplyAsync(() -> bad("s")).get());
        say("exj", () -> CompletableFuture.supplyAsync(() -> bad("s")).join());
        say("exn", () -> {
            CompletableFuture<String> q = cf();
            q.completeExceptionally(new Exception("raw"));
            return q.getNow("d");
        });
        say("exg", () -> {
            CompletableFuture<String> q = cf();
            q.completeExceptionally(new Exception("raw"));
            return q.get();
        });
        say("handle", () -> {
            CompletableFuture<String> q = cf();
            String[] o = {""};
            q.handle((v, e) -> o[0] += "h" + v + e);
            q.whenComplete((v, e) -> o[0] += "w" + v + e);
            q.exceptionally(e -> o[0] += "x" + e);
            q.thenApply(v -> v).handle((v, e) -> o[0] += "d" + e);
            q.completeExceptionally(new Exception("raw"));
            return o[0] + s(q) + q.isCompletedExceptionally() + q.isCancelled() + q.isDone();
        });
        say("when", () -> {
            CompletableFuture<String> q = cf();
            CompletableFuture<String> w = q.whenComplete((v, e) -> bad("in when"));
            q.completeExceptionally(new Exception("first"));
            return w.join();
        });
        say("when2", () -> CompletableFuture.completedFuture("k").whenComplete((v, e) -> bad("only")).join());
        say("when3", () -> CompletableFuture.completedFuture("k").whenComplete((v, e) -> { }).join());
        say("cancel", () -> {
            CompletableFuture<String> q = cf(), d = q.thenApply(v -> v);
            System.out.println(q.cancel(true) + "" + q.cancel(false) + q.isCancelled() + d.isCancelled() + d.isCompletedExceptionally() + s(q) + s(d));
            return d.join();
        });
        say("cancelled", () -> {
            CompletableFuture<String> q = cf();
            q.cancel(true);
            return q.get();
        });
        say("all", () -> {
            CompletableFuture<String> p = cf(), q = cf(), r = cf();
            CompletableFuture<Void> all = CompletableFuture.allOf(p, q, r);
            r.completeExceptionally(new Exception("3"));
            q.completeExceptionally(new Exception("2"));
            System.out.println(all.isDone());
            p.complete("1");
            return all.join();
        });
        say("all0", () -> CompletableFuture.allOf().join() + "" + CompletableFuture.anyOf().isDone());
        say("alln", () -> CompletableFuture.allOf(cf(), null));
        say("any", () -> {
            CompletableFuture<String> p = cf(), q = cf();
            CompletableFuture<Object> any = CompletableFuture.anyOf(p, q);
            q.complete("second");
            p.complete("first");
            return any.join() + "" + CompletableFuture.anyOf(cf(), p).join();
        });
        say("anyx", () -> {
            CompletableFuture<String> p = cf();
            CompletableFuture<Object> any = CompletableFuture.anyOf(p, cf());
            p.completeExceptionally(new Exception("e"));
            return any.join();
        });
        say("either", () -> {
            CompletableFuture<String> p = cf(), q = cf();
            String[] o = {""};
            p.applyToEither(q, v -> o[0] += "a" + v);
            p.acceptEither(q, v -> o[0] += "b" + v);
            p.runAfterEither(q, () -> o[0] += "c");
            p.thenAcceptBoth(q, (v, w) -> o[0] += "d" + v + w);
            p.runAfterBoth(q, () -> o[0] += "e");
            q.complete("q");
            o[0] += "|";
            p.complete("p");
            return o[0];
        });
        say("both", () -> {
            CompletableFuture<String> p = cf(), q = cf();
            CompletableFuture<String> c = p.thenCombine(q, String::concat);
            q.completeExceptionally(new Exception("q"));
            System.out.println(c.isDone());
            p.complete("p");
            return c.join();
        });
        say("same", () -> {
            CompletableFuture<String> p = cf();
            CompletableFuture<String> c = p.thenCombine(p, String::concat);
            p.complete("p");
            return c.join();
        });
        say("compose", () -> {
            CompletableFuture<String> p = cf(), q = cf();
            CompletableFuture<String> c = p.thenCompose(v -> q);
            p.complete("p");
            System.out.println(s(c) + q.getNumberOfDependents());
            q.complete("q");
            return c.join();
        });
        say("composex", () -> CompletableFuture.completedFuture(1).thenCompose(v -> {
            CompletableFuture<String> q = cf();
            q.completeExceptionally(new Exception("in"));
            return q;
        }).join());
        say("compose0", () -> CompletableFuture.completedFuture(1).thenCompose(v -> null).join());
        say("exc", () -> CompletableFuture.<String>failedFuture(new Exception("f")).exceptionallyCompose(e -> CompletableFuture.completedFuture("got " + e)).join());
        say("exca", () -> CompletableFuture.<String>failedFuture(new Exception("f")).exceptionallyAsync(e -> "async " + e).exceptionallyComposeAsync(e -> null).join());
        say("minimal", () -> {
            CompletionStage<String> m = CompletableFuture.completedStage("m");
            System.out.println(m.thenApply(v -> v + "!").toCompletableFuture().join() + s(m) + s(m.thenApply(v -> v)));
            return ((CompletableFuture<String>) m).join();
        });
        say("minimal2", () -> {
            CompletableFuture<String> q = cf();
            CompletionStage<String> m = q.minimalCompletionStage();
            CompletableFuture<String> t = m.toCompletableFuture(), c = q.copy();
            q.completeExceptionally(new Exception("n"));
            System.out.println(s(t) + s(c) + s(m));
            return t.join();
        });
        say("fstage", () -> CompletableFuture.failedStage(new Exception("fs")).toCompletableFuture().join());
        say("obtrude", () -> {
            CompletableFuture<String> q = cf();
            q.obtrudeValue("o");
            q.obtrudeValue("p");
            String r = q.join();
            q.obtrudeException(new Exception("ob"));
            return r + s(q) + q.join();
        });
        say("timeout", () -> cf().orTimeout(3, TimeUnit.MILLISECONDS).join());
        say("timeoutg", () -> cf().get(3, TimeUnit.MILLISECONDS));
        say("ontime", () -> cf().completeOnTimeout("late", 3, TimeUnit.MILLISECONDS).join());
        say("intime", () -> {
            CompletableFuture<String> q = cf().orTimeout(1, TimeUnit.HOURS);
            q.complete("in time");
            return q.join();
        });
        say("delayed", () -> CompletableFuture.supplyAsync(() -> "delayed", CompletableFuture.delayedExecutor(5, TimeUnit.MILLISECONDS)).join());
        say("casync", () -> cf().completeAsync(() -> "ca").join());
        ExecutorService ex = Executors.newFixedThreadPool(2);
        say("exec", () -> CompletableFuture.supplyAsync(() -> Thread.currentThread().getName(), ex).thenApplyAsync(v -> v + Thread.currentThread().getName().length(), ex).thenRunAsync(() -> { }, ex).handleAsync((v, e) -> v + "" + e, ex).join());
        ex.shutdown();
        say("rejected", () -> CompletableFuture.completedFuture(1).thenApplyAsync(v -> v, r -> {
            throw new RejectedExecutionException("no");
        }).join());
        say("nulls", () -> cf().thenApply(null));
        say("nulls2", () -> cf().thenCombine(null, (v, w) -> v));
        say("nulls3", () -> cf().thenApplyAsync(v -> v, null));
        say("nulls4", () -> { cf().completeExceptionally(null); return 0; });
        say("mine", () -> {
            Mine<String> m = new Mine<>();
            CompletableFuture<String> t = m.thenApplyAsync(v -> v + Thread.currentThread().getName());
            m.complete("m");
            return t.join() + t.getClass() + s(m);
        });
        int n = 20000;
        CompletableFuture<Integer> deep = new CompletableFuture<>(), end = deep;
        for (int i = 0; i < n; i++) end = end.thenApply(v -> v + 1);
        deep.complete(0);
        System.out.println(end.join());
        CompletableFuture<Integer> sum = CompletableFuture.completedFuture(0);
        for (int i = 0; i < 300; i++) {
            int k = i;
            sum = sum.thenCombineAsync(CompletableFuture.supplyAsync(() -> k), Integer::sum);
        }
        System.out.println(sum.join());
        CompletableFuture<String> self = cf();
        self.thenRun(() -> System.out.println("self " + self.join()));
        self.complete("s");
    }
}
