package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.lang.reflect.Proxy;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;

/** What zjar does not write or read, and circles of objects that a program makes of what it read. `expected.stops` has what it says for each argument. */
public final class Main {
    static final class Node implements Serializable {
        private static final long serialVersionUID = 1;
        Object next;
        Object[] all = new Object[2];
    }

    static final class Failure extends Exception {
        private static final long serialVersionUID = 1;
        Object data;
    }

    private static byte[] write(Object of) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(of);
        }
        return bytes.toByteArray();
    }

    private static Object read(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            return in.readObject();
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T copy(T of) throws IOException, ClassNotFoundException {
        return (T) read(write(of));
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        System.out.println("before");
        if (args.length == 0) return;
        switch (args[0]) {
            case "lambda" -> write((Runnable & Serializable) () -> System.out.println(1));
            case "proxy" -> write(Proxy.newProxyInstance(Main.class.getClassLoader(), new Class<?>[] {Runnable.class}, (proxy, method, all) -> null));
            case "format" -> write(new SimpleDateFormat("y"));
            case "queue" -> write(new ArrayBlockingQueue<>(2));
            case "stream" -> {
                // The null in the array becomes the array itself.
                byte[] bytes = write(new Object[] {null});
                int end = bytes.length - 1;
                byte[] circle = new byte[end + 5];
                System.arraycopy(bytes, 0, circle, 0, end);
                circle[end] = 0x71;
                circle[end + 2] = 0x7e;
                circle[end + 4] = 1;
                System.out.println(((Object[]) read(circle)).length);
            }
            case "field" -> {
                Node node = copy(new Node());
                node.next = node;
            }
            case "fields" -> {
                Node node = copy(new Node());
                Node other = copy(new Node());
                node.next = other;
                other.next = List.of(1, node);
            }
            case "element" -> {
                Node node = copy(new Node());
                node.all[1] = node;
            }
            case "elements" -> {
                Node node = copy(new Node());
                Object[] from = {"text", node};
                System.arraycopy(from, 0, node.all, 0, 2);
            }
            case "list" -> {
                List<Object> list = copy(new ArrayList<>(List.of("one")));
                List<Object> other = copy(new ArrayList<>(List.of("two")));
                list.add(other);
                other.add(list);
            }
            case "map" -> {
                Map<String, Object> map = copy(new HashMap<>(Map.of("one", 1)));
                map.put("one", map.entrySet());
            }
            case "exception" -> {
                Failure failure = copy(new Failure());
                Failure other = copy(new Failure());
                failure.data = other;
                other.initCause(failure);
            }
            default -> System.out.println("unknown");
        }
        System.out.println("after");
    }
}
