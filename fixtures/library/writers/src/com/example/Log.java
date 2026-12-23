package com.example;

import java.io.IOException;
import java.io.OutputStream;

/** Prints each call. Those whose letter is in `fails` throw after that. */
class Log extends OutputStream {
    private final String fails;
    private final boolean checked;
    /** How often it still fails. */
    private int left;
    private int count;

    Log(String fails) {
        this(fails, true, 1000);
    }

    Log(String fails, boolean checked, int left) {
        this.fails = fails;
        this.checked = checked;
        this.left = left;
    }

    private void called(String letter) throws IOException {
        if (!fails.contains(letter) || left == 0) return;
        left--;
        String message = "no " + letter + " " + ++count;
        if (checked) throw new IOException(message);
        throw new IllegalStateException(message);
    }

    @Override
    public void write(int b) throws IOException {
        System.out.print("w(" + b + ") ");
        called("w");
    }

    @Override
    public void write(byte[] b) throws IOException {
        System.out.print("W[" + b.length + "] ");
        called("w");
    }

    @Override
    public void write(byte[] b, int off, int len) throws IOException {
        System.out.print("w[" + (b == null ? "null" : "" + b.length) + "," + off + "," + len + ":");
        if (b != null && off >= 0 && len >= 0 && off <= b.length - len) {
            int sum = 0;
            for (int i = 0; i < len; i++) sum = sum * 31 + b[off + i];
            for (int i = 0; i < Math.min(len, 8); i++) System.out.print(Integer.toHexString(b[off + i] & 255) + " ");
            System.out.print(sum);
        }
        System.out.print("] ");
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
