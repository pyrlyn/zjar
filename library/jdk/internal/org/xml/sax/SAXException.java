package jdk.internal.org.xml.sax;

/** What Java gives as the cause when a document with properties is wrong. */
public class SAXException extends Exception {
    private static final long serialVersionUID = 1;

    public SAXException(String message) {
        super(message);
    }
}
