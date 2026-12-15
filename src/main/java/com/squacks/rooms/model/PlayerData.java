package com.squacks.rooms.model;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.UUID;

public class PlayerData {
    public final UUID id;
    public final String name;
    public Team team;
    public boolean alive = true;
    /** true cuando el jugador ya fue restaurado y sacado de la partida. */
    public boolean out = false;
    public final Location origin;
    public final GameMode gameMode;
    public int kills, deaths;
    public double damage;
    public final long joinedAt = System.currentTimeMillis();
    public UUID lastAttacker;
    public long lastAttackAt;

    public PlayerData(Player p) {
        this.id = p.getUniqueId();
        this.name = p.getName();
        this.origin = p.getLocation().clone();
        this.gameMode = p.getGameMode();
    }
}
