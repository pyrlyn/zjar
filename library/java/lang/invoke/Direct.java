package java.lang.invoke;

import static java.lang.invoke.MethodHandleInfo.*;

import java.lang.constant.MethodHandleDesc;
import java.lang.reflect.Linked;
import java.lang.reflect.Modifier;
import java.util.Optional;

/** A handle of a member. */
final class Direct extends MethodHandle {
    /** One of {@link MethodHandleInfo}. */
    final int kind;
    /** As Java says: a class has the methods of its interfaces that it does not declare. */
    final Class<?> declaring;
    final int modifiers;
    final Linked member;

    Direct(int kind, Class<?> declaring, Linked member, MethodType type) {
        super(type);
        this.kind = kind;
        this.declaring = declaring;
        this.member = member;
        this.modifiers = declaring != member.declaring() && Modifier.isAbstract(member.modifiers()) ? SYNTHETIC | Modifier.VOLATILE | Modifier.PUBLIC : member.modifiers();
    }

    private static final int SYNTHETIC = 0x1000;

    /** The type without what a handle adds to it. */
    static MethodType type(int kind, Linked member) {
        return switch (kind) {
            case REF_getField, REF_getStatic -> MethodType.methodType(member.result());
            case REF_putField, REF_putStatic -> MethodType.methodType(void.class, member.result());
            default -> MethodType.methodType(member.result(), member.parameters());
        };
    }

    private static Object present(Object target) {
        if (target == null) throw new NullPointerException();
        return target;
    }

    private static Object[] rest(Object[] args) {
        Object[] rest = new Object[args.length - 1];
        System.arraycopy(args, 1, rest, 0, rest.length);
        return rest;
    }

    @Override
    Object call(Object[] args) throws Throwable {
        switch (kind) {
            case REF_getField:
                return member.read(present(args[0]));
            case REF_getStatic:
                member.initialize();
                return member.read(null);
            case REF_putField:
                member.write(present(args[0]), args[1]);
                return null;
            case REF_putStatic:
                member.initialize();
                member.write(null, args[0]);
                return null;
            case REF_invokeStatic:
                member.initialize();
                return member.call(null, args, true);
            case REF_newInvokeSpecial:
                if (Modifier.isAbstract(member.declaring().getModifiers())) throw new InstantiationException(member.declaring().getName());
                member.initialize();
                return member.call(null, args, true);
            case REF_invokeSpecial:
                present(args[0]);
                if (Modifier.isAbstract(member.modifiers())) throw new AbstractMethodError("Method " + declaring.getName().replace('.', '/') + "." + member.name() + type(kind, member).toMethodDescriptorString() + " is abstract");
                return member.call(args[0], rest(args), false);
            default:
                return member.call(present(args[0]), rest(args), true);
        }
    }

    @Override
    Direct direct() {
        return this;
    }

    @Override
    public Optional<MethodHandleDesc> describeConstable() {
        throw Linked.stop("MethodHandle.describeConstable");
    }
}
