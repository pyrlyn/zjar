package com.example;

import java.io.IOException;
import java.io.Writer;

/** As `Log`, for characters. */
class WriterLog extends Writer {
    private final String fails;
    private int count;

    WriterLog(String fails) {
        this.fails = fails;
    }

    private void called(String letter) throws IOException {
        if (fails.contains(letter)) throw new IOException("no " + letter + " " + ++count);
    }

    @Override
    public void write(int c) throws IOException {
        System.out.print("w(" + c + ") ");
        called("w");
    }

    @Override
    public void write(char[] c, int off, int len) throws IOException {
        System.out.print("w[" + (c == null ? "null" : "" + c.length) + "," + off + "," + len + ":");
        if (c != null && off >= 0 && len >= 0 && off <= c.length - len) {
            for (int i = 0; i < Math.min(len, 6); i++) System.out.print(c[off + i] == '\n' ? '$' : c[off + i]);
        }
        System.out.print("] ");
        called("w");
    }

    @Override
    public void write(String s, int off, int len) throws IOException {
        System.out.print("s[" + (s == null ? "null" : "" + s.length()) + "," + off + "," + len + "] ");
        called("w");
    }

    @Override
    public void flush() throws IOException {
        System.out.print("f ");
        called("f");
    }

    @Override
    public void close() throws IOException {
        System.out.print("c ");
        called("c");
    }
}
