package ru.itis.network;

import java.io.Closeable;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;

public class TcpServer implements Closeable {

    private final ServerSocket serverSocket;

    public TcpServer(int port) throws IOException {
        this.serverSocket = new ServerSocket(port);
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    public Socket acceptConnection() throws IOException {
        return serverSocket.accept();
    }

    @Override
    public void close() throws IOException {
        serverSocket.close();
    }
}
