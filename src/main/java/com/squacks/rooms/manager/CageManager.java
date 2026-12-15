package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.model.Region;
import com.squacks.rooms.model.Room;
import com.squacks.rooms.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.util.*;

/** Construye, cierra, abre y restaura la jaula y la division de equipos. */
public class CageManager {
    private record Snap(int x, int y, int z, String data) {}

    private record Target(int x, int y, int z, Material mat) {}

    private final SquackSRooms plugin;
    private final Map<String, List<Snap>> active = new HashMap<>();
    private final Map<String, Set<Long>> keys = new HashMap<>();
    private final Map<String, String> worlds = new HashMap<>();
    private final Map<String, BukkitTask> tasks = new HashMap<>();
    private final File backupDir;

    public CageManager(SquackSRooms plugin) {
        this.plugin = plugin;
        this.backupDir = new File(plugin.getDataFolder(), "backup");
    }

    private YamlConfiguration cfg() { return plugin.cfg("cages"); }

    public boolean releaseCenter() { return "CENTER".equalsIgnoreCase(cfg().getString("release-mode", "OPEN")); }

    private Material mat(Room r, String key, Material def) {
        String s = cfg().getString("cages." + r.name + "." + key, cfg().getString("defaults." + key));
        Material m = s == null ? null : Material.matchMaterial(s);
        return m != null && m.isBlock() ? m : def;
    }

    public boolean isClosed(Room r) { return active.containsKey(r.name.toLowerCase(Locale.ROOT)); }

    public boolean isProtected(Block b) {
        if (active.isEmpty()) return false;
        long k = Util.pack(b.getX(), b.getY(), b.getZ());
        for (Map.Entry<String, Set<Long>> e : keys.entrySet())
            if (b.getWorld().getName().equals(worlds.get(e.getKey())) && e.getValue().contains(k)) return true;
        return false;
    }

    // ---------- calculo de bloques ----------
    private List<int[]> divider(Room r) {
        List<int[]> out = new ArrayList<>();
        Region c = r.cage, a = r.redZone, b = r.blueZone;
        if (c == null || a == null || b == null) return out;
        int x0 = 0, x1 = -1, z0 = 0, z1 = -1;
        boolean ok = false;
        if (a.maxX < b.minX) { x0 = a.maxX + 1; x1 = b.minX - 1; z0 = c.minZ + 1; z1 = c.maxZ - 1; ok = x1 >= x0; }
        else if (b.maxX < a.minX) { x0 = b.maxX + 1; x1 = a.minX - 1; z0 = c.minZ + 1; z1 = c.maxZ - 1; ok = x1 >= x0; }
        else if (a.maxZ < b.minZ) { z0 = a.maxZ + 1; z1 = b.minZ - 1; x0 = c.minX + 1; x1 = c.maxX - 1; ok = z1 >= z0; }
        else if (b.maxZ < a.minZ) { z0 = b.maxZ + 1; z1 = a.minZ - 1; x0 = c.minX + 1; x1 = c.maxX - 1; ok = z1 >= z0; }
        if (!ok) return out;
        for (int y = c.minY; y < c.maxY; y++)
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) out.add(new int[]{x, y, z});
        return out;
    }

    private List<Target> targets(Room r) {
        Region c = r.cage;
        Material wall = mat(r, "wall-material", Material.IRON_BARS);
        Material roof = mat(r, "roof-material", Material.IRON_BARS);
        Material div = mat(r, "division-material", Material.GLASS);
        boolean floor = cfg().getBoolean("defaults.include-floor", false);
        List<Target> t = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        for (int y = c.minY; y <= c.maxY; y++)
            for (int x = c.minX; x <= c.maxX; x++)
                for (int z = c.minZ; z <= c.maxZ; z++) {
                    boolean isRoof = y == c.maxY;
                    boolean isFloor = floor && y == c.minY;
                    boolean isWall = x == c.minX || x == c.maxX || z == c.minZ || z == c.maxZ;
                    if (isRoof) { t.add(new Target(x, y, z, roof)); seen.add(Util.pack(x, y, z)); }
                    else if (isFloor || isWall) { t.add(new Target(x, y, z, wall)); seen.add(Util.pack(x, y, z)); }
                }
        if (cfg().getBoolean("defaults.division-enabled", true))
            for (int[] p : divider(r))
                if (seen.add(Util.pack(p[0], p[1], p[2]))) t.add(new Target(p[0], p[1], p[2], div));
        return t;
    }

    // ---------- cerrar ----------
    public void close(Room room, Runnable done) {
        if (room.cage == null || Bukkit.getWorld(room.cage.world) == null) { done.run(); return; }
        restoreNow(room);
        String key = room.name.toLowerCase(Locale.ROOT);
        World w = Bukkit.getWorld(room.cage.world);
        List<Target> work = new ArrayList<>();
        List<Snap> snaps = new ArrayList<>();
        Set<Long> pk = new HashSet<>();
        for (Target t : targets(room)) {
            Block b = w.getBlockAt(t.x, t.y, t.z);
            if (b.getType() == t.mat) continue;
            if (!b.getType().isAir() && b.getState() instanceof Container) continue; // no se destruyen inventarios
            snaps.add(new Snap(t.x, t.y, t.z, b.getBlockData().getAsString()));
            work.add(t);
            pk.add(Util.pack(t.x, t.y, t.z));
        }
        active.put(key, snaps);
        keys.put(key, pk);
        worlds.put(key, w.getName());
        writeBackup(key, w.getName(), snaps);

        int per = Math.max(1, cfg().getInt("animation.blocks-per-tick", 16));
        Particle part = plugin.effects().particle(cfg().getString("animation.particle", "CRIT"));
        boolean showParticles = cfg().getBoolean("animation.particles", true);
        if (!cfg().getBoolean("animation.enabled", true)) {
            for (Target t : work) w.getBlockAt(t.x, t.y, t.z).setType(t.mat, false);
            done.run();
            return;
        }
        tasks.put(key, new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                for (int n = 0; n < per && i < work.size(); n++, i++) {
                    Target t = work.get(i);
                    w.getBlockAt(t.x, t.y, t.z).setType(t.mat, false);
                    if (showParticles && part != null) w.spawnParticle(part, t.x + .5, t.y + .5, t.z + .5, 1, 0, 0, 0, 0);
                }
                if (i >= work.size()) {
                    cancel();
                    tasks.remove(key);
                    done.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    // ---------- abrir ----------
    public void open(Room room, Runnable done) {
        String key = room.name.toLowerCase(Locale.ROOT);
        List<Snap> snaps = active.get(key);
        World w = Bukkit.getWorld(worlds.getOrDefault(key, ""));
        if (snaps == null || w == null) { done.run(); return; }
        cancelTask(key);
        List<Snap> rev = new ArrayList<>(snaps);
        Collections.reverse(rev);
        int per = Math.max(1, cfg().getInt("animation.blocks-per-tick", 16));
        Particle part = plugin.effects().particle(cfg().getString("animation.particle", "CRIT"));
        boolean showParticles = cfg().getBoolean("animation.particles", true);
        if (!cfg().getBoolean("animation.enabled", true)) {
            restoreList(w, rev);
            finishRestore(key);
            done.run();
            return;
        }
        tasks.put(key, new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                for (int n = 0; n < per && i < rev.size(); n++, i++) {
                    Snap s = rev.get(i);
                    w.getBlockAt(s.x, s.y, s.z).setBlockData(Bukkit.createBlockData(s.data), false);
                    if (showParticles && part != null) w.spawnParticle(part, s.x + .5, s.y + .5, s.z + .5, 1, 0, 0, 0, 0);
                }
                if (i >= rev.size()) {
                    cancel();
                    tasks.remove(key);
                    finishRestore(key);
                    done.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    public void restoreNow(Room room) {
        String key = room.name.toLowerCase(Locale.ROOT);
        cancelTask(key);
        List<Snap> snaps = active.get(key);
        if (snaps == null) return;
        World w = Bukkit.getWorld(worlds.getOrDefault(key, ""));
        if (w != null) {
            List<Snap> rev = new ArrayList<>(snaps);
            Collections.reverse(rev);
            restoreList(w, rev);
        }
        finishRestore(key);
    }

    public void restoreAllNow() {
        for (Room r : plugin.rooms().all()) restoreNow(r);
    }

    private void cancelTask(String key) {
        BukkitTask t = tasks.remove(key);
        if (t != null) t.cancel();
    }

    private void restoreList(World w, List<Snap> list) {
        for (Snap s : list) {
            try {
                w.getBlockAt(s.x, s.y, s.z).setBlockData(Bukkit.createBlockData(s.data), false);
            } catch (IllegalArgumentException ex) {
                w.getBlockAt(s.x, s.y, s.z).setType(Material.AIR, false);
            }
        }
    }

    private void finishRestore(String key) {
        active.remove(key);
        keys.remove(key);
        worlds.remove(key);
        new File(backupDir, key + ".yml").delete();
    }

    // ---------- persistencia (restauracion tras reinicio/crash) ----------
    private void writeBackup(String key, String world, List<Snap> snaps) {
        try {
            if (!backupDir.exists()) backupDir.mkdirs();
            YamlConfiguration y = new YamlConfiguration();
            y.set("world", world);
            List<String> l = new ArrayList<>(snaps.size());
            for (Snap s : snaps) l.add(s.x + ";" + s.y + ";" + s.z + ";" + s.data);
            y.set("blocks", l);
            y.save(new File(backupDir, key + ".yml"));
        } catch (Exception e) {
            plugin.getLogger().severe("No se pudo guardar el respaldo de la jaula " + key + ": " + e.getMessage());
        }
    }

    public void restoreBackups() {
        File[] files = backupDir.listFiles((d, n) -> n.endsWith(".yml"));
        if (files == null) return;
        for (File f : files) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            World w = Bukkit.getWorld(y.getString("world", ""));
            if (w == null) continue;
            List<Snap> list = new ArrayList<>();
            for (String s : y.getStringList("blocks")) {
                String[] p = s.split(";", 4);
                if (p.length < 4) continue;
                try {
                    list.add(new Snap(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), p[3]));
                } catch (NumberFormatException ignored) {
                }
            }
            Collections.reverse(list);
            restoreList(w, list);
            f.delete();
            plugin.getLogger().info("Jaula restaurada desde respaldo: " + f.getName());
        }
    }
}
