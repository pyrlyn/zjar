package jdk.internal.access;

import java.util.List;

/** How one package of the library gets what another one does not offer to programs. */
public class SharedSecrets {
    private static JavaUtilCollectionAccess javaUtilCollectionAccess;

    public static void setJavaUtilCollectionAccess(JavaUtilCollectionAccess juca) {
        javaUtilCollectionAccess = juca;
    }

    public static JavaUtilCollectionAccess getJavaUtilCollectionAccess() {
        // The class that sets it is initialized by this.
        if (javaUtilCollectionAccess == null) List.of();
        return javaUtilCollectionAccess;
    }
}
