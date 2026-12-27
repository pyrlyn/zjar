package com.example;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.jar.Attributes;
import java.util.jar.Manifest;

/** Reads and writes manifests, right and wrong ones. */
public final class Main {
    private interface Call {
        Object run() throws Exception;
    }

    private static void show(String what, Call call) {
        try {
            System.out.println(what + ": " + call.run());
        } catch (Exception e) {
            System.out.println(what + " throws " + e);
        }
    }

    /** Long texts only with their length. */
    private static String line(String text) {
        String out = text.replace("\r", "\\r").replace("\n", "\\n");
        return out.length() < 400 ? out : out.substring(0, 20) + ".." + out.length() + ".." + out.substring(out.length() - 20);
    }

    private static Manifest read(String text) throws IOException {
        return new Manifest(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static String write(Manifest manifest) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        manifest.write(out);
        return out.toString(StandardCharsets.UTF_8);
    }

    private static String all(Manifest manifest) {
        StringBuilder out = new StringBuilder().append(manifest.getMainAttributes().entrySet());
        for (Map.Entry<String, Attributes> each : new TreeMap<>(manifest.getEntries()).entrySet()) out.append(" [").append(each.getKey()).append("]=").append(each.getValue().entrySet());
        return line(out.toString()) + " " + manifest.hashCode();
    }

    private static void reads() {
        String[] texts = {
            "", "\n", "a: b", "a: b\n", "Manifest-Version: 1.0\r\nA: b\r\n\r\nName: x\r\nB: c\r\n\r\n", "A: b\rB: c\r\r", "A: b\n c\n  d\nB:e\n", "A:b\n", "A : b\n", "A\n", ":\n", "A:\n", "A:", ": b\n",
            " a: b\n", "A: b\n\n c: d\n", "A: b\n\n\n\nName: x\nB: c\nName: y\n", "A: b\n\nB: c\n", "A: b\n\nName: x\n y\nB: c\n\nName: x y\nC: d\n", "A: b\n\nName: xy\nB: 1\n\nName: xy\nC: 3\n", "A: b\nname: x\nB: c\n",
            "A: b\n\nname: x\nB: c\n", "A: b\n\nNAME:x\n", "A: b\n\nName:\n", "A: b\n\nName: \nB: c\n", "A: \nB: \n \n", "A: b \nB:  c\n", "\u00e9: b\n", "A: \u00e9\u20ac\n", "a_b-1: c\n", "a.b: c\n", "a b: c\n", "A: b\r\n\r\n\u001a",
            "A: b\u0000c\n", "a: b\n c", "A: b\nxx", "A: b\n\nName: x\nB", "A: b\n\nName: x\n y", "A: b\n\nName: x\n: c\n", "A: b\n\nName: x\n B: c\n", "Name: x\nA: b\n", "\nName: " + "x".repeat(100) + "\n " + "y".repeat(100) + "\nK: v\n", "A: b\n\n\n\n",
            "A: b\n\nName:x\n", "A: b\n\nName: x\n\nB: c\n", "A:  b\n \n  \nC: d\n", "A: b\n\nName: x\n \n y\n", "A: b\n\nName: q\n\nName: r\n", "A: \u00e9" + "\n \u00e9\n", "\n\n\nName: a\n\n\n\nName: b\n",
            "A: " + "x".repeat(507) + "\r\nB: c\n", "A: " + "x".repeat(508) + "\r\nB: c\n", "A: " + "x".repeat(508) + "\nB: c\n", "A: " + "x".repeat(509) + "\nB: c\n", "A: " + "x".repeat(509) + "\r\nB: c\n", "A: " + "x".repeat(509), "A: " + "x".repeat(508),
            "x".repeat(71) + ": b\n", "A: b\n" + "\n".repeat(20000) + "Name: x\nB: c\n"};
        for (String text : texts) show(line(text), () -> all(read(text)));
        // A character in two lines.
        byte[] cut = {'A', ':', ' ', (byte) 0xc3, '\n', ' ', (byte) 0xa9, '\n'};
        show("cut", () -> all(new Manifest(new ByteArrayInputStream(cut))));

        // `Name` only after an empty line: Java warns about a name that comes twice.
        Random random = new Random(5);
        for (int i = 0; i < 1500; i++) {
            StringBuilder text = new StringBuilder();
            for (int left = random.nextInt(12), names = 0; left > 0; left--) {
                switch (random.nextInt(8)) {
                    case 0, 1, 2 -> text.append((char) ('A' + names++)).append(": v");
                    case 3 -> text.append(" more");
                    case 4 -> text.append(text.toString().endsWith("\n\n") ? "Name: n" : "K" + names + ": n").append(names++);
                    case 5 -> text.append("");
                    case 6 -> text.append(random.nextInt(4) == 0 ? "wrong" : "");
                    default -> text.append((char) ('a' + names++)).append(": \u20ac ").append("z".repeat(random.nextInt(200)));
                }
                text.append(random.nextInt(20) == 0 ? "" : random.nextInt(3) == 0 ? "\r\n" : random.nextInt(9) == 0 ? "\r" : "\n");
            }
            show(line(text.toString()), () -> {
                Manifest manifest = read(text.toString());
                String written = write(manifest);
                return all(manifest) + " " + line(written) + " " + read(written).equals(manifest);
            });
        }
    }

    private static void writes() throws IOException {
        for (int size : new int[] {0, 1, 66, 67, 68, 69, 70, 71, 72, 73, 139, 140, 141, 142, 143, 1000}) {
            Manifest manifest = new Manifest();
            manifest.getMainAttributes().putValue("Manifest-Version", "1.0");
            manifest.getMainAttributes().putValue("A", "x".repeat(size));
            manifest.getEntries().put("y".repeat(size), new Attributes());
            String text = write(manifest);
            System.out.println(size + " " + line(text) + " " + read(text).equals(manifest));
        }
        Manifest manifest = new Manifest();
        Attributes main = manifest.getMainAttributes();
        main.putValue("B", "1");
        manifest.getEntries().put("e", new Attributes());
        System.out.println(line(write(manifest)));
        main.putValue("signature-version", "2");
        main.putValue("Name", "2");
        main.put(new Attributes.Name("n"), "");
        main.putValue("lines", "a\nb\r\nc");
        System.out.println(line(write(manifest)));
        main.putValue("manifest-version", "3");
        System.out.println(line(write(manifest)));
        main.putValue("null", null);
        System.out.println(line(write(manifest)));
        manifest.getEntries().put("z", null);
        show("null attributes", () -> write(manifest));
        for (int i = 0; i < 40; i++) manifest.getEntries().put("name" + i, new Attributes());
        manifest.getEntries().remove("z");
        System.out.println(line(write(manifest)).length() + " " + manifest.getEntries().keySet());

        show("copy", () -> new Manifest(manifest).equals(manifest) + " " + manifest.clone().equals(manifest) + " " + (manifest.hashCode() == manifest.clone().hashCode()));
        show("of null", () -> new Manifest((Manifest) null));
        show("of null", () -> new Manifest((InputStream) null));
        show("no entry", () -> new Manifest().getAttributes("x"));
        show("equals", () -> new Manifest().equals(null) + " " + new Manifest().hashCode() + " " + new Manifest().equals(new Manifest()));
        show("read twice", () -> {
            Manifest twice = read("A: b\n\nName: x\nB: c\n");
            twice.read(new ByteArrayInputStream("C: d\n\nName: x\nD: e\n".getBytes()));
            String text = all(twice);
            twice.clear();
            return text + " " + all(twice);
        });
    }

    private static void attributes() {
        Attributes all = new Attributes();
        show("a text as a name", () -> all.put("a", "b"));
        show("a number", () -> all.put(new Attributes.Name("a"), 1));
        show("null", () -> all.put(null, null));
        show("null", () -> all.size() + " " + all.hashCode() + " " + all.isEmpty());
        show("remove", () -> all.remove(null));
        show("putValue", () -> all.putValue(null, "x"));
        show("putValue", () -> all.putValue("a b", "x"));
        show("putValue", () -> all.putValue("a", "x"));
        show("putValue", () -> all.putValue("A", "y"));
        show("getValue", () -> all.getValue("A") + all.getValue("zz"));
        show("getValue", () -> all.getValue((String) null));
        show("getValue", () -> all.getValue((Attributes.Name) null));
        show("getValue", () -> all.getValue("a b"));
        show("get", () -> all.get("a") + " " + all.get(new Attributes.Name("A")));
        show("contains", () -> all.containsKey(new Attributes.Name("a")) + " " + all.containsKey("a") + " " + all.containsValue("y"));
        show("putAll", () -> {
            all.putAll(new HashMap<>());
            return 1;
        });
        show("putAll", () -> {
            all.putAll(null);
            return 1;
        });
        show("putAll", () -> {
            Attributes other = new Attributes(3);
            other.putValue("Q", "r");
            all.putAll(other);
            return all.entrySet() + " " + all.keySet() + " " + all.values() + " " + all.hashCode();
        });
        show("equals", () -> all.equals(new Attributes(all)) + " " + all.equals(all.clone()) + " " + all.equals(new HashMap<>(all)) + " " + new HashMap<>(all).equals(all) + " " + all.clone().getClass());
        show("size", () -> new Attributes(-1));
        for (String name : new String[] {"a", "A", "Main-Class", "x".repeat(70), "x".repeat(71), "", "a.b", "a_b", "\u00e9", "\u212a", null}) {
            show("name " + name, () -> {
                Attributes.Name one = new Attributes.Name(name);
                return one + " " + one.hashCode() + " " + one.equals(new Attributes.Name(name.toUpperCase())) + " " + one.equals(name);
            });
        }
        System.out.println(Attributes.Name.MANIFEST_VERSION + " " + Attributes.Name.SIGNATURE_VERSION + " " + Attributes.Name.CONTENT_TYPE + " " + Attributes.Name.CLASS_PATH + " " + Attributes.Name.MAIN_CLASS + " " + Attributes.Name.SEALED);
        System.out.println(Attributes.Name.EXTENSION_LIST + " " + Attributes.Name.EXTENSION_NAME + " " + Attributes.Name.EXTENSION_INSTALLATION + " " + Attributes.Name.IMPLEMENTATION_VENDOR_ID + " " + Attributes.Name.IMPLEMENTATION_URL);
        System.out.println(Attributes.Name.IMPLEMENTATION_TITLE + " " + Attributes.Name.IMPLEMENTATION_VERSION + " " + Attributes.Name.IMPLEMENTATION_VENDOR + " " + Attributes.Name.SPECIFICATION_TITLE + " " + Attributes.Name.SPECIFICATION_VERSION + " " + Attributes.Name.SPECIFICATION_VENDOR + " " + Attributes.Name.MULTI_RELEASE);
    }

    public static void main(String[] args) throws IOException {
        reads();
        writes();
        attributes();
    }
}
