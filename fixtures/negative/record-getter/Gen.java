import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;

/** Writes a record whose methods ask a method for the component. Java takes that; javac never writes it. */
public final class Gen implements Opcodes {
    static final Handle BOOTSTRAP = new Handle(H_INVOKESTATIC, "java/lang/runtime/ObjectMethods", "bootstrap",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/TypeDescriptor;Ljava/lang/Class;"
                    + "Ljava/lang/String;[Ljava/lang/invoke/MethodHandle;)Ljava/lang/Object;",
            false);

    static void ask(ClassWriter cw, String owner, String name, String result, Object... arguments) {
        boolean two = name.equals("equals");
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_FINAL, name, (two ? "(Ljava/lang/Object;)" : "()") + result, null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        if (two) m.visitVarInsn(ALOAD, 1);
        m.visitInvokeDynamicInsn(name, "(L" + owner + (two ? ";Ljava/lang/Object;)" : ";)") + result, BOOTSTRAP, arguments);
        m.visitInsn(result.equals("Ljava/lang/String;") ? ARETURN : IRETURN);
        m.visitMaxs(2, two ? 2 : 1);
        m.visitEnd();
    }

    static ClassWriter record(String owner, int flags) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, flags | ACC_SUPER, owner, null, "java/lang/Record", null);
        cw.visitField(ACC_PRIVATE | ACC_FINAL, "x", "I", null, null);
        cw.visitField(ACC_PRIVATE | ACC_FINAL, "y", "I", null, null);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "<init>", "(II)V", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, "java/lang/Record", "<init>", "()V", false);
        for (int i = 1; i <= 2; i++) {
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ILOAD, i);
            m.visitFieldInsn(PUTFIELD, owner, i == 1 ? "x" : "y", "I");
        }
        m.visitInsn(RETURN);
        m.visitMaxs(2, 3);
        m.visitEnd();
        return cw;
    }

    static void save(ClassWriter cw, Path out, String name) throws Exception {
        cw.visitEnd();
        Path file = out.resolve(name + ".class");
        Files.createDirectories(file.getParent());
        Files.write(file, cw.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        String ops = "com/example/Ops";
        ClassWriter cw = record(ops, ACC_PUBLIC | ACC_FINAL);
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC, "x", "()I", null, null);
        m.visitCode();
        m.visitInsn(ICONST_1);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        Object[] arguments = {Type.getObjectType(ops), "x", new Handle(H_INVOKEVIRTUAL, ops, "x", "()I", false)};
        ask(cw, ops, "toString", "Ljava/lang/String;", arguments);
        ask(cw, ops, "hashCode", "I", arguments);
        ask(cw, ops, "equals", "Z", arguments);
        save(cw, Path.of(args[0]), ops);
    }
}
