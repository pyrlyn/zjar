package com.example;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;

/** Where the units of threads and the times of files meet java.time. */
public class Main {
    interface Text {
        Object get() throws Exception;
    }

    static void show(String name, Text text) {
        String result;
        try {
            result = String.valueOf(text.get());
        } catch (Exception e) {
            result = e.toString();
        }
        System.out.println(name + " -> " + result);
    }

    public static void main(String[] args) throws Exception {
        Random random = new Random(0x7a6a6172L);
        for (TimeUnit unit : TimeUnit.values()) System.out.println(unit + " " + unit.toChronoUnit() + " " + (TimeUnit.of(unit.toChronoUnit()) == unit));
        for (ChronoUnit unit : ChronoUnit.values()) show(unit.name(), () -> TimeUnit.of(unit));
        List<Duration> durations = new ArrayList<>(List.of(Duration.ZERO, Duration.ofNanos(1), Duration.ofNanos(-1), Duration.ofSeconds(-1, 1), Duration.ofSeconds(-1), Duration.ofSeconds(Long.MAX_VALUE, 999_999_999), Duration.ofSeconds(Long.MIN_VALUE), Duration.ofSeconds(Long.MIN_VALUE, 1),
            Duration.ofNanos(Long.MAX_VALUE), Duration.ofNanos(Long.MIN_VALUE), Duration.ofNanos(Long.MAX_VALUE).plusNanos(1), Duration.ofNanos(Long.MIN_VALUE).minusNanos(1), Duration.ofMillis(Long.MAX_VALUE).plusMillis(1), Duration.ofSeconds(9_223_372_036L, 999_999_999), Duration.ofSeconds(-9_223_372_037L, 1)));
        for (int i = 0; i < 200; i++) durations.add(Duration.ofSeconds(random.nextLong() >> random.nextInt(64), random.nextInt(1_000_000_000)));
        for (Duration duration : durations) {
            StringBuilder line = new StringBuilder().append(duration);
            for (TimeUnit unit : TimeUnit.values()) line.append(' ').append(unit.convert(duration));
            System.out.println(line);
        }
        List<FileTime> times = new ArrayList<>(List.of(FileTime.from(Instant.MIN), FileTime.from(Instant.MAX), FileTime.from(Instant.EPOCH), FileTime.fromMillis(0), FileTime.fromMillis(Long.MAX_VALUE), FileTime.from(Long.MAX_VALUE, TimeUnit.DAYS), FileTime.from(Long.MIN_VALUE, TimeUnit.SECONDS), FileTime.from(1, TimeUnit.SECONDS), FileTime.from(Instant.ofEpochSecond(1, 1)), FileTime.from(Instant.ofEpochSecond(-1, 999_999_999)),
            FileTime.from(Instant.ofEpochSecond(9_223_372_036L, 854_775_807)), FileTime.from(Instant.ofEpochSecond(9_223_372_036L, 854_775_808)), FileTime.from(Instant.ofEpochSecond(-9_223_372_037L, 145_224_192)), FileTime.from(Instant.ofEpochSecond(-9_223_372_037L, 145_224_191))));
        for (int i = 0; i < 60; i++) times.add(FileTime.from(Instant.ofEpochSecond((random.nextLong() >> random.nextInt(64)) / 1000, random.nextInt(1_000_000_000))));
        for (int i = 0; i < 40; i++) times.add(FileTime.from(random.nextLong() >> random.nextInt(64), TimeUnit.values()[random.nextInt(7)]));
        for (FileTime time : times) {
            StringBuilder line = new StringBuilder().append(time).append(' ').append(time.toInstant()).append(' ').append(time.hashCode()).append(' ').append(time.toMillis()).append(' ').append(FileTime.from(time.toInstant()).equals(time));
            for (TimeUnit unit : TimeUnit.values()) line.append(' ').append(time.to(unit));
            int order = 0;
            for (FileTime other : times) order = order * 3 + Integer.signum(time.compareTo(other));
            System.out.println(line.append(' ').append(order));
        }
        show("null", () -> FileTime.from(null));
        show("null", () -> TimeUnit.of(null));
        show("null", () -> TimeUnit.DAYS.convert((Duration) null));
        Path file = Files.createTempFile("time", null);
        Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2020-02-29T12:34:56.123456789Z")));
        System.out.println(Files.getLastModifiedTime(file).toInstant());
        Files.delete(file);
    }
}
