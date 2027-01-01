package java.nio.file.attribute;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

public final class AclEntry {
    private final AclEntryType type;
    private final UserPrincipal who;
    private final Set<AclEntryPermission> perms;
    private final Set<AclEntryFlag> flags;

    private AclEntry(AclEntryType type, UserPrincipal who, Set<AclEntryPermission> perms, Set<AclEntryFlag> flags) {
        this.type = type;
        this.who = who;
        this.perms = perms;
        this.flags = flags;
    }

    public static Builder newBuilder() {
        return new Builder(null, null, Collections.emptySet(), Collections.emptySet());
    }

    public static Builder newBuilder(AclEntry entry) {
        return new Builder(entry.type, entry.who, entry.perms, entry.flags);
    }

    public AclEntryType type() {
        return type;
    }

    public UserPrincipal principal() {
        return who;
    }

    public Set<AclEntryPermission> permissions() {
        return new HashSet<>(perms);
    }

    public Set<AclEntryFlag> flags() {
        return new HashSet<>(flags);
    }

    @Override
    public boolean equals(Object ob) {
        if (!(ob instanceof AclEntry)) return false;
        AclEntry other = (AclEntry) ob;
        return type == other.type && who.equals(other.who) && perms.equals(other.perms) && flags.equals(other.flags);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, who, perms, flags);
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder(who.getName()).append(':');
        String before = "";
        for (AclEntryPermission one : perms) {
            text.append(before).append(one);
            before = "/";
        }
        if (!perms.isEmpty()) text.append(':');
        before = "";
        for (AclEntryFlag one : flags) {
            text.append(before).append(one);
            before = "/";
        }
        if (!flags.isEmpty()) text.append(':');
        return text.append(type).toString();
    }

    public static final class Builder {
        private AclEntryType type;
        private UserPrincipal who;
        private Set<AclEntryPermission> perms;
        private Set<AclEntryFlag> flags;

        private Builder(AclEntryType type, UserPrincipal who, Set<AclEntryPermission> perms, Set<AclEntryFlag> flags) {
            this.type = type;
            this.who = who;
            this.perms = perms;
            this.flags = flags;
        }

        public AclEntry build() {
            if (type == null) throw new IllegalStateException("Missing type component");
            if (who == null) throw new IllegalStateException("Missing who component");
            return new AclEntry(type, who, perms, flags);
        }

        public Builder setType(AclEntryType type) {
            if (type == null) throw new NullPointerException();
            this.type = type;
            return this;
        }

        public Builder setPrincipal(UserPrincipal who) {
            if (who == null) throw new NullPointerException();
            this.who = who;
            return this;
        }

        public Builder setPermissions(Set<AclEntryPermission> perms) {
            this.perms = perms.isEmpty() ? Collections.emptySet() : EnumSet.copyOf(perms);
            return this;
        }

        public Builder setPermissions(AclEntryPermission... perms) {
            Set<AclEntryPermission> all = EnumSet.noneOf(AclEntryPermission.class);
            for (AclEntryPermission one : perms) {
                if (one == null) throw new NullPointerException();
                all.add(one);
            }
            this.perms = all;
            return this;
        }

        public Builder setFlags(Set<AclEntryFlag> flags) {
            this.flags = flags.isEmpty() ? Collections.emptySet() : EnumSet.copyOf(flags);
            return this;
        }

        public Builder setFlags(AclEntryFlag... flags) {
            Set<AclEntryFlag> all = EnumSet.noneOf(AclEntryFlag.class);
            for (AclEntryFlag one : flags) {
                if (one == null) throw new NullPointerException();
                all.add(one);
            }
            this.flags = all;
            return this;
        }
    }
}
