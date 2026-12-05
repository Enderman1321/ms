package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/**
 * Strefy: bezpieczny spawn i arena PvP.
 * Autor: n_2_
 */
final class Zones {

    private final SkyPvPPlugin plugin;

    Zones(SkyPvPPlugin plugin) {
        this.plugin = plugin;
    }

    Location spawn() {
        FileConfiguration c = plugin.getConfig();
        if (c.contains("spawn.world")) {
            World w = Bukkit.getWorld(c.getString("spawn.world", ""));
            if (w != null) {
                return new Location(w, c.getDouble("spawn.x"), c.getDouble("spawn.y"), c.getDouble("spawn.z"),
                        (float) c.getDouble("spawn.yaw"), (float) c.getDouble("spawn.pitch"));
            }
        }
        Location fromMap = plugin.core().firstPoint("spawn");
        if (fromMap != null && fromMap.getWorld() != null) return fromMap;
        return Bukkit.getWorlds().get(0).getSpawnLocation();
    }

    void setSpawn(Location l) {
        FileConfiguration c = plugin.getConfig();
        c.set("spawn.world", l.getWorld().getName());
        c.set("spawn.x", l.getX());
        c.set("spawn.y", l.getY());
        c.set("spawn.z", l.getZ());
        c.set("spawn.yaw", l.getYaw());
        c.set("spawn.pitch", l.getPitch());
        plugin.saveConfig();
    }

    boolean isSafe(Location l) {
        if (l == null || l.getWorld() == null) return false;
        List<String> worlds = plugin.getConfig().getStringList("safe-worlds");
        if (worlds.contains(l.getWorld().getName())) return true;
        Location s = spawn();
        if (s.getWorld() == null || !s.getWorld().equals(l.getWorld())) return false;
        double r = plugin.getConfig().getDouble("spawn-protection-radius", 25);
        return l.distanceSquared(s) <= r * r;
    }

    boolean isArena(Location l) {
        if (l == null || l.getWorld() == null) return false;
        return plugin.getConfig().getStringList("arena-worlds").contains(l.getWorld().getName());
    }

    /** Losowy punkt wejscia na arene (z mapy), a w razie braku - spawn. */
    Location arenaEntry() {
        Location p = plugin.core().randomPoint("arena");
        return p != null && p.getWorld() != null ? p : null;
    }
}
