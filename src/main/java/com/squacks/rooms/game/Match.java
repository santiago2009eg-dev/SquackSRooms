package com.squacks.rooms.game;

import com.squacks.rooms.SquackSRooms;
import com.squacks.rooms.model.*;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

@SuppressWarnings("deprecation")
public class Match {
    public enum State { WAITING, CLOSING, COUNTDOWN, OPENING, FIGHTING, ENDING }

    private final SquackSRooms plugin;
    public final Room room;
    public final String id = Integer.toHexString(ThreadLocalRandom.current().nextInt(0x1000, 0xFFFFF));
    public final boolean duel;
    public volatile State state;
    public final Map<UUID, PlayerData> players = new LinkedHashMap<>();
    private final BukkitTask ticker;
    private int countdown;
    private boolean finished;

    public Match(SquackSRooms plugin, Room room, boolean duel) {
        this.plugin = plugin;
        this.room = room;
        this.duel = duel;
        this.state = duel ? State.COUNTDOWN : State.WAITING;
        this.ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    // ---------- utilidades ----------
    public int capacity() { return room.mode.teamSize * 2; }

    public int count(Team t) {
        int c = 0;
        for (PlayerData d : players.values()) if (d.team == t && !d.out) c++;
        return c;
    }

    public int aliveCount(Team t) {
        int c = 0;
        for (PlayerData d : players.values()) if (d.team == t && d.alive && !d.out) c++;
        return c;
    }

    public List<Player> online() {
        List<Player> l = new ArrayList<>();
        for (PlayerData d : players.values()) {
            if (d.out) continue;
            Player p = Bukkit.getPlayer(d.id);
            if (p != null) l.add(p);
        }
        return l;
    }

    public List<Player> teamPlayers(Team t) {
        List<Player> l = new ArrayList<>();
        for (PlayerData d : players.values()) {
            if (d.out || d.team != t) continue;
            Player p = Bukkit.getPlayer(d.id);
            if (p != null) l.add(p);
        }
        return l;
    }

    public List<String> names(Team t) {
        List<String> l = new ArrayList<>();
        for (PlayerData d : players.values()) if (d.team == t && !d.out) l.add(d.name);
        return l;
    }

    private void broadcast(String key, String... kv) {
        for (Player p : online()) plugin.messages().send(p, key, kv);
    }

    private void fx(String event, Collection<Player> focus, Collection<Player> sound) {
        plugin.effects().play(event, room, focus);
        plugin.sounds().play(event, sound);
    }

    private int timer(String k, int def) { return plugin.cfg("config").getInt("timers." + k, def); }

    private boolean cfgBool(String k, boolean def) { return plugin.cfg("config").getBoolean(k, def); }

    // ---------- entrada a room de equipos ----------
    public void addPlayer(Player p) {
        PlayerData d = new PlayerData(p);
        players.put(p.getUniqueId(), d);
        plugin.games().register(p, this);
        plugin.potions().clear(p);
        p.setGameMode(GameMode.ADVENTURE);
        p.setFallDistance(0);
        plugin.games().tp(p, room.lobby);
        plugin.messages().send(p, "joined-room", "%room%", room.name, "%mode%", room.mode.label);
        broadcast("player-joined", "%player%", p.getName(), "%count%", String.valueOf(players.size()), "%max%", String.valueOf(capacity()));
        fx("enter", List.of(p), List.of(p));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!finished && players.containsKey(p.getUniqueId())) plugin.menus().openTeamSelect(p, this);
        });
    }

    public boolean chooseTeam(Player p, Team t) {
        PlayerData d = players.get(p.getUniqueId());
        if (d == null || d.out) return false;
        if (state != State.WAITING) { plugin.messages().send(p, "team-closed"); return false; }
        if (d.team == t) return true;
        if (count(t) >= room.mode.teamSize) { plugin.messages().send(p, "team-full", "%team%", plugin.teamName(t)); return false; }
        d.team = t;
        plugin.games().tp(p, t == Team.RED ? room.redSpawn : room.blueSpawn);
        plugin.messages().send(p, "team-chosen", "%team%", plugin.teamName(t));
        broadcast("team-chosen-broadcast", "%player%", p.getName(), "%team%", plugin.teamName(t),
                "%count%", String.valueOf(count(t)), "%size%", String.valueOf(room.mode.teamSize));
        fx("team-select", List.of(p), List.of(p));
        if (count(t) == room.mode.teamSize) {
            broadcast("team-complete", "%team%", plugin.teamName(t));
            fx("team-full", teamPlayers(t), teamPlayers(t));
        }
        if (count(Team.RED) == room.mode.teamSize && count(Team.BLUE) == room.mode.teamSize) lock();
        return true;
    }

    private void lock() {
        state = State.CLOSING;
        List<Player> all = online();
        broadcast("room-closed");
        fx("room-close", all, all);
        for (Player p : all) plugin.potions().clear(p);
        plugin.glow().start(this);
        fx("cage-close", all, all);
        broadcast("cage-closing");
        plugin.cages().close(room, () -> {
            if (finished) return;
            state = State.COUNTDOWN;
            setCountdown(timer("prep-time", 10));
        });
    }

    // ---------- duelo 1vs1 ----------
    public void startDuel(Player a, Player b) {
        PlayerData da = new PlayerData(a), db = new PlayerData(b);
        da.team = Team.RED;
        db.team = Team.BLUE;
        players.put(a.getUniqueId(), da);
        players.put(b.getUniqueId(), db);
        for (Player p : List.of(a, b)) {
            plugin.games().register(p, this);
            plugin.potions().clear(p);
            p.setGameMode(GameMode.SURVIVAL);
            p.setHealth(p.getMaxHealth());
            p.setFoodLevel(20);
            plugin.games().tp(p, p == a ? room.redSpawn : room.blueSpawn);
        }
        plugin.messages().send(a, "duel-start", "%opponent%", b.getName());
        plugin.messages().send(b, "duel-start", "%opponent%", a.getName());
        fx("enter", List.of(a, b), List.of(a, b));
        state = State.COUNTDOWN;
        setCountdown(timer("duel-countdown", 5));
    }

    // ---------- ciclo ----------
    private void setCountdown(int n) {
        countdown = n;
        showCount(n);
    }

    private void showCount(int n) {
        List<Player> all = online();
        boolean title = n <= timer("title-countdown-from", 5);
        for (Player p : all) {
            plugin.messages().actionBar(p, plugin.messages().raw("countdown-actionbar", "%time%", String.valueOf(n)));
            if (title) plugin.messages().title(p, "count-title", null, "%time%", String.valueOf(n));
        }
        if (title) plugin.sounds().play("countdown", all);
    }

    private void tick() {
        if (finished) return;
        try {
            switch (state) {
                case WAITING: waitingTick(); break;
                case COUNTDOWN:
                    countdown--;
                    if (countdown <= 0) {
                        if (duel) beginFight(); else openCage();
                    } else showCount(countdown);
                    break;
                default: break;
            }
        } catch (Throwable t) {
            plugin.getLogger().severe("Error en la partida de " + room.name + ": " + t);
            t.printStackTrace();
            forceEnd("internal-error");
        }
    }

    private void waitingTick() {
        long limit = plugin.cfg("teams").getLong("team-select-timeout", 30) * 1000L;
        if (limit <= 0) return;
        long now = System.currentTimeMillis();
        List<UUID> kick = new ArrayList<>();
        for (PlayerData d : players.values()) if (d.team == null && now - d.joinedAt > limit) kick.add(d.id);
        for (UUID u : kick) {
            Player p = Bukkit.getPlayer(u);
            if (p != null) plugin.messages().send(p, "team-timeout");
            leave(u, false);
        }
    }

    private void openCage() {
        state = State.OPENING;
        List<Player> all = online();
        broadcast("cage-opening");
        fx("cage-open", all, all);
        plugin.cages().open(room, () -> {
            if (!finished) beginFight();
        });
    }

    private void beginFight() {
        state = State.FIGHTING;
        boolean center = !duel && plugin.cages().releaseCenter();
        for (Player p : online()) {
            PlayerData d = players.get(p.getUniqueId());
            if (!d.alive) continue;
            plugin.potions().clear(p);
            p.setGameMode(GameMode.SURVIVAL);
            if (cfgBool("match.heal-on-start", true)) {
                p.setHealth(p.getMaxHealth());
                p.setFoodLevel(20);
            }
            if (center && room.center != null) {
                double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                Location l = room.center.clone().add(Math.cos(a) * 2, 0, Math.sin(a) * 2);
                plugin.games().tp(p, l);
            }
            plugin.messages().title(p, "fight-title", "fight-subtitle");
        }
        List<Player> all = online();
        fx("fight-start", all, all);
    }

    // ---------- bajas y victoria ----------
    public void onLethal(Player victim, Player killer) {
        PlayerData d = players.get(victim.getUniqueId());
        if (d == null || d.out || !d.alive || state != State.FIGHTING) return;
        if (killer == null && d.lastAttacker != null && System.currentTimeMillis() - d.lastAttackAt < 10000)
            killer = Bukkit.getPlayer(d.lastAttacker);
        d.alive = false;
        d.deaths++;
        PlayerData kd = killer == null ? null : players.get(killer.getUniqueId());
        if (kd != null && kd.team != d.team) {
            kd.kills++;
            broadcast("kill-message", "%killer%", kd.name, "%victim%", d.name);
        } else broadcast("death-message", "%victim%", d.name);
        victim.setFireTicks(0);
        victim.setFallDistance(0);
        victim.setHealth(victim.getMaxHealth());
        for (PotionEffect e : new ArrayList<>(victim.getActivePotionEffects())) victim.removePotionEffect(e.getType());
        if (cfgBool("match.spectate-eliminated", true)) {
            victim.setGameMode(GameMode.SPECTATOR);
            plugin.games().tp(victim, room.center);
            plugin.messages().title(victim, "eliminated-title", "eliminated-subtitle");
        } else release(d);
        checkWin();
    }

    private void checkWin() {
        if (state != State.FIGHTING) return;
        int r = aliveCount(Team.RED), b = aliveCount(Team.BLUE);
        if (r == 0 && b == 0) end(null);
        else if (r == 0) end(Team.BLUE);
        else if (b == 0) end(Team.RED);
    }

    private void end(Team winner) {
        if (finished || state == State.ENDING) return;
        state = State.ENDING;
        plugin.glow().stop(this);
        plugin.cages().restoreNow(room);
        List<Player> win = new ArrayList<>(), lose = new ArrayList<>();
        for (Player p : online()) {
            PlayerData d = players.get(p.getUniqueId());
            if (winner != null && d.team == winner) win.add(p); else lose.add(p);
        }
        // pueden quedar jugadores ya sacados (out) que tambien reciben el resumen
        List<Player> recipients = new ArrayList<>();
        for (PlayerData d : players.values()) {
            Player p = Bukkit.getPlayer(d.id);
            if (p != null) recipients.add(p);
        }
        for (Player p : recipients) {
            if (winner == null) plugin.messages().send(p, "draw-announce");
            else plugin.messages().send(p, "win-announce", "%team%", plugin.teamName(winner));
            plugin.messages().sendRaw(p, "stats-header");
            for (PlayerData d : players.values())
                plugin.messages().sendRaw(p, "stats-line", "%player%", d.name,
                        "%team%", d.team == null ? "-" : plugin.teamName(d.team), "%kills%", String.valueOf(d.kills),
                        "%deaths%", String.valueOf(d.deaths), "%damage%", String.format(Locale.US, "%.1f", d.damage));
        }
        for (Player p : win) plugin.messages().title(p, "winner-title", "winner-subtitle");
        for (Player p : lose) plugin.messages().title(p, winner == null ? "draw-title" : "loser-title", winner == null ? "draw-subtitle" : "loser-subtitle");
        fx("victory", win, win);
        fx("defeat", lose, lose);
        Bukkit.getScheduler().runTaskLater(plugin, this::cleanup, Math.max(1, timer("end-delay", 5)) * 20L);
    }

    // ---------- salidas ----------
    public void leave(UUID id, boolean quitting) {
        PlayerData d = players.get(id);
        if (d == null || d.out) return;
        switch (state) {
            case WAITING:
                players.remove(id);
                d.out = true;
                plugin.games().unregister(id);
                Player p = Bukkit.getPlayer(id);
                if (p != null) restorePlayer(p, d);
                broadcast("player-left", "%player%", d.name, "%count%", String.valueOf(players.size()), "%max%", String.valueOf(capacity()));
                if (players.isEmpty()) finish();
                break;
            case CLOSING: case COUNTDOWN: case OPENING:
                forceEnd("match-cancelled", "%player%", d.name);
                break;
            case FIGHTING:
                if (d.alive) {
                    d.alive = false;
                    d.deaths++;
                    broadcast("player-forfeit", "%player%", d.name);
                }
                release(d);
                checkWin();
                break;
            default:
                release(d);
        }
    }

    private void release(PlayerData d) {
        if (d.out) return;
        d.out = true;
        plugin.games().unregister(d.id);
        plugin.glow().remove(d.id);
        Player p = Bukkit.getPlayer(d.id);
        if (p != null) restorePlayer(p, d);
    }

    private void restorePlayer(Player p, PlayerData d) {
        p.closeInventory();
        if (cfgBool("match.clear-effects-on-finish", true))
            for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.setGameMode(d.gameMode);
        if (cfgBool("match.restore-heal", true)) {
            p.setHealth(p.getMaxHealth());
            p.setFoodLevel(20);
        }
        Location dest = d.origin;
        if ("EXIT".equalsIgnoreCase(plugin.cfg("config").getString("match.return-to", "ORIGIN")) && room.exit != null) dest = room.exit;
        plugin.games().tp(p, dest);
    }

    private void finish() {
        finished = true;
        ticker.cancel();
        room.match = null;
    }

    private void cleanup() {
        if (finished) return;
        plugin.cages().restoreNow(room);
        for (PlayerData d : new ArrayList<>(players.values())) release(d);
        players.clear();
        finish();
    }

    /** Cancela la partida: restaura todo y libera la room. */
    public void forceEnd(String key, String... kv) {
        if (finished) return;
        if (key != null) broadcast(key, kv);
        plugin.glow().stop(this);
        plugin.cages().restoreNow(room);
        for (PlayerData d : new ArrayList<>(players.values())) release(d);
        players.clear();
        state = State.ENDING;
        finish();
    }
}
