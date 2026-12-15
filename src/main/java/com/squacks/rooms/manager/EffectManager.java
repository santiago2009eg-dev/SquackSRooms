package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.model.Room;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;
import java.util.function.Supplier;

public class EffectManager {
    public static final List<String> EVENTS = List.of("enter", "team-select", "team-full", "cage-close", "cage-open",
            "fight-start", "victory", "defeat", "room-close");
    private static final String[][] ALIASES = {
            {"SMOKE", "SMOKE_NORMAL"}, {"LARGE_SMOKE", "SMOKE_LARGE"}, {"POOF", "EXPLOSION_NORMAL"},
            {"FIREWORK", "FIREWORKS_SPARK"}, {"ENCHANT", "ENCHANTMENT_TABLE"}, {"HAPPY_VILLAGER", "VILLAGER_HAPPY"},
            {"ANGRY_VILLAGER", "VILLAGER_ANGRY"}, {"ENCHANTED_HIT", "CRIT_MAGIC"}, {"EXPLOSION_EMITTER", "EXPLOSION_HUGE"},
            {"EXPLOSION", "EXPLOSION_LARGE"}, {"DUST_PLUME", "SPELL_MOB"}, {"WITCH", "SPELL_WITCH"}, {"ENTITY_EFFECT", "SPELL_MOB"}
    };
    private final SquackSRooms plugin;
    private final Set<String> warned = new HashSet<>();

    public EffectManager(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    public Particle particle(String name) {
        if (name == null) return null;
        String n = name.toUpperCase(Locale.ROOT);
        Particle p = tryParticle(n);
        if (p != null) return p;
        for (String[] pair : ALIASES) {
            String alt = pair[0].equals(n) ? pair[1] : pair[1].equals(n) ? pair[0] : null;
            if (alt != null && (p = tryParticle(alt)) != null) return p;
        }
        if (warned.add(n)) plugin.getLogger().warning("Particula desconocida en effects.yml: " + name);
        return null;
    }

    private Particle tryParticle(String n) {
        try {
            return Particle.valueOf(n);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String str(Map<?, ?> m, String k, String d) {
        Object o = m.get(k);
        return o == null ? d : String.valueOf(o);
    }

    private static double dbl(Map<?, ?> m, String k, double d) {
        Object o = m.get(k);
        if (o instanceof Number) return ((Number) o).doubleValue();
        try {
            return o == null ? d : Double.parseDouble(String.valueOf(o));
        } catch (NumberFormatException e) {
            return d;
        }
    }

    public void play(String event, Room room, Collection<Player> focus) {
        YamlConfiguration y = plugin.cfg("effects");
        String base = "effects." + event;
        if (!y.getBoolean(base + ".enabled", true)) return;
        for (Map<?, ?> part : y.getMapList(base + ".parts")) {
            try {
                run(part, room, focus);
            } catch (Exception ex) {
                plugin.getLogger().warning("Efecto invalido en '" + event + "': " + ex.getMessage());
            }
        }
    }

    private void run(Map<?, ?> m, Room room, Collection<Player> focus) {
        String loc = str(m, "location", "CENTER").toUpperCase(Locale.ROOT);
        List<Supplier<Location>> sources = new ArrayList<>();
        switch (loc) {
            case "PLAYER": case "PLAYERS":
                for (Player p : focus) sources.add(() -> p.isOnline() ? p.getLocation() : null);
                break;
            case "CAGE":
                if (room.cage != null) sources.add(() -> room.cage.center());
                break;
            case "LOBBY": sources.add(() -> room.lobby); break;
            case "RED_SPAWN": sources.add(() -> room.redSpawn); break;
            case "BLUE_SPAWN": sources.add(() -> room.blueSpawn); break;
            default: sources.add(() -> room.center);
        }
        if (sources.isEmpty()) return;
        int duration = (int) dbl(m, "duration", 0);
        int freq = Math.max(1, (int) dbl(m, "frequency", 5));
        if (duration <= 0) {
            for (Supplier<Location> s : sources) burst(m, s.get());
            return;
        }
        new BukkitRunnable() {
            int elapsed = 0;

            @Override
            public void run() {
                for (Supplier<Location> s : sources) burst(m, s.get());
                elapsed += freq;
                if (elapsed >= duration) cancel();
            }
        }.runTaskTimer(plugin, 0L, freq);
    }

    private void burst(Map<?, ?> m, Location base) {
        if (base == null || base.getWorld() == null) return;
        String type = str(m, "type", "PARTICLE").toUpperCase(Locale.ROOT);
        double height = dbl(m, "height", 1.0);
        double intensity = dbl(m, "intensity", 1.0);
        Location l = base.clone().add(0, height, 0);
        World w = l.getWorld();
        try {
            switch (type) {
                case "LIGHTNING": w.strikeLightningEffect(base); break;
                case "EXPLOSION": w.createExplosion(l, 0F, false, false); break;
                case "CIRCLE": {
                    Particle p = particle(str(m, "particle", "FLAME"));
                    if (p == null) return;
                    double r = dbl(m, "radius", 2.0) * intensity;
                    int pts = Math.max(6, (int) dbl(m, "count", 24));
                    for (int i = 0; i < pts; i++) {
                        double a = 2 * Math.PI * i / pts;
                        w.spawnParticle(p, l.getX() + Math.cos(a) * r, l.getY(), l.getZ() + Math.sin(a) * r, 1, 0, 0, 0, dbl(m, "speed", 0));
                    }
                    break;
                }
                default: {
                    Particle p = particle(str(m, "particle", "CLOUD"));
                    if (p == null) return;
                    double s = dbl(m, "spread", 0.3);
                    w.spawnParticle(p, l, Math.max(1, (int) (dbl(m, "count", 10) * intensity)), s, s, s, dbl(m, "speed", 0.02));
                }
            }
        } catch (Exception ex) {
            // particulas que requieren datos extra (DUST, etc.) no se soportan: se ignoran
        }
    }
}
