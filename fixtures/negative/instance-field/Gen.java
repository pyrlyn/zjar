import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class, which javac would refuse. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        cw.visitField(0, "own", "I", null, null).visitEnd();
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "get", "()I", null, null);
        m.visitCode();
        m.visitFieldInsn(GETSTATIC, "com/example/Ops", "own", "I");
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
