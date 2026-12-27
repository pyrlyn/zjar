package com.example;

import java.util.Date;
import java.util.Timer;
import java.util.TimerTask;

/** There are no dates. */
public class Main {
    static void start(Timer timer, TimerTask task, Date at) {
        timer.schedule(task, at);
    }

    public static void main(String[] args) {
        start(new Timer(), null, null);
    }
}
