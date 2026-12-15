package com.squacks.rooms.game;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.model.Room;
import com.squacks.rooms.model.RoomMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.*;

public class GameManager {
    private final SquackSRooms plugin;
    private final Map<UUID, Match> byPlayer = new HashMap<>();
    private final Set<UUID> internalTp = new HashSet<>();

    public GameManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    public Match matchOf(Player p) { return byPlayer.get(p.getUniqueId()); }

    public boolean isBusy(Player p) { return byPlayer.containsKey(p.getUniqueId()); }

    void register(Player p, Match m) { byPlayer.put(p.getUniqueId(), m); }

    void unregister(UUID id) { byPlayer.remove(id); }

    public int activeMatches() { return new HashSet<>(byPlayer.values()).size(); }

    /** Teletransporte propio del plugin (no es bloqueado por el filtro anti-exploits). */
    public void tp(Player p, Location l) {
        if (l == null) return;
        UUID id = p.getUniqueId();
        internalTp.add(id);
        try {
            p.teleport(l);
        } finally {
            internalTp.remove(id);
        }
    }

    public boolean isInternalTp(UUID id) { return internalTp.contains(id); }

    public boolean modeEnabled(RoomMode m) {
        return plugin.cfg("config").getBoolean("modes." + m.name() + ".enabled", true);
    }

    /** "busy", "pvp" o null si puede jugar. */
    public String problem(Player p) {
        if (isBusy(p)) return "busy";
        if (plugin.combat().isBlocked(p)) return "pvp";
        return null;
    }

    public boolean hasDuelRoom() {
        for (Room r : plugin.rooms().all())
            if (r.mode == RoomMode.ONE && r.enabled && r.isReady()) return true;
        return false;
    }

    public boolean startDuel(Player a, Player b) {
        if (!modeEnabled(RoomMode.ONE)) return false;
        for (Room r : plugin.rooms().all()) {
            if (r.mode != RoomMode.ONE || !r.enabled || !r.isReady()) continue;
            Match m;
            synchronized (r) {
                if (r.match != null) continue;
                m = new Match(plugin, r, true);
                r.match = m;
            }
            m.startDuel(a, b);
            return true;
        }
        return false;
    }

    private Room findTeamRoom(RoomMode mode) {
        Room best = null;
        int bestScore = -1;
        for (Room r : plugin.rooms().all()) {
            if (r.mode != mode || !r.enabled || !r.isReady()) continue;
            Match m = r.match;
            int score;
            if (m == null) score = 0;
            else if (!m.duel && m.state == Match.State.WAITING && m.players.size() < m.capacity()) score = m.players.size() + 1;
            else continue;
            if (score > bestScore) { best = r; bestScore = score; }
        }
        return best;
    }

    public void joinRoom(Player p, String arg) {
        var msg = plugin.messages();
        if (arg == null || arg.isEmpty()) { msg.send(p, "join-usage"); return; }
        String prob = problem(p);
        if (prob != null) {
            if (prob.equals("busy")) msg.send(p, "busy-self");
            else msg.send(p, "pvp-blocked", "%time%", String.valueOf(plugin.combat().remaining(p)));
            return;
        }
        Room room;
        RoomMode mode = RoomMode.parse(arg);
        if (mode != null) {
            if (!mode.isTeam()) { msg.send(p, "mode-no-join"); return; }
            if (!modeEnabled(mode)) { msg.send(p, "mode-disabled"); return; }
            room = findTeamRoom(mode);
            if (room == null) { msg.send(p, "no-room"); return; }
        } else {
            room = plugin.rooms().get(arg);
            if (room == null) { msg.send(p, "room-not-found", "%room%", arg); return; }
            if (!room.mode.isTeam()) { msg.send(p, "mode-no-join"); return; }
            if (!room.enabled || !modeEnabled(room.mode)) { msg.send(p, "room-disabled"); return; }
            if (!room.isReady()) { msg.send(p, "room-not-ready", "%missing%", String.join(", ", room.missing())); return; }
        }
        synchronized (room) {
            Match m = room.match;
            if (m == null) {
                m = new Match(plugin, room, false);
                room.match = m;
            } else {
                if (m.duel || m.state != Match.State.WAITING) { msg.send(p, "room-in-progress"); return; }
                if (m.players.size() >= m.capacity()) { msg.send(p, "room-full"); return; }
            }
            m.addPlayer(p);
        }
    }

    public void leave(Player p) {
        Match m = matchOf(p);
        if (m == null) { plugin.messages().send(p, "not-in-room"); return; }
        if (m.state == Match.State.FIGHTING && !plugin.cfg("config").getBoolean("match.allow-leave-during-fight", true)) {
            plugin.messages().send(p, "cannot-leave");
            return;
        }
        m.leave(p.getUniqueId(), false);
        plugin.messages().send(p, "left-room");
    }

    public void handleDisconnect(Player p) {
        Match m = matchOf(p);
        if (m != null) m.leave(p.getUniqueId(), true);
    }

    public void shutdown() {
        for (Match m : new HashSet<>(byPlayer.values())) m.forceEnd("match-cancelled-admin");
    }
}
