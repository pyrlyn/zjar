import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes a class that makes a charset. Java throws an IllegalAccessError; javac refuses the source. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_SUPER, "com/example/Hidden", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, "make", "()Ljava/lang/Object;", null, null);
        m.visitCode();
        m.visitTypeInsn(NEW, "sun/nio/cs/UTF_8");
        m.visitInsn(DUP);
        m.visitMethodInsn(INVOKESPECIAL, "sun/nio/cs/UTF_8", "<init>", "()V", false);
        m.visitInsn(ARETURN);
        m.visitMaxs(2, 0);
        m.visitEnd();
        cw.visitEnd();
        Path file = Path.of(args[0], "com/example/Hidden.class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }
}
