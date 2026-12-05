package pl.minestar.essentials;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Dane trwale: domy, warpy, kary, ignorowani.
 * Autor: n_2_
 */
public final class DataStore {

    private final EssentialsPlugin plugin;
    private final File homesFile, warpsFile, punishFile, ignoreFile;
    private final YamlConfiguration homes, warps, punish, ignore;

    public DataStore(EssentialsPlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        homesFile = new File(plugin.getDataFolder(), "homes.yml");
        warpsFile = new File(plugin.getDataFolder(), "warps.yml");
        punishFile = new File(plugin.getDataFolder(), "punishments.yml");
        ignoreFile = new File(plugin.getDataFolder(), "ignore.yml");
        homes = YamlConfiguration.loadConfiguration(homesFile);
        warps = YamlConfiguration.loadConfiguration(warpsFile);
        punish = YamlConfiguration.loadConfiguration(punishFile);
        ignore = YamlConfiguration.loadConfiguration(ignoreFile);
    }

    private synchronized void save(YamlConfiguration y, File f) {
        try {
            y.save(f);
        } catch (IOException e) {
            plugin.getLogger().severe("Blad zapisu " + f.getName() + ": " + e.getMessage());
        }
    }

    public synchronized void saveAll() {
        save(homes, homesFile);
        save(warps, warpsFile);
        save(punish, punishFile);
        save(ignore, ignoreFile);
    }

    // ---------- domy ----------
    public synchronized Set<String> homeNames(UUID id) {
        ConfigurationSection s = homes.getConfigurationSection(id.toString());
        return s == null ? new TreeSet<>() : new TreeSet<>(s.getKeys(false));
    }

    public synchronized Location home(UUID id, String name) {
        return homes.getLocation(id + "." + name.toLowerCase());
    }

    public synchronized void setHome(UUID id, String name, Location l) {
        homes.set(id + "." + name.toLowerCase(), l);
        save(homes, homesFile);
    }

    public synchronized boolean delHome(UUID id, String name) {
        String p = id + "." + name.toLowerCase();
        if (!homes.contains(p)) return false;
        homes.set(p, null);
        save(homes, homesFile);
        return true;
    }

    // ---------- warpy ----------
    public synchronized Set<String> warpNames() {
        return new TreeSet<>(warps.getKeys(false));
    }

    public synchronized Location warp(String name) {
        return warps.getLocation(name.toLowerCase());
    }

    public synchronized void setWarp(String name, Location l) {
        warps.set(name.toLowerCase(), l);
        save(warps, warpsFile);
    }

    public synchronized boolean delWarp(String name) {
        if (!warps.contains(name.toLowerCase())) return false;
        warps.set(name.toLowerCase(), null);
        save(warps, warpsFile);
        return true;
    }

    // ---------- kary ----------
    public record Punishment(String type, UUID target, String name, long until, String reason, String by) {
        public boolean permanent() { return until == 0; }
        public boolean active() { return until == 0 || until > System.currentTimeMillis(); }
        public long remainingSeconds() { return until == 0 ? -1 : Math.max(0, (until - System.currentTimeMillis()) / 1000); }
    }

    public synchronized void punish(String type, UUID id, String name, long seconds, String reason, String by) {
        String p = type + "." + id;
        punish.set(p + ".name", name);
        punish.set(p + ".until", seconds == 0 ? 0L : System.currentTimeMillis() + seconds * 1000L);
        punish.set(p + ".reason", reason);
        punish.set(p + ".by", by);
        save(punish, punishFile);
    }

    public synchronized Punishment getPunishment(String type, UUID id) {
        String p = type + "." + id;
        if (!punish.contains(p + ".until")) return null;
        Punishment pu = new Punishment(type, id, punish.getString(p + ".name", "?"), punish.getLong(p + ".until"),
                punish.getString(p + ".reason", "-"), punish.getString(p + ".by", "?"));
        if (!pu.active()) {
            punish.set(p, null);
            save(punish, punishFile);
            return null;
        }
        return pu;
    }

    public synchronized boolean removePunishment(String type, UUID id) {
        String p = type + "." + id;
        if (!punish.contains(p)) return false;
        punish.set(p, null);
        save(punish, punishFile);
        return true;
    }

    // ---------- ignorowanie ----------
    public synchronized boolean isIgnoring(UUID who, UUID target) {
        return ignore.getStringList(who.toString()).contains(target.toString());
    }

    /** @return true gdy teraz ignoruje. */
    public synchronized boolean toggleIgnore(UUID who, UUID target) {
        List<String> l = new ArrayList<>(ignore.getStringList(who.toString()));
        boolean now;
        if (l.remove(target.toString())) now = false;
        else {
            l.add(target.toString());
            now = true;
        }
        ignore.set(who.toString(), l);
        save(ignore, ignoreFile);
        return now;
    }
}
