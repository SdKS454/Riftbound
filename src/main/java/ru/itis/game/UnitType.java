package ru.itis.game;

public enum UnitType {

    KAEL("Каэль"),
    LYRA("Лира"),
    EIRA("Эйра"),
    MORGAT("Моргат");

    private final String displayName;

    UnitType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
