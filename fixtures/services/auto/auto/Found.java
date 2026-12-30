package auto;

/** In a JAR without a descriptor, where only the constructor counts. */
public class Found implements api.Service {
    public static api.Service provider() {
        return null;
    }

    public String name() {
        return "found";
    }
}
