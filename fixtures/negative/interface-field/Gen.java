import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class, for which javac would want a cast. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "put", "()V", null, null);
        m.visitCode();
        m.visitTypeInsn(NEW, "java/lang/Object");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
        m.visitFieldInsn(PUTSTATIC, "com/example/Main", "shape", "Lcom/example/Main$Shape;");
        m.visitInsn(RETURN);
        m.visitMaxs(2, 0);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
