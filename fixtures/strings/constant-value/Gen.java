import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/** Writes com/example/Ops.class with ConstantValue attributes (JVMS 4.7.2) and an ldc_w of a string. */
public final class Gen implements Opcodes {
    static MethodVisitor method(ClassWriter cw, String name) {
        MethodVisitor m = cw.visitMethod(ACC_STATIC, name, "()Ljava/lang/String;", null, null);
        m.visitCode();
        return m;
    }

    static void end(MethodVisitor m) {
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
    }

    public static void main(String[] args) throws Exception {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Ops", null, "java/lang/Object", null);
        for (int i = 0; i < 300; i++) cw.newConst(1000 + i);
        cw.visitField(ACC_STATIC | ACC_FINAL, "GREETING", "Ljava/lang/String;", null, "Gr\u00fc\u00dfe\0").visitEnd();
        // Without final the field starts with the constant all the same.
        cw.visitField(ACC_STATIC, "plain", "Ljava/lang/String;", null, "plain").visitEnd();
        MethodVisitor m = method(cw, "get");
        m.visitFieldInsn(GETSTATIC, "com/example/Ops", "GREETING", "Ljava/lang/String;");
        end(m);
        m = method(cw, "name");
        m.visitLdcInsn("Gr\u00fc\u00dfe\0");
        end(m);
        m = method(cw, "plain");
        m.visitFieldInsn(GETSTATIC, "com/example/Ops", "plain", "Ljava/lang/String;");
        end(m);
        cw.visitEnd();
        Path out = Path.of(args[0], "com", "example", "Ops.class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }
}
