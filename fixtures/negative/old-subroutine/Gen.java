import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Label;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** A subroutine has one `ret`. Java refuses this one, which has two. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V1_4, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", "(I)Ljava/lang/Object;", null, null);
        m.visitCode();
        Label body = new Label(), other = new Label();
        m.visitJumpInsn(JSR, body);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ARETURN);
        m.visitLabel(body);
        m.visitVarInsn(ASTORE, 1);
        m.visitVarInsn(ILOAD, 0);
        m.visitJumpInsn(IFEQ, other);
        m.visitVarInsn(RET, 1);
        m.visitLabel(other);
        m.visitVarInsn(RET, 1);
        m.visitMaxs(2, 2);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
