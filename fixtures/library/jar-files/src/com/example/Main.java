package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.jar.JarEntry;
import java.util.jar.JarException;
import java.util.jar.JarFile;
import java.util.jar.JarInputStream;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Writes and reads JAR files, with entries for versions of Java. */
public final class Main {
    private interface Call {
        Object run() throws Exception;
    }

    private static Path path;

    private static void show(String what, Call call) {
        try {
            System.out.println(what + ": " + call.run());
        } catch (Exception e) {
            System.out.println(what + " throws " + e.toString().replace(path.toString(), "PATH"));
        }
    }

    private static String line(String text) {
        return text.replace("\r", "\\r").replace("\n", "\\n");
    }

    /** Names and texts by turns. */
    private static byte[] zip(String... parts) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (int i = 0; i < parts.length; i += 2) {
                zip.putNextEntry(new ZipEntry(parts[i]));
                zip.write(parts[i + 1].getBytes(StandardCharsets.UTF_8));
            }
        }
        return out.toByteArray();
    }

    private static Manifest manifest(String text) throws IOException {
        return new Manifest(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static String text(JarFile file, JarEntry entry) throws IOException {
        if (entry == null) return "-";
        try (InputStream in = file.getInputStream(entry)) {
            return entry + "<" + entry.getRealName() + "|" + entry.getName() + "|" + entry.isDirectory() + "|" + entry.hashCode() + "|" + (entry.getAttributes() == null ? null : entry.getAttributes().entrySet()) + "|" + line(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void versions() throws IOException {
        String[] names = {"a", "META-INF/versions/9/a", "META-INF/versions/11/b", "META-INF/versions/21/a", "META-INF/versions/9/META-INF/x", "META-INF/versions/x/a", "b", "c/", "META-INF/versions/9/c/d", "META-INF/versions/8/a", "META-INF/versions/8/e", "META-INF/versions/9/c/",
            "META-INF/versions/9/", "META-INF/versions/010/f", "META-INF/versions/+10/g", "META-INF/versions/9", "META-INF/versions/99/h", "meta-inf/versions/9/i", "META-INF/y", "META-INF/versions/7/j"};
        String[] asked = {"a", "b", "c", "c/", "c/d", "e", "f", "g", "h", "i", "j", "", "/", "META-INF/versions/9/a", "META-INF/versions/9", "META-INF/x", "META-INF/y", "zz", "META-INF/MANIFEST.MF", "meta-inf/manifest.mf"};
        Runtime.Version[] versions = {JarFile.baseVersion(), JarFile.runtimeVersion(), Runtime.Version.parse("9.0.1"), Runtime.Version.parse("7"), Runtime.Version.parse("25-ea")};
        for (String says : new String[] {"true", "TRUE", "true ", "false"}) {
            try (JarOutputStream out = new JarOutputStream(Files.newOutputStream(path), manifest("Manifest-Version: 1.0\nMulti-Release: " + says + "\n\nName: a\nK: v\n\nName: META-INF/versions/9/a\nK: 9\n"))) {
                for (String name : names) {
                    out.putNextEntry(new JarEntry(name));
                    out.write(name.getBytes(StandardCharsets.UTF_8));
                    out.closeEntry();
                }
            }
            for (Runtime.Version version : versions) {
                try (JarFile file = new JarFile(path.toFile(), true, JarFile.OPEN_READ, version)) {
                    System.out.println(says + " " + version + " " + file.isMultiRelease() + " " + file.getVersion() + " " + file.size() + " " + (file.getManifest() == file.getManifest()));
                    for (String name : asked) System.out.println("  " + name + "=" + text(file, file.getJarEntry(name)));
                    StringBuilder all = new StringBuilder(" ");
                    file.versionedStream().forEach(e -> all.append(' ').append(e).append('<').append(e.getRealName()));
                    System.out.println(all);
                }
            }
            try (JarFile file = new JarFile(path.toString())) {
                System.out.println(file.stream().map(e -> e.getName() + " " + e.getRealName() + " " + Arrays.toString(e.getExtra())).toList());
                for (JarEntry entry : Collections.list(file.entries())) System.out.print(entry + " " + entry.getMethod() + " " + entry.getSize() + ";");
                System.out.println();
                JarEntry entry = file.getJarEntry("a");
                System.out.println(text(file, new JarEntry(entry)) + " " + text(file, new JarEntry((ZipEntry) entry)) + " " + text(file, (JarEntry) entry.clone()));
            }
        }
    }

    /** Which texts make a JAR one for more versions. */
    private static void says() throws IOException {
        for (String text : new String[] {"Multi-Release: true\n", "Multi-Release: true", "multi-release: true\n", "MULTI-RELEASE: TRUE\r\n", "Multi-Release:  true\n", "Multi-Release: true\n x\n", "Multi-Release: t\n rue\n", "A: b\nMulti-Release: true\n\n",
            "A: b\n\nMulti-Release: true\n", "A: b\n\nName: x\nMulti-Release: true\n", "A: Multi-Release: true\n", "XMulti-Release: true\n", "A: b\r\nMulti-Release: true\r\nC: d\r\n", "A\nMulti-Release: true\n", "", "x", "Multi-Release: true\r", "Multi-Release: true\n \n",
            "Multi-Release: true\t\n", "Multi-Release: false\nA: b\n"}) {
            Files.write(path, zip("META-INF/MANIFEST.MF", text, "k", "1", "META-INF/versions/9/k", "2"));
            try (JarFile file = new JarFile(path.toFile(), true, JarFile.OPEN_READ, Runtime.version())) {
                System.out.println(line(text) + " " + file.isMultiRelease() + " " + file.getJarEntry("k").getRealName());
                show("  manifest", () -> file.getManifest().getMainAttributes().entrySet());
                show("  attributes", () -> file.getJarEntry("k").getAttributes());
                show("  stream", () -> new String(file.getInputStream(file.getEntry("k")).readAllBytes()));
            }
        }
    }

    private static void manifests() throws IOException {
        String[][] files = {
            {"meta-inf/manifest.mf", "A: b\n"}, {"Meta-Inf/Manifest.MF", "A: b\n"}, {"META-INF/a", "1", "META-INF/MANIFEST.MF", "A: b\n"}, {"x", "1"}, {"META-INF/", "", "META-INF/MANIFEST.MF", "A: b\n\nName: x\nK: v\n", "x", "1", "y", "2"},
            {"META-INF/", "", "x", "1"}, {"meta-inf/", "", "META-INF/MANIFEST.MF", "A: b\n"}, {"meta-inf/manifest.mf", "A: b\n", "META-INF/MANIFEST.MF", "A: c\n"}, {"META-INF/MANIFEST.MF", "A: c\n", "meta-inf/manifest.mf", "A: b\n"}, {"META-INF/MANIFEST.MF", "wrong\n", "x", "1"}, {}};
        for (String[] parts : files) {
            byte[] bytes = zip(parts);
            Files.write(path, bytes);
            System.out.println(line(Arrays.toString(parts)));
            try (JarFile file = new JarFile(path.toFile())) {
                show("  file", () -> file.getManifest() == null ? null : file.getManifest().getMainAttributes().entrySet());
            }
            for (boolean verify : new boolean[] {true, false}) {
                show("  stream", () -> {
                    JarInputStream in = verify ? new JarInputStream(new ByteArrayInputStream(bytes)) : new JarInputStream(new ByteArrayInputStream(bytes), false);
                    StringBuilder out = new StringBuilder().append(in.getManifest() == null ? null : in.getManifest().getMainAttributes().entrySet());
                    for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                        JarEntry it = (JarEntry) entry;
                        out.append(' ').append(it).append(' ').append(it.getClass().getSimpleName()).append(' ').append(it.getAttributes() == null ? null : it.getAttributes().entrySet()).append(' ').append(line(new String(in.readAllBytes())));
                    }
                    return out.append(' ').append(in.getNextJarEntry());
                });
            }
        }
        byte[] bytes = zip("META-INF/MANIFEST.MF", "A: b\n\nName: k\nX: y\n", "k", "abc", "META-INF/z", "d");
        JarInputStream in = new JarInputStream(new ByteArrayInputStream(bytes));
        System.out.println(in.read(new byte[2]) + " " + in.available() + " " + in.getNextJarEntry() + " " + in.read(new byte[2], 0, 2) + " " + in.read() + " " + in.read() + " " + in.available() + " " + in.getNextEntry() + " " + in.getNextEntry() + " " + in.getNextEntry());
        in.close();
        show("closed", in::getNextEntry);
        JarInputStream early = new JarInputStream(new ByteArrayInputStream(bytes));
        early.close();
        show("closed before", early::getNextEntry);
        show("closed before", early::getNextEntry);
    }

    private static void rest() throws IOException {
        Files.write(path, zip("META-INF/MANIFEST.MF", "Multi-Release: true\n", "a", "1"));
        show("null", () -> new JarFile((String) null));
        show("null", () -> new JarFile((File) null));
        show("no version", () -> new JarFile(path.toFile(), true, JarFile.OPEN_READ, null));
        show("no file", () -> new JarFile("/none", false));
        show("mode", () -> new JarFile(path.toFile(), true, 9));
        JarFile file = new JarFile(path.toFile(), false);
        show("getName", () -> file.getName().equals(path.toString()));
        show("null entry", () -> file.getEntry(null));
        show("null entry", () -> file.getJarEntry(null));
        show("null stream", () -> file.getInputStream(null));
        show("no stream", () -> file.getInputStream(new ZipEntry("q")));
        show("stream", () -> file.getInputStream(new ZipEntry("a")).read());
        file.close();
        show("closed", file::getManifest);
        show("closed", () -> file.getEntry("a"));
        show("closed", file::entries);
        show("closed", file::stream);
        show("closed", file::versionedStream);
        show("closed", file::isMultiRelease);
        show("closed", () -> file.getInputStream(new ZipEntry("a")));
        JarFile other = new JarFile(path.toFile());
        System.out.println(other.isMultiRelease() + " " + other.getManifest().getMainAttributes().entrySet());
        other.close();
        System.out.println(other.isMultiRelease() + " " + other.getManifest().getMainAttributes().entrySet());
        show("closed", () -> other.getEntry("a"));

        show("entry", () -> new JarEntry((String) null));
        show("entry", () -> new JarEntry((ZipEntry) null));
        show("entry", () -> new JarEntry((JarEntry) null));
        show("entry", () -> new JarEntry("k").getAttributes() + new JarEntry("k").getRealName());
        show("in", () -> new JarInputStream(null));
        show("in", () -> new JarInputStream(new ByteArrayInputStream(new byte[0])).getManifest());
        show("out", () -> new JarOutputStream(null));
        show("out", () -> new JarOutputStream(new ByteArrayOutputStream(), null));
        show("out", () -> {
            new JarOutputStream(new ByteArrayOutputStream()).putNextEntry(null);
            return 0;
        });
        for (byte[] extra : new byte[][] {null, {}, {1, 2, 0, 0}, {-2, -54, 0, 0}, {1, 2, 1, 0, 9, -2, -54, 0, 0}, {1, 2, 9, 0}, {1, 2, 3}}) {
            show("mark " + Arrays.toString(extra), () -> {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                JarOutputStream out = new JarOutputStream(bytes);
                for (String name : new String[] {"f", "g"}) {
                    ZipEntry entry = new ZipEntry(name);
                    if (extra != null) entry.setExtra(extra);
                    out.putNextEntry(entry);
                }
                out.close();
                JarInputStream in = new JarInputStream(new ByteArrayInputStream(bytes.toByteArray()));
                return Arrays.toString(in.getNextEntry().getExtra()) + Arrays.toString(in.getNextEntry().getExtra());
            });
        }
        System.out.println(new JarException() + " " + new JarException("m"));
        // Without a manifest nothing says that these are signatures.
        byte[] signed = zip("META-INF/A.SF", "1", "META-INF/A.RSA", "2", "k", "3");
        Files.write(path, signed);
        try (JarFile it = new JarFile(path.toFile())) {
            System.out.println(text(it, it.getJarEntry("k")));
        }
        byte[] both = zip("META-INF/MANIFEST.MF", "A: b\n", "META-INF/A.SF", "1", "k", "3");
        Files.write(path, both);
        try (JarFile it = new JarFile(path.toFile(), false)) {
            System.out.println(text(it, it.getJarEntry("k")) + " " + it.getManifest().getMainAttributes().entrySet());
        }
        JarInputStream in = new JarInputStream(new ByteArrayInputStream(both), false);
        System.out.println(in.getNextEntry() + " " + in.getNextEntry());
    }

    public static void main(String[] args) throws IOException {
        path = Files.createTempDirectory("jar-files").resolve("a.jar");
        try {
            versions();
            says();
            manifests();
            rest();
        } finally {
            Files.deleteIfExists(path);
            Files.delete(path.getParent());
        }
    }
}
