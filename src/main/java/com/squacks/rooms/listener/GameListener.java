package com.squacks.rooms.listener;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.game.Match;
import com.squacks.rooms.model.PlayerData;
import com.squacks.rooms.model.Region;
import com.squacks.rooms.model.Room;
import com.squacks.rooms.model.Team;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.projectiles.ProjectileSource;

import java.util.List;
import java.util.Locale;

public class GameListener implements Listener {
    private final SquackSRooms plugin;

    public GameListener(SquackSRooms plugin) {
        this.plugin = plugin;
    }

    private Match match(Player p) { return plugin.games().matchOf(p); }

    private Player resolve(Entity damager) {
        if (damager instanceof Player) return (Player) damager;
        if (damager instanceof Projectile) {
            ProjectileSource src = ((Projectile) damager).getShooter();
            if (src instanceof Player) return (Player) src;
        }
        return null;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        plugin.games().handleDisconnect(p);
        plugin.challenges().cancelFor(p);
        plugin.rooms().clearSelection(p.getUniqueId());
    }

    // ---------- movimiento: zonas, division, limites ----------
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom(), to = e.getTo();
        if (to == null) return;
        Player p = e.getPlayer();
        Match m = match(p);
        if (m == null) return;
        PlayerData d = m.players.get(p.getUniqueId());
        if (d == null || d.out) return;
        Room r = m.room;
        if (m.duel && m.state == Match.State.COUNTDOWN) {
            if (from.getX() != to.getX() || from.getZ() != to.getZ()) {
                Location t = from.clone();
                t.setYaw(to.getYaw());
                t.setPitch(to.getPitch());
                e.setTo(t);
            }
            return;
        }
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) return;
        if (!d.alive) {
            if (r.combat != null && !r.combat.contains(to) && r.center != null) e.setTo(r.center);
            return;
        }
        switch (m.state) {
            case WAITING: case CLOSING: case COUNTDOWN: case OPENING:
                if (!m.duel && d.team != null) {
                    Region z = d.team == Team.RED ? r.redZone : r.blueZone;
                    if (z != null && !z.contains(to)) e.setCancelled(true);
                }
                break;
            case FIGHTING:
                if (r.combat != null && !r.combat.contains(to)) outOfBounds(e, p, m);
                break;
            default:
        }
    }

    private void outOfBounds(PlayerMoveEvent e, Player p, Match m) {
        String act = plugin.cfg("config").getString("zones.out-of-bounds", "TELEPORT_CENTER").toUpperCase(Locale.ROOT);
        plugin.messages().send(p, "out-of-bounds");
        switch (act) {
            case "BLOCK": e.setCancelled(true); break;
            case "DAMAGE": p.damage(plugin.cfg("config").getDouble("zones.damage-amount", 2.0)); break;
            case "ELIMINATE": Bukkit.getScheduler().runTask(plugin, () -> m.onLethal(p, null)); break;
            default: if (m.room.center != null) e.setTo(m.room.center);
        }
    }

    // ---------- dano / PvP ----------
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Player victim = (Player) e.getEntity();
        Player attacker = e instanceof EntityDamageByEntityEvent ? resolve(((EntityDamageByEntityEvent) e).getDamager()) : null;
        Match m = match(victim);
        Match am = attacker == null ? null : match(attacker);
        if (m == null) {
            if (am != null && attacker != victim) e.setCancelled(true);
            return;
        }
        PlayerData vd = m.players.get(victim.getUniqueId());
        if (vd == null || vd.out) return;
        if (m.state != Match.State.FIGHTING || !vd.alive) { e.setCancelled(true); return; }
        Player killer = null;
        if (attacker != null && attacker != victim) {
            PlayerData ad = m.players.get(attacker.getUniqueId());
            boolean ff = plugin.cfg("teams").getBoolean("friendly-fire", false);
            if (am != m || ad == null || !ad.alive || (ad.team == vd.team && !ff)) { e.setCancelled(true); return; }
            ad.damage += e.getFinalDamage();
            vd.lastAttacker = attacker.getUniqueId();
            vd.lastAttackAt = System.currentTimeMillis();
            killer = attacker;
        }
        if (victim.getHealth() - e.getFinalDamage() <= 0) {
            e.setCancelled(true);
            m.onLethal(victim, killer);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageTag(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Player v = (Player) e.getEntity();
        Player a = resolve(e.getDamager());
        if (a == null || a == v || match(v) != null || match(a) != null) return;
        plugin.combat().tag(a);
        plugin.combat().tag(v);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        Match m = match(p);
        if (m == null) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.setDeathMessage(null);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isDead()) p.spigot().respawn();
            m.onLethal(p, null);
        });
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        Match m = match((Player) e.getEntity());
        if (m != null && m.state != Match.State.FIGHTING) e.setCancelled(true);
    }

    // ---------- pociones ----------
    @EventHandler(ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent e) {
        if (!(e.getEntity() instanceof Player) || e.getNewEffect() == null) return;
        Match m = match((Player) e.getEntity());
        if (m == null || !plugin.potions().shouldRemove(e.getNewEffect().getType())) return;
        if (m.state != Match.State.FIGHTING || plugin.potions().duringMatch()) e.setCancelled(true);
    }

    // ---------- proteccion de bloques ----------
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (plugin.cages().isProtected(e.getBlock()) ||
                (match(e.getPlayer()) != null && !plugin.cfg("config").getBoolean("protection.block-modify", false))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (plugin.cages().isProtected(e.getBlock()) ||
                (match(e.getPlayer()) != null && !plugin.cfg("config").getBoolean("protection.block-modify", false))) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.cages().isProtected(b));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.cages().isProtected(b));
    }

    // ---------- anti exploits ----------
    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (match(p) == null || p.hasPermission("squackrooms.bypass")) return;
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase(Locale.ROOT);
        if (cmd.contains(":")) cmd = cmd.substring(cmd.indexOf(':') + 1);
        List<String> allowed = plugin.cfg("config").getStringList("protection.allowed-commands");
        for (String a : allowed) if (a.equalsIgnoreCase(cmd)) return;
        e.setCancelled(true);
        plugin.messages().send(p, "command-blocked");
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        if (plugin.games().isInternalTp(p.getUniqueId())) return;
        Match m = match(p);
        if (m == null) return;
        PlayerData d = m.players.get(p.getUniqueId());
        if (d == null || d.out) return;
        PlayerTeleportEvent.TeleportCause c = e.getCause();
        boolean pearl = c == PlayerTeleportEvent.TeleportCause.ENDER_PEARL || c == PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT;
        if (pearl && m.state == Match.State.FIGHTING && d.alive && m.room.combat != null && m.room.combat.contains(e.getTo())) return;
        if (p.getGameMode() == GameMode.SPECTATOR && c == PlayerTeleportEvent.TeleportCause.SPECTATE) { e.setCancelled(true); return; }
        e.setCancelled(true);
    }
}
