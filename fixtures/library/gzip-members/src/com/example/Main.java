package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** GZIP members one after the other, with buffers of each size. */
public class Main {
    static byte[] z(int n) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        GZIPOutputStream g = new GZIPOutputStream(o);
        g.write(new byte[n]);
        g.close();
        return o.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(z(9));
        o.write(z(5));
        byte[] b = o.toByteArray();
        for (int size = 1; size < 70; size++) for (int av = 0; av < 2; av++) {
            int v = av;
            GZIPInputStream g = new GZIPInputStream(new ByteArrayInputStream(b) {
                public int available() {
                    return v * super.available();
                }
            }, size);
            int n = 0;
            try {
                while (g.read() >= 0) n++;
            } catch (IOException e) {
                System.out.println(e);
            }
            System.out.println(size + " " + av + " " + n);
        }
    }
}
