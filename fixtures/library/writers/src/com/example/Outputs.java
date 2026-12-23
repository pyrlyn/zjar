package com.example;

import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** `FilterOutputStream` and `BufferedOutputStream`. */
final class Outputs {
    private static final byte[] ABC = {'a', 'b', 'c'};

    private Outputs() {
    }

    /** Uses the fields. */
    private static final class Peek extends BufferedOutputStream {
        Peek(OutputStream out, int size) {
            super(out, size);
        }

        String state() {
            return count + " of " + buf.length + " " + buf[0] + " " + (out == null);
        }

        void forget() {
            count = 0;
        }
    }

    /** Only one method, which the others call. */
    private static final class Doubling extends FilterOutputStream {
        Doubling(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            super.write(b);
            out.write(b + 1);
        }
    }

    private static void all(String title, OutputStream out) {
        Main.title(title);
        Main.call("one", () -> out.write(1));
        Main.call("300", () -> out.write(300));
        Main.call("array", () -> out.write(new byte[] {'a', 'b'}));
        Main.call("part", () -> out.write(ABC, 1, 2));
        Main.call("nothing", () -> out.write(ABC, 3, 0));
        Main.call("too long", () -> out.write(ABC, 2, 2));
        Main.call("before", () -> out.write(ABC, -1, 2));
        Main.call("negative", () -> out.write(ABC, 1, -1));
        Main.call("null", () -> out.write((byte[]) null));
        Main.call("null part", () -> out.write(null, 0, 1));
        Main.call("null nothing", () -> out.write(null, 0, 0));
        for (int size : new int[] {3, 4, 5, 8191, 8192, 8193}) {
            Main.call("size " + size, () -> out.write(new byte[size], 0, size < 100 ? size : size - 8100));
        }
        Main.call("flush", out::flush);
        Main.call("one", () -> out.write(2));
        Main.call("close", out::close);
        Main.call("again", out::close);
        Main.call("after", () -> out.write(1));
        Main.call("after", () -> {
            out.write(new byte[] {'a', 'b'});
            out.flush();
        });
    }

    static void run() {
        all("filter", new FilterOutputStream(new Log("")));
        all("doubling", new Doubling(new Log("")));
        all("buffered", new BufferedOutputStream(new Log("")));
        all("buffered 4", new BufferedOutputStream(new Log(""), 4));
        for (String fails : new String[] {"w", "f", "c", "fc", "wfc"}) {
            all("filter without " + fails, new FilterOutputStream(new Log(fails)));
            all("buffered without " + fails, new BufferedOutputStream(new Log(fails), 4));
        }
        all("filter of null", new FilterOutputStream(null));
        all("buffered of null", new BufferedOutputStream(null, 4));
        Main.see("no size", () -> new BufferedOutputStream(null, 0));
        Main.title("whole buffer");
        for (int size : new int[] {8191, 8192, 8193}) {
            OutputStream out = new BufferedOutputStream(new Log(""));
            Main.call("before " + size, () -> out.write(7));
            Main.call("size " + size, () -> out.write(new byte[size]));
            Main.call("flush", out::flush);
        }
        Main.title("fields");
        Peek peek = new Peek(new Log("w", false, 2), 3);
        Main.see("start", peek::state);
        for (int i = 0; i < 6; i++) {
            int value = 65 + i;
            Main.call("one", () -> peek.write(value));
            Main.see("then", peek::state);
        }
        Main.call("many", () -> peek.write(new byte[] {1, 2, 3, 4}));
        Main.see("then", peek::state);
        peek.forget();
        Main.call("flush", peek::flush);
    }
}
