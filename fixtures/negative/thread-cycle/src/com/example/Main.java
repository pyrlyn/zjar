package com.example;

/** A thread and what it works for hold each other, also when the thread has ended. */
public class Main {
    private final Worker worker = new Worker(this);

    static final class Worker extends Thread {
        private final Main main;

        Worker(Main main) {
            this.main = main;
        }

        public void run() {
            System.out.println(main != null);
        }
    }

    public static void main(String[] args) {
        new Main().worker.start();
    }
}
