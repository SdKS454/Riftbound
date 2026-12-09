package ru.itis.network;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TcpConnectionTest {

    private static final int READ_TIMEOUT_MILLIS = 2_000;

    @Test
    void transfersByteFromClientToServer() throws IOException {

        int expectedByte = 42;

        try (TcpServer server = new TcpServer(0);
             TcpClient client = new TcpClient("127.0.0.1", server.getPort());
             Socket serverConnection = server.acceptConnection()) {
            serverConnection.setSoTimeout(READ_TIMEOUT_MILLIS);
            client.getSocket().getOutputStream().write(expectedByte);

            assertEquals(expectedByte, serverConnection.getInputStream().read());
        }
    }
}
