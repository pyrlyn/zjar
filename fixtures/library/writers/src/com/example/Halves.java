package com.example;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** Half of a surrogate pair where the bytes of an OutputStreamWriter are full, and after a write that failed. */
final class Halves {
    private static final int SIZE = 8192;

    private Halves() {
    }

    /** Takes nothing the first few times. */
    private static final class Late extends ByteArrayOutputStream {
        private int failures;

        Late(int failures) {
            this.failures = failures;
        }

        @Override
        public void write(byte[] b, int off, int len) {
            if (failures-- > 0) throw new IllegalStateException(len + " bytes");
            super.write(b, off, len);
        }
    }

    private static void write(OutputStreamWriter to, Late out, String text) {
        String what = "";
        try {
            to.write(text);
        } catch (IOException | IllegalStateException e) {
            what = " " + e.getMessage();
        }
        System.out.print(" " + out.size() + what);
    }

    /** An array of objects that knows its own, which is no circle. */
    private record All(Object[] parts) {
    }

    static void run() {
        All all = new All(new Object[] {StandardCharsets.US_ASCII, StandardCharsets.ISO_8859_1, StandardCharsets.UTF_8, StandardCharsets.UTF_16, StandardCharsets.UTF_16BE, StandardCharsets.UTF_16LE});
        String[][] texts = {{"\ud801"}, {"\ud801", "\ud802\ud803"}, {"\ud801\udc01"}, {"\ud801", "\udc01"}, {"\ud801", "\ud802"}, {"\ud801", "x\ud802"}};
        for (Object charset : all.parts()) {
            System.out.println(charset.toString().toLowerCase(java.util.Locale.ROOT));
            for (String[] text : texts) {
                for (int left = 0; left < 5; left++) {
                    for (int failures = 0; failures < 3; failures++) {
                        Late out = new Late(failures);
                        OutputStreamWriter to = new OutputStreamWriter(out, (Charset) charset);
                        int width = charset.toString().startsWith("UTF-16") ? 2 : 1;
                        int before = SIZE / width - left - (charset == StandardCharsets.UTF_16 ? 1 : 0);
                        write(to, out, "a".repeat(before));
                        for (String one : text) write(to, out, one);
                        write(to, out, "\udc05");
                        write(to, out, "b");
                        try {
                            to.close();
                        } catch (IOException | IllegalStateException e) {
                            System.out.print(" close " + e.getMessage());
                        }
                        byte[] bytes = out.toByteArray();
                        System.out.print(":");
                        for (int i = Math.max(0, bytes.length - 14); i < bytes.length; i++) System.out.print(" " + bytes[i]);
                        System.out.println();
                    }
                }
            }
        }
    }
}
