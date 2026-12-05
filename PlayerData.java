package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

/**
 * Dane SkyPvP: cooldowny kitow, nagroda dzienna, bounty. Zapis asynchroniczny.
 * Autor: n_2_
 */
final class PlayerData {

    private final SkyPvPPlugin plugin;
    private final File file;
    private final YamlConfiguration yml;
    private volatile boolean dirty;

    PlayerData(SkyPvPPlugin plugin) {
        this.plugin = plugin;
        plugin.getDataFolder().mkdirs();
        file = new File(plugin.getDataFolder(), "data.yml");
        yml = YamlConfiguration.loadConfiguration(file);
    }

    long kitReady(UUID id, String kit) {
        return yml.getLong("kitcd." + id + "." + kit, 0L);
    }

    void setKitReady(UUID id, String kit, long epochMs) {
        yml.set("kitcd." + id + "." + kit, epochMs);
        dirty = true;
    }

    long lastDaily(UUID id) {
        return yml.getLong("daily." + id, -1L);
    }

    void setLastDaily(UUID id, long epochDay) {
        yml.set("daily." + id, epochDay);
        dirty = true;
    }

    int bounty(UUID id) {
        return yml.getInt("bounty." + id, 0);
    }

    void setBounty(UUID id, int value) {
        yml.set("bounty." + id, value <= 0 ? null : value);
        dirty = true;
    }

    void saveAsync() {
        if (!dirty) return;
        dirty = false;
        final String data = yml.saveToString();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(data));
    }

    void saveNow() {
        dirty = false;
        write(yml.saveToString());
    }

    private synchronized void write(String data) {
        try {
            Files.writeString(file.toPath(), data, StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().severe("Blad zapisu data.yml: " + e.getMessage());
        }
    }
}
