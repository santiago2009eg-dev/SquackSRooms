package com.squacks.rooms.gui;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.game.Match;
import com.squacks.rooms.manager.EffectManager;
import com.squacks.rooms.manager.SoundManager;
import com.squacks.rooms.model.Room;
import com.squacks.rooms.model.RoomMode;
import com.squacks.rooms.model.Team;
import com.squacks.rooms.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public class Menus implements Listener {
    private static final String[] WALL = {"IRON_BARS", "GLASS", "BARRIER", "WHITE_STAINED_GLASS", "RED_STAINED_GLASS",
            "BLUE_STAINED_GLASS", "STONE_BRICKS", "OBSIDIAN", "NETHER_BRICK_FENCE"};
    private static final String[][] MAIN = {
            {"rooms", "&6Rooms", "ARMOR_STAND"}, {"modes", "&6Modalidades", "DIAMOND_SWORD"}, {"teams", "&6Equipos", "RED_BANNER"},
            {"cages", "&6Jaulas", "IRON_BARS"}, {"zones", "&6Zonas", "BLAZE_ROD"}, {"effects", "&6Efectos", "FIREWORK_ROCKET"},
            {"sounds", "&6Sonidos", "NOTE_BLOCK"}, {"potions", "&6Pociones", "POTION"}, {"timers", "&6Temporizadores", "CLOCK"},
            {"general", "&6Configuracion general", "COMPARATOR"}};
    private static final int[] MAIN_SLOTS = {10, 11, 12, 13, 14, 15, 16, 20, 22, 24};

    private final SquackSRooms plugin;

    public Menus(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    public static final class Holder implements InventoryHolder {
        final String type;
        final Match match;
        final Map<Integer, String> targets = new HashMap<>();
        final List<Setting> settings = new ArrayList<>();
        final List<String> rooms = new ArrayList<>();
        Inventory inv;

        Holder(String type, Match match) {
            this.type = type;
            this.match = match;
        }

        @Override
        public Inventory getInventory() { return inv; }
    }

    private ItemStack item(Material m, String name, String... lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(Util.color(name));
        List<String> l = new ArrayList<>();
        for (String s : lore) l.add(Util.color(s));
        meta.setLore(l);
        it.setItemMeta(meta);
        return it;
    }

    private Material mat(String n) {
        Material m = Material.matchMaterial(n);
        return m == null ? Material.STONE : m;
    }

    // ---------- menu principal ----------
    public void openMain(Player p) {
        Holder h = new Holder("main", null);
        h.inv = Bukkit.createInventory(h, 36, Util.color("&8SquackSRooms &7| Panel"));
        for (int i = 0; i < MAIN.length; i++) {
            h.inv.setItem(MAIN_SLOTS[i], item(mat(MAIN[i][2]), MAIN[i][1], "&7Clic para abrir"));
            h.targets.put(MAIN_SLOTS[i], MAIN[i][0]);
        }
        p.openInventory(h.inv);
    }

    // ---------- rooms ----------
    public void openRooms(Player p) {
        Holder h = new Holder("rooms", null);
        int n = plugin.rooms().all().size();
        int size = Math.min(54, (n / 9 + 1) * 9);
        h.inv = Bukkit.createInventory(h, size, Util.color("&8Rooms"));
        int i = 0;
        for (Room r : plugin.rooms().all()) {
            if (i >= size - 1) break;
            Match m = r.match;
            h.inv.setItem(i, item(r.mode.isTeam() ? Material.RED_BANNER : Material.IRON_SWORD, "&e" + r.name,
                    "&7Modalidad: &f" + r.mode.label, "&7Activa: " + (r.enabled ? "&aSi" : "&cNo"),
                    "&7Lista: " + (r.isReady() ? "&aSi" : "&cNo &7(" + String.join(", ", r.missing()) + ")"),
                    "&7Estado: &f" + (m == null ? "LIBRE" : m.state.name()),
                    "&8Izq: activar/desactivar | Der: info", "&8Shift+izq: teletransportarme"));
            h.rooms.add(r.name);
            i++;
        }
        h.inv.setItem(size - 1, item(Material.BARRIER, "&cVolver"));
        p.openInventory(h.inv);
    }

    // ---------- seleccion de equipo ----------
    public void openTeamSelect(Player p, Match m) {
        Holder h = new Holder("team", m);
        h.inv = Bukkit.createInventory(h, 9, Util.color("&8Elige tu equipo"));
        for (Team t : Team.values()) {
            List<String> lore = new ArrayList<>();
            lore.add("&7Jugadores: &f" + m.count(t) + "/" + m.room.mode.teamSize);
            for (String n : m.names(t)) lore.add("&8- &7" + n);
            lore.add(m.count(t) >= m.room.mode.teamSize ? "&cEquipo completo" : "&aClic para unirte");
            h.inv.setItem(t == Team.RED ? 2 : 6, item(t == Team.RED ? Material.RED_WOOL : Material.BLUE_WOOL,
                    plugin.teamName(t), lore.toArray(new String[0])));
        }
        h.inv.setItem(4, item(Material.BARRIER, "&cSalir de la room"));
        p.openInventory(h.inv);
    }

    // ---------- menus de ajustes ----------
    private List<Setting> settingsFor(String id) {
        List<Setting> l = new ArrayList<>();
        switch (id) {
            case "modes":
                for (RoomMode m : RoomMode.values())
                    l.add(Setting.bool("config", "modes." + m.name() + ".enabled", "Modalidad " + m.label, Material.DIAMOND_SWORD));
                break;
            case "teams":
                l.add(Setting.bool("teams", "friendly-fire", "Fuego amigo", Material.IRON_SWORD));
                l.add(Setting.bool("teams", "glow.enabled", "Brillo por equipo (ProtocolLib)", Material.GLOWSTONE));
                l.add(Setting.integer("teams", "team-select-timeout", "Tiempo para elegir equipo (s, 0=sin limite)", Material.CLOCK, 5, 0, 300));
                break;
            case "cages":
                l.add(Setting.choice("cages", "defaults.wall-material", "Material de paredes", Material.IRON_BARS, WALL));
                l.add(Setting.choice("cages", "defaults.roof-material", "Material del techo", Material.GLASS, WALL));
                l.add(Setting.choice("cages", "defaults.division-material", "Material de la division", Material.GLASS_PANE, WALL));
                l.add(Setting.bool("cages", "defaults.division-enabled", "Division entre equipos", Material.OAK_FENCE));
                l.add(Setting.bool("cages", "defaults.include-floor", "Incluir suelo", Material.STONE_SLAB));
                l.add(Setting.bool("cages", "animation.enabled", "Animacion de cierre/apertura", Material.PISTON));
                l.add(Setting.integer("cages", "animation.blocks-per-tick", "Bloques por tick (animacion)", Material.REPEATER, 4, 1, 200));
                l.add(Setting.bool("cages", "animation.particles", "Particulas de animacion", Material.FIREWORK_STAR));
                l.add(Setting.choice("cages", "release-mode", "Al abrir: liberar", Material.ENDER_PEARL, "OPEN", "CENTER"));
                break;
            case "zones":
                l.add(Setting.choice("config", "zones.out-of-bounds", "Al salir de la arena", Material.BARRIER, "TELEPORT_CENTER", "BLOCK", "DAMAGE", "ELIMINATE"));
                l.add(Setting.decimal("config", "zones.damage-amount", "Dano por salir (modo DAMAGE)", Material.REDSTONE, 0.5, 0.5, 20));
                l.add(Setting.bool("config", "protection.block-modify", "Permitir romper/colocar en partida", Material.IRON_PICKAXE));
                break;
            case "effects":
                for (String ev : EffectManager.EVENTS)
                    l.add(Setting.bool("effects", "effects." + ev + ".enabled", "Efectos: " + ev, Material.FIREWORK_ROCKET));
                break;
            case "sounds":
                for (String ev : SoundManager.EVENTS) {
                    l.add(Setting.bool("sounds", "events." + ev + ".enabled", "Sonido " + ev, Material.NOTE_BLOCK));
                    l.add(Setting.decimal("sounds", "events." + ev + ".volume", ev + " - volumen", Material.JUKEBOX, 0.1, 0, 2));
                    l.add(Setting.decimal("sounds", "events." + ev + ".pitch", ev + " - pitch", Material.BELL, 0.1, 0.5, 2));
                }
                break;
            case "potions":
                l.add(Setting.bool("potions", "enabled", "Eliminar pociones al entrar", Material.POTION));
                l.add(Setting.choice("potions", "mode", "Que efectos eliminar", Material.BREWING_STAND, "ALL", "POSITIVE", "NEGATIVE", "SPECIFIC"));
                l.add(Setting.bool("potions", "remove-during-match", "Bloquear efectos durante la partida", Material.MILK_BUCKET));
                break;
            case "timers":
                l.add(Setting.integer("config", "timers.challenge-expire", "Expiracion de retos (s)", Material.PAPER, 5, 5, 300));
                l.add(Setting.integer("config", "timers.duel-countdown", "Cuenta regresiva 1vs1 (s)", Material.CLOCK, 1, 1, 60));
                l.add(Setting.integer("config", "timers.prep-time", "Preparacion en jaula (s)", Material.CLOCK, 1, 3, 120));
                l.add(Setting.integer("config", "timers.end-delay", "Espera al terminar (s)", Material.CLOCK, 1, 1, 60));
                l.add(Setting.integer("config", "timers.pvp-tag", "Duracion etiqueta PvP (s)", Material.IRON_SWORD, 1, 1, 300));
                l.add(Setting.integer("config", "timers.pvp-cooldown", "Espera tras PvP (s)", Material.HOPPER, 1, 0, 300));
                l.add(Setting.integer("config", "timers.title-countdown-from", "Titulo de cuenta desde (s)", Material.NAME_TAG, 1, 1, 10));
                l.add(Setting.integer("teams", "team-select-timeout", "Tiempo para elegir equipo (s)", Material.WHITE_WOOL, 5, 0, 300));
                break;
            default:
                l.add(Setting.bool("config", "match.spectate-eliminated", "Eliminados como espectadores", Material.ENDER_EYE));
                l.add(Setting.bool("config", "match.heal-on-start", "Curar al empezar", Material.GOLDEN_APPLE));
                l.add(Setting.bool("config", "match.restore-heal", "Curar al terminar", Material.APPLE));
                l.add(Setting.bool("config", "match.clear-effects-on-finish", "Limpiar efectos al terminar", Material.MILK_BUCKET));
                l.add(Setting.bool("config", "match.allow-leave-during-fight", "Permitir /sqrooms leave en combate", Material.OAK_DOOR));
                l.add(Setting.choice("config", "match.return-to", "Volver a", Material.COMPASS, "ORIGIN", "EXIT"));
        }
        return l;
    }

    public void openSettings(Player p, String id) {
        Holder h = new Holder("settings:" + id, null);
        h.settings.addAll(settingsFor(id));
        int n = h.settings.size();
        int size = Math.min(54, (n / 9 + 1) * 9);
        h.inv = Bukkit.createInventory(h, size, Util.color("&8SquackSRooms &7| " + id));
        for (int i = 0; i < n && i < size - 1; i++) h.inv.setItem(i, h.settings.get(i).item(plugin.configs()));
        h.inv.setItem(size - 1, item(Material.BARRIER, "&cVolver"));
        p.openInventory(h.inv);
    }

    private void open(Player p, String id) {
        if (id.equals("main")) openMain(p);
        else if (id.equals("rooms")) openRooms(p);
        else openSettings(p, id);
    }

    // ---------- eventos ----------
    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player) || e.getClickedInventory() != e.getInventory()) return;
        Holder h = (Holder) e.getInventory().getHolder();
        Player p = (Player) e.getWhoClicked();
        int slot = e.getRawSlot();
        int last = e.getInventory().getSize() - 1;

        if (h.type.equals("team")) {
            Match m = h.match;
            if (slot == 4) { p.closeInventory(); plugin.games().leave(p); return; }
            Team t = slot == 2 ? Team.RED : slot == 6 ? Team.BLUE : null;
            if (t == null) return;
            boolean ok = m.chooseTeam(p, t);
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (ok) p.closeInventory();
                else if (plugin.games().matchOf(p) == m) openTeamSelect(p, m);
            });
            return;
        }
        if (!p.hasPermission("squackrooms.admin")) { p.closeInventory(); return; }
        if (h.type.equals("main")) {
            String t = h.targets.get(slot);
            if (t != null) Bukkit.getScheduler().runTask(plugin, () -> open(p, t));
            return;
        }
        if (slot == last) { Bukkit.getScheduler().runTask(plugin, () -> openMain(p)); return; }
        if (h.type.equals("rooms")) {
            if (slot < 0 || slot >= h.rooms.size()) return;
            Room r = plugin.rooms().get(h.rooms.get(slot));
            if (r == null) return;
            if (e.getClick().isShiftClick() && e.getClick().isLeftClick()) {
                Location_tp(p, r);
            } else if (e.getClick().isLeftClick()) {
                r.enabled = !r.enabled;
                plugin.rooms().save(r);
                Bukkit.getScheduler().runTask(plugin, () -> openRooms(p));
            } else {
                p.closeInventory();
                p.performCommand("sqrooms info " + r.name);
            }
            return;
        }
        String id = h.type.substring("settings:".length());
        if (slot < 0 || slot >= h.settings.size()) return;
        Setting s = h.settings.get(slot);
        s.click(plugin.configs(), e.getClick());
        e.getInventory().setItem(slot, s.item(plugin.configs()));
        if (id.equals("sounds")) {
            // la ruta es events.<ev>.<campo>: reproduce una vista previa
            String[] parts = s.path.split("\\.");
            if (parts.length == 3) plugin.sounds().preview(p, parts[1]);
        }
    }

    private void Location_tp(Player p, Room r) {
        org.bukkit.Location l = r.lobby != null ? r.lobby : r.center;
        if (l == null) { plugin.messages().send(p, "no-location"); return; }
        p.closeInventory();
        p.teleport(l);
    }
}
