package pl.minestar.essentials;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import pl.minestar.core.Text;

import java.util.UUID;

/** Autor: n_2_ */
final class EssentialsListener implements Listener {

    private final EssentialsPlugin plugin;

    EssentialsListener(EssentialsPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------- bany ----------
    @EventHandler(priority = EventPriority.HIGH)
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        DataStore.Punishment p = plugin.data().getPunishment("ban", e.getUniqueId());
        if (p != null) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_BANNED, PunishCommands.banScreen(p));
        }
    }

    // ---------- czat ----------
    @EventHandler(priority = EventPriority.HIGH)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        DataStore.Punishment mute = plugin.data().getPunishment("mute", p.getUniqueId());
        if (mute != null) {
            e.setCancelled(true);
            String left = mute.permanent() ? "na zawsze" : Text.time(mute.remainingSeconds());
            plugin.msg(p, "&cJestes wyciszony (" + left + "). Powod: &f" + mute.reason());
            return;
        }
        // ignorowanie
        e.viewers().removeIf(v -> v instanceof Player vp && !vp.equals(p)
                && plugin.data().isIgnoring(vp.getUniqueId(), p.getUniqueId())
                && !p.hasPermission("minestar.essentials.ignore.exempt"));

        final String format = plugin.getConfig().getString("chat.format", "%prefix%&7%player% &8» &f");
        final String prefix = prefixFor(p);
        final boolean colors = p.hasPermission("minestar.essentials.chat.color");
        e.renderer(ChatRenderer.viewerUnaware((source, name, msg) -> {
            Component body = colors ? Text.c(Text.plain(msg)) : msg;
            return Text.c(format.replace("%prefix%", prefix).replace("%player%", source.getName())).append(body);
        }));
    }

    private String prefixFor(Player p) {
        ConfigurationSection sec = plugin.getConfig().getConfigurationSection("chat.prefixes");
        if (sec == null) return "";
        for (String key : sec.getKeys(false)) {
            String perm = sec.getString(key + ".permission", "");
            if (!perm.isEmpty() && p.hasPermission(perm)) return sec.getString(key + ".prefix", "");
        }
        return "";
    }

    // ---------- wejscie / wyjscie ----------
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        String jm = plugin.getConfig().getString("messages.join", "&8[&a+&8] &7%player%");
        e.joinMessage(jm.isEmpty() ? null : Text.c(jm.replace("%player%", p.getName())));
        for (UUID id : plugin.state().vanish) {
            Player v = Bukkit.getPlayer(id);
            if (v != null && !p.hasPermission("minestar.essentials.vanish.see")) p.hidePlayer(plugin, v);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        String qm = plugin.getConfig().getString("messages.quit", "&8[&c-&8] &7%player%");
        e.quitMessage(qm.isEmpty() ? null : Text.c(qm.replace("%player%", p.getName())));
        plugin.teleports().cancel(p, false);
        plugin.state().reply.remove(p.getUniqueId());
        plugin.state().vanish.remove(p.getUniqueId());
        plugin.state().god.remove(p.getUniqueId());
    }

    // ---------- /back ----------
    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (e.getFrom().getWorld() == null) return;
        plugin.state().back.put(e.getPlayer().getUniqueId(), e.getFrom().clone());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (p.hasPermission("minestar.essentials.back.death")) {
            plugin.state().back.put(p.getUniqueId(), p.getLocation().clone());
        }
    }

    // ---------- god / fly / vanish ----------
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p && plugin.state().god.contains(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!plugin.getConfig().getBoolean("fly.disable-on-pvp", true)) return;
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = e.getDamager() instanceof Player p ? p
                : (e.getDamager() instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Player sp ? sp : null);
        if (attacker == null) return;
        stopFly(victim);
        stopFly(attacker);
    }

    private void stopFly(Player p) {
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) return;
        if (p.hasPermission("minestar.essentials.fly.pvp")) return;
        if (p.getAllowFlight()) {
            p.setFlying(false);
            p.setAllowFlight(false);
            plugin.msg(p, "&cLatanie wylaczone - walka!");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (e.getEntity() instanceof Player p && plugin.state().vanish.contains(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }
}
