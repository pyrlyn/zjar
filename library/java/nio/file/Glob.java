package java.nio.file;

import java.util.regex.PatternSyntaxException;

/** The patterns for names that a shell has, as regular expressions. */
final class Glob {
    private final String glob;
    private final StringBuilder out = new StringBuilder();
    private int next;

    private Glob(String glob) {
        this.glob = glob;
    }

    static String regex(String glob) {
        Glob it = new Glob(glob);
        it.translate();
        return "^" + it.out + "$";
    }

    private void translate() {
        boolean inGroup = false;
        while (next < glob.length()) {
            char c = glob.charAt(next++);
            switch (c) {
                case '\\':
                    if (next == glob.length()) throw new PatternSyntaxException("No character to escape", glob, next - 1);
                    literal(glob.charAt(next++));
                    break;
                case '[':
                    set();
                    break;
                case '{':
                    if (inGroup) throw new PatternSyntaxException("Cannot nest groups", glob, next - 1);
                    out.append("(?:(?:");
                    inGroup = true;
                    break;
                case '}':
                    if (inGroup) out.append("))");
                    else out.append("\\}");
                    inGroup = false;
                    break;
                case ',':
                    out.append(inGroup ? ")|(?:" : ",");
                    break;
                case '*':
                    boolean all = next < glob.length() && glob.charAt(next) == '*';
                    if (all) next++;
                    out.append(all ? ".*" : "[^/]*");
                    break;
                case '?':
                    out.append("[^/]");
                    break;
                default:
                    literal(c);
            }
        }
        if (inGroup) throw new PatternSyntaxException("Missing '}", glob, next - 1);
    }

    private void literal(char c) {
        if ("\\^$.|?*+()[]{}".indexOf(c) >= 0) out.append('\\');
        out.append(c);
    }

    private void set() {
        out.append("[[^/]&&[");
        if (next < glob.length() && glob.charAt(next) == '^') {
            // As a character, not as in a regular expression.
            out.append("\\^");
            next++;
        } else {
            if (next < glob.length() && glob.charAt(next) == '!') {
                out.append('^');
                next++;
            }
            if (next < glob.length() && glob.charAt(next) == '-') {
                out.append('-');
                next++;
            }
        }
        boolean afterOne = false;
        char last = 0;
        while (next < glob.length()) {
            char c = glob.charAt(next++);
            if (c == ']') {
                out.append("]]");
                return;
            }
            if (c == '/') throw new PatternSyntaxException("Explicit 'name separator' in class", glob, next - 1);
            if (c == '\\' || c == '[' || (c == '&' && next < glob.length() && glob.charAt(next) == '&')) out.append('\\');
            out.append(c);
            if (c != '-') {
                afterOne = true;
                last = c;
                continue;
            }
            if (!afterOne) throw new PatternSyntaxException("Invalid range", glob, next - 1);
            if (next == glob.length()) throw new PatternSyntaxException("Missing ']", glob, next);
            c = glob.charAt(next++);
            if (c == ']') {
                out.append("]]");
                return;
            }
            if (c < last) throw new PatternSyntaxException("Invalid range", glob, next - 3);
            out.append(c);
            afterOne = false;
        }
        throw new PatternSyntaxException("Missing ']", glob, next - 1);
    }
}
