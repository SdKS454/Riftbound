package ru.itis.network;

import java.io.Closeable;
import java.io.IOException;
import java.net.Socket;

public class TcpClient implements Closeable {

    private final Socket socket;

    public TcpClient(String host, int port) throws IOException {

        if (host == null || host.trim().isEmpty()) {
            throw new IllegalArgumentException("Host must not be empty");
        }

        if (port < 1 || port > 65_535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535");
        }

        this.socket = new Socket(host, port);
    }

    public Socket getSocket() {
        return socket;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
