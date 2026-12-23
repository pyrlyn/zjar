import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;

/** Writes a method reference for an abstract class. Java makes only objects of interfaces from them. */
public final class Gen implements Opcodes {
    static final Handle FACTORY = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
            false);

    public static void main(String[] args) throws Exception {
        String name = "com/example/Cases";
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_SUPER, name, null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "show", "()Lcom/example/Main$Task;", null, null);
        m.visitCode();
        m.visitInvokeDynamicInsn("run", "()Lcom/example/Main$Task;", FACTORY, Type.getMethodType("()V"),
                new Handle(H_INVOKESTATIC, "com/example/Main", "show", "()V", false), Type.getMethodType("()V"));
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
        cw.visitEnd();
        Path file = Path.of(args[0], name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }
}
