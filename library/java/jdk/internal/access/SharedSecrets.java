package jdk.internal.access;

import java.util.List;

/** How one package of the library gets what another one does not offer to programs. */
public class SharedSecrets {
    private static JavaUtilCollectionAccess javaUtilCollectionAccess;
    private static JavaLangAccess javaLangAccess;

    public static void setJavaLangAccess(JavaLangAccess jla) {
        javaLangAccess = jla;
    }

    public static JavaLangAccess getJavaLangAccess() {
        if (javaLangAccess == null) Thread.currentThread();
        return javaLangAccess;
    }

    public static void setJavaUtilCollectionAccess(JavaUtilCollectionAccess juca) {
        javaUtilCollectionAccess = juca;
    }

    public static JavaUtilCollectionAccess getJavaUtilCollectionAccess() {
        // The class that sets it is initialized by this.
        if (javaUtilCollectionAccess == null) List.of();
        return javaUtilCollectionAccess;
    }
}
