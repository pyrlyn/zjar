import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.ModuleVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes the modules of cases.txt, which says how. Each package has a class
 * Named with a method that gives the names of the package and the module.
 */
public final class Make implements Opcodes {
    public static void main(String[] args) throws IOException {
        for (String line : Files.readAllLines(Path.of(args[0]))) {
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split("\\|");
            Path out = Path.of(args[1], parts[0]);
            for (String module : parts[2].split(";")) new Make(module.strip()).write(out);
        }
    }

    private final String place, file, name, version;
    private final Map<String, List<String>> has = new TreeMap<>();
    private final Map<String, byte[]> files = new TreeMap<>();

    private Make(String text) {
        String[] words = text.split(" +");
        int colon = words[0].indexOf(':');
        place = colon < 0 ? "mods" : words[0].substring(0, colon);
        String[] id = words[0].substring(colon + 1).split("@");
        name = id[0];
        version = id.length == 1 ? null : id[1];
        file = version == null ? name : name + "-" + version;
        for (int i = 1; i < words.length; i++) {
            int equals = words[i].indexOf('=');
            has.put(words[i].substring(0, equals), List.of(words[i].substring(equals + 1).split(",")));
        }
    }

    private List<String> all(String what) {
        return has.getOrDefault(what, List.of());
    }

    private void write(Path out) throws IOException {
        List<String> packages = has.getOrDefault("has", List.of(name));
        for (String each : packages) files.put(path(each) + "Named.class", named(each));
        if (name.equals("app")) files.put(path(packages.get(0)) + "Main.class", mainClass(path(packages.get(0)) + "Main"));
        for (String each : all("file")) files.put(each, new byte[0]);
        for (String each : all("service")) files.put("META-INF/services/" + each.split(":")[0], each.split(":")[1].replace('+', '\n').getBytes());
        StringBuilder manifest = new StringBuilder("Manifest-Version: 1.0\r\n");
        for (String each : all("manifest")) manifest.append(each.replace("=", ": ")).append("\r\n");
        files.put("META-INF/MANIFEST.MF", manifest.toString().getBytes());
        boolean automatic = place.startsWith("auto") || place.startsWith("path");
        if (!automatic) files.put(has.containsKey("info") ? all("info").get(0) : "module-info.class", descriptor());
        Path place = out.resolve(name.equals("app") ? "." : this.place.replace("auto", "mods"));
        Files.createDirectories(place);
        if (this.place.equals("open")) {
            for (Map.Entry<String, byte[]> each : files.entrySet()) {
                Path to = place.resolve(name).resolve(each.getKey());
                Files.createDirectories(to.getParent());
                Files.write(to, each.getValue());
            }
        } else Files.write(place.resolve((has.containsKey("jar") ? all("jar").get(0) : name.equals("app") ? "app" : file) + ".jar"), jar());
    }

    private static String path(String name) {
        return name.isEmpty() ? "" : name.replace('.', '/') + "/";
    }

    private byte[] jar() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.setMethod(ZipOutputStream.STORED);
            for (Map.Entry<String, byte[]> each : files.entrySet()) {
                ZipEntry entry = new ZipEntry(each.getKey());
                CRC32 crc = new CRC32();
                crc.update(each.getValue());
                entry.setSize(each.getValue().length);
                entry.setCrc(crc.getValue());
                entry.setTime(1577836800000L);
                zip.putNextEntry(entry);
                zip.write(each.getValue());
            }
        }
        return bytes.toByteArray();
    }

    private int flags(String what) {
        int flags = 0;
        for (String each : all("flags")) if (each.startsWith(what + ":")) flags |= Integer.decode(each.substring(what.length() + 1));
        return flags;
    }

    private byte[] descriptor() {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(has.containsKey("major") ? Integer.parseInt(all("major").get(0)) : V17, ACC_MODULE | flags("class"), "module-info", null, null, null);
        ModuleVisitor module = writer.visitModule(name, flags("module"), version);
        for (String each : all("main")) module.visitMainClass(each.replace('.', '/'));
        for (String each : all("packages")) module.visitPackage(each.replace('.', '/'));
        if (!all("requires").contains("java.base") && !has.containsKey("rootless")) module.visitRequire("java.base", ACC_MANDATED, null);
        for (String each : all("requires")) {
            String[] parts = each.split(":");
            int access = 0;
            for (int i = 0; i < parts.length - 1; i++) access |= switch (parts[i]) {
                case "transitive" -> ACC_TRANSITIVE;
                case "static" -> ACC_STATIC_PHASE;
                default -> Integer.decode(parts[i]);
            };
            module.visitRequire(parts[parts.length - 1], access, null);
        }
        for (String each : all("exports")) module.visitExport(each.split(":")[0].replace('.', '/'), 0, to(each));
        for (String each : all("opens")) module.visitOpen(each.split(":")[0].replace('.', '/'), 0, to(each));
        for (String each : all("uses")) module.visitUse(each.replace('.', '/'));
        for (String each : all("provides")) module.visitProvide(each.split(":")[0].replace('.', '/'), slashes(each));
        module.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String[] to(String each) {
        return each.contains(":") ? each.split(":")[1].split("\\+") : null;
    }

    private static String[] slashes(String each) {
        List<String> names = new ArrayList<>();
        for (String one : each.split(":")[1].split("\\+")) names.add(one.replace('.', '/'));
        return names.toArray(String[]::new);
    }

    private byte[] named(String owner) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(V17, (all("hides").contains(owner) ? 0 : ACC_PUBLIC) | ACC_SUPER, path(owner) + "Named", null, "java/lang/Object", null);
        constructor(writer, "java/lang/Object");
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC | ACC_STATIC, "name", "()Ljava/lang/String;", null, null);
        method.visitCode();
        if (has.containsKey("passes")) method.visitMethodInsn(INVOKESTATIC, path(all("passes").get(0)) + "Named", "name", "()Ljava/lang/String;", false);
        else method.visitLdcInsn(owner + " in " + name);
        method.visitInsn(ARETURN);
        method.visitMaxs(1, 0);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static void constructor(ClassWriter writer, String above) {
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        method.visitCode();
        method.visitVarInsn(ALOAD, 0);
        method.visitMethodInsn(INVOKESPECIAL, above, "<init>", "()V", false);
        method.visitInsn(RETURN);
        method.visitMaxs(1, 1);
        method.visitEnd();
    }

    /** Calls the method of each class that `calls` names, and extends the class of `extends`. */
    private byte[] mainClass(String own) {
        String above = has.containsKey("extends") ? path(all("extends").get(0)) + "Named" : "java/lang/Object";
        ClassWriter writer = new ClassWriter(0);
        writer.visit(V17, ACC_PUBLIC | ACC_SUPER, own, null, above, null);
        constructor(writer, above);
        MethodVisitor method = writer.visitMethod(ACC_PUBLIC | ACC_STATIC, "main", "([Ljava/lang/String;)V", null, null);
        method.visitCode();
        for (String each : all("calls")) {
            method.visitFieldInsn(GETSTATIC, "java/lang/System", "out", "Ljava/io/PrintStream;");
            method.visitMethodInsn(INVOKESTATIC, path(each) + "Named", "name", "()Ljava/lang/String;", false);
            method.visitMethodInsn(INVOKEVIRTUAL, "java/io/PrintStream", "println", "(Ljava/lang/String;)V", false);
        }
        method.visitInsn(RETURN);
        method.visitMaxs(2, 1);
        method.visitEnd();
        writer.visitEnd();
        return writer.toByteArray();
    }
}
