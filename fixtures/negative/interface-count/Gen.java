import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class and changes the count of its `invokeinterface` from 1 to 2. */
public final class Gen implements Opcodes {
    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "call", "(Lcom/example/Main$Source;)I", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKEINTERFACE, "com/example/Main$Source", "next", "()I", true);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        cw.visitEnd();
        byte[] bytes = cw.toByteArray();
        for (int i = 0; i + 5 < bytes.length; i++) {
            if ((bytes[i] & 0xff) == INVOKEINTERFACE && bytes[i + 3] == 1 && bytes[i + 4] == 0 && (bytes[i + 5] & 0xff) == IRETURN) {
                bytes[i + 3] = 2;
            }
        }
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, bytes);
    }
}
