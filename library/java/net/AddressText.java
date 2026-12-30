package java.net;

/** Addresses that are written as numbers. */
final class AddressText {
    private AddressText() {}

    /** One to four numbers, of which the last fills all that is left. Null if it is something else. */
    static byte[] version4(String text) {
        int length = text.length();
        if (length == 0 || length > 15) return null;
        long value = 0;
        long part = 0;
        int parts = 1;
        boolean empty = true;
        for (int i = 0; i < length; i++) {
            char c = text.charAt(i);
            if (c == '.') {
                if (empty || part > 255 || parts == 4) return null;
                value = value << 8 | part;
                part = 0;
                parts++;
                empty = true;
            } else {
                int digit = Character.digit(c, 10);
                if (digit < 0) return null;
                part = part * 10 + digit;
                empty = false;
            }
        }
        int bits = 8 * (5 - parts);
        if (empty || part >= 1L << bits) return null;
        value = value << bits | part;
        return new byte[] {(byte) (value >> 24), (byte) (value >> 16), (byte) (value >> 8), (byte) value};
    }

    /** Whether the system would read it as an address with hexadecimal or octal numbers. */
    static boolean isOtherVersion4(String text) {
        int parts = 1;
        int from = 0;
        for (int i = 0; i <= text.length(); i++) {
            if (i < text.length() && text.charAt(i) != '.') continue;
            boolean last = i == text.length();
            if (!last && parts == 4) return false;
            if (!isNumber(text.substring(from, i), last ? 1L << 8 * (5 - parts) : 256)) return false;
            parts++;
            from = i + 1;
        }
        return true;
    }

    private static boolean isNumber(String text, long limit) {
        int from = 0;
        int radix = 10;
        if (text.startsWith("0x") || text.startsWith("0X")) {
            from = 2;
            radix = 16;
        } else if (text.length() > 1 && text.charAt(0) == '0') {
            from = 1;
            radix = 8;
        }
        long value = 0;
        for (int i = from; i < text.length(); i++) {
            int digit = Character.digit(text.charAt(i), radix);
            if (digit < 0) return false;
            value = value * radix + digit;
            if (value >= limit) return false;
        }
        return from < text.length();
    }

    /** Sixteen bytes, without a scope. Null if it is something else. */
    static byte[] version6(String text) {
        int length = text.length();
        if (length < 2) return null;
        byte[] bytes = new byte[16];
        int size = 0;
        int gap = -1;
        int i = 0;
        if (text.charAt(0) == ':') {
            if (text.charAt(1) != ':') return null;
            i = 1;
        }
        int from = i;
        int value = 0;
        boolean empty = true;
        while (i < length) {
            char c = text.charAt(i++);
            int digit = Character.digit(c, 16);
            if (digit >= 0) {
                value = value << 4 | digit;
                if (value > 0xFFFF) return null;
                empty = false;
            } else if (c == ':') {
                from = i;
                if (empty) {
                    if (gap >= 0) return null;
                    gap = size;
                    continue;
                }
                if (i == length || size == 16) return null;
                bytes[size++] = (byte) (value >> 8);
                bytes[size++] = (byte) value;
                value = 0;
                empty = true;
            } else if (c == '.' && size <= 12) {
                String end = text.substring(from);
                byte[] last = parts(end) == 4 ? version4(end) : null;
                if (last == null) return null;
                for (byte b : last) bytes[size++] = b;
                empty = true;
                break;
            } else {
                return null;
            }
        }
        if (!empty) {
            if (size == 16) return null;
            bytes[size++] = (byte) (value >> 8);
            bytes[size++] = (byte) value;
        }
        if (gap >= 0) {
            if (size == 16) return null;
            int behind = size - gap;
            for (int k = 1; k <= behind; k++) {
                bytes[16 - k] = bytes[size - k];
                bytes[size - k] = 0;
            }
            size = 16;
        }
        return size == 16 ? bytes : null;
    }

    private static int parts(String text) {
        int parts = 1;
        for (int i = 0; i < text.length(); i++) if (text.charAt(i) == '.') parts++;
        return parts;
    }

    /** The last four bytes of an IPv6 address that stands for one of IPv4, or else null. */
    static byte[] mapped(byte[] address) {
        for (int i = 0; i < 12; i++) if (address[i] != (i < 10 ? 0 : -1)) return null;
        return new byte[] {address[12], address[13], address[14], address[15]};
    }

    /** With a scope, which can be anything. */
    static boolean isVersion6(String text) {
        int percent = text.indexOf('%');
        if (percent == text.length() - 1) return false;
        return version6(percent < 0 ? text : text.substring(0, percent)) != null;
    }

    /** What is wrong with the name of a computer in an address, or null. */
    static String problem(String host) {
        for (int i = 0; i < host.length(); i++) {
            char c = host.charAt(i);
            if (c == '\n') return "Illegal character found in host: LF";
            if (c == '\r') return "Illegal character found in host: CR";
            if (c < ' ' || c == 127) return "Illegal character found in host: control char (code=" + (int) c + ")";
            // The others look like a mark that ends the name, or have one in them.
            if (c == '/' || "\u2047\u2048\u2049\u2100\u2101\u2105\u2106\u2A74\uFE55\uFE56\uFE5F\uFE6B\uFF03\uFF0F\uFF1A\uFF1F\uFF20".indexOf(c) >= 0) return "Illegal character found in host: '" + c + "'";
        }
        return null;
    }
}
