package java.lang.invoke;

import java.lang.reflect.Linked;

/** A handle that does something with others, or with none. */
final class Adapter extends MethodHandle {
    interface Code {
        Object run(Object[] args) throws Throwable;
    }

    private final Code code;
    /** What Java calls a member, or null. */
    private final String member;

    Adapter(MethodType type, Code code) {
        this(type, code, null);
    }

    Adapter(MethodType type, Code code, String member) {
        super(type);
        this.code = code;
        this.member = member;
    }

    @Override
    Object call(Object[] args) throws Throwable {
        return code.run(args);
    }

    @Override
    Direct direct() {
        if (member != null) throw Linked.stop("MethodHandles.Lookup.revealDirect of " + member);
        return null;
    }
}
