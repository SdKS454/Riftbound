package ru.itis.network.protocol;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;

public final class MessageCodec {

    private static final int HEADER_SIZE_BYTES = 2 * Integer.BYTES;
    private static final int MAX_BODY_SIZE_BYTES = 64 * 1024;

    private MessageCodec() {
    }

    public static void write(OutputStream output, Message message) throws IOException {

        // ByteBuffer - класс из nio для удобного чтения и записи байтов :)
        ByteBuffer body = StandardCharsets.UTF_8.newEncoder()
                .encode(CharBuffer.wrap(message.getJson()));

        int bodyLength = body.remaining();

        checkBodyLength(bodyLength);

        ByteBuffer frame = ByteBuffer.allocate(HEADER_SIZE_BYTES + bodyLength);
        frame.putInt(message.getType().getCode());
        frame.putInt(bodyLength);
        frame.put(body);

        output.write(frame.array());
        output.flush();
    }

    public static Message read(InputStream input) throws IOException {

        byte[] headerBytes = input.readNBytes(HEADER_SIZE_BYTES);

        if (headerBytes.length == 0) {
            throw new EOFException("Connection closed");
        }

        if (headerBytes.length != HEADER_SIZE_BYTES) {
            throw new IOException("Incomplete message header");
        }

        ByteBuffer header = ByteBuffer.wrap(headerBytes);
        int code = header.getInt();
        int bodyLength = header.getInt();

        try {
            MessageType type = MessageType.fromCode(code);
            checkBodyLength(bodyLength);
            return new Message(type, readBody(input, bodyLength));
        } catch (IllegalArgumentException ex) {
            throw new IOException("Invalid message", ex);
        }
    }

    private static String readBody(InputStream input, int bodyLength) throws IOException {

        byte[] body = input.readNBytes(bodyLength);

        if (body.length != bodyLength) {
            throw new IOException("Incomplete message body");
        }

        return StandardCharsets.UTF_8.newDecoder()
                .decode(ByteBuffer.wrap(body))
                .toString();
    }

    private static void checkBodyLength(int bodyLength) {

        if (bodyLength < 1 || bodyLength > MAX_BODY_SIZE_BYTES) {
            throw new IllegalArgumentException("Invalid message body length " + bodyLength);
        }

    }
}
