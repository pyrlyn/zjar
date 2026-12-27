package com.example;

import java.lang.ref.Cleaner;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class Main {
    private static final Cleaner CLEANER = Cleaner.create();

    /** As the documentation of `Cleaner` shows it. */
    static final class Room implements AutoCloseable {
        private static final class State implements Runnable {
            private final String name;
            private final AtomicInteger open;

            State(String name, AtomicInteger open) {
                this.name = name;
                this.open = open;
            }

            public void run() {
                open.decrementAndGet();
                if (name.endsWith("0")) System.out.println("cleaned " + name + " " + Thread.currentThread().getName().startsWith("Cleaner-"));
                if (name.equals("bad")) throw new IllegalStateException(name);
            }
        }

        private final Cleaner.Cleanable cleanable;

        Room(String name, AtomicInteger open) {
            open.incrementAndGet();
            cleanable = CLEANER.register(this, new State(name, open));
        }

        public void close() {
            cleanable.clean();
        }
    }

    static void await(AtomicInteger open, int count) throws InterruptedException {
        for (int i = 0; i < 3000 && open.get() > count; i++) {
            System.gc();
            Thread.sleep(1);
        }
        System.out.println(open.get());
    }

    public static void main(String[] args) throws InterruptedException {
        AtomicInteger open = new AtomicInteger();
        try (Room room = new Room("10", open)) {
            System.out.println(open.get());
            room.close();
            System.out.println(open.get());
        }
        System.out.println(open.get());
        List<Room> kept = new ArrayList<>();
        for (int i = 1; i <= 300; i++) {
            Room room = new Room(i == 77 ? "bad" : "r" + i + "x", open);
            if (i % 10 == 0) kept.add(room);
        }
        await(open, 30);
        kept.subList(0, 10).clear();
        await(open, 20);
        try {
            new Room("bad", open).close();
        } catch (IllegalStateException e) {
            System.out.println(e.getMessage());
        }
        for (Room room : kept) room.close();
        System.out.println(open.get());
        Thread[] made = new Thread[1];
        Cleaner own = Cleaner.create(work -> made[0] = new Thread(work, "own"));
        AtomicInteger ran = new AtomicInteger(1);
        own.register(new Object(), ran::decrementAndGet);
        await(ran, 0);
        System.out.println(made[0].isDaemon() + " " + made[0].isAlive());
        own = null;
        for (int i = 0; i < 3000 && made[0].isAlive(); i++) {
            System.gc();
            Thread.sleep(1);
        }
        System.out.println(made[0].isAlive());
        for (Runnable one : new Runnable[] {() -> Cleaner.create(null), () -> CLEANER.register(null, () -> {}), () -> CLEANER.register("", null)}) {
            try {
                one.run();
            } catch (NullPointerException e) {
                System.out.println(e.getMessage());
            }
        }
        new Room("20", open);
        await(open, 0);
    }
}
