import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class, which asks whether a new string is null before the constructor ran. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "isNull", "()I", null, null);
        m.visitCode();
        Label yes = new Label();
        m.visitTypeInsn(NEW, "java/lang/String");
        m.visitJumpInsn(IFNULL, yes);
        m.visitInsn(ICONST_0);
        m.visitInsn(IRETURN);
        m.visitLabel(yes);
        m.visitFrame(F_SAME, 0, null, 0, null);
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
