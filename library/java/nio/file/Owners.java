package java.nio.file;

import java.io.IOException;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.UserPrincipal;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.attribute.UserPrincipalNotFoundException;
import java.util.Objects;

/** The users and groups of the system. */
final class Owners extends UserPrincipalLookupService {
    static final Owners ALL = new Owners();

    private Owners() {}

    /** Null if the system has no name for the number. */
    private static native String name(int id, boolean group);

    /** The number, or {@code NONE}. */
    private static native long number(String name, boolean group);

    private static final long NONE = Long.MIN_VALUE;

    static UserPrincipal user(int id) {
        String name = name(id, false);
        return new User(id, name == null ? Integer.toString(id) : name);
    }

    static GroupPrincipal group(int id) {
        String name = name(id, true);
        return new Group(id, name == null ? Integer.toString(id) : name);
    }

    static int userOf(UserPrincipal owner) throws IOException {
        Objects.requireNonNull(owner, "'owner' is null");
        if (!(owner instanceof User)) throw new ProviderMismatchException();
        if (owner instanceof Group) throw new IOException("'owner' parameter can't be a group");
        return ((User) owner).id;
    }

    static int groupOf(GroupPrincipal group) {
        Objects.requireNonNull(group, "'owner' is null");
        if (!(group instanceof Group)) throw new ProviderMismatchException();
        return ((Group) group).id;
    }

    private static int find(String name, boolean group) throws IOException {
        long number = name.indexOf('\0') >= 0 ? NONE : number(name, group);
        if (number != NONE) return (int) number;
        try {
            return Integer.parseInt(name);
        } catch (NumberFormatException e) {
            throw new UserPrincipalNotFoundException(name);
        }
    }

    public UserPrincipal lookupPrincipalByName(String name) throws IOException {
        if (name == null) throw new NullPointerException("Cannot invoke \"String.equals(Object)\" because \"name\" is null");
        return new User(find(name, false), name);
    }

    public GroupPrincipal lookupPrincipalByGroupName(String group) throws IOException {
        if (group == null) throw new NullPointerException("Cannot invoke \"String.getBytes(java.nio.charset.Charset)\" because \"s\" is null");
        return new Group(find(group, true), group);
    }

    private static class User implements UserPrincipal {
        final int id;
        private final boolean isGroup;
        private final String name;

        User(int id, String name) {
            this(id, name, false);
        }

        User(int id, String name, boolean isGroup) {
            this.id = id;
            this.name = name;
            this.isGroup = isGroup;
        }

        public String getName() {
            return name;
        }

        public String toString() {
            return name;
        }

        public boolean equals(Object obj) {
            if (!(obj instanceof User)) return false;
            User other = (User) obj;
            if (id != other.id || isGroup != other.isGroup) return false;
            // Nobody has this number, so only the name says who it is.
            return id != -1 || name.equals(other.name);
        }

        public int hashCode() {
            return id == -1 ? name.hashCode() : id;
        }
    }

    private static final class Group extends User implements GroupPrincipal {
        Group(int id, String name) {
            super(id, name, true);
        }
    }
}
