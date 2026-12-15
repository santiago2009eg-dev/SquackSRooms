package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

/** Etiqueta de PvP: bloquea retos y entradas a rooms mientras haya combate + tiempo de espera. */
public class CombatManager {
    private final SquackSRooms plugin;
    private final Map<UUID, Long> until = new HashMap<>();
    private final Set<UUID> endNotified = new HashSet<>();
    private BukkitTask task;

    public CombatManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    private long tagMs() { return plugin.cfg("config").getLong("timers.pvp-tag", 15) * 1000L; }

    private long cdMs() { return plugin.cfg("config").getLong("timers.pvp-cooldown", 5) * 1000L; }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
    }

    public void tag(Player p) {
        UUID id = p.getUniqueId();
        boolean fresh = !isTagged(p);
        until.put(id, System.currentTimeMillis() + tagMs());
        endNotified.remove(id);
        if (fresh) plugin.messages().send(p, "pvp-tagged", "%time%", String.valueOf(tagMs() / 1000));
    }

    public boolean isTagged(Player p) {
        Long u = until.get(p.getUniqueId());
        return u != null && System.currentTimeMillis() < u;
    }

    public boolean isBlocked(Player p) {
        Long u = until.get(p.getUniqueId());
        return u != null && System.currentTimeMillis() < u + cdMs();
    }

    public long remaining(Player p) {
        Long u = until.get(p.getUniqueId());
        if (u == null) return 0;
        return Math.max(0, (u + cdMs() - System.currentTimeMillis() + 999) / 1000);
    }

    public void clear(UUID id) {
        until.remove(id);
        endNotified.remove(id);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> it = until.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> e = it.next();
            Player p = Bukkit.getPlayer(e.getKey());
            if (now >= e.getValue() && endNotified.add(e.getKey()) && p != null)
                plugin.messages().send(p, "pvp-ended", "%time%", String.valueOf(cdMs() / 1000));
            if (now >= e.getValue() + cdMs()) {
                if (p != null) plugin.messages().send(p, "pvp-free");
                endNotified.remove(e.getKey());
                it.remove();
            }
        }
    }
}
