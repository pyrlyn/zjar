package com.example;

import java.io.IOException;
import java.io.InputStream;

/** Reads the file `input` of this fixture. */
public final class Main {
    interface Step {
        Object run() throws IOException;
    }

    static void step(String name, Step step) {
        try {
            System.err.println(name + " " + step.run());
        } catch (IOException e) {
            System.err.println(name + " " + e);
        }
    }

    public static void main(String[] args) {
        InputStream in = System.in;
        System.err.println(in.getClass().getName() + " " + (in == System.in));
        step("available", in::available);
        step("skip", () -> in.skip(1));
        step("skip", () -> in.skip(2));
        step("read", in::read);
        step("skip", () -> in.skip(2));
        step("available", in::available);
        in.mark(3);
        byte[] bytes = new byte[5];
        step("read", () -> in.read(bytes));
        step("bytes", () -> new String(bytes, 0, 5));
        step("reset", () -> {
            in.reset();
            return in.read();
        });
        step("read", () -> new String(in.readNBytes(9)));
        step("transfer", () -> in.transferTo(System.out));
        step("read", in::read);
        step("read", () -> in.read(new byte[10000]));
        step("available", in::available);
        step("skip", () -> in.skip(1));
        step("close", () -> {
            in.close();
            return in.read();
        });
        step("available", in::available);
        System.out.close();
        System.out.write('x');
        System.out.write('\n');
        System.out.write(bytes, 5, 5);
    }
}
