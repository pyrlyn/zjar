package java.lang;

import java.io.File;
import java.io.IOException;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.StringTokenizer;

public class Runtime {
    private static final Runtime currentRuntime = new Runtime();

    private Runtime() {}

    public static Runtime getRuntime() {
        return currentRuntime;
    }

    /** Only the number of the Java whose methods there are. */
    public static Version version() {
        return Version.parse("17");
    }

    public void exit(int status) {
        System.exit(status);
    }

    public void halt(int status) {
        Shutdown.halt(status);
    }

    public void addShutdownHook(Thread hook) {
        Shutdown.Hooks.add(hook);
    }

    public boolean removeShutdownHook(Thread hook) {
        return Shutdown.Hooks.remove(hook);
    }

    public Process exec(String command) throws IOException {
        return exec(command, null, null);
    }

    public Process exec(String command, String[] envp) throws IOException {
        return exec(command, envp, null);
    }

    /** Quotation marks mean nothing here. */
    public Process exec(String command, String[] envp, File dir) throws IOException {
        if (command.isEmpty()) throw new IllegalArgumentException("Empty command");
        StringTokenizer words = new StringTokenizer(command);
        String[] all = new String[words.countTokens()];
        for (int i = 0; i < all.length; i++) all[i] = words.nextToken();
        return exec(all, envp, dir);
    }

    public Process exec(String[] cmdarray) throws IOException {
        return exec(cmdarray, null, null);
    }

    public Process exec(String[] cmdarray, String[] envp) throws IOException {
        return exec(cmdarray, envp, null);
    }

    public Process exec(String[] cmdarray, String[] envp, File dir) throws IOException {
        return new ProcessBuilder(cmdarray).environment(envp).directory(dir).start();
    }

    public int availableProcessors() {
        return (int) SystemValues.number(SystemValues.PROCESSORS);
    }

    /** What the program has taken from the system and does not use. */
    public long freeMemory() {
        return totalMemory() - SystemValues.number(SystemValues.USED);
    }

    public long totalMemory() {
        return SystemValues.number(SystemValues.TAKEN);
    }

    /** All the memory of the computer: nothing else limits the program. */
    public long maxMemory() {
        return SystemValues.number(SystemValues.MEMORY);
    }

    @Deprecated
    public void runFinalization() {}

    public void gc() {
        System.gc();
    }

    public static final class Version implements Comparable<Version> {
        private final List<Integer> version;
        private final Optional<String> pre;
        private final Optional<Integer> build;
        private final Optional<String> optional;

        private Version(List<Integer> version, Optional<String> pre, Optional<Integer> build, Optional<String> optional) {
            this.version = version;
            this.pre = pre;
            this.build = build;
            this.optional = optional;
        }

        public static Version parse(String s) {
            if (s == null) throw new NullPointerException();
            int at = 0;
            while (at < s.length() && isDigit(s.charAt(at))) at++;
            if (at == s.length() && !s.startsWith("0")) return new Version(List.of(Integer.parseInt(s)), Optional.empty(), Optional.empty(), Optional.empty());
            List<Integer> numbers = new ArrayList<>();
            for (int from = 0;; from = ++at) {
                while (at < s.length() && isDigit(s.charAt(at))) at++;
                if (!isNumber(s, from, at)) throw wrong(s);
                numbers.add(Integer.parseInt(s.substring(from, at)));
                if (at == s.length() || s.charAt(at) != '.') break;
            }
            if (numbers.get(0) == 0 || numbers.get(numbers.size() - 1) == 0) throw wrong(s);

            String pre = null, build = null, optional = null;
            if (s.startsWith("-", at)) {
                int end = at + 1;
                while (end < s.length() && isLetter(s.charAt(end))) end++;
                if (end > at + 1 && (end == s.length() || s.charAt(end) == '-' || s.charAt(end) == '+')) {
                    pre = s.substring(at + 1, end);
                    at = end;
                }
            }
            boolean hasPlus = s.startsWith("+", at);
            if (hasPlus) {
                int end = ++at;
                while (end < s.length() && isDigit(s.charAt(end))) end++;
                if (end > at) {
                    if (!isNumber(s, at, end)) throw wrong(s);
                    build = s.substring(at, end);
                    at = end;
                }
            }
            if (at < s.length()) {
                optional = s.substring(at + 1);
                if (s.charAt(at) != '-' || optional.isEmpty() && (pre == null || hasPlus)) throw wrong(s);
                // In `17-ea-` all of `ea-` is the optional part.
                if (optional.isEmpty()) pre = null;
                for (int i = 0; i < optional.length(); i++) {
                    char c = optional.charAt(i);
                    if (c != '-' && c != '.' && !isLetter(c)) throw wrong(s);
                }
            }
            if (build == null) {
                if (hasPlus && optional == null) throw new IllegalArgumentException("'+' found with neither build or optional components: '" + s + "'");
                if (hasPlus && pre != null) throw new IllegalArgumentException("'+' found with pre-release and optional components:'" + s + "'");
                if (!hasPlus && optional != null && pre == null) throw new IllegalArgumentException("optional component must be preceded by a pre-release component or '+': '" + s + "'");
            }
            return new Version(List.copyOf(numbers), Optional.ofNullable(pre), build == null ? Optional.empty() : Optional.of(Integer.parseInt(build)), Optional.ofNullable(optional));
        }

        private static IllegalArgumentException wrong(String s) {
            return new IllegalArgumentException("Invalid version string: '" + s + "'");
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }

        private static boolean isLetter(char c) {
            return isDigit(c) || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
        }

        /** Without a zero in front. */
        private static boolean isNumber(String s, int from, int to) {
            return to - from == 1 || to > from && s.charAt(from) != '0';
        }

        private int number(int at) {
            return at < version.size() ? version.get(at) : 0;
        }

        public int feature() {
            return number(0);
        }

        public int interim() {
            return number(1);
        }

        public int update() {
            return number(2);
        }

        public int patch() {
            return number(3);
        }

        @Deprecated(since = "10")
        public int major() {
            return feature();
        }

        @Deprecated(since = "10")
        public int minor() {
            return interim();
        }

        @Deprecated(since = "10")
        public int security() {
            return update();
        }

        public List<Integer> version() {
            return version;
        }

        public Optional<String> pre() {
            return pre;
        }

        public Optional<Integer> build() {
            return build;
        }

        public Optional<String> optional() {
            return optional;
        }

        public int compareTo(Version obj) {
            return compare(obj, false);
        }

        public int compareToIgnoreOptional(Version obj) {
            return compare(obj, true);
        }

        private int compare(Version other, boolean ignoresOptional) {
            if (other == null) throw new NullPointerException();
            int result = compareNumbers(other);
            if (result == 0) result = comparePre(other);
            if (result == 0) result = Integer.signum(build.orElse(-1) - other.build.orElse(-1));
            if (result == 0 && !ignoresOptional) result = compareOptional(other);
            return result;
        }

        private int compareNumbers(Version other) {
            int size = Math.min(version.size(), other.version.size());
            for (int i = 0; i < size; i++) if (number(i) != other.number(i)) return number(i) - other.number(i);
            return version.size() - other.version.size();
        }

        private static boolean isNumeric(String s) {
            for (int i = 0; i < s.length(); i++) if (!isDigit(s.charAt(i))) return false;
            return true;
        }

        /** One without this comes after one with it, and a number before other text. */
        private int comparePre(Version other) {
            if (pre.isEmpty() || other.pre.isEmpty()) return Boolean.compare(pre.isEmpty(), other.pre.isEmpty());
            String a = pre.get(), b = other.pre.get();
            boolean isNumber = isNumeric(a);
            if (isNumber != isNumeric(b)) return isNumber ? -1 : 1;
            return isNumber ? new BigInteger(a).compareTo(new BigInteger(b)) : a.compareTo(b);
        }

        private int compareOptional(Version other) {
            if (optional.isEmpty() || other.optional.isEmpty()) return Boolean.compare(optional.isPresent(), other.optional.isPresent());
            return optional.get().compareTo(other.optional.get());
        }

        public String toString() {
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < version.size(); i++) out.append(i == 0 ? "" : ".").append(version.get(i));
            if (pre.isPresent()) out.append('-').append(pre.get());
            if (build.isPresent() || pre.isEmpty() && optional.isPresent()) out.append('+');
            if (build.isPresent()) out.append(build.get());
            if (optional.isPresent()) out.append('-').append(optional.get());
            return out.toString();
        }

        public boolean equals(Object obj) {
            return equalsIgnoreOptional(obj) && optional.equals(((Version) obj).optional);
        }

        public boolean equalsIgnoreOptional(Object obj) {
            return obj instanceof Version it && version.equals(it.version) && pre.equals(it.pre) && build.equals(it.build);
        }

        public int hashCode() {
            return (((17 + version.hashCode()) * 17 + pre.hashCode()) * 17 + build.hashCode()) * 17 + optional.hashCode();
        }
    }
}
