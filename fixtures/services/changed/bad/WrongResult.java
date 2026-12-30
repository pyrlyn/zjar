package bad;

public class WrongResult implements api.Service {
    public static Object provider() {
        return new WrongResult();
    }

    public String name() {
        return "wrong";
    }
}
