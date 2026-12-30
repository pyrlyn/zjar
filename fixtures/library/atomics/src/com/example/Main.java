package com.example;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

public class Main {
    static int next(AtomicInteger counter) {
        return counter.incrementAndGet();
    }

    public static void main(String[] args) {
        AtomicInteger i = new AtomicInteger();
        System.out.println(i.getAndIncrement() + " " + next(i) + " " + i.getAndAdd(5) + " " + i.addAndGet(-3) + " " + i.getAndDecrement() + " " + i.decrementAndGet() + " " + i);
        System.out.println(i.compareAndSet(2, 9) + " " + i.compareAndSet(2, 10) + " " + i.get() + " " + i.getAndSet(4) + " " + i.getAndUpdate(x -> x * 3) + " " + i.updateAndGet(x -> x + 1) + " " + i.getAndAccumulate(2, Math::max) + " " + i.accumulateAndGet(20, Math::max));
        System.out.println(i.compareAndExchange(20, 21) + " " + i.compareAndExchange(20, 22) + " " + i.getPlain() + " " + i.weakCompareAndSetPlain(21, 1) + " " + i.getAcquire() + " " + i.intValue() + " " + i.longValue() + " " + i.doubleValue() + " " + i.floatValue() + " " + i.byteValue());
        i.set(Integer.MAX_VALUE);
        i.lazySet(i.incrementAndGet());
        System.out.println(i);
        AtomicLong l = new AtomicLong(1L << 40);
        System.out.println(l.incrementAndGet() + " " + l.getAndAdd(1L << 40) + " " + l.compareAndSet(0, 1) + " " + l.accumulateAndGet(3, (a, b) -> a % b) + " " + l.intValue() + " " + l);
        AtomicBoolean flag = new AtomicBoolean();
        System.out.println(flag.compareAndSet(false, true) + " " + flag.compareAndSet(false, true) + " " + flag.getAndSet(false) + " " + flag);
        AtomicReference<String> text = new AtomicReference<>("a");
        String held = text.get();
        System.out.println(text.compareAndSet(held, "b") + " " + text.compareAndSet("a", "c") + " " + text.updateAndGet(s -> s + "!") + " " + text.getAndAccumulate("x", String::concat) + " " + text + " " + text.getAndSet(null) + " " + text);
        AtomicInteger sum = new AtomicInteger();
        IntStream.rangeClosed(1, 100).forEach(sum::addAndGet);
        IntStream.range(0, 3).mapToObj(n -> "job" + n + "-" + sum.incrementAndGet()).forEach(System.out::println);
        AtomicReference<AtomicReference<Integer>> outer = new AtomicReference<>(new AtomicReference<>(5));
        System.out.println(outer + " " + outer.get().get());
    }
}
