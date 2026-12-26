package java.nio.file.attribute;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

public final class PosixFilePermissions {
    private PosixFilePermissions() {}

    public static String toString(Set<PosixFilePermission> perms) {
        StringBuilder text = new StringBuilder(9);
        for (PosixFilePermission one : PosixFilePermission.values()) {
            text.append(perms.contains(one) ? "rwx".charAt(one.ordinal() % 3) : '-');
        }
        return text.toString();
    }

    public static Set<PosixFilePermission> fromString(String perms) {
        if (perms.length() != 9) throw new IllegalArgumentException("Invalid mode");
        Set<PosixFilePermission> all = EnumSet.noneOf(PosixFilePermission.class);
        for (PosixFilePermission one : PosixFilePermission.values()) {
            char c = perms.charAt(one.ordinal());
            if (c == "rwx".charAt(one.ordinal() % 3)) all.add(one);
            else if (c != '-') throw new IllegalArgumentException("Invalid mode");
        }
        return all;
    }

    public static FileAttribute<Set<PosixFilePermission>> asFileAttribute(Set<PosixFilePermission> perms) {
        Set<PosixFilePermission> copy = new HashSet<>(perms);
        for (PosixFilePermission one : copy) {
            if (one == null) throw new NullPointerException();
        }
        return new Permissions(Collections.unmodifiableSet(copy));
    }

    private static final class Permissions implements FileAttribute<Set<PosixFilePermission>> {
        private final Set<PosixFilePermission> value;

        Permissions(Set<PosixFilePermission> value) {
            this.value = value;
        }

        public String name() {
            return "posix:permissions";
        }

        public Set<PosixFilePermission> value() {
            return value;
        }
    }
}
