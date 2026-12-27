import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;

/** Writes a method reference whose types name a class that is not there. Java loads it to make the object. */
public final class Gen implements Opcodes {
    static final Handle FACTORY = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
            false);

    public static void main(String[] args) throws Exception {
        String name = "com/example/Cases";
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_SUPER, name, null, "java/lang/Object", null);
        MethodVisitor m = cw.visitMethod(ACC_STATIC, "show", "()Ljava/util/function/Consumer;", null, null);
        m.visitCode();
        m.visitInvokeDynamicInsn("accept", "()Ljava/util/function/Consumer;", FACTORY, Type.getMethodType("(Ljava/lang/Object;)V"),
                new Handle(H_INVOKESTATIC, "com/example/Main", "show", "(Ljava/lang/Object;)V", false), Type.getMethodType("(Lcom/example/Gone;)V"));
        m.visitInsn(ARETURN);
        m.visitMaxs(1, 0);
        m.visitEnd();
        cw.visitEnd();
        Path file = Path.of(args[0], name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }
}
