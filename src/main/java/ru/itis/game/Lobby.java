package ru.itis.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Lobby {

    private static final int MAX_PLAYERS = 4;
    private static final int MAX_NAME_LENGTH = 32;
    private static final String MATCH_STARTED_MESSAGE = "Матч уже начался";

    private final List<String> players = new ArrayList<>();
    private final Map<String, UnitType> selectedCharacters = new HashMap<>();
    private boolean matchStarted;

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

        if (matchStarted) {
            return Optional.of(MATCH_STARTED_MESSAGE);
        }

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

    public Optional<String> trySelectCharacter(String name, UnitType character) {

        if (matchStarted) {
            return Optional.of(MATCH_STARTED_MESSAGE);
        }

        int index = findPlayerIndex(normalizeName(name));
        if (index < 0) {
            return Optional.of("Игрок не найден в лобби");
        }

        if (character == null) {
            return Optional.of("Выберите персонажа");
        }

        String playerName = players.get(index);
        if (selectedCharacters.containsValue(character) && selectedCharacters.get(playerName) != character) {
            return Optional.of("Персонаж уже занят");
        }

        selectedCharacters.put(playerName, character);
        return Optional.empty();
    }

    public boolean cancelCharacterSelection(String name) {
        if (matchStarted) {
            return false;
        }

        int index = findPlayerIndex(normalizeName(name));
        if (index < 0) {
            return false;
        }

        String playerName = players.get(index);
        return selectedCharacters.remove(playerName) != null;
    }

    public boolean removePlayer(String name) {

        int index = findPlayerIndex(normalizeName(name));

        if (index <= 0) {
            return false;
        }

        String playerName = players.remove(index);
        selectedCharacters.remove(playerName);
        return true;
    }

    public List<String> getPlayers() {
        return new ArrayList<>(players);
    }

    public Map<String, UnitType> getSelectedCharacters() {
        return new HashMap<>(selectedCharacters);
    }

    public boolean canStartMatch() {
        return !matchStarted && players.size() == MAX_PLAYERS && selectedCharacters.size() == MAX_PLAYERS;
    }

    public boolean tryStartMatch() {
        if (!canStartMatch()) {
            return false;
        }

        matchStarted = true;
        return true;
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
