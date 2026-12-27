package java.net;

import java.util.ArrayList;

/** Paths of URIs as lists of names. */
final class UriPath {
    private UriPath() {}

    /** Without `.`, and without `..` after a name. */
    static String normalize(String path) {
        boolean absolute = path.startsWith("/");
        ArrayList<String> names = new ArrayList<>();
        boolean changed = false;
        // Whether a slash ends the path.
        boolean open = false;
        int i = 0;
        while (i < path.length()) {
            if (path.charAt(i) == '/') {
                if (i > 0 && path.charAt(i - 1) == '/') changed = true;
                open = true;
                i++;
                continue;
            }
            int end = path.indexOf('/', i);
            if (end < 0) end = path.length();
            String name = path.substring(i, end);
            i = end;
            open = false;
            if (name.equals(".")) {
                changed = true;
                open = true;
            } else if (name.equals("..") && !names.isEmpty() && !names.get(names.size() - 1).equals("..")) {
                names.remove(names.size() - 1);
                changed = true;
                open = true;
            } else {
                names.add(name);
            }
        }
        if (!changed) return path;
        StringBuilder text = new StringBuilder();
        if (absolute) text.append('/');
        // Else the name would be a scheme.
        else if (!names.isEmpty() && names.get(0).indexOf(':') >= 0) text.append("./");
        for (int n = 0; n < names.size(); n++) {
            if (n > 0) text.append('/');
            text.append(names.get(n));
        }
        if (open && !names.isEmpty()) text.append('/');
        return text.toString();
    }

    static String resolve(String base, String path, boolean absolute) {
        int slash = base.lastIndexOf('/');
        String to;
        if (path.isEmpty()) to = slash >= 0 ? base.substring(0, slash + 1) : "";
        else if (slash >= 0) to = base.substring(0, slash + 1) + path;
        else to = absolute ? "/" + path : path;
        return normalize(to);
    }
}
