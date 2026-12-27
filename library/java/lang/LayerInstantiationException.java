package java.lang;

public class LayerInstantiationException extends RuntimeException {
    private static final long serialVersionUID = 1;

    public LayerInstantiationException() {
    }

    public LayerInstantiationException(String s) {
        super(s);
    }

    public LayerInstantiationException(String s, Throwable cause) {
        super(s, cause);
    }

    public LayerInstantiationException(Throwable cause) {
        super(cause);
    }
}
