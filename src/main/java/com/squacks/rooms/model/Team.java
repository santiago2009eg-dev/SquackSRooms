package com.squacks.rooms.model;

import java.util.Locale;

public enum Team {
    RED("red"), BLUE("blue");

    public final String key;

    Team(String key) {
        this.key = key;
    }

    public Team other() {
        return this == RED ? BLUE : RED;
    }

    public static Team parse(String s) {
        if (s == null) return null;
        switch (s.toLowerCase(Locale.ROOT)) {
            case "red": case "rojo": case "roja": return RED;
            case "blue": case "azul": return BLUE;
            default: return null;
        }
    }
}
