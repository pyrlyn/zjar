package java.lang;

public class OutOfMemoryError extends VirtualMachineError {
    private static final long serialVersionUID = 1;

    public OutOfMemoryError() {
    }

    public OutOfMemoryError(String s) {
        super(s);
    }
}
