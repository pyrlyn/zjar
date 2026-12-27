package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarFile;
import java.util.jar.JarInputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Signatures are not checked. `expected.stops` has what zjar says for each argument. */
public final class Main {
    private static byte[] signed(String signature) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (String name : new String[] {"META-INF/MANIFEST.MF", signature, "text"}) {
                zip.putNextEntry(new ZipEntry(name));
                zip.write("Manifest-Version: 1.0\n".getBytes(StandardCharsets.UTF_8));
            }
        }
        return out.toByteArray();
    }

    private static String stream(String signature) throws IOException {
        JarInputStream in = new JarInputStream(new ByteArrayInputStream(signed(signature)));
        return in.getNextEntry() + " " + in.getNextEntry();
    }

    private static String file() throws IOException {
        Path path = Files.createTempFile("jar-stops", ".jar");
        Files.write(path, signed("meta-inf/a.sf"));
        try (JarFile file = new JarFile(path.toFile())) {
            Files.delete(path);
            return new String(file.getInputStream(file.getEntry("text")).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    public static void main(String[] args) throws IOException {
        System.out.println("before");
        System.out.println(args.length == 0 ? stream("META-INF/a/A.SF") : args[0].equals("file") ? file() : stream("META-INF/A.SF"));
    }
}
