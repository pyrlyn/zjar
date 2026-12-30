import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import jdk.internal.org.objectweb.asm.ClassReader;
import jdk.internal.org.objectweb.asm.ClassVisitor;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Makes the class files in a directory those of an older Java, for which javac
 * 17 does not compile: `Older.java DIRECTORY VERSION`, such as 50 for Java 6.
 * They lose the types for the verifier, which only newer ones must have.
 */
public class Older {
    public static void main(String[] args) throws IOException {
        int version = Integer.parseInt(args[1]);
        List<Path> files;
        try (Stream<Path> all = Files.walk(Path.of(args[0]))) {
            files = all.filter(p -> p.toString().endsWith(".class")).collect(Collectors.toList());
        }
        for (Path file : files) {
            ClassReader in = new ClassReader(Files.readAllBytes(file));
            // Gen.java has made that one.
            if (in.readUnsignedShort(6) <= version) continue;
            ClassWriter out = new ClassWriter(0);
            in.accept(new ClassVisitor(Opcodes.ASM8, out) {
                @Override
                public void visit(int newer, int access, String name, String signature, String superName, String[] interfaces) {
                    super.visit(version, access, name, signature, superName, interfaces);
                }
            }, ClassReader.SKIP_FRAMES);
            Files.write(file, out.toByteArray());
        }
    }
}
