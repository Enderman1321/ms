package pl.minestar.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * MineStarCore - wspolna biblioteka: statystyki, ekonomia, wiadomosci, punkty swiata.
 * Autor: n_2_
 */
public final class MineStarCore extends JavaPlugin {

    private static MineStarCore instance;

    private StatsService stats;
    private final Map<String, List<Location>> points = new ConcurrentHashMap<>();
    private volatile Predicate<Player> combatCheck = p -> false;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        stats = new StatsService(this);

        Bukkit.getScheduler().runTaskTimer(this, stats::saveAsync, 20L * 60 * 2, 20L * 60 * 2);

        getLogger().info("=======================================");
        getLogger().info(" MineStarCore " + getPluginMeta().getVersion() + " - autor: n_2_");
        getLogger().info("=======================================");
    }

    @Override
    public void onDisable() {
        if (stats != null) stats.saveNow();
    }

    public static MineStarCore get() {
        return instance;
    }

    public StatsService stats() {
        return stats;
    }

    // ---------- wiadomosci ----------
    public String prefix() {
        return getConfig().getString("prefix", "&b&lMineStar &8» &7");
    }

    public void send(CommandSender to, String msg) {
        to.sendMessage(Text.c(prefix() + msg));
    }

    public void broadcast(String msg) {
        Bukkit.broadcast(Text.c(prefix() + msg));
    }

    // ---------- walka (ustawiane przez MineStarSkyPvP) ----------
    public void setCombatCheck(Predicate<Player> check) {
        this.combatCheck = check == null ? p -> false : check;
    }

    public boolean inCombat(Player p) {
        return combatCheck.test(p);
    }

    // ---------- punkty swiata (spawn, areny, skrzynki) ----------
    public void setPoints(String key, List<Location> list) {
        points.put(key.toLowerCase(), new ArrayList<>(list));
    }

    public List<Location> points(String key) {
        List<Location> l = points.get(key.toLowerCase());
        return l == null ? List.of() : Collections.unmodifiableList(l);
    }

    public Location firstPoint(String key) {
        List<Location> l = points(key);
        return l.isEmpty() ? null : l.get(0).clone();
    }

    public Location randomPoint(String key) {
        List<Location> l = points(key);
        return l.isEmpty() ? null : l.get(new Random().nextInt(l.size())).clone();
    }
}
