package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.util.Util;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class Messages {
    private final SquackSRooms plugin;

    public Messages(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    private YamlConfiguration y() {
        return plugin.cfg("messages");
    }

    private String replace(String s, String... kv) {
        for (int i = 0; i + 1 < kv.length; i += 2) s = s.replace(kv[i], kv[i + 1]);
        return Util.color(s);
    }

    public String raw(String key, String... kv) {
        String s = y().getString("messages." + key);
        if (s == null) s = "&c[mensaje faltante: " + key + "]";
        return replace(s, kv);
    }

    public List<String> list(String key, String... kv) {
        List<String> out = new ArrayList<>();
        for (String s : y().getStringList("messages." + key)) out.add(replace(s, kv));
        return out;
    }

    public String prefix() {
        return Util.color(y().getString("prefix", ""));
    }

    public void send(CommandSender to, String key, String... kv) {
        String m = raw(key, kv);
        if (!m.isEmpty()) to.sendMessage(prefix() + m);
    }

    public void sendRaw(CommandSender to, String key, String... kv) {
        String m = raw(key, kv);
        if (!m.isEmpty()) to.sendMessage(m);
    }

    public void sendList(CommandSender to, String key, String... kv) {
        for (String l : list(key, kv)) to.sendMessage(l);
    }

    public void actionBar(Player p, String text) {
        p.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(text));
    }

    public void title(Player p, String titleKey, String subKey, String... kv) {
        p.sendTitle(raw(titleKey, kv), subKey == null ? "" : raw(subKey, kv), 5, 30, 10);
    }
}
