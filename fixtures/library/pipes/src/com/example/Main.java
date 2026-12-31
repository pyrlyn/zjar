package com.example;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.Pipe;
import java.nio.channels.SelectionKey;
import java.nio.channels.spi.SelectorProvider;
import java.util.Arrays;

/** The two ends of a pipe, waiting and not. */
public final class Main {
    private interface Work {
        Object run() throws Exception;
    }

    private static void show(String what, Work work) {
        try {
            System.out.println(what + ": " + work.run());
        } catch (Exception e) {
            System.out.println(what + ": " + e + (e.getCause() == null ? "" : " from " + e.getCause()));
        }
    }

    private static ByteBuffer of(String text) {
        return ByteBuffer.wrap(text.getBytes());
    }

    private static String text(ByteBuffer buffer) {
        buffer.flip();
        byte[] bytes = new byte[buffer.remaining()];
        buffer.get(bytes);
        buffer.clear();
        return new String(bytes);
    }

    private static void plain() throws IOException {
        Pipe pipe = Pipe.open();
        Pipe.SourceChannel source = pipe.source();
        Pipe.SinkChannel sink = pipe.sink();
        System.out.println((source == pipe.source()) + " " + (sink == pipe.sink()) + " " + source.validOps() + " " + sink.validOps() + " " + source.isBlocking() + " " + sink.isRegistered() + " " + (source.provider() == SelectorProvider.provider()));
        ByteBuffer buffer = ByteBuffer.allocate(20);
        ByteBuffer direct = ByteBuffer.allocateDirect(4);
        show("write", () -> sink.write(of("hello world")));
        show("read direct", () -> source.read(direct) + " " + text(direct));
        show("read", () -> source.read(buffer) + " " + text(buffer));
        show("write many", () -> sink.write(new ByteBuffer[] {of("a"), of(""), of("bcd"), of("ef")}));
        show("write some", () -> sink.write(new ByteBuffer[] {of("a"), of("GHI"), of("JK")}, 1, 1));
        ByteBuffer[] parts = {ByteBuffer.allocate(2), ByteBuffer.allocateDirect(3), ByteBuffer.allocate(9)};
        show("read many", () -> source.read(parts) + " " + text(parts[0]) + " " + text(parts[1]) + " " + text(parts[2]));
        show("write nothing", () -> sink.write(of("")));
        show("write no buffers", () -> sink.write(new ByteBuffer[0]));
        show("read into nothing", () -> source.read(ByteBuffer.allocate(0)));
        show("read into no buffers", () -> source.read(new ByteBuffer[0]));
        show("read null", () -> source.read((ByteBuffer) null));
        show("write null", () -> sink.write((ByteBuffer) null));
        show("read range", () -> source.read(parts, 2, 2));
        show("write range", () -> sink.write(parts, -1, 2));
        show("read read-only", () -> source.read(of("x").asReadOnlyBuffer()));
        show("write read-only", () -> sink.write(of("x").asReadOnlyBuffer()));
        show("read many read-only", () -> source.read(new ByteBuffer[] {buffer, of("x").asReadOnlyBuffer()}));
        source.configureBlocking(false);
        show("read", () -> source.read(buffer) + " " + text(buffer));
        show("read now", () -> source.read(buffer));
        show("read many now", () -> source.read(parts));
        sink.configureBlocking(false);
        ByteBuffer large = ByteBuffer.allocate(1 << 20);
        for (int i = 0; i < large.capacity(); i++) large.put(i, (byte) (i * 7));
        show("write large", () -> {
            int count = sink.write(large);
            return (count > 0 && count < large.capacity()) + " " + (large.position() == count);
        });
        show("write when full", () -> sink.write(large));
        show("read large", () -> {
            ByteBuffer all = ByteBuffer.allocate(large.capacity());
            while (all.position() < large.position()) source.read(all);
            return Arrays.equals(Arrays.copyOf(all.array(), all.position()), Arrays.copyOf(large.array(), all.position()));
        });
        sink.close();
        sink.close();
        show("closed", () -> sink.isOpen() + " " + sink.isBlocking());
        show("write closed", () -> sink.write(of("x")));
        show("write many closed", () -> sink.write(new ByteBuffer[] {of("x")}));
        show("blocking closed", () -> sink.configureBlocking(true));
        show("read the end", () -> source.read(buffer));
        show("read many at the end", () -> source.read(parts));
        source.configureBlocking(true);
        show("read the end", () -> source.read(buffer));
        source.close();
        show("read closed", () -> source.read(buffer));
        show("read many closed", () -> source.read(parts));
    }

    private static void broken() throws IOException {
        for (boolean waits : new boolean[] {true, false}) {
            Pipe pipe = Pipe.open();
            pipe.source().close();
            pipe.sink().configureBlocking(waits);
            show("nobody reads", () -> pipe.sink().write(of("x")));
            show("still open", pipe.sink()::isOpen);
            pipe.sink().close();
        }
    }

    private static void streams() throws IOException {
        Pipe pipe = Pipe.open();
        OutputStream out = Channels.newOutputStream(pipe.sink());
        InputStream in = Channels.newInputStream(pipe.source());
        out.write("through streams".getBytes());
        System.out.println(new String(in.readNBytes(7)));
        out.close();
        System.out.println(new String(in.readAllBytes()) + " " + pipe.sink().isOpen());
        pipe.source().configureBlocking(false);
        show("stream without waiting", in::read);
        in.close();
    }

    public static void main(String[] args) throws IOException {
        plain();
        broken();
        streams();
        System.out.println(SelectionKey.OP_READ + " " + SelectorProvider.provider().inheritedChannel());
    }
}
