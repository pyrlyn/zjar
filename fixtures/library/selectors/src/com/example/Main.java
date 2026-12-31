package com.example;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.channels.Pipe;
import java.nio.channels.SelectableChannel;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.channels.spi.SelectorProvider;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** Selectors with channels of every kind. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private interface Act {
        void run() throws Exception;
    }

    private static void show(String what, Work work) {
        try {
            System.out.println(what + ": " + work.run());
        } catch (Exception e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " from " + e.getCause()));
        }
    }

    private static void run(String what, Act act) {
        show(what, () -> {
            act.run();
            return "done";
        });
    }

    private static ByteBuffer of(String text) {
        return ByteBuffer.wrap(text.getBytes());
    }

    private static InetSocketAddress here(int port) {
        return new InetSocketAddress(InetAddress.getLoopbackAddress(), port);
    }

    /** In the order of their names. */
    private static String names(Set<SelectionKey> keys) {
        TreeMap<String, String> all = new TreeMap<>();
        for (SelectionKey key : keys) all.put(String.valueOf(key.attachment()), key.isValid() ? key.interestOps() + "/" + key.readyOps() : "invalid");
        return all.toString();
    }

    private static void keys() throws IOException {
        Selector selector = Selector.open();
        System.out.println(selector.isOpen() + " " + (selector.provider() == SelectorProvider.provider()) + " " + selector.keys() + " " + selector.selectedKeys());
        Pipe pipe = Pipe.open();
        Pipe.SourceChannel source = pipe.source();
        Pipe.SinkChannel sink = pipe.sink();
        show("register waiting", () -> source.register(selector, SelectionKey.OP_READ));
        show("register wrong", () -> source.register(selector, SelectionKey.OP_WRITE));
        source.configureBlocking(false);
        sink.configureBlocking(false);
        show("register nowhere", () -> source.register(null, SelectionKey.OP_READ));
        SelectionKey reads = source.register(selector, SelectionKey.OP_READ, "reads");
        SelectionKey writes = sink.register(selector, 0);
        System.out.println(reads.attachment() + " " + writes.attachment() + " " + reads.isValid() + " " + reads.interestOps() + " " + reads.readyOps() + " " + writes.interestOps());
        System.out.println((reads.channel() == source) + " " + (reads.selector() == selector) + " " + (source.keyFor(selector) == reads) + " " + source.isRegistered() + " " + selector.keys().size());
        show("blocking registered", () -> source.configureBlocking(true));
        show("blocking the same", () -> source.configureBlocking(false).isBlocking());
        show("nothing", selector::selectNow);
        show("nothing", () -> selector.select(5));
        writes.attach("writes");
        show("attached", () -> writes.attach("writes"));
        show("wrong interest", () -> writes.interestOps(SelectionKey.OP_READ));
        show("interest", () -> writes.interestOps(SelectionKey.OP_WRITE) == writes);
        show("or", () -> writes.interestOpsOr(SelectionKey.OP_WRITE) + " " + writes.interestOps());
        show("and", () -> writes.interestOpsAnd(0) + " " + writes.interestOps());
        writes.interestOps(SelectionKey.OP_WRITE);
        show("can write", selector::select);
        show("selected", () -> names(selector.selectedKeys()));
        show("flags", () -> writes.isWritable() + " " + writes.isReadable() + " " + writes.isConnectable() + " " + writes.isAcceptable());
        show("again", selector::select);
        sink.write(of("abc"));
        show("can read", selector::select);
        show("selected", () -> names(selector.selectedKeys()));
        show("all", () -> names(selector.keys()));
        Set<SelectionKey> selected = selector.selectedKeys();
        show("add", () -> selected.add(reads));
        show("add all", () -> selected.addAll(List.of(reads)));
        show("add to keys", () -> selector.keys().add(reads));
        show("remove from keys", () -> selector.keys().remove(reads));
        show("remove", () -> selected.remove(reads) + " " + selected.contains(reads) + " " + selected.contains(writes) + " " + selected.size());
        for (Iterator<SelectionKey> all = selected.iterator(); all.hasNext();) {
            all.next();
            all.remove();
        }
        show("both", () -> selector.selectNow() + " " + names(selector.selectedKeys()));
        selected.clear();
        // The same channel once more is the same key.
        show("register again", () -> source.register(selector, 0, "other") == reads);
        show("all", () -> names(selector.keys()));
        reads.interestOps(SelectionKey.OP_READ);
        List<String> found = new ArrayList<>();
        show("with an action", () -> selector.select(key -> found.add(key.attachment() + " " + key.readyOps())));
        found.sort(Comparator.naturalOrder());
        System.out.println(found + " " + selector.selectedKeys());
        show("now", () -> selector.selectNow(key -> key.interestOps(0)) + " " + names(selector.keys()));
        show("none", () -> selector.select(key -> found.clear(), 5) + " " + found.size());
        show("no action", () -> selector.select(null));
        show("no action", () -> selector.select(null, 1));
        show("no action", () -> selector.selectNow(null));
        show("negative", () -> selector.select(-1));
        show("negative", () -> selector.select(key -> {}, -1));
        writes.interestOps(SelectionKey.OP_WRITE);
        show("in an action", () -> selector.select(key -> {
            show("inside", selector::selectNow);
        }));
        show("action throws", () -> selector.select(key -> {
            throw new IllegalStateException("mine");
        }));
        reads.cancel();
        reads.cancel();
        System.out.println(reads.isValid() + " " + source.isRegistered() + " " + selector.keys().size() + " " + (source.keyFor(selector) == reads) + " " + reads.attachment() + " " + (reads.channel() == source));
        show("cancelled", reads::interestOps);
        show("cancelled", reads::readyOps);
        show("cancelled", () -> reads.interestOps(0));
        show("cancelled", reads::isReadable);
        show("register cancelled", () -> source.register(selector, 1));
        show("after", () -> selector.selectNow() + " " + names(selector.selectedKeys()) + " " + names(selector.keys()) + " " + source.isRegistered() + " " + source.keyFor(selector));
        SelectionKey second = source.register(selector, 1, "second");
        System.out.println((second == reads) + " " + selector.keys().size());
        selected.clear();
        show("second", () -> selector.select() + " " + names(selected));
        // A channel in two selectors.
        try (Selector other = Selector.open()) {
            SelectionKey third = source.register(other, 1, "third");
            System.out.println((source.keyFor(other) == third) + " " + (source.keyFor(selector) == second) + " " + other.select() + " " + names(other.selectedKeys()));
        }
        System.out.println(source.isRegistered());
        source.close();
        System.out.println(second.isValid() + " " + source.isRegistered());
        show("closed", () -> selector.selectNow() + " " + names(selected) + " " + names(selector.keys()));
        show("register closed", () -> source.register(selector, 1));
        // Nobody reads, which shows as something to write.
        writes.interestOps(4);
        selected.clear();
        show("broken", () -> selector.select() + " " + names(selected));
        show("wakes", () -> selector.wakeup() == selector);
        selector.wakeup();
        writes.interestOps(0);
        show("woken", selector::select);
        show("only once", () -> selector.select(5));
        selector.wakeup();
        show("now takes it", selector::selectNow);
        show("so not here", () -> selector.select(5));
        selector.close();
        selector.close();
        System.out.println(selector.isOpen() + " " + writes.isValid() + " " + sink.isRegistered() + " " + sink.isOpen() + " " + (writes.selector() == selector));
        show("select", selector::select);
        show("select", () -> selector.select(1));
        show("select", () -> selector.select(-1));
        show("select", selector::selectNow);
        show("select", () -> selector.select(key -> {}));
        show("keys", selector::keys);
        show("selected keys", selector::selectedKeys);
        show("wakeup", () -> selector.wakeup() == selector);
        show("register", () -> sink.register(selector, 0));
        show("the set", selected::size);
        run("cancel", writes::cancel);
        sink.close();
    }

    /** A server for lines with one thread, and its clients in the same one. */
    private static void server() throws IOException {
        Selector selector = Selector.open();
        ServerSocketChannel server = ServerSocketChannel.open().bind(here(0));
        server.configureBlocking(false);
        SocketAddress place = server.getLocalAddress();
        show("server reads", () -> server.register(selector, SelectionKey.OP_READ));
        SelectionKey accepts = server.register(selector, SelectionKey.OP_ACCEPT, "server");
        show("nobody", selector::selectNow);
        int clients = 5;
        int[] left = {clients};
        String[] answers = new String[clients];
        for (int i = 0; i < clients; i++) {
            SocketChannel client = SocketChannel.open();
            client.configureBlocking(false);
            boolean done = client.connect(place);
            client.register(selector, done ? SelectionKey.OP_WRITE : SelectionKey.OP_CONNECT, i);
        }
        while (left[0] > 0) {
            selector.select(key -> {
                try {
                    step(key, selector, answers, left);
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            });
        }
        System.out.println(String.join(" ", answers));
        server.close();
        System.out.println(accepts.isValid());
        for (SelectionKey key : selector.keys()) key.channel().close();
        show("all gone", () -> selector.selectNow() + " " + selector.keys().size());
        selector.close();
    }

    private static void step(SelectionKey key, Selector selector, String[] answers, int[] left) throws IOException {
        if (key.isAcceptable()) {
            SocketChannel one = ((ServerSocketChannel) key.channel()).accept();
            if (one == null) return;
            one.configureBlocking(false);
            one.register(selector, SelectionKey.OP_READ, ByteBuffer.allocate(64));
            return;
        }
        SocketChannel channel = (SocketChannel) key.channel();
        if (key.isConnectable()) {
            if (channel.finishConnect()) key.interestOps(SelectionKey.OP_WRITE);
            return;
        }
        if (key.attachment() instanceof ByteBuffer buffer) {
            if (key.isReadable()) {
                if (channel.read(buffer) < 0) {
                    channel.close();
                    return;
                }
                if (buffer.position() == 0 || buffer.get(buffer.position() - 1) != '\n') return;
                buffer.flip();
                key.interestOps(SelectionKey.OP_WRITE);
            } else if (key.isWritable()) {
                channel.write(buffer);
                if (buffer.hasRemaining()) return;
                channel.close();
            }
            return;
        }
        int number = (Integer) key.attachment();
        if (key.isWritable()) {
            channel.write(of("client " + number + "\n"));
            key.interestOps(SelectionKey.OP_READ);
        } else if (key.isReadable()) {
            ByteBuffer buffer = ByteBuffer.allocate(64);
            int count = channel.read(buffer);
            if (count < 0) {
                channel.close();
                left[0]--;
            } else if (count > 0) {
                String so = answers[number];
                answers[number] = (so == null ? "" : so) + new String(buffer.array(), 0, count).trim();
            }
        }
    }

    private static void connections() throws IOException {
        Selector selector = Selector.open();
        // A port where nobody listens.
        ServerSocketChannel gone = ServerSocketChannel.open().bind(here(0));
        SocketAddress nobody = gone.getLocalAddress();
        gone.close();
        SocketChannel client = SocketChannel.open();
        client.configureBlocking(false);
        show("before", () -> {
            SelectionKey key = client.register(selector, SelectionKey.OP_CONNECT, "client");
            return key.interestOps() + " " + key.readyOps();
        });
        show("refused", () -> {
            if (client.connect(nobody)) return "connected";
            selector.select();
            System.out.println(names(selector.selectedKeys()));
            return client.finishConnect();
        });
        System.out.println(client.isOpen() + " " + client.isRegistered());
        show("after", () -> selector.selectNow() + " " + selector.keys().size());
        try (ServerSocketChannel server = ServerSocketChannel.open().bind(here(0)); SocketChannel one = SocketChannel.open(server.getLocalAddress()); SocketChannel two = server.accept()) {
            two.configureBlocking(false);
            SelectionKey key = two.register(selector, SelectionKey.OP_READ | SelectionKey.OP_WRITE, "two");
            show("write only", () -> selector.select() + " " + names(selector.selectedKeys()));
            one.write(of("x"));
            show("and read", () -> {
                while (selector.select(1000) == 0 && !key.isReadable()) Thread.sleep(1);
                return names(selector.selectedKeys());
            });
            selector.selectedKeys().clear();
            two.read(ByteBuffer.allocate(9));
            key.interestOps(SelectionKey.OP_READ);
            show("all read", selector::selectNow);
            one.close();
            show("the end", () -> selector.select() + " " + names(selector.selectedKeys()));
            show("read", () -> two.read(ByteBuffer.allocate(1)));
        }
        selector.close();
    }

    private static void datagrams() throws IOException {
        try (Selector selector = Selector.open(); DatagramChannel one = DatagramChannel.open(); DatagramChannel two = DatagramChannel.open()) {
            one.bind(here(0)).configureBlocking(false);
            SelectionKey key = one.register(selector, SelectionKey.OP_READ, "one");
            show("nothing", selector::selectNow);
            two.send(of("datagram"), one.getLocalAddress());
            show("one", () -> selector.select() + " " + names(selector.selectedKeys()));
            ByteBuffer buffer = ByteBuffer.allocate(20);
            one.receive(buffer);
            System.out.println(new String(buffer.array(), 0, buffer.position()));
            selector.selectedKeys().clear();
            show("nothing", selector::selectNow);
            key.interestOps(SelectionKey.OP_WRITE);
            show("writes", () -> selector.select() + " " + names(selector.selectedKeys()));
        }
    }

    /** A channel that is not of this provider. */
    private static final class Mine extends java.nio.channels.spi.AbstractSelectableChannel {
        Mine() {
            super(SelectorProvider.provider());
        }

        protected void implCloseSelectableChannel() {
            System.out.println("closes mine");
        }

        protected void implConfigureBlocking(boolean block) {
            System.out.println("mine waits: " + block);
        }

        public int validOps() {
            return SelectionKey.OP_READ;
        }
    }

    private static void mine() throws IOException {
        try (Selector selector = Selector.open()) {
            SelectableChannel mine = new Mine();
            mine.configureBlocking(false).configureBlocking(false);
            show("mine", () -> mine.register(selector, SelectionKey.OP_READ));
            System.out.println(mine.isRegistered() + " " + mine.isOpen() + " " + mine.isBlocking() + " " + (mine.blockingLock() == mine.blockingLock()));
            mine.close();
            mine.close();
        }
    }

    public static void main(String[] args) throws IOException {
        keys();
        server();
        connections();
        datagrams();
        mine();
    }
}
