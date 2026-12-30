package com.example;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.Writer;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** A server with a pool of threads and many clients at the same time, and more bytes than the system keeps. */
public final class Main {
    private static void answer(Socket socket) {
        try (socket) {
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            Writer out = new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8);
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                out.write(line.toUpperCase(Locale.ROOT) + "\n");
                out.flush();
            }
        } catch (IOException e) {
            System.out.println("answer: " + e);
        }
    }

    private static void serve(ServerSocket server, ExecutorService pool) {
        try {
            while (true) {
                Socket socket = server.accept();
                pool.execute(() -> answer(socket));
            }
        } catch (IOException e) {
            System.out.println("accept: " + e);
        }
    }

    private static void ask(int client, int port, AtomicLong answers) {
        try {
            for (int i = 0; i < 20; i++) {
                try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
                    PrintWriter out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                    BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                    for (int k = 0; k < 10; k++) {
                        String line = "é" + client + "x" + i + "y" + k;
                        out.println(line);
                        if (line.toUpperCase(Locale.ROOT).equals(in.readLine())) answers.incrementAndGet();
                    }
                }
            }
        } catch (IOException e) {
            System.out.println("ask: " + e);
        }
    }

    private static void large() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Thread echo = new Thread(() -> {
                try (Socket socket = server.accept()) {
                    System.out.println(socket.getInputStream().transferTo(socket.getOutputStream()));
                } catch (IOException e) {
                    System.out.println("echo: " + e);
                }
            });
            echo.start();
            try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), server.getLocalPort())) {
                byte[] bytes = new byte[8_000_000];
                new Random(5).nextBytes(bytes);
                Thread writer = new Thread(() -> {
                    try {
                        socket.getOutputStream().write(bytes);
                        socket.shutdownOutput();
                    } catch (IOException e) {
                        System.out.println("write: " + e);
                    }
                });
                writer.start();
                byte[] back = socket.getInputStream().readAllBytes();
                writer.join();
                echo.join();
                System.out.println(Arrays.equals(bytes, back));
            }
        }
    }

    public static void main(String[] args) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(16);
        AtomicLong answers = new AtomicLong();
        ServerSocket server = new ServerSocket(0, 100, InetAddress.getLoopbackAddress());
        int port = server.getLocalPort();
        Thread accepts = new Thread(() -> serve(server, pool));
        accepts.start();
        List<Thread> clients = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            int client = i;
            Thread thread = new Thread(() -> ask(client, port, answers));
            clients.add(thread);
            thread.start();
        }
        for (Thread thread : clients) thread.join();
        System.out.println(answers);
        server.close();
        accepts.join();
        pool.shutdown();
        System.out.println(pool.awaitTermination(10, TimeUnit.SECONDS));
        large();
    }
}
