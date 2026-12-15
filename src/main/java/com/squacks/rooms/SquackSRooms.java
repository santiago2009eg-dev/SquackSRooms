package com.squacks.rooms;

import com.squacks.rooms.command.RetarCommand;
import com.squacks.rooms.command.SqRoomsCommand;
import com.squacks.rooms.game.ChallengeManager;
import com.squacks.rooms.game.GameManager;
import com.squacks.rooms.gui.Menus;
import com.squacks.rooms.listener.GameListener;
import com.squacks.rooms.listener.WandListener;
import com.squacks.rooms.manager.*;
import com.squacks.rooms.model.Team;
import com.squacks.rooms.util.Util;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class SquackSRooms extends JavaPlugin {
    private ConfigManager configs;
    private Messages messages;
    private SoundManager sounds;
    private EffectManager effects;
    private PotionManager potions;
    private GlowManager glow;
    private CombatManager combat;
    private CageManager cages;
    private RoomManager rooms;
    private GameManager games;
    private ChallengeManager challenges;
    private Menus menus;

    @Override
    public void onEnable() {
        configs = new ConfigManager(this);
        messages = new Messages(this);
        sounds = new SoundManager(this);
        effects = new EffectManager(this);
        potions = new PotionManager(this);
        glow = new GlowManager(this);
        combat = new CombatManager(this);
        cages = new CageManager(this);
        rooms = new RoomManager(this);
        games = new GameManager(this);
        challenges = new ChallengeManager(this);
        menus = new Menus(this);

        rooms.load();
        cages.restoreBackups();
        glow.init();
        combat.start();

        RetarCommand retar = new RetarCommand(this);
        getCommand("retar").setExecutor(retar);
        getCommand("retar").setTabCompleter(retar);
        SqRoomsCommand sq = new SqRoomsCommand(this);
        getCommand("sqrooms").setExecutor(sq);
        getCommand("sqrooms").setTabCompleter(sq);

        getServer().getPluginManager().registerEvents(new GameListener(this), this);
        getServer().getPluginManager().registerEvents(new WandListener(this), this);
        getServer().getPluginManager().registerEvents(menus, this);
        getLogger().info("SquackSRooms v" + getDescription().getVersion() + " por SquackS Studio - " + rooms.all().size() + " rooms cargadas.");
    }

    @Override
    public void onDisable() {
        if (games != null) games.shutdown();
        if (cages != null) cages.restoreAllNow();
        if (combat != null) combat.stop();
        if (glow != null) glow.shutdown();
    }

    public YamlConfiguration cfg(String name) { return configs.get(name); }

    public String teamName(Team t) {
        YamlConfiguration y = cfg("teams");
        return Util.color(y.getString("teams." + t.key + ".color", "&f") + y.getString("teams." + t.key + ".name", t.name()));
    }

    public ConfigManager configs() { return configs; }
    public Messages messages() { return messages; }
    public SoundManager sounds() { return sounds; }
    public EffectManager effects() { return effects; }
    public PotionManager potions() { return potions; }
    public GlowManager glow() { return glow; }
    public CombatManager combat() { return combat; }
    public CageManager cages() { return cages; }
    public RoomManager rooms() { return rooms; }
    public GameManager games() { return games; }
    public ChallengeManager challenges() { return challenges; }
    public Menus menus() { return menus; }
}
