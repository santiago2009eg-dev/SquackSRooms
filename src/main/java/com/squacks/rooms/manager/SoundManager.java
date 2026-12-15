package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;
import java.util.Locale;

public class SoundManager {
    public static final List<String> EVENTS = List.of("enter", "team-select", "team-full", "cage-close", "cage-open",
            "fight-start", "victory", "defeat", "room-close", "countdown");
    private final SquackSRooms plugin;

    public SoundManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    /** Acepta claves "entity.player.levelup" (recomendado) o estilo ENTITY_PLAYER_LEVELUP. */
    private String key(String s) {
        if (s == null) return null;
        String k = s.trim();
        if (k.contains(".") || k.contains(":")) return k.toLowerCase(Locale.ROOT);
        return k.toLowerCase(Locale.ROOT).replace('_', '.');
    }

    public void play(String event, Collection<Player> targets) {
        YamlConfiguration y = plugin.cfg("sounds");
        String b = "events." + event;
        if (!y.getBoolean(b + ".enabled", true)) return;
        String s = key(y.getString(b + ".sound"));
        if (s == null || s.isEmpty()) return;
        float vol = (float) y.getDouble(b + ".volume", 1.0);
        float pitch = (float) y.getDouble(b + ".pitch", 1.0);
        for (Player p : targets) {
            try {
                p.playSound(p.getLocation(), s, vol, pitch);
            } catch (Exception ignored) {
            }
        }
    }

    public void preview(Player p, String event) {
        YamlConfiguration y = plugin.cfg("sounds");
        String s = key(y.getString("events." + event + ".sound"));
        if (s == null) return;
        p.playSound(p.getLocation(), s, (float) y.getDouble("events." + event + ".volume", 1.0),
                (float) y.getDouble("events." + event + ".pitch", 1.0));
    }
}
