package java.lang;

public class UnknownError extends VirtualMachineError {
    private static final long serialVersionUID = 1;

    public UnknownError() {
    }

    public UnknownError(String s) {
        super(s);
    }
}
