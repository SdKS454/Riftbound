package ru.itis.network.protocol;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MessageCodecTest {

    private static final int HEADER_SIZE_BYTES = 2 * Integer.BYTES;

    @Test
    void readsTwoConsecutiveMessages() throws IOException {

        Message joinRequest = new Message(MessageType.JOIN_REQUEST, "{\"name\":\"Иван 🙂\"}");
        Message lobbyState = new Message(MessageType.LOBBY_STATE, "{\"players\":[\"Иван 🙂\"]}");
        ByteArrayOutputStream output = new ByteArrayOutputStream();

        MessageCodec.write(output, joinRequest);
        MessageCodec.write(output, lobbyState);

        ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray());
        Message first = MessageCodec.read(input);
        Message second = MessageCodec.read(input);

        assertEquals(joinRequest.getType(), first.getType());
        assertEquals(joinRequest.getJson(), first.getJson());
        assertEquals(lobbyState.getType(), second.getType());
        assertEquals(lobbyState.getJson(), second.getJson());
    }

    @Test
    void rejectsIncompleteBody() {

        ByteBuffer frame = ByteBuffer.allocate(HEADER_SIZE_BYTES + 1);
        frame.putInt(MessageType.JOIN_REQUEST.getCode());
        frame.putInt(2);
        frame.put((byte) '{');

        ByteArrayInputStream input = new ByteArrayInputStream(frame.array());
        assertThrows(IOException.class, () -> MessageCodec.read(input));
    }

    @Test
    void rejectsMalformedUtf8() {

        ByteBuffer frame = ByteBuffer.allocate(HEADER_SIZE_BYTES + 1);
        frame.putInt(MessageType.JOIN_REQUEST.getCode());
        frame.putInt(1);
        frame.put((byte) 0xC3);

        ByteArrayInputStream input = new ByteArrayInputStream(frame.array());
        assertThrows(CharacterCodingException.class, () -> MessageCodec.read(input));
    }
}
