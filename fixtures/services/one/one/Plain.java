package one;

/** No package of this module is exported. */
public class Plain implements api.Service {
    public Plain() {
        System.out.println("a plain one");
    }

    public String name() {
        return "plain";
    }
}
