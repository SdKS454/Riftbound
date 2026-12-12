package ru.itis.network;

import java.io.Closeable;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

public class TcpClient implements Closeable {

    private final Socket socket;

    public TcpClient(String host, int port) throws IOException {
        this(host, port, 0);
    }

    public TcpClient(String host, int port, int connectTimeoutMillis) throws IOException {

        if (host == null || host.trim().isEmpty()) {
            throw new IllegalArgumentException("Host must not be empty");
        }

        if (port < 1 || port > 65_535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535");
        }
        if (connectTimeoutMillis < 0) {
            throw new IllegalArgumentException("Connection timeout must be non-negative");
        }

        Socket connection = new Socket();
        try {
            connection.connect(new InetSocketAddress(host, port), connectTimeoutMillis);
        } catch (IOException | RuntimeException exception) {
            try (connection) {
                throw exception;
            }
        }
        this.socket = connection;
    }

    public Socket getSocket() {
        return socket;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
