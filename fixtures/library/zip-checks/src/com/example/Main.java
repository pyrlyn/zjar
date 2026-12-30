package com.example;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.zip.CRC32;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Sizes and checksums of an entry that are not those of its bytes. */
public class Main {
    public static void main(String[] args) throws Exception {
        for (int m = 0; m < 9; m += 8) for (int k = 0; k < 8; k++) {
            ZipOutputStream z = new ZipOutputStream(new ByteArrayOutputStream());
            ZipEntry e = new ZipEntry("n");
            e.setMethod(m);
            byte[] d = "aaaaaaaaaaaa".getBytes();
            Deflater f = new Deflater(-1, true);
            f.setInput(d);
            f.finish();
            int n = f.deflate(new byte[99]);
            CRC32 c = new CRC32();
            c.update(d);
            e.setSize(d.length + (k & 1));
            e.setCompressedSize((m == 0 ? d.length : n) + (k >> 1 & 1));
            e.setCrc(c.getValue() + (k >> 2));
            try {
                z.putNextEntry(e);
                z.write(d);
                z.closeEntry();
                System.out.println("ok");
            } catch (IOException x) {
                System.out.println(x);
            }
        }
    }
}
