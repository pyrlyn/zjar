import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes a subclass that overrides a final method of Throwable. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        cw.visit(V17, ACC_PUBLIC | ACC_SUPER, "com/example/Ops", null, "java/lang/RuntimeException", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "addSuppressed", "(Ljava/lang/Throwable;)V", null, null);
        m.visitCode();
        m.visitInsn(RETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", "()I", null, null);
        m.visitCode();
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com/example/Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
