import java.nio.file.Files;
import java.nio.file.Path;
import jdk.internal.org.objectweb.asm.ClassWriter;
import jdk.internal.org.objectweb.asm.MethodVisitor;
import jdk.internal.org.objectweb.asm.Opcodes;

/**
 * Writes classes whose interface methods javac would refuse: a class has a
 * private, static or less visible method where its interface has a public one,
 * or `super` takes the default method of a superclass's interface.
 */
public final class Gen implements Opcodes {
    private static final String TOP = "com/example/Top";
    private static final String OBJECT = "java/lang/Object";
    private static final int INTERFACE = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;

    public static void main(String[] args) throws Exception {
        // Neither selects anything for the method in Top (JVMS 5.4.6).
        ClassWriter hidden = open("Hidden", OBJECT, TOP);
        constant(hidden, ACC_PRIVATE, "name", 11);
        constant(hidden, ACC_PUBLIC | ACC_STATIC, "size", 12);
        write(args[0], "Hidden", hidden);

        // The search goes on above the private method.
        ClassWriter upper = open("Upper", OBJECT);
        constant(upper, ACC_PUBLIC, "name", 13);
        write(args[0], "Upper", upper);
        ClassWriter middle = open("Middle", "com/example/Upper");
        constant(middle, ACC_PRIVATE, "name", 14);
        write(args[0], "Middle", middle);
        write(args[0], "Skip", open("Skip", "com/example/Middle", TOP));

        // Private and static methods of an interface do not count as more specific.
        ClassWriter sub = interfaceClass("Sub", TOP);
        constant(sub, ACC_PRIVATE, "name", 15);
        constant(sub, ACC_PUBLIC | ACC_STATIC, "size", 16);
        write(args[0], "Sub", sub);
        write(args[0], "OfSub", open("OfSub", OBJECT, "com/example/Sub"));

        // The abstract method of an unrelated interface does not hide the default.
        ClassWriter bare = interfaceClass("Bare");
        abstractMethod(bare, "name");
        write(args[0], "Bare", bare);
        write(args[0], "Mixed", open("Mixed", OBJECT, "com/example/Bare", TOP));

        // Of a chain of interfaces the lowest one counts, in any order of the list.
        ClassWriter low = interfaceClass("Low", TOP);
        constant(low, ACC_PUBLIC, "name", 17);
        write(args[0], "Low", low);
        write(args[0], "Chain", open("Chain", OBJECT, TOP, "com/example/Low"));

        // `super` of a class that has the method from its interface, although the
        // caller's own interface has a more specific one (JVMS 6.5).
        write(args[0], "Above", open("Above", OBJECT, TOP));
        ClassWriter ops = open("Ops", "com/example/Above", "com/example/Low");
        special(ops, "above", "com/example/Above", "name", false);
        special(ops, "direct", "com/example/Low", "name", true);
        special(ops, "inherited", "com/example/Low", "size", true);
        special(ops, "own", "com/example/Ops", "name", false);
        write(args[0], "Ops", ops);
    }

    private static ClassWriter interfaceClass(String name, String... above) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, INTERFACE, "com/example/" + name, null, OBJECT, above);
        return cw;
    }

    private static ClassWriter open(String name, String above, String... interfaces) {
        ClassWriter cw = new ClassWriter(0);
        cw.visit(V17, ACC_PUBLIC | ACC_SUPER, "com/example/" + name, null, above, interfaces);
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
        Path out = Path.of(directory, "com", "example", name + ".class");
        Files.createDirectories(out.getParent());
        Files.write(out, cw.toByteArray());
    }

    private static void abstractMethod(ClassWriter cw, String name) {
        cw.visitMethod(ACC_PUBLIC | ACC_ABSTRACT, name, "()I", null, null).visitEnd();
    }

    private static void constant(ClassWriter cw, int access, String name, int value) {
        MethodVisitor m = cw.visitMethod(access, name, "()I", null, null);
        m.visitCode();
        m.visitIntInsn(BIPUSH, value);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
    }

    private static void special(ClassWriter cw, String method, String owner, String name, boolean isInterface) {
        MethodVisitor m = cw.visitMethod(ACC_PUBLIC | ACC_STATIC, method, "(Lcom/example/Ops;)I", null, null);
        m.visitCode();
        m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(INVOKESPECIAL, owner, name, "()I", isInterface);
        m.visitInsn(IRETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
    }
}
