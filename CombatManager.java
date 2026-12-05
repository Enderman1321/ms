package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pl.minestar.core.Text;

import java.util.*;

/**
 * Combat tag + sledzenie asyst.
 * Autor: n_2_
 */
final class CombatManager {

    private final SkyPvPPlugin plugin;
    private final Map<UUID, Long> until = new HashMap<>();
    private final Map<UUID, UUID> opponent = new HashMap<>();
    /** ofiara -> (atakujacy -> czas ostatniego uderzenia) */
    private final Map<UUID, Map<UUID, Long>> damagers = new HashMap<>();
    private final Map<UUID, Long> protectedUntil = new HashMap<>();

    CombatManager(SkyPvPPlugin plugin) {
        this.plugin = plugin;
        // actionbar z licznikiem walki
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (isTagged(p)) p.sendActionBar(Text.c("&c⚔ Walka: &f" + remaining(p) + "s"));
            }
        }, 20L, 20L);
    }

    void tag(Player a, Player b) {
        tagOne(a, b);
        tagOne(b, a);
        damagers.computeIfAbsent(b.getUniqueId(), k -> new HashMap<>()).put(a.getUniqueId(), System.currentTimeMillis());
    }

    private void tagOne(Player p, Player other) {
        long ms = plugin.getConfig().getInt("combat-tag-seconds", 15) * 1000L;
        boolean was = isTagged(p);
        until.put(p.getUniqueId(), System.currentTimeMillis() + ms);
        opponent.put(p.getUniqueId(), other.getUniqueId());
        if (!was) plugin.core().send(p, "&cJestes w walce! Nie wylogowuj sie i nie uzywaj komend.");
    }

    boolean isTagged(Player p) {
        Long t = until.get(p.getUniqueId());
        if (t == null) return false;
        if (t < System.currentTimeMillis()) {
            until.remove(p.getUniqueId());
            opponent.remove(p.getUniqueId());
            return false;
        }
        return true;
    }

    int remaining(Player p) {
        Long t = until.get(p.getUniqueId());
        if (t == null) return 0;
        return (int) Math.max(0, (t - System.currentTimeMillis() + 999) / 1000);
    }

    Player opponent(Player p) {
        if (!isTagged(p)) return null;
        UUID o = opponent.get(p.getUniqueId());
        return o == null ? null : Bukkit.getPlayer(o);
    }

    /** Gracze, ktorzy ostatnio bili ofiare (bez zabojcy) - do asyst. */
    List<Player> assists(Player victim, Player killer) {
        List<Player> out = new ArrayList<>();
        Map<UUID, Long> m = damagers.get(victim.getUniqueId());
        if (m == null) return out;
        long window = plugin.getConfig().getInt("assist-window-seconds", 10) * 1000L;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> e : m.entrySet()) {
            if (now - e.getValue() > window) continue;
            if (killer != null && e.getKey().equals(killer.getUniqueId())) continue;
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null && !p.equals(victim)) out.add(p);
        }
        return out;
    }

    void untag(Player p) {
        until.remove(p.getUniqueId());
        opponent.remove(p.getUniqueId());
    }

    void clear(Player p) {
        untag(p);
        damagers.remove(p.getUniqueId());
    }

    // ---------- ochrona po wejsciu na arene ----------
    void protect(Player p, int seconds) {
        protectedUntil.put(p.getUniqueId(), System.currentTimeMillis() + seconds * 1000L);
    }

    boolean isProtected(Player p) {
        Long t = protectedUntil.get(p.getUniqueId());
        if (t == null) return false;
        if (t < System.currentTimeMillis()) {
            protectedUntil.remove(p.getUniqueId());
            return false;
        }
        return true;
    }

    void unprotect(Player p) {
        protectedUntil.remove(p.getUniqueId());
    }
}
