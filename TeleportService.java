package pl.minestar.essentials;

import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import pl.minestar.core.Text;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Teleportacje z odliczaniem, anulowane ruchem lub walka.
 * Autor: n_2_
 */
public final class TeleportService {

    private final EssentialsPlugin plugin;
    private final Map<UUID, BukkitRunnable> pending = new HashMap<>();

    public TeleportService(EssentialsPlugin plugin) {
        this.plugin = plugin;
    }

    public void teleport(Player p, Location dest, String what) {
        if (dest == null || dest.getWorld() == null) {
            plugin.msg(p, "&cCel teleportacji jest nieprawidlowy.");
            return;
        }
        boolean bypass = p.hasPermission("minestar.essentials.bypass");
        if (!bypass && plugin.core().inCombat(p)) {
            plugin.msg(p, "&cNie mozesz sie teleportowac podczas walki!");
            return;
        }
        int warm = bypass ? 0 : plugin.getConfig().getInt("teleport.warmup", 3);
        cancel(p, false);
        if (warm <= 0) {
            go(p, dest, what);
            return;
        }
        final Location start = p.getLocation();
        BukkitRunnable r = new BukkitRunnable() {
            int left = warm;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    pending.remove(p.getUniqueId());
                    cancel();
                    return;
                }
                if (moved(start, p.getLocation())) {
                    plugin.msg(p, "&cTeleportacja anulowana - ruszyles sie.");
                    pending.remove(p.getUniqueId());
                    cancel();
                    return;
                }
                if (plugin.core().inCombat(p)) {
                    plugin.msg(p, "&cTeleportacja anulowana - jestes w walce.");
                    pending.remove(p.getUniqueId());
                    cancel();
                    return;
                }
                if (left <= 0) {
                    pending.remove(p.getUniqueId());
                    cancel();
                    go(p, dest, what);
                    return;
                }
                p.sendActionBar(Text.c("&bTeleportacja za &f" + left + "s &7- nie ruszaj sie"));
                left--;
            }
        };
        pending.put(p.getUniqueId(), r);
        r.runTaskTimer(plugin, 0L, 20L);
    }

    private void go(Player p, Location dest, String what) {
        p.teleportAsync(dest).thenAccept(ok -> {
            if (ok) {
                p.sendActionBar(Component.empty());
                plugin.msg(p, "&aTeleportowano: &f" + what);
            }
        });
    }

    private static boolean moved(Location a, Location b) {
        if (a.getWorld() != b.getWorld()) return true;
        return a.getBlockX() != b.getBlockX() || a.getBlockY() != b.getBlockY() || a.getBlockZ() != b.getBlockZ();
    }

    public void cancel(Player p, boolean notify) {
        BukkitRunnable r = pending.remove(p.getUniqueId());
        if (r != null) {
            r.cancel();
            if (notify) plugin.msg(p, "&cTeleportacja anulowana.");
        }
    }
}
