package com.squacks.rooms.game;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.model.RoomMode;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;

/** Sistema de retos: SOLO 1vs1. */
public class ChallengeManager {
    private static final class Challenge {
        final UUID from, to;
        Challenge(UUID from, UUID to) { this.from = from; this.to = to; }
    }

    private final SquackSRooms plugin;
    private final Map<UUID, Challenge> byTarget = new HashMap<>();

    public ChallengeManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    private void blocked(Player who, String problem, boolean self) {
        if (problem.equals("busy")) plugin.messages().send(who, self ? "busy-self" : "busy-target");
        else plugin.messages().send(who, self ? "pvp-blocked" : "pvp-blocked-target",
                "%time%", String.valueOf(plugin.combat().remaining(self ? who : who)));
    }

    public void send(Player from, String targetName) {
        var msg = plugin.messages();
        Player to = Bukkit.getPlayerExact(targetName);
        if (to == null) { msg.send(from, "player-not-found", "%player%", targetName); return; }
        if (to == from) { msg.send(from, "cannot-self"); return; }
        if (!plugin.games().modeEnabled(RoomMode.ONE)) { msg.send(from, "mode-disabled"); return; }
        String p1 = plugin.games().problem(from);
        if (p1 != null) {
            if (p1.equals("busy")) msg.send(from, "busy-self");
            else msg.send(from, "pvp-blocked", "%time%", String.valueOf(plugin.combat().remaining(from)));
            return;
        }
        String p2 = plugin.games().problem(to);
        if (p2 != null) {
            if (p2.equals("busy")) msg.send(from, "busy-target", "%player%", to.getName());
            else msg.send(from, "pvp-blocked-target", "%player%", to.getName());
            return;
        }
        for (Challenge c : byTarget.values()) if (c.from.equals(from.getUniqueId())) { msg.send(from, "challenge-pending"); return; }
        if (byTarget.containsKey(to.getUniqueId())) { msg.send(from, "target-has-pending", "%player%", to.getName()); return; }
        if (!plugin.games().hasDuelRoom()) { msg.send(from, "no-room"); return; }

        Challenge c = new Challenge(from.getUniqueId(), to.getUniqueId());
        byTarget.put(to.getUniqueId(), c);
        int secs = plugin.cfg("config").getInt("timers.challenge-expire", 30);
        msg.send(from, "challenge-sent", "%player%", to.getName(), "%seconds%", String.valueOf(secs));
        msg.send(to, "challenge-received", "%player%", from.getName(), "%seconds%", String.valueOf(secs));

        TextComponent line = new TextComponent("");
        TextComponent ok = new TextComponent(msg.raw("challenge-btn-accept"));
        ok.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/retar aceptar " + from.getName()));
        ok.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(msg.raw("challenge-btn-accept-hover"))));
        TextComponent no = new TextComponent(msg.raw("challenge-btn-deny"));
        no.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/retar rechazar"));
        no.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, new Text(msg.raw("challenge-btn-deny-hover"))));
        line.addExtra(ok);
        line.addExtra(new TextComponent("  "));
        line.addExtra(no);
        to.spigot().sendMessage(line);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (byTarget.get(to.getUniqueId()) == c) {
                byTarget.remove(to.getUniqueId());
                Player f = Bukkit.getPlayer(c.from);
                if (f != null) msg.send(f, "challenge-expired-target", "%player%", to.getName());
                Player t = Bukkit.getPlayer(c.to);
                if (t != null) msg.send(t, "challenge-expired");
            }
        }, secs * 20L);
    }

    private Challenge find(Player target, String fromName) {
        Challenge c = byTarget.get(target.getUniqueId());
        if (c == null) return null;
        if (fromName != null) {
            Player f = Bukkit.getPlayer(c.from);
            if (f == null || !f.getName().equalsIgnoreCase(fromName)) return null;
        }
        return c;
    }

    public void accept(Player target, String fromName) {
        var msg = plugin.messages();
        Challenge c = find(target, fromName);
        if (c == null) { msg.send(target, "no-challenge"); return; }
        Player from = Bukkit.getPlayer(c.from);
        byTarget.remove(target.getUniqueId());
        if (from == null) { msg.send(target, "player-not-found", "%player%", "?"); return; }
        String p1 = plugin.games().problem(from), p2 = plugin.games().problem(target);
        if (p1 != null || p2 != null) {
            msg.send(target, p2 != null ? (p2.equals("busy") ? "busy-self" : "pvp-blocked") : "busy-target",
                    "%time%", String.valueOf(plugin.combat().remaining(target)), "%player%", from.getName());
            msg.send(from, p1 != null ? (p1.equals("busy") ? "busy-self" : "pvp-blocked") : "busy-target",
                    "%time%", String.valueOf(plugin.combat().remaining(from)), "%player%", target.getName());
            return;
        }
        msg.send(from, "challenge-accepted", "%player%", target.getName());
        if (!plugin.games().startDuel(from, target)) {
            msg.send(from, "no-room-free");
            msg.send(target, "no-room-free");
        }
    }

    public void deny(Player target) {
        Challenge c = byTarget.remove(target.getUniqueId());
        if (c == null) { plugin.messages().send(target, "no-challenge"); return; }
        plugin.messages().send(target, "challenge-denied");
        Player f = Bukkit.getPlayer(c.from);
        if (f != null) plugin.messages().send(f, "challenge-denied-target", "%player%", target.getName());
    }

    public void cancelFor(Player p) {
        byTarget.remove(p.getUniqueId());
        byTarget.values().removeIf(c -> c.from.equals(p.getUniqueId()));
    }
}
