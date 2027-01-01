package java.lang;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.PackageNotes;
import java.util.HashMap;
import java.util.Map;

/** Which packages there are depends in Java on the classes that are loaded, so nothing here says it. */
public class Package extends NamedPackage implements AnnotatedElement {
    private static final Map<String, Package> ALL = new HashMap<>();

    private final String[] texts;
    private final Class<?> info;

    private Package(Class<?> of) {
        super(of.getPackageName());
        texts = PackageNotes.texts(of);
        info = PackageNotes.info(of);
    }

    static synchronized Package of(Class<?> type) {
        if (type.isPrimitive() || type.isArray()) return null;
        Package found = ALL.get(type.getPackageName());
        if (found == null) {
            found = new Package(type);
            ALL.put(found.getName(), found);
        }
        return found;
    }

    public String getName() {
        return packageName();
    }

    public String getSpecificationTitle() {
        return texts[0];
    }

    public String getSpecificationVersion() {
        return texts[1];
    }

    public String getSpecificationVendor() {
        return texts[2];
    }

    public String getImplementationTitle() {
        return texts[3];
    }

    public String getImplementationVersion() {
        return texts[4];
    }

    public String getImplementationVendor() {
        return texts[5];
    }

    public boolean isSealed() {
        return "true".equalsIgnoreCase(texts[6]);
    }

    private static int[] numbers(String version) {
        String[] parts = version.split("\\.", -1);
        int[] numbers = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            numbers[i] = Integer.parseInt(parts[i]);
            if (numbers[i] < 0) throw new NumberFormatException("For input string: \"" + parts[i] + "\"");
        }
        return numbers;
    }

    public boolean isCompatibleWith(String desired) throws NumberFormatException {
        String version = getSpecificationVersion();
        if (version == null || version.length() < 1) throw new NumberFormatException("Empty version string");
        int[] own = numbers(version);
        if (desired == null) throw new NullPointerException("Cannot invoke \"String.split(String, int)\" because \"desired\" is null");
        int[] wanted = numbers(desired);
        for (int i = 0; i < Math.max(own.length, wanted.length); i++) {
            int a = i < own.length ? own[i] : 0;
            int b = i < wanted.length ? wanted[i] : 0;
            if (a != b) return a > b;
        }
        return true;
    }

    @Override
    public int hashCode() {
        return packageName().hashCode();
    }

    @Override
    public String toString() {
        String title = getSpecificationTitle();
        String version = getSpecificationVersion();
        return "package " + packageName() + (title != null && !title.isEmpty() ? ", " + title : "") + (version != null && !version.isEmpty() ? ", version " + version : "");
    }

    @Override
    @SuppressWarnings("unchecked")
    public <A extends Annotation> A getAnnotation(Class<A> annotationClass) {
        if (annotationClass == null) throw new NullPointerException();
        for (Annotation one : getAnnotations()) if (one.annotationType() == annotationClass) return (A) one;
        return null;
    }

    @Override
    public boolean isAnnotationPresent(Class<? extends Annotation> annotationClass) {
        return AnnotatedElement.super.isAnnotationPresent(annotationClass);
    }

    @Override
    public <A extends Annotation> A[] getAnnotationsByType(Class<A> annotationClass) {
        return AnnotatedElement.super.getAnnotationsByType(annotationClass);
    }

    @Override
    public Annotation[] getAnnotations() {
        return PackageNotes.annotations(info);
    }

    @Override
    public <A extends Annotation> A getDeclaredAnnotation(Class<A> annotationClass) {
        return AnnotatedElement.super.getDeclaredAnnotation(annotationClass);
    }

    @Override
    public <A extends Annotation> A[] getDeclaredAnnotationsByType(Class<A> annotationClass) {
        return AnnotatedElement.super.getDeclaredAnnotationsByType(annotationClass);
    }

    @Override
    public Annotation[] getDeclaredAnnotations() {
        return getAnnotations();
    }
}
