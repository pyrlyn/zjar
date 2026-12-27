package com.example;

import java.io.*;
import java.util.*;

public class Main {
    interface Act { Object run() throws Exception; }
    static void say(String n, Act a) {
        try { System.out.println(n + " " + a.run()); } catch (Exception e) { System.out.println(n + " " + e); }
    }

    static final class Seen extends PipedInputStream {
        Seen(int size) { super(size); }
        String at() { return buffer.length + " " + in + " " + out + " " + PIPE_SIZE; }
        protected synchronized void receive(int b) throws IOException { super.receive(b + 1); }
    }

    static void ended(Thread t) throws InterruptedException {
        t.start();
        t.join();
    }

    public static void main(String[] args) throws Exception {
        say("not connected", () -> new PipedInputStream().read());
        say("not connected out", () -> { new PipedOutputStream().write(1); return ""; });
        say("not connected array", () -> new PipedInputStream().read(new byte[1]));
        say("not connected available", () -> new PipedInputStream().available());
        say("size", () -> new PipedInputStream(0));
        say("size reader", () -> new PipedReader(-1));
        say("null", () -> new PipedOutputStream(null));
        say("null in", () -> new PipedInputStream((PipedOutputStream) null));
        PipedInputStream in = new PipedInputStream(8);
        PipedOutputStream out = new PipedOutputStream(in);
        say("again", () -> { in.connect(out); return ""; });
        say("again out", () -> { out.connect(new PipedInputStream()); return ""; });
        say("some", () -> { out.write(1); out.write(new byte[] {2, 3, 4, 5, 6}, 1, 4); out.flush(); byte[] b = new byte[4]; return in.available() + " " + in.read() + in.read(b) + Arrays.toString(b) + in.available(); });
        say("around", () -> { out.write(new byte[] {1, 2, 3, 4, 5, 6, 7}); byte[] b = new byte[9]; return in.available() + " " + in.read(b, 1, 8) + Arrays.toString(b) + in.available(); });
        say("range", () -> in.read(new byte[1], 0, 2));
        say("range out", () -> { out.write(new byte[1], 1, 1); return ""; });
        say("ended", () -> { out.write(9); out.close(); return in.read() + " " + in.read() + " " + in.read(new byte[2]) + in.available(); });
        say("write after", () -> { out.write(9); return ""; });
        say("read closed", () -> { in.close(); return in.read(); });
        Seen seen = new Seen(3);
        say("seen", () -> { PipedOutputStream o = new PipedOutputStream(); seen.connect(o); String s = seen.at(); o.write(5); o.write(6); String t = seen.at(); return s + "|" + t + "|" + seen.read() + seen.read() + "|" + seen.at(); });

        PipedReader r = new PipedReader(4);
        PipedWriter w = new PipedWriter();
        say("reader", () -> { w.connect(r); w.write("ab\u20AC"); char[] c = new char[2]; return r.ready() + " " + r.read(c) + new String(c) + (char) r.read() + r.ready(); });
        say("reader range", () -> r.read(new char[1], 0, 2));
        say("writer range", () -> { w.write(new char[1], 0, 2); return ""; });
        say("writer again", () -> { w.connect(r); return ""; });
        say("writer closed", () -> { w.close(); return r.read() + "" + r.ready(); });
        say("writer flush", () -> { w.flush(); return ""; });
        say("writer late", () -> { w.write('x'); return ""; });
        say("reader closed", () -> { r.close(); return r.ready(); });
        say("closed first", () -> { PipedWriter x = new PipedWriter(); x.close(); x.connect(new PipedReader()); return ""; });
        say("not connected reader", () -> new PipedReader().ready());
        say("not connected writer", () -> { PipedWriter x = new PipedWriter(); x.flush(); x.write(1); return ""; });

        // More than the pipe holds.
        PipedInputStream from = new PipedInputStream(100);
        PipedOutputStream to = new PipedOutputStream(from);
        Thread writer = new Thread(() -> {
            try (DataOutputStream d = new DataOutputStream(to)) {
                for (int i = 0; i < 5000; i++) d.writeUTF("line " + i);
            } catch (IOException e) {
                System.out.println(e);
            }
        });
        writer.start();
        DataInputStream d = new DataInputStream(from);
        int same = 0;
        for (int i = 0; i < 5000; i++) if (d.readUTF().equals("line " + i)) same++;
        System.out.println(same + " " + d.read());
        writer.join();

        PipedReader chars = new PipedReader(7);
        PipedWriter text = new PipedWriter(chars);
        Thread[] both = {new Thread(() -> {
            try (PrintWriter p = new PrintWriter(text)) {
                for (int i = 0; i < 1000; i++) p.println("number " + i);
            }
        })};
        both[0].start();
        System.out.println(new BufferedReader(chars).lines().mapToInt(s -> Integer.parseInt(s.substring(7))).sum());
        both[0].join();

        // A writer that ends without `close`.
        PipedInputStream lost = new PipedInputStream();
        PipedOutputStream loser = new PipedOutputStream(lost);
        ended(new Thread(() -> say("lost", () -> { loser.write(4); return ""; })));
        say("lost read", () -> lost.read() + " " + lost.read());
        // And a reader.
        PipedInputStream gone = new PipedInputStream(1);
        PipedOutputStream late = new PipedOutputStream(gone);
        late.write(1);
        ended(new Thread(() -> say("gone", gone::read)));
        say("gone write", () -> { late.write(2); return ""; });
        // An interrupt ends a wait.
        PipedInputStream empty = new PipedInputStream(new PipedOutputStream());
        Thread waits = new Thread(() -> say("interrupted", empty::read));
        waits.start();
        waits.interrupt();
        waits.join();
    }
}
