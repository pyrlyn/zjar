package java.text;

/** The key of a RuleBasedCollator: the orders of the text, one level after the other. */
final class OrderKey extends CollationKey {
    private final String key;

    OrderKey(String source, String key) {
        super(source);
        this.key = key;
    }

    @Override
    public int compareTo(CollationKey target) {
        return Integer.signum(key.compareTo(((OrderKey) target).key));
    }

    @Override
    public boolean equals(Object target) {
        return this == target || target != null && getClass() == target.getClass() && key.equals(((OrderKey) target).key);
    }

    @Override
    public int hashCode() {
        return key.hashCode();
    }

    @Override
    public byte[] toByteArray() {
        byte[] all = new byte[2 * key.length()];
        for (int i = 0; i < key.length(); i++) {
            all[2 * i] = (byte) (key.charAt(i) >> 8);
            all[2 * i + 1] = (byte) key.charAt(i);
        }
        return all;
    }
}
