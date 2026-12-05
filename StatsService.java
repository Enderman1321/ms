package pl.minestar.core;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/**
 * Statystyki i monety graczy (wspoldzielone przez wszystkie pluginy MineStar).
 * Zapis: serializacja na glownym watku, zapis pliku asynchronicznie. Autor: n_2_
 */
public final class StatsService {

    private final MineStarCore plugin;
    private final File file;
    private final YamlConfiguration yml;
    private final Object ioLock = new Object();
    private volatile boolean dirty;

    StatsService(MineStarCore plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        this.file = new File(plugin.getDataFolder(), "stats.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    private static String path(UUID id, String key) {
        return "players." + id + "." + key;
    }

    public boolean exists(UUID id) {
        return yml.contains("players." + id + ".name");
    }

    public int get(UUID id, String key) {
        return yml.getInt(path(id, key), 0);
    }

    public void set(UUID id, String key, int value) {
        yml.set(path(id, key), value);
        dirty = true;
    }

    public int add(UUID id, String key, int delta) {
        int v = Math.max(0, get(id, key) + delta);
        set(id, key, v);
        return v;
    }

    public void setName(UUID id, String name) {
        yml.set(path(id, "name"), name);
        dirty = true;
    }

    public String getName(UUID id) {
        return yml.getString(path(id, "name"), "?");
    }

    public UUID findByName(String name) {
        ConfigurationSection sec = yml.getConfigurationSection("players");
        if (sec == null) return null;
        for (String k : sec.getKeys(false)) {
            if (name.equalsIgnoreCase(sec.getString(k + ".name", ""))) {
                try {
                    return UUID.fromString(k);
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        return null;
    }

    public double kdr(UUID id) {
        int k = get(id, "kills"), d = get(id, "deaths");
        return d == 0 ? k : (double) k / d;
    }

    public List<Map.Entry<String, Integer>> top(String key, int n) {
        List<Map.Entry<String, Integer>> list = new ArrayList<>();
        ConfigurationSection sec = yml.getConfigurationSection("players");
        if (sec != null) {
            for (String k : sec.getKeys(false)) {
                list.add(new AbstractMap.SimpleEntry<>(sec.getString(k + ".name", "?"), sec.getInt(k + "." + key, 0)));
            }
        }
        list.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        return list.size() > n ? new ArrayList<>(list.subList(0, n)) : list;
    }

    // ---------- ekonomia (monety) ----------
    public int balance(UUID id) {
        return get(id, "coins");
    }

    public boolean has(UUID id, int amount) {
        return balance(id) >= amount;
    }

    public boolean withdraw(UUID id, int amount) {
        if (amount < 0 || !has(id, amount)) return false;
        add(id, "coins", -amount);
        return true;
    }

    public void deposit(UUID id, int amount) {
        if (amount > 0) add(id, "coins", amount);
    }

    // ---------- zapis ----------
    /** Zapis asynchroniczny (wywolywac z glownego watku). */
    public void saveAsync() {
        if (!dirty) return;
        dirty = false;
        final String data = yml.saveToString();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(data));
    }

    /** Zapis synchroniczny (onDisable). */
    public void saveNow() {
        dirty = false;
        write(yml.saveToString());
    }

    private void write(String data) {
        synchronized (ioLock) {
            try {
                Files.writeString(file.toPath(), data, StandardCharsets.UTF_8);
            } catch (IOException e) {
                plugin.getLogger().severe("Nie mozna zapisac stats.yml: " + e.getMessage());
            }
        }
    }
}
