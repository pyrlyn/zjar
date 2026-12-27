package com.example;

import java.io.IOException;
import java.security.AccessController;
import java.security.PrivilegedAction;
import java.security.PrivilegedActionException;
import java.security.PrivilegedExceptionAction;

/** Calls that older code makes. */
@SuppressWarnings({"deprecation", "removal"})
public final class Main {
    /** As in SLF4J. */
    private static final class Callers extends SecurityManager {
        Class<?>[] callers() {
            return getClassContext();
        }
    }

    private Main() {}

    private static void text(byte[] ascii, int hibyte, int offset, int count) {
        try {
            String s = new String(ascii, hibyte, offset, count);
            System.out.print(s.length());
            for (int i = 0; i < s.length(); i++) System.out.print(" " + (int) s.charAt(i));
            System.out.println();
        } catch (RuntimeException e) {
            System.out.println(e);
        }
    }

    private static void privileged(PrivilegedExceptionAction<String> action) {
        try {
            System.out.println(AccessController.doPrivileged(action));
        } catch (PrivilegedActionException e) {
            System.out.println(e + " | " + e.getMessage() + " | " + e.getException() + " | " + (e.getCause() == e.getException()));
        } catch (RuntimeException | Error e) {
            System.out.println("as it is: " + e);
        }
    }

    private static int fill(int depth) {
        if (depth == 0) throw new OutOfMemoryError("no room for " + depth);
        return fill(depth - 1) + 1;
    }

    public static void main(String[] args) {
        byte[] bytes = {65, 0, 127, -128, -1, 66};
        for (int high : new int[] {0, 1, 4, 255, 256, -1, 0x1234}) text(bytes, high, 0, 6);
        text(bytes, 0, 1, 3);
        text(bytes, 0, 6, 0);
        text(bytes, 0, 7, 0);
        text(bytes, 0, -1, 2);
        text(bytes, 0, 2, -1);
        text(bytes, 0, 3, 4);
        text(bytes, 0, 3, Integer.MAX_VALUE);
        text(null, 0, 0, 0);
        System.out.println(new String(new byte[] {'o', 'l', 'd'}, 0) + new String(new byte[0], 5).isEmpty());
        try {
            System.out.println(new String(args.length == 0 ? null : bytes, 0));
        } catch (NullPointerException e) {
            System.out.println(e);
        }

        for (int i : new int[] {0, 1, -1, 0x1234, 0x80, 0xFF00, 255}) System.out.print(Short.reverseBytes((short) i) + " ");
        System.out.println();

        try {
            fill(3);
        } catch (OutOfMemoryError e) {
            System.out.println(e + " " + (e instanceof VirtualMachineError));
        }
        try {
            throw new OutOfMemoryError();
        } catch (VirtualMachineError e) {
            System.out.println(e);
        }

        ExceptionInInitializerError failed = new ExceptionInInitializerError(new IOException("read"));
        System.out.println(failed + " " + failed.getException() + " " + new ExceptionInInitializerError("text").getException());

        String said = AccessController.doPrivileged((PrivilegedAction<String>) () -> "done");
        System.out.println(said);
        privileged(() -> "also done");
        privileged(() -> { throw new IOException("closed"); });
        privileged(() -> { throw new IllegalStateException("not now"); });
        privileged(() -> { throw new AssertionError("wrong"); });
        privileged(null);
        System.out.println(new PrivilegedActionException(null));
        try {
            AccessController.doPrivileged((PrivilegedAction<String>) null);
        } catch (NullPointerException e) {
            System.out.println(e.getMessage());
        }

        SecurityManager none = System.getSecurityManager();
        if (none != null) none.checkExit(1);
        System.out.println(none);
        ThreadGroup group = none == null ? Thread.currentThread().getThreadGroup() : none.getThreadGroup();
        System.out.println(group.getName());
        Callers callers = new Callers();
        System.out.println(callers.getThreadGroup() == group);
        if (args.length > 5) System.out.println(callers.callers().length);
    }
}
