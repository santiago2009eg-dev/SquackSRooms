package com.squacks.rooms.model;

import java.util.Locale;

public enum RoomMode {
    ONE(1, "1vs1"), TWO(2, "2vs2"), THREE(3, "3vs3"), FOUR(4, "4vs4");

    public final int teamSize;
    public final String label;

    RoomMode(int teamSize, String label) {
        this.teamSize = teamSize;
        this.label = label;
    }

    public boolean isTeam() {
        return teamSize > 1;
    }

    /** Acepta "1v1", "2vs2", "3V3"... */
    public static RoomMode parse(String s) {
        if (s == null) return null;
        String n = s.toLowerCase(Locale.ROOT).replace("vs", "v");
        for (RoomMode m : values()) if (n.equals(m.teamSize + "v" + m.teamSize)) return m;
        return null;
    }
}
