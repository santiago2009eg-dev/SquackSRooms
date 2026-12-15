package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.game.Match;
import com.squacks.rooms.model.PlayerData;
import com.squacks.rooms.model.Team;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Brillo por equipo visible solo para companeros (paquetes de metadata por jugador via ProtocolLib).
 * Ningun efecto global: cada espectador recibe un paquete distinto.
 */
public class GlowManager {
    private final SquackSRooms plugin;
    private ProtocolHook hook;
    private final Map<Integer, UUID> idToPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, String> groupOf = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> groups = new ConcurrentHashMap<>();

    public GlowManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    public void init() {
        if (Bukkit.getPluginManager().getPlugin("ProtocolLib") == null) {
            plugin.getLogger().warning("ProtocolLib no encontrado: el brillo por equipo estara DESACTIVADO. Instalalo para habilitarlo.");
            return;
        }
        try {
            hook = new ProtocolHook(plugin, this);
            hook.register();
            plugin.getLogger().info("Brillo por equipo activo (ProtocolLib).");
        } catch (Throwable t) {
            hook = null;
            plugin.getLogger().warning("No se pudo iniciar ProtocolHook: " + t);
        }
    }

    public void shutdown() {
        if (hook != null) hook.unregister();
    }

    public boolean available() { return hook != null; }

    UUID playerForEntity(int id) { return idToPlayer.get(id); }

    String groupOf(UUID id) { return groupOf.get(id); }

    public void start(Match m) {
        if (hook == null || !plugin.cfg("teams").getBoolean("glow.enabled", true)) return;
        for (PlayerData d : m.players.values()) {
            Player p = Bukkit.getPlayer(d.id);
            if (p == null || d.team == null || d.out) continue;
            String g = m.id + ":" + d.team.key;
            groupOf.put(d.id, g);
            idToPlayer.put(p.getEntityId(), d.id);
            groups.computeIfAbsent(g, k -> ConcurrentHashMap.newKeySet()).add(d.id);
        }
        for (Set<UUID> members : groups.values()) refresh(members, true);
    }

    private void refresh(Set<UUID> members, boolean on) {
        for (UUID v : members) {
            Player viewer = Bukkit.getPlayer(v);
            if (viewer == null) continue;
            for (UUID t : members) {
                Player target = Bukkit.getPlayer(t);
                if (target != null && !t.equals(v)) hook.send(viewer, target, on);
            }
        }
    }

    public void remove(UUID id) {
        if (hook == null) return;
        String g = groupOf.remove(id);
        if (g == null) return;
        Player self = Bukkit.getPlayer(id);
        if (self != null) idToPlayer.remove(self.getEntityId());
        idToPlayer.values().remove(id);
        Set<UUID> members = groups.get(g);
        if (members == null) return;
        members.remove(id);
        for (UUID o : members) {
            Player mate = Bukkit.getPlayer(o);
            if (mate != null && self != null) {
                hook.send(self, mate, false);
                hook.send(mate, self, false);
            } else if (mate != null) {
                // jugador desconectado: nada que enviar
            }
        }
        if (members.isEmpty()) groups.remove(g);
    }

    public void stop(Match m) {
        if (hook == null) return;
        for (UUID id : new ArrayList<>(m.players.keySet())) remove(id);
    }
}
