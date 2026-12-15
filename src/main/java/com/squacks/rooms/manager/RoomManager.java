package com.squacks.rooms.manager;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.model.Region;
import com.squacks.rooms.model.Room;
import com.squacks.rooms.model.RoomMode;
import com.squacks.rooms.util.Util;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public class RoomManager {
    private final SquackSRooms plugin;
    private final Map<String, Room> rooms = new LinkedHashMap<>();
    private final Map<UUID, Location[]> selections = new HashMap<>();
    private final NamespacedKey wandKey;

    public RoomManager(SquackSRooms plugin) {
        this.plugin = plugin;
        this.wandKey = new NamespacedKey(plugin, "wand");
    }

    public Collection<Room> all() { return rooms.values(); }

    public Room get(String name) { return name == null ? null : rooms.get(name.toLowerCase(Locale.ROOT)); }

    public List<String> names() {
        List<String> l = new ArrayList<>();
        for (Room r : rooms.values()) l.add(r.name);
        return l;
    }

    public static boolean validName(String n) {
        return n != null && n.matches("[A-Za-z0-9_-]{1,24}") && RoomMode.parse(n) == null;
    }

    public void load() {
        rooms.clear();
        YamlConfiguration rc = plugin.cfg("rooms"), ac = plugin.cfg("arenas"), cc = plugin.cfg("cages"), tc = plugin.cfg("teams");
        ConfigurationSection sec = rc.getConfigurationSection("rooms");
        if (sec == null) return;
        for (String name : sec.getKeys(false)) {
            RoomMode mode;
            try {
                mode = RoomMode.valueOf(sec.getString(name + ".mode", "ONE"));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Room '" + name + "' con modalidad invalida, ignorada.");
                continue;
            }
            Room r = new Room(name, mode);
            r.enabled = sec.getBoolean(name + ".enabled", true);
            r.lobby = Util.stringToLoc(sec.getString(name + ".lobby"));
            r.exit = Util.stringToLoc(sec.getString(name + ".exit"));
            String a = "arenas." + name;
            r.combat = Region.parse(ac.getString(a + ".combat"));
            r.center = Util.stringToLoc(ac.getString(a + ".center"));
            r.redSpawn = Util.stringToLoc(ac.getString(a + ".spawn-red"));
            r.blueSpawn = Util.stringToLoc(ac.getString(a + ".spawn-blue"));
            r.cage = Region.parse(cc.getString("cages." + name + ".region"));
            r.redZone = Region.parse(tc.getString("zones." + name + ".red"));
            r.blueZone = Region.parse(tc.getString("zones." + name + ".blue"));
            rooms.put(name.toLowerCase(Locale.ROOT), r);
        }
    }

    private static String reg(Region r) { return r == null ? null : r.serialize(); }

    public void save(Room r) {
        YamlConfiguration rc = plugin.cfg("rooms"), ac = plugin.cfg("arenas"), cc = plugin.cfg("cages"), tc = plugin.cfg("teams");
        String n = r.name;
        rc.set("rooms." + n + ".mode", r.mode.name());
        rc.set("rooms." + n + ".enabled", r.enabled);
        rc.set("rooms." + n + ".lobby", Util.locToString(r.lobby));
        rc.set("rooms." + n + ".exit", Util.locToString(r.exit));
        ac.set("arenas." + n + ".combat", reg(r.combat));
        ac.set("arenas." + n + ".center", Util.locToString(r.center));
        ac.set("arenas." + n + ".spawn-red", Util.locToString(r.redSpawn));
        ac.set("arenas." + n + ".spawn-blue", Util.locToString(r.blueSpawn));
        cc.set("cages." + n + ".region", reg(r.cage));
        tc.set("zones." + n + ".red", reg(r.redZone));
        tc.set("zones." + n + ".blue", reg(r.blueZone));
        for (String f : new String[]{"rooms", "arenas", "cages", "teams"}) plugin.configs().save(f);
    }

    public Room create(String name, RoomMode mode) {
        Room r = new Room(name, mode);
        rooms.put(name.toLowerCase(Locale.ROOT), r);
        save(r);
        return r;
    }

    public void delete(Room r) {
        if (r.match != null) r.match.forceEnd("match-cancelled-admin");
        plugin.cages().restoreNow(r);
        rooms.remove(r.name.toLowerCase(Locale.ROOT));
        plugin.cfg("rooms").set("rooms." + r.name, null);
        plugin.cfg("arenas").set("arenas." + r.name, null);
        plugin.cfg("cages").set("cages." + r.name, null);
        plugin.cfg("teams").set("zones." + r.name, null);
        for (String f : new String[]{"rooms", "arenas", "cages", "teams"}) plugin.configs().save(f);
    }

    // ---- seleccion con varita ----
    public void setPos(Player p, int idx, Location l) {
        selections.computeIfAbsent(p.getUniqueId(), k -> new Location[2])[idx] = l;
    }

    public Region selection(Player p) {
        Location[] s = selections.get(p.getUniqueId());
        if (s == null || s[0] == null || s[1] == null || s[0].getWorld() == null || s[0].getWorld() != s[1].getWorld()) return null;
        return Region.of(s[0], s[1]);
    }

    public void clearSelection(UUID id) { selections.remove(id); }

    public ItemStack createWand() {
        ItemStack it = new ItemStack(Material.BLAZE_ROD);
        ItemMeta m = it.getItemMeta();
        m.setDisplayName(Util.color("&6&lVarita SquackSRooms"));
        m.setLore(List.of(Util.color("&eClic izquierdo: &fPosicion 1"), Util.color("&eClic derecho: &fPosicion 2")));
        m.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(m);
        return it;
    }

    public boolean isWand(ItemStack it) {
        return it != null && it.getType() == Material.BLAZE_ROD && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }
}
