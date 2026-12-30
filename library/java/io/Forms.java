package java.io;

import sun.util.resources.Texts;

/**
 * Finds the forms of classes. Those of the classes that src/library.zig has, and not library/, are
 * here: each from a method with the name of its class.
 */
final class Forms {
    private Forms() {
    }

    /** Null if the class is not Serializable or zjar does not have its form. */
    static native Form form(Class<?> of);

    /** The classes that the program can get, one for each number from 0, and null after the last one. */
    static native Class<?> known(int at);

    /** From now on objects can come from a stream. */
    static native void begin();

    static Error stop(String what) {
        Texts.stop(what + " in a stream of objects");
        return new InternalError(what);
    }

    /** Of a class that the stream has as one value, the object itself. */
    private static final class Box extends Form {
        private final char type;

        Box(char type, String version) {
            super(WHOLE | CONSTRUCTS | OF_LIBRARY, version, type + " value kept\n");
            this.type = type;
        }

        public Class<?>[] types() {
            return new Class<?>[] {switch (type) {
                case 'Z' -> boolean.class;
                case 'B' -> byte.class;
                case 'C' -> char.class;
                case 'S' -> short.class;
                case 'I' -> int.class;
                case 'J' -> long.class;
                case 'F' -> float.class;
                default -> double.class;
            }};
        }

        public Object get(Object of, int field) {
            return of;
        }

        /** Not one of those that `valueOf` keeps. */
        @SuppressWarnings({"deprecation", "removal"})
        public Object record(Object[] values) {
            Object value = values[0];
            return switch (type) {
                case 'Z' -> new Boolean((Boolean) value);
                case 'B' -> new Byte((Byte) value);
                case 'C' -> new Character((Character) value);
                case 'S' -> new Short((Short) value);
                case 'I' -> new Integer((Integer) value);
                case 'J' -> new Long((Long) value);
                case 'F' -> new Float((Float) value);
                default -> new Double((Double) value);
            };
        }
    }

    /** Of a class without anything in the stream. */
    private static final class Empty extends Form {
        Empty(String version) {
            super(OF_LIBRARY, version, "");
        }
    }

    static Form java_lang_Number() {
        return new Empty("-8742448824652078965");
    }

    static Form java_lang_Boolean() {
        return new Box('Z', "-3665804199014368530");
    }

    static Form java_lang_Byte() {
        return new Box('B', "-7183698231559129828");
    }

    static Form java_lang_Character() {
        return new Box('C', "3786198910865385080");
    }

    static Form java_lang_Short() {
        return new Box('S', "7515723908773894738");
    }

    static Form java_lang_Integer() {
        return new Box('I', "1360826667806852920");
    }

    static Form java_lang_Long() {
        return new Box('J', "4290774380558885855");
    }

    static Form java_lang_Float() {
        return new Box('F', "-2671257302660747028");
    }

    static Form java_lang_Double() {
        return new Box('D', "-9172774392245257468");
    }
}
