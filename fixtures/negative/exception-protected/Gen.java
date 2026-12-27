import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import static jdk.internal.org.objectweb.asm.Opcodes.*;

/** `Ops` calls a protected constructor of a class that it does not extend. */
public class Gen {
    public static void main(String[] args) throws Exception {
        ClassWriter w = new ClassWriter(0);
        w.visit(V17, ACC_PUBLIC | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, "call", "()V", null, null);
        m.visitCode();
        m.visitTypeInsn(NEW, "java/lang/RuntimeException");
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ACONST_NULL);
        m.visitInsn(ICONST_0);
        m.visitInsn(ICONST_0);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/RuntimeException", "<init>", "(Ljava/lang/String;Ljava/lang/Throwable;ZZ)V", false);
        m.visitInsn(RETURN);
        m.visitMaxs(5, 0);
        m.visitEnd();
        w.visitEnd();
        Path out = Path.of(args[0], "com/example/Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, w.toByteArray());
    }
}
