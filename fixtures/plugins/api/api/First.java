package api;

/** The program has its name as a string. */
public class First implements Plugin {
    @Override
    public String name() {
        try {
            // Only this class has the name of the next one.
            return "first, " + ((Plugin) Class.forName("other.Second").getConstructor().newInstance()).name();
        } catch (ReflectiveOperationException e) {
            return "first alone, " + e;
        }
    }
}
