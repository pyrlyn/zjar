package java.lang.reflect;

import java.lang.annotation.Annotation;

/** What the program has of a package, for {@link Package}. */
public final class PackageNotes {
    private static final int TEXTS = 7;

    private PackageNotes() {}

    /** The title, version and vendor of the specification, those of the implementation, and whether the package is sealed. */
    public static String[] texts(Class<?> of) {
        String[] texts = new String[TEXTS];
        if (of.getClassLoader() == null || !Members.isUnnamed(of)) {
            texts[TEXTS - 1] = "true";
            return texts;
        }
        String all = Names.versions();
        String name = " " + of.getPackageName() + " ";
        int at = name.length() == 2 ? -1 : all.indexOf(name);
        if (at < 0) return texts;
        at += name.length();
        if (all.charAt(at) == '?') throw Members.stop("Class.getPackage of " + of.getName() + ", because several files have other texts about the package");
        for (int i = 0; i < TEXTS; i++) {
            int end = all.indexOf('\1', at);
            if (end > at) texts[i] = all.substring(at + 1, end);
            at = end + 1;
        }
        return texts;
    }

    /** The class with the annotations of the package, or null. */
    public static Class<?> info(Class<?> of) {
        if (of.getClassLoader() != null) return Names.find(of.getPackageName() + ".package-info");
        return null;
    }

    public static Annotation[] annotations(Class<?> info) {
        return info == null ? new Annotation[0] : Annotations.all(info);
    }
}
