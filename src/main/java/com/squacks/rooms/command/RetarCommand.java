package com.squacks.rooms.command;

import com.squacks.rooms.SquackSRooms;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class RetarCommand implements CommandExecutor, TabCompleter {
    private final SquackSRooms plugin;

    public RetarCommand(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player)) { plugin.messages().send(s, "player-only"); return true; }
        Player p = (Player) s;
        if (!p.hasPermission("squackrooms.play")) { plugin.messages().send(p, "no-permission"); return true; }
        if (a.length == 0) { plugin.messages().send(p, "usage-retar"); return true; }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "aceptar": case "accept": plugin.challenges().accept(p, a.length > 1 ? a[1] : null); break;
            case "rechazar": case "deny": case "reject": plugin.challenges().deny(p); break;
            default: plugin.challenges().send(p, a[0]);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        List<String> out = new ArrayList<>();
        if (a.length != 1) return out;
        String pre = a[0].toLowerCase(Locale.ROOT);
        for (String o : List.of("aceptar", "rechazar")) if (o.startsWith(pre)) out.add(o);
        for (Player p : Bukkit.getOnlinePlayers())
            if (!p.getName().equals(s.getName()) && p.getName().toLowerCase(Locale.ROOT).startsWith(pre)) out.add(p.getName());
        return out;
    }
}
