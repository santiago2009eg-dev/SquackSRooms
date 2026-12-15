package com.squacks.rooms.command;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.game.Match;
import com.squacks.rooms.manager.PotionManager;
import com.squacks.rooms.manager.RoomManager;
import com.squacks.rooms.model.*;
import com.squacks.rooms.util.Util;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;

public class SqRoomsCommand implements CommandExecutor, TabCompleter {
    private static final List<String> PLAY = List.of("join", "leave", "team", "list");
    private static final List<String> ADMIN = List.of("wand", "pos1", "pos2", "create", "setarena", "setcage", "setteamzone",
            "setspawn", "setcenter", "setlobby", "setexit", "save", "delete", "info", "potions", "gui", "reload", "forcestop", "enable", "disable", "help");
    private final SquackSRooms plugin;

    public SqRoomsCommand(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    private void msg(CommandSender s, String key, String... kv) { plugin.messages().send(s, key, kv); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            plugin.messages().sendList(s, s.hasPermission("squackrooms.admin") ? "help-admin" : "help-player");
            return true;
        }
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (PLAY.contains(sub)) return playCommand(s, sub, a);
        if (!s.hasPermission("squackrooms.admin")) { msg(s, "no-permission"); return true; }
        if (!ADMIN.contains(sub)) { msg(s, "unknown-sub"); return true; }
        return adminCommand(s, sub, a);
    }

    private boolean playCommand(CommandSender s, String sub, String[] a) {
        if (sub.equals("list")) {
            msg(s, "list-header");
            for (Room r : plugin.rooms().all()) {
                Match m = r.match;
                plugin.messages().sendRaw(s, "list-line", "%room%", r.name, "%mode%", r.mode.label,
                        "%state%", m == null ? "LIBRE" : m.state.name(),
                        "%players%", m == null ? "0" : String.valueOf(m.players.size()),
                        "%ready%", r.isReady() && r.enabled ? "&aSI" : "&cNO");
            }
            return true;
        }
        if (!(s instanceof Player)) { msg(s, "player-only"); return true; }
        Player p = (Player) s;
        if (!p.hasPermission("squackrooms.play")) { msg(p, "no-permission"); return true; }
        switch (sub) {
            case "join": plugin.games().joinRoom(p, a.length > 1 ? a[1] : null); break;
            case "leave": plugin.games().leave(p); break;
            case "team": {
                Match m = plugin.games().matchOf(p);
                if (m == null || m.duel) { msg(p, "not-in-room"); break; }
                Team t = a.length > 1 ? Team.parse(a[1]) : null;
                if (t == null) plugin.menus().openTeamSelect(p, m); else m.chooseTeam(p, t);
                break;
            }
            default:
        }
        return true;
    }

    private boolean adminCommand(CommandSender s, String sub, String[] a) {
        if (sub.equals("reload")) {
            if (plugin.games().activeMatches() > 0) { msg(s, "reload-busy"); return true; }
            plugin.configs().loadAll();
            plugin.rooms().load();
            msg(s, "reload-done");
            return true;
        }
        if (sub.equals("potions")) return potions(s, a);
        if (sub.equals("list")) return true;
        if (!(s instanceof Player)) { msg(s, "player-only"); return true; }
        Player p = (Player) s;
        RoomManager rm = plugin.rooms();
        switch (sub) {
            case "wand": p.getInventory().addItem(rm.createWand()); msg(p, "wand-given"); return true;
            case "pos1": case "pos2": {
                int i = sub.equals("pos1") ? 0 : 1;
                rm.setPos(p, i, p.getLocation().getBlock().getLocation());
                msg(p, "pos-set", "%n%", String.valueOf(i + 1), "%pos%", Util.fmtPos(p.getLocation()));
                return true;
            }
            case "gui": plugin.menus().openMain(p); return true;
            case "create": {
                if (a.length < 3) { msg(p, "usage-create"); return true; }
                RoomMode mode = RoomMode.parse(a[2]);
                if (mode == null) { msg(p, "invalid-mode"); return true; }
                if (!RoomManager.validName(a[1])) { msg(p, "invalid-name"); return true; }
                if (rm.get(a[1]) != null) { msg(p, "room-exists"); return true; }
                rm.create(a[1], mode);
                msg(p, "room-created", "%room%", a[1], "%mode%", mode.label);
                return true;
            }
            case "list": return true;
            default:
        }
        // comandos que requieren sala existente
        if (a.length < 2) { msg(p, "usage-room", "%sub%", sub); return true; }
        Room r = rm.get(a[1]);
        if (r == null) { msg(p, "room-not-found", "%room%", a[1]); return true; }
        switch (sub) {
            case "setarena": case "setcage": case "setteamzone": {
                Region sel = rm.selection(p);
                if (sel == null) { msg(p, "no-selection"); return true; }
                String what;
                if (sub.equals("setarena")) { r.combat = sel; what = "arena"; }
                else if (sub.equals("setcage")) {
                    if (!r.mode.isTeam()) { msg(p, "not-team-room"); return true; }
                    r.cage = sel; what = "cage";
                } else {
                    if (!r.mode.isTeam()) { msg(p, "not-team-room"); return true; }
                    Team t = a.length > 2 ? Team.parse(a[2]) : null;
                    if (t == null) { msg(p, "invalid-team"); return true; }
                    if (t == Team.RED) r.redZone = sel; else r.blueZone = sel;
                    what = "teamzone-" + t.key;
                }
                rm.save(r);
                msg(p, "region-set", "%what%", what, "%room%", r.name, "%size%", String.valueOf(sel.volume()));
                if (r.cage != null && r.combat != null && !(r.combat.contains(r.cage.center()) )) msg(p, "warn-cage-outside");
                return true;
            }
            case "setspawn": {
                Team t = a.length > 2 ? Team.parse(a[2]) : null;
                if (t == null) { msg(p, "invalid-team"); return true; }
                if (t == Team.RED) r.redSpawn = p.getLocation(); else r.blueSpawn = p.getLocation();
                rm.save(r);
                msg(p, "spawn-set", "%team%", plugin.teamName(t), "%room%", r.name);
                return true;
            }
            case "setcenter": r.center = p.getLocation(); rm.save(r); msg(p, "center-set", "%room%", r.name); return true;
            case "setlobby": r.lobby = p.getLocation(); rm.save(r); msg(p, "lobby-set", "%room%", r.name); return true;
            case "setexit": r.exit = p.getLocation(); rm.save(r); msg(p, "exit-set", "%room%", r.name); return true;
            case "enable": case "disable": r.enabled = sub.equals("enable"); rm.save(r); msg(p, "room-toggled", "%room%", r.name, "%state%", r.enabled ? "&aactivada" : "&cdesactivada"); return true;
            case "save": {
                rm.save(r);
                if (r.isReady()) msg(p, "saved-ready", "%room%", r.name);
                else msg(p, "saved-incomplete", "%room%", r.name, "%missing%", String.join(", ", r.missing()));
                return true;
            }
            case "delete": rm.delete(r); msg(p, "room-deleted", "%room%", r.name); return true;
            case "forcestop":
                if (r.match == null) { msg(p, "no-match"); return true; }
                r.match.forceEnd("match-cancelled-admin");
                msg(p, "force-stopped", "%room%", r.name);
                return true;
            case "info": {
                Match m = r.match;
                plugin.messages().sendList(p, "info", "%room%", r.name, "%mode%", r.mode.label,
                        "%enabled%", r.enabled ? "&aSi" : "&cNo", "%ready%", r.isReady() ? "&aSi" : "&cNo",
                        "%missing%", r.missing().isEmpty() ? "-" : String.join(", ", r.missing()),
                        "%state%", m == null ? "LIBRE" : m.state.name(), "%players%", m == null ? "0" : String.valueOf(m.players.size()));
                return true;
            }
            default: return true;
        }
    }

    private boolean potions(CommandSender s, String[] a) {
        PotionManager pm = plugin.potions();
        if (a.length == 1) {
            pm.setEnabled(!pm.enabled());
            msg(s, "potions-toggled", "%state%", pm.enabled() ? "&aACTIVADA" : "&cDESACTIVADA");
            return true;
        }
        String sub = a[1].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "mode": {
                try {
                    pm.setMode(PotionManager.Mode.valueOf(a.length > 2 ? a[2].toUpperCase(Locale.ROOT) : ""));
                    msg(s, "potions-mode", "%mode%", pm.mode().name());
                } catch (IllegalArgumentException e) { msg(s, "potions-usage"); }
                break;
            }
            case "add": case "remove": {
                if (a.length < 3) { msg(s, "potions-usage"); break; }
                boolean ok = sub.equals("add") ? pm.addSpecific(a[2]) : pm.removeSpecific(a[2]);
                msg(s, ok ? "potions-list-updated" : "potions-invalid", "%effect%", a[2]);
                break;
            }
            case "during": {
                boolean v = a.length > 2 && (a[2].equalsIgnoreCase("on") || a[2].equalsIgnoreCase("true"));
                pm.setDuringMatch(v);
                msg(s, "potions-during", "%state%", v ? "&aSI" : "&cNO");
                break;
            }
            case "list":
                msg(s, "potions-status", "%state%", pm.enabled() ? "&aON" : "&cOFF", "%mode%", pm.mode().name(),
                        "%during%", pm.duringMatch() ? "SI" : "NO", "%list%", pm.specific().isEmpty() ? "-" : String.join(", ", pm.specific()));
                break;
            default: msg(s, "potions-usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        boolean admin = s.hasPermission("squackrooms.admin");
        if (a.length == 1) {
            out.addAll(PLAY);
            if (admin) out.addAll(ADMIN);
        } else if (a.length == 2) {
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (sub.equals("join")) { out.addAll(plugin.rooms().names()); out.addAll(List.of("2v2", "3v3", "4v4")); }
            else if (sub.equals("team")) out.addAll(List.of("red", "blue"));
            else if (admin && sub.equals("potions")) out.addAll(List.of("mode", "add", "remove", "during", "list"));
            else if (admin && !List.of("wand", "pos1", "pos2", "gui", "reload", "create", "list", "leave").contains(sub)) out.addAll(plugin.rooms().names());
        } else if (a.length == 3 && admin) {
            String sub = a[0].toLowerCase(Locale.ROOT);
            if (sub.equals("setteamzone") || sub.equals("setspawn")) out.addAll(List.of("red", "blue"));
            else if (sub.equals("create")) out.addAll(List.of("1v1", "2v2", "3v3", "4v4"));
            else if (sub.equals("potions")) {
                String m = a[1].toLowerCase(Locale.ROOT);
                if (m.equals("mode")) for (PotionManager.Mode x : PotionManager.Mode.values()) out.add(x.name());
                else if (m.equals("add") || m.equals("remove")) out.addAll(PotionManager.allEffectNames());
                else if (m.equals("during")) out.addAll(List.of("on", "off"));
            }
        }
        String last = a[a.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(x -> !x.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
