import java.util.TreeSet;

/**
 * Prints src/platform_packages.txt: the packages of the modules that Java 17
 * starts with. It never looks for their classes on the class path. Those that
 * begin with java/ are left out, because no program may have such a package.
 */
public final class PlatformPackages {
    public static void main(String[] args) {
        TreeSet<String> names = new TreeSet<>();
        for (Module module : ModuleLayer.boot().modules()) names.addAll(module.getPackages());
        names.removeIf(name -> name.startsWith("java."));
        for (String name : names) System.out.println(name.replace('.', '/'));
    }
}
