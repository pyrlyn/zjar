import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes a class with every mix of a source file and a line, each of which divides by zero in the last one. */
public final class Gen implements Opcodes {
    static void save(Path out, String name, String file, int line, String next) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, name, null, "java/lang/Object", null);
        if (file != null) cw.visitSource(file, null);
        MethodVisitor m = cw.visitMethod(ACC_STATIC | ACC_PUBLIC, "run", "()I", null, null);
        m.visitCode();
        m.visitInsn(ICONST_1);
        m.visitInsn(ICONST_0);
        if (line >= 0) {
            Label here = new Label();
            m.visitLabel(here);
            m.visitLineNumber(line, here);
        }
        if (next == null) m.visitInsn(IDIV);
        else {
            m.visitInsn(POP);
            m.visitInsn(POP);
            m.visitMethodInsn(INVOKESTATIC, next, "run", "()I", false);
        }
        m.visitInsn(IRETURN);
        m.visitMaxs(2, 0);
        m.visitEnd();
        cw.visitEnd();
        Path to = out.resolve(name + ".class");
        Files.createDirectories(to.getParent());
        Files.write(to, cw.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        Path out = Path.of(args[0]);
        save(out, "com/example/Neither", null, -1, "com/example/OnlyFile");
        save(out, "com/example/OnlyFile", "OnlyFile.java", -1, "com/example/OnlyLine");
        save(out, "com/example/OnlyLine", null, 7, "com/example/Zero");
        save(out, "com/example/Zero", "Zero.java", 0, "com/example/Both");
        save(out, "com/example/Both", "Both.java", 7, null);
    }
}
