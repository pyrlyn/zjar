package jdk.internal.org.xml.sax;

public class SAXParseException extends SAXException {
    private static final long serialVersionUID = 1;

    public SAXParseException(String message) {
        super(message);
    }

    @Override
    public String toString() {
        return getClass().getName() + "; " + getMessage();
    }
}
