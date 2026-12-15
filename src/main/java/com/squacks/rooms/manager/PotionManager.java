package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;

@SuppressWarnings("deprecation")
public class PotionManager {
    public enum Mode { ALL, POSITIVE, NEGATIVE, SPECIFIC }

    private static final Set<String> NEGATIVE = Set.of("SLOW", "SLOWNESS", "SLOW_DIGGING", "MINING_FATIGUE", "CONFUSION",
            "NAUSEA", "BLINDNESS", "HUNGER", "WEAKNESS", "POISON", "WITHER", "LEVITATION", "UNLUCK", "BAD_LUCK", "DARKNESS",
            "BAD_OMEN", "HARM", "INSTANT_DAMAGE", "RAID_OMEN", "TRIAL_OMEN", "INFESTED", "OOZING", "WEAVING", "WIND_CHARGED");
    private final SquackSRooms plugin;

    public PotionManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    private YamlConfiguration y() {
        return plugin.cfg("potions");
    }

    public boolean enabled() { return y().getBoolean("enabled", true); }

    public void setEnabled(boolean v) { y().set("enabled", v); plugin.configs().save("potions"); }

    public boolean duringMatch() { return y().getBoolean("remove-during-match", false); }

    public void setDuringMatch(boolean v) { y().set("remove-during-match", v); plugin.configs().save("potions"); }

    public Mode mode() {
        try {
            return Mode.valueOf(y().getString("mode", "ALL").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return Mode.ALL;
        }
    }

    public void setMode(Mode m) { y().set("mode", m.name()); plugin.configs().save("potions"); }

    public List<String> specific() { return y().getStringList("specific"); }

    public boolean addSpecific(String name) {
        PotionEffectType t = PotionEffectType.getByName(name.toUpperCase(Locale.ROOT));
        if (t == null) return false;
        List<String> l = new ArrayList<>(specific());
        if (!l.contains(t.getName())) l.add(t.getName());
        y().set("specific", l);
        plugin.configs().save("potions");
        return true;
    }

    public boolean removeSpecific(String name) {
        PotionEffectType t = PotionEffectType.getByName(name.toUpperCase(Locale.ROOT));
        if (t == null) return false;
        List<String> l = new ArrayList<>(specific());
        boolean r = l.remove(t.getName());
        y().set("specific", l);
        plugin.configs().save("potions");
        return r;
    }

    public boolean shouldRemove(PotionEffectType type) {
        if (!enabled()) return false;
        String n = type.getName().toUpperCase(Locale.ROOT);
        switch (mode()) {
            case ALL: return true;
            case NEGATIVE: return NEGATIVE.contains(n);
            case POSITIVE: return !NEGATIVE.contains(n);
            default:
                for (String s : specific()) {
                    PotionEffectType t = PotionEffectType.getByName(s.toUpperCase(Locale.ROOT));
                    if (t != null && t.equals(type)) return true;
                }
                return false;
        }
    }

    /** Elimina los efectos configurados del jugador. */
    public void clear(Player p) {
        if (!enabled()) return;
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects()))
            if (shouldRemove(e.getType())) p.removePotionEffect(e.getType());
    }

    public static List<String> allEffectNames() {
        List<String> l = new ArrayList<>();
        for (PotionEffectType t : PotionEffectType.values()) if (t != null) l.add(t.getName());
        return l;
    }
}
