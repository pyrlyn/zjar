package java.util.zip;

import java.nio.ByteBuffer;

public interface Checksum {
    void update(int b);

    default void update(byte[] b) {
        update(b, 0, b.length);
    }

    void update(byte[] b, int off, int len);

    default void update(ByteBuffer buffer) {
        int left = buffer.remaining();
        if (left <= 0) return;
        if (buffer.hasArray()) {
            update(buffer.array(), buffer.arrayOffset() + buffer.position(), left);
        } else {
            byte[] bytes = new byte[Math.min(left, 4096)];
            for (; left > 0; left = buffer.remaining()) {
                int count = Math.min(left, bytes.length);
                buffer.get(bytes, 0, count);
                update(bytes, 0, count);
            }
        }
        buffer.position(buffer.limit());
    }

    long getValue();

    void reset();
}
