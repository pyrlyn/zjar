import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.Handle;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;
import jdk.internal.org.objectweb.asm.Type;

/** Writes records that javac never writes: components twice, in another order, or without the Record attribute (JVMS 4.7.30). */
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
        // javac writes the first one like this, except that it has every component once and in order.
        for (String kind : new String[] {"Full", "Bare", "Open"}) {
            String name = "com/example/" + kind;
            ClassWriter cw = record(name, ACC_PUBLIC | (kind.equals("Open") ? 0 : ACC_FINAL));
            if (!kind.equals("Bare")) {
                cw.visitRecordComponent("x", "I", null).visitEnd();
                cw.visitRecordComponent("y", "I", null).visitEnd();
            }
            Handle x = new Handle(H_GETFIELD, name, "x", "I", false);
            Handle y = new Handle(H_GETFIELD, name, "y", "I", false);
            Type type = Type.getObjectType(name);
            ask(cw, name, "toString", "Ljava/lang/String;", type, "second one;x;second one", y, x, y);
            // The names do not count here.
            ask(cw, name, "hashCode", "I", type, "", y, x);
            ask(cw, name, "equals", "Z", type, "a;b;c", y);
            save(cw, Path.of(args[0]), name);
        }
        // The attribute alone makes no record.
        ClassWriter other = new ClassWriter(0);
        other.visit(V17, ACC_PUBLIC | ACC_FINAL | ACC_SUPER, "com/example/Other", null, "java/lang/Object", null);
        other.visitRecordComponent("x", "I", null).visitEnd();
        save(other, Path.of(args[0]), "com/example/Other");
    }
}
