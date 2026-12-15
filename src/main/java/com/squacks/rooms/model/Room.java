package com.squacks.rooms.model;

import com.squacks.rooms.game.Match;

import java.util.ArrayList;
import java.util.List;

public class Room {
    public final String name;
    public RoomMode mode;
    public boolean enabled = true;
    public org.bukkit.Location lobby, exit, center, redSpawn, blueSpawn;
    public Region combat, cage, redZone, blueZone;
    /** Partida activa (null = room libre). Solo se modifica desde el hilo principal y bajo synchronized(room). */
    public volatile Match match;

    public Room(String name, RoomMode mode) {
        this.name = name;
        this.mode = mode;
    }

    public List<String> missing() {
        List<String> m = new ArrayList<>();
        if (combat == null || !combat.worldLoaded()) m.add("arena");
        if (center == null) m.add("center");
        if (redSpawn == null) m.add("spawn-red");
        if (blueSpawn == null) m.add("spawn-blue");
        if (mode.isTeam()) {
            if (lobby == null) m.add("lobby");
            if (cage == null || !cage.worldLoaded()) m.add("cage");
            if (redZone == null) m.add("teamzone-red");
            if (blueZone == null) m.add("teamzone-blue");
        }
        return m;
    }

    public boolean isReady() {
        return missing().isEmpty();
    }
}
