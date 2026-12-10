package ru.itis.network.lobby;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class LobbyClientTest {

    private static final String LOCALHOST = "127.0.0.1";
    private static final String HOST_NAME = "Хост";
    private static final Duration LOBBY_TIMEOUT = Duration.ofSeconds(5);

    @Test
    void sharesPlayerListWithHostAndThreeGuests() throws IOException {

        try (LobbyServer server = new LobbyServer(0, HOST_NAME)) {
            server.start();
            int port = server.getPort();

            assertTimeoutPreemptively(LOBBY_TIMEOUT, () -> {
                try (LobbyClient firstGuest = new LobbyClient(LOCALHOST, port, "Каэль")) {
                    assertEquals(List.of(HOST_NAME, "Каэль"), firstGuest.readPlayers());

                    try (LobbyClient secondGuest = new LobbyClient(LOCALHOST, port, "Лира")) {
                        List<String> threePlayers = List.of(HOST_NAME, "Каэль", "Лира");
                        assertEquals(threePlayers, firstGuest.readPlayers());
                        assertEquals(threePlayers, secondGuest.readPlayers());

                        try (LobbyClient thirdGuest = new LobbyClient(LOCALHOST, port, "Моргат")) {
                            List<String> fourPlayers = List.of(HOST_NAME, "Каэль", "Лира", "Моргат");
                            assertEquals(fourPlayers, firstGuest.readPlayers());
                            assertEquals(fourPlayers, secondGuest.readPlayers());
                            assertEquals(fourPlayers, thirdGuest.readPlayers());
                            assertEquals(fourPlayers, server.getPlayers());
                        }
                    }
                }
            });
        }
    }

    @Test
    void reportsRejectionForTakenName() throws IOException {

        try (LobbyServer server = new LobbyServer(0, HOST_NAME)) {
            server.start();

            assertTimeoutPreemptively(LOBBY_TIMEOUT, () -> {
                try (LobbyClient guest = new LobbyClient(LOCALHOST, server.getPort(), HOST_NAME)) {
                    IOException rejection = assertThrows(IOException.class, guest::readPlayers);
                    assertEquals("Имя уже занято", rejection.getMessage());
                }
            });
        }
    }
}
