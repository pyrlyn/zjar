import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes com/example/Ops.class, a subclass of Middle, and three subclasses
 * of Top. javac for Java 17 uses `invokespecial` only for `super`, with the
 * direct superclass, and refuses a private, static or less visible method
 * where the superclass has a public one.
 */
public final class Gen implements Opcodes {
    private static final String OPS = "com/example/Ops";

    public static void main(String[] args) throws Exception {
        // Neither of its methods overrides the one in Top (JVMS 5.4.5, 5.4.6).
        ClassWriter hiding = open("com/example/Hiding", "com/example/Top");
        constant(hiding, ACC_PRIVATE, "name", 11);
        constant(hiding, ACC_PUBLIC | ACC_STATIC, "size", 12);
        write(args[0], "com/example/Hiding", hiding);

        // Strong overrides the method in Top, but not the one in between, which
        // only its own package can see.
        ClassWriter weak = open("com/other/Weak", "com/example/Top");
        constant(weak, 0, "name", 13);
        write(args[0], "com/other/Weak", weak);
        ClassWriter strong = open("com/example/Strong", "com/other/Weak");
        constant(strong, ACC_PUBLIC, "name", 14);
        write(args[0], "com/example/Strong", strong);

        ClassWriter cw = open(OPS, "com/example/Middle");
        constant(cw, ACC_PRIVATE, "secret", 5);
        constant(cw, ACC_PUBLIC, "name", 6);
        // A private method of this class.
        call(cw, "own", OPS, "secret");
        // A public one of this class, also for an object of a subclass that overrides it.
        call(cw, "exact", OPS, "name");
        // Names Top, but the search starts at the direct superclass (JVMS 6.5).
        call(cw, "above", "com/example/Top", "name");
        // Inherited: the direct superclass does not declare it.
        call(cw, "inherited", "com/example/Middle", "size");
        call(cw, "ownInherited", OPS, "size");
        write(args[0], OPS, cw);
    }

    private static ClassWriter open(String name, String above) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, above, null);
        MethodVisitor init = cw.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, above, "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        return cw;
    }

    private static void write(String directory, String name, ClassWriter cw) throws Exception {
        cw.visitEnd();
        Path out = Path.of(directory, name + ".class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static void constant(ClassWriter cw, int access, String name, int value) {
        MethodVisitor m = cw.visitMethod(access, name, "()I", null, null);
        m.visitCode();
        m.visitIntInsn(BIPUSH, value);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
    }

    private static void call(ClassWriter cw, String method, String owner, String name) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC, method, "()I", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, owner, name, "()I", false);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        // The same for an object that may be null.
        m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, method, "(L" + OPS + ";)I", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, owner, name, "()I", false);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
    }
}
