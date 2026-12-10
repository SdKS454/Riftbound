package ru.itis.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class Lobby {

    private static final int MAX_PLAYERS = 4;
    private static final int MAX_NAME_LENGTH = 32;

    private final List<String> players = new ArrayList<>();

    public Lobby(String hostName) {

        String playerName = normalizeName(hostName);

        if (playerName.isEmpty()) {
            throw new IllegalArgumentException("Host name is required");
        }

        if (playerName.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("Host name must be at most " + MAX_NAME_LENGTH + " characters");
        }

        players.add(playerName);
    }

    public Optional<String> tryJoin(String name) {

        String playerName = normalizeName(name);

        if (playerName.isEmpty()) {
            return Optional.of("Введите имя");
        }

        if (playerName.length() > MAX_NAME_LENGTH) {
            return Optional.of("Имя должно быть не длиннее " + MAX_NAME_LENGTH + " символов");
        }

        if (findPlayerIndex(playerName) >= 0) {
            return Optional.of("Имя уже занято");
        }

        if (players.size() >= MAX_PLAYERS) {
            return Optional.of("Лобби заполнено");
        }

        players.add(playerName);
        return Optional.empty();
    }

    public boolean removePlayer(String name) {

        int index = findPlayerIndex(normalizeName(name));

        if (index <= 0) {
            return false;
        }

        players.remove(index);
        return true;
    }

    public List<String> getPlayers() {
        return new ArrayList<>(players);
    }

    private String normalizeName(String name) {
        return name == null ? "" : name.trim();
    }

    private int findPlayerIndex(String name) {

        for (int index = 0; index < players.size(); index++) {
            if (players.get(index).equalsIgnoreCase(name)) {
                return index;
            }
        }

        return -1;
    }
}
