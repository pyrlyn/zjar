import java.lang.module.ModuleDescriptor;
import java.lang.module.ModuleDescriptor.Requires;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.util.List;
import java.util.stream.Stream;

/**
 * Prints src/platform_modules.txt: a line for each module that comes with
 * Java 17. After its name are what it requires, the packages that it exports
 * to all, the services that it uses and those that it provides.
 */
public final class PlatformModules {
    public static void main(String[] args) {
        List<ModuleDescriptor> all = ModuleFinder.ofSystem().findAll().stream().map(ModuleReference::descriptor).sorted().toList();
        for (ModuleDescriptor module : all) {
            StringBuilder line = new StringBuilder(module.name());
            module.requires().stream().sorted().forEach(one -> line.append(
                    one.modifiers().contains(Requires.Modifier.TRANSITIVE) ? " transitive:" : " requires:").append(one.name()));
            append(line, " exports:", module.exports().stream().filter(one -> !one.isQualified()).map(one -> one.source()));
            append(line, " uses:", module.uses().stream());
            append(line, " provides:", module.provides().stream().map(one -> one.service()));
            System.out.println(line);
        }
    }

    private static void append(StringBuilder line, String kind, Stream<String> names) {
        names.sorted().forEach(name -> line.append(kind).append(name.replace('.', '/')));
    }
}
