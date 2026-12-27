package com.example;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** `BufferedWriter`, `OutputStreamWriter` and `StringWriter`. */
final class Writers {
    private static final char[] ABC = {'a', 'b', 'c'};

    private Writers() {
    }

    static void all(String title, Writer out) {
        Main.title(title);
        Main.call("string", () -> out.write("héllo"));
        Main.call("one", () -> out.write('x'));
        Main.call("one of 17 bits", () -> out.write(0x10041));
        Main.call("first half", () -> out.write('\ud83d'));
        Main.call("flush", out::flush);
        Main.call("second half", () -> out.write('\ude00'));
        Main.call("flush", out::flush);
        Main.call("halves", () -> out.write("\ud83dx\ude00\ud83d\ud83d\ude00"));
        Main.call("part", () -> out.write("abcdef", 2, 3));
        Main.call("array", () -> out.write(ABC));
        Main.call("part of it", () -> out.write(ABC, 1, 2));
        Main.call("nothing", () -> out.write(ABC, 1, 0));
        Main.call("nothing", () -> out.write("abc", 1, 0));
        Main.call("too long", () -> out.write(ABC, 1, 3));
        Main.call("before", () -> out.write(ABC, -1, 1));
        Main.call("negative", () -> out.write(ABC, 1, -1));
        Main.call("too long", () -> out.write("abc", 1, 3));
        Main.call("negative", () -> out.write("abc", 1, -3));
        Main.call("before", () -> out.write("abc", -1, 1));
        Main.call("null", () -> out.write((char[]) null));
        Main.call("null", () -> out.write((String) null));
        Main.call("null part", () -> out.write((char[]) null, 0, 1));
        Main.call("null nothing", () -> out.write((char[]) null, 0, 0));
        Main.call("null part", () -> out.write((String) null, 0, 1));
        Main.call("null nothing", () -> out.write((String) null, 0, 0));
        Main.see("append", () -> out.append("xyz", 1, 2).append('c').append(null) == out);
        Main.see("append null", () -> out.append(null, 1, 3) == out);
        Main.see("append text", () -> out.append(new StringBuilder("xyz")) == out);
        Main.see("append too much", () -> out.append("xyz", 2, 1) == out);
        for (int size : new int[] {4, 5, 6, 1024, 1025, 8191, 8192, 8193, 20000}) {
            Main.call("string of " + size, () -> out.write("x".repeat(size)));
            Main.call("array of " + size, () -> out.write("y".repeat(size).toCharArray()));
        }
        Main.call("wide", () -> out.write("€".repeat(9000)));
        Main.call("flush", out::flush);
        Main.call("half at the end", () -> out.write("tail\ud83d"));
        Main.call("close", out::close);
        Main.call("again", out::close);
        Main.call("after", () -> out.write("z"));
        Main.call("after", () -> out.write('z'));
        Main.call("after", () -> out.write("", 0, 0));
        Main.call("after", () -> out.write(new char[0]));
        Main.call("after", () -> out.write((char[]) null, 0, 1));
        Main.call("after", () -> out.append(null));
        Main.call("after", out::flush);
    }

    static void run() {
        all("string", new StringWriter());
        all("bytes", new OutputStreamWriter(new Log("")));
        for (Charset charset : new Charset[] {
            StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_16, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE,
        }) {
            all("bytes of " + charset, new OutputStreamWriter(new Log(""), charset));
        }
        all("buffered", new BufferedWriter(new WriterLog("")));
        all("buffered 5", new BufferedWriter(new WriterLog(""), 5));
        all("buffered bytes", new BufferedWriter(new OutputStreamWriter(new Log(""))));
        for (String fails : new String[] {"w", "f", "c", "fc", "wfc"}) {
            all("bytes without " + fails, new OutputStreamWriter(new Log(fails)));
            all("buffered without " + fails, new BufferedWriter(new WriterLog(fails), 5));
        }
        Main.title("constructors");
        Main.see("no size", () -> new BufferedWriter(new WriterLog(""), 0));
        Main.see("null", () -> new BufferedWriter(null));
        Main.see("null", () -> new BufferedWriter(null, 0));
        Main.see("null", () -> new OutputStreamWriter(null));
        Main.see("no charset", () -> new OutputStreamWriter(new Log(""), (Charset) null));
        Main.see("null", () -> new OutputStreamWriter(null, (Charset) null));
        Main.see("negative", () -> new StringWriter(-1));
        Main.title("StringWriter");
        StringWriter text = new StringWriter(0);
        Main.see("write", () -> {
            text.write("ab\ud83d");
            text.write('c');
            text.write(ABC, 1, 2);
            text.append('d').append("ef").append("ghi", 1, 2);
            return text + " " + text.getBuffer().length();
        });
        Main.see("change", () -> {
            text.getBuffer().setLength(2);
            text.close();
            text.write("still");
            return text.toString();
        });
        Main.see("line", () -> {
            StringWriter lines = new StringWriter();
            BufferedWriter out = new BufferedWriter(lines);
            out.write("a");
            out.newLine();
            out.write("b");
            out.flush();
            return lines;
        });
        // The buffer has only as much room as the write that failed left.
        for (int times = 1; times < 5; times++) {
            Main.title("fails " + times);
            Writer out = new OutputStreamWriter(new Log("wfc", false, times));
            Main.call("three bytes", () -> {
                out.write("ab€");
                out.flush();
            });
            Main.call("half", () -> out.write("c\ud83d"));
            Main.call("other half", () -> {
                out.write("\ude00d");
                out.flush();
            });
            Main.call("close", () -> {
                out.write("zz");
                out.close();
            });
            Main.call("close", out::close);
        }
        Writer out = new OutputStreamWriter(new Log("w", true, 1), StandardCharsets.UTF_16);
        for (String part : new String[] {"a", "€", "\ud83d\ude00", "\ud83d", "\ude00"}) {
            Main.call("part", () -> {
                out.write(part);
                out.flush();
            });
        }
        // After a write that fails there is only room for what it had, and a
        // first half that waits comes again if what follows it was not written.
        String[][] rounds = {
            {"a", "b\ud83d", "x"}, {"ab", "c\ud83d", "\ude00"}, {"ab", "cd\ud83d", "\ude00"}, {"\ud83d", "\ud83d\ud83dxyz", "z"},
            {"ab\ud83d", "\ud83d\ud83d\ud83dxyz", "\ude00"}, {"a\ud83d", "\ude00bcdef", "\ude00"}, {"abc\ud83d", "xy\ud83dz\ud83d", "\ude00"},
        };
        for (Charset charset : new Charset[] {StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_16}) {
            for (String[] parts : rounds) {
                for (int times = 1; times < 4; times++) {
                    Main.title(charset + " fails " + times);
                    Writer narrow = new OutputStreamWriter(new Log("w", false, times), charset);
                    for (String part : parts) {
                        Main.call("part", () -> narrow.write(part));
                        Main.call("flush", narrow::flush);
                    }
                    for (String part : parts) Main.call("part", () -> narrow.write(part));
                    Main.call("close", narrow::close);
                }
            }
        }
        Main.call("in try", () -> {
            try (Writer both = new BufferedWriter(new OutputStreamWriter(new Log("fc")))) {
                both.write("in");
                throw new IOException("in try");
            }
        });
    }
}
