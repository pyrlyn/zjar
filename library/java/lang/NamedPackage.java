package java.lang;

/** The name of a package. */
class NamedPackage {
    private final String name;

    NamedPackage(String name) {
        this.name = name;
    }

    String packageName() {
        return name;
    }
}
