package com.squacks.rooms.manager;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class ConfigManager {
    public static final String[] FILES = {"config", "messages", "rooms", "arenas", "cages", "teams", "effects", "sounds", "potions"};
    private final JavaPlugin plugin;
    private final Map<String, YamlConfiguration> cfgs = new HashMap<>();

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        loadAll();
    }

    public void loadAll() {
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        for (String n : FILES) {
            File f = new File(plugin.getDataFolder(), n + ".yml");
            if (!f.exists()) plugin.saveResource(n + ".yml", false);
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            InputStream in = plugin.getResource(n + ".yml");
            if (in != null) y.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            cfgs.put(n, y);
        }
    }

    public YamlConfiguration get(String name) {
        return cfgs.get(name);
    }

    public void save(String name) {
        try {
            cfgs.get(name).save(new File(plugin.getDataFolder(), name + ".yml"));
        } catch (IOException e) {
            plugin.getLogger().severe("No se pudo guardar " + name + ".yml: " + e.getMessage());
        }
    }
}
