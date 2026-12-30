package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.Channel;
import java.nio.channels.DatagramChannel;
import java.nio.channels.Pipe;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.zip.CRC32;

/** What ends the wait of a channel or a selector: another thread closes, interrupts or wakes it. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private interface Act {
        void run() throws Exception;
    }

    private static InetSocketAddress here(int port) {
        return new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
    }

    /** Runs `work` in a thread and `act` once that waits. */
    private static void during(String what, Work work, Act act) throws Exception {
        Thread thread = start(what, work);
        Thread.sleep(40);
        act.run();
        thread.join();
    }

    private static void interrupted(String what, Work work) throws Exception {
        Thread thread = start(what, work);
        Thread.sleep(40);
        thread.interrupt();
        thread.join();
    }

    private static Thread start(String what, Work work) {
        Thread thread = new Thread(() -> {
            String result;
            try {
                result = String.valueOf(work.run());
            } catch (Exception e) {
                result = e + (e.getCause() == null ? "" : " from " + e.getCause());
            }
            System.out.println(what + ": " + result + ", interrupted " + Thread.currentThread().isInterrupted());
        });
        thread.start();
        return thread;
    }

    private static void fill(SocketChannel channel) throws IOException {
        ByteBuffer much = ByteBuffer.allocate(1 << 16);
        while (true) {
            much.clear();
            channel.write(much);
        }
    }

    private static void sockets() throws Exception {
        ServerSocketChannel server = ServerSocketChannel.open().bind(here(0));
        InetSocketAddress place = (InetSocketAddress) server.getLocalAddress();
        ByteBuffer buffer = ByteBuffer.allocate(10);
        for (boolean interrupts : new boolean[] {false, true}) {
            for (int kind = 0; kind < 4; kind++) {
                SocketChannel client = SocketChannel.open(place);
                SocketChannel other = server.accept();
                int which = kind;
                InputStream in = client.socket().getInputStream();
                String what = (interrupts ? "interrupt " : "close ") + kind;
                Work work = () -> switch (which) {
                    case 0 -> client.read(buffer);
                    case 1 -> client.read(new ByteBuffer[] {buffer});
                    case 2 -> in.read();
                    default -> {
                        fill(client);
                        yield 0;
                    }
                };
                if (interrupts) interrupted(what, work);
                else during(what, work, client::close);
                System.out.println(client.isOpen());
                client.close();
                other.close();
            }
        }
        // The other side ends it, or its input is shut here.
        SocketChannel client = SocketChannel.open(place);
        SocketChannel other = server.accept();
        during("other side", () -> client.read(buffer), other::close);
        client.close();
        SocketChannel second = SocketChannel.open(place);
        SocketChannel third = server.accept();
        during("input shut", () -> second.read(buffer), second::shutdownInput);
        second.close();
        third.close();
        interrupted("accept", server::accept);
        System.out.println(server.isOpen());
        ServerSocketChannel again = ServerSocketChannel.open().bind(here(0));
        during("accept", again::accept, again::close);
        ServerSocketChannel last = ServerSocketChannel.open().bind(here(0));
        during("accept of the socket", () -> last.socket().accept(), last::close);
    }

    /** Whoever is interrupted already does not begin. */
    private static void before() throws Exception {
        ServerSocketChannel server = ServerSocketChannel.open().bind(here(0));
        SocketChannel client = SocketChannel.open(server.getLocalAddress());
        SocketChannel other = server.accept();
        other.write(ByteBuffer.wrap(new byte[5]));
        SocketChannel fresh = SocketChannel.open();
        Channel[] all = {client, server, fresh, other};
        start("read", () -> {
            Thread.currentThread().interrupt();
            return client.read(ByteBuffer.allocate(5));
        }).join();
        start("accept", () -> {
            Thread.currentThread().interrupt();
            return server.accept();
        }).join();
        start("connect", () -> {
            Thread.currentThread().interrupt();
            return fresh.connect(here(9));
        }).join();
        start("write", () -> {
            Thread.currentThread().interrupt();
            return other.write(ByteBuffer.allocate(5));
        }).join();
        for (Channel one : all) System.out.print(one.isOpen() + " ");
        System.out.println();
        Pipe pipe = Pipe.open();
        pipe.sink().configureBlocking(false);
        start("write without waiting", () -> {
            Thread.currentThread().interrupt();
            return pipe.sink().write(ByteBuffer.allocate(5));
        }).join();
        System.out.println(pipe.sink().isOpen());
        pipe.sink().close();
        pipe.source().close();
    }

    private static void others() throws Exception {
        ByteBuffer buffer = ByteBuffer.allocate(10);
        Pipe one = Pipe.open();
        during("pipe", () -> one.source().read(buffer), one.source()::close);
        Pipe two = Pipe.open();
        interrupted("pipe", () -> two.source().read(buffer));
        Pipe three = Pipe.open();
        during("written", () -> three.source().read(buffer), () -> three.sink().write(ByteBuffer.wrap(new byte[3])));
        during("sink closed", () -> three.source().read(buffer), three.sink()::close);
        Pipe four = Pipe.open();
        during("sink full", () -> {
            while (true) four.sink().write(ByteBuffer.allocate(5000));
        }, four.sink()::close);
        DatagramChannel channel = DatagramChannel.open().bind(here(0));
        during("datagrams", () -> channel.receive(buffer), channel::close);
        DatagramChannel second = DatagramChannel.open().bind(here(0));
        interrupted("datagrams", () -> second.receive(buffer));
        System.out.println(second.isOpen());
    }

    private static void selectors() throws Exception {
        Selector selector = Selector.open();
        during("wakeup", selector::select, selector::wakeup);
        during("wakeup", () -> selector.select(10000), selector::wakeup);
        interrupted("interrupt", selector::select);
        System.out.println(selector.isOpen());
        start("interrupted before", () -> {
            Thread.currentThread().interrupt();
            return selector.select();
        }).join();
        show("late", () -> selector.select(20));
        Pipe pipe = Pipe.open();
        pipe.source().configureBlocking(false);
        SelectionKey key = pipe.source().register(selector, SelectionKey.OP_READ);
        during("written", selector::select, () -> pipe.sink().write(ByteBuffer.allocate(1)));
        System.out.println(key.isReadable() + " " + selector.selectedKeys().size());
        selector.selectedKeys().clear();
        pipe.source().read(ByteBuffer.allocate(5));
        during("cancelled", selector::select, () -> {
            key.cancel();
            selector.wakeup();
        });
        System.out.println(selector.keys().size());
        during("closed", selector::select, selector::close);
        System.out.println(selector.isOpen());
        pipe.sink().close();
        pipe.source().close();
    }

    private static void show(String what, Work work) throws Exception {
        System.out.println(what + ": " + work.run());
    }

    /** A thread serves what others send. */
    private static void traffic() throws Exception {
        ServerSocketChannel server = ServerSocketChannel.open().bind(here(0));
        InetSocketAddress place = (InetSocketAddress) server.getLocalAddress();
        int size = 3_000_000;
        Thread thread = new Thread(() -> {
            try (SocketChannel client = SocketChannel.open(place)) {
                byte[] part = new byte[1000];
                for (int i = 0; i < part.length; i++) part[i] = (byte) (i * 31 >>> 3);
                ByteBuffer all = ByteBuffer.allocateDirect(size);
                while (all.hasRemaining()) all.put(part);
                all.flip();
                System.out.println("wrote " + client.write(all));
            } catch (IOException e) {
                System.out.println(e);
            }
        });
        thread.start();
        CRC32 sum = new CRC32();
        int count = 0;
        try (SocketChannel channel = server.accept()) {
            ByteBuffer buffer = ByteBuffer.allocate(10007);
            while (channel.read(buffer) >= 0) {
                buffer.flip();
                count += buffer.remaining();
                sum.update(buffer);
                buffer.clear();
            }
        }
        thread.join();
        server.close();
        System.out.println(count + " " + sum.getValue());
    }

    public static void main(String[] args) throws Exception {
        sockets();
        before();
        others();
        selectors();
        traffic();
    }
}
