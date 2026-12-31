import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Paths meet with different depths of the stack, which no type can stand for. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V1_6, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", "(I)Ljava/lang/Object;", null, null);
        m.visitCode();
        Label end = new Label();
        m.visitInsn(ACONST_NULL);
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(IFEQ, end);
        m.visitInsn(ACONST_NULL);
        m.visitLabel(end);
        m.visitInsn(ARETURN);
        m.visitMaxs(2, 2);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
