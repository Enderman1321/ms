package pl.minestar.guard;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import pl.minestar.core.MineStarCore;
import pl.minestar.core.Text;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.regex.Pattern;

/** MineStarGuard - anty-lag + ochrona czatu + anty-bot. Autor: n_2_ */
public final class GuardPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private final Map<UUID, Long> lastChat = new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<Long> joins = new ConcurrentLinkedDeque<>();
    private Pattern adPattern;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        adPattern = Pattern.compile(getConfig().getString("chat.ad-regex", "(?i)(\\d{1,3}\\.){3}\\d{1,3}"));
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("lag").setExecutor(this);
        getCommand("clearlag").setExecutor(this);
        if (getConfig().getBoolean("clear-items.enabled", true)) {
            long iv = getConfig().getInt("clear-items.interval-seconds", 120) * 20L;
            long warn = getConfig().getInt("clear-items.warn-seconds", 10) * 20L;
            Bukkit.getScheduler().runTaskTimer(this, () -> {
                if (warn > 0 && warn < iv) {
                    Bukkit.getScheduler().runTaskLater(this, () -> {}, 1L);
                }
                int n = clearItems();
                if (n > 0) MineStarCore.get().broadcast("&7Wyczyszczono &f" + n + " &7przedmiotow z ziemi.");
            }, iv, iv);
            if (warn > 0 && warn < iv) {
                Bukkit.getScheduler().runTaskTimer(this, () ->
                        MineStarCore.get().broadcast("&eZa &f" + (warn / 20) + "s &ewyczyszczenie przedmiotow z ziemi!"),
                        iv - warn, iv);
            }
        }
        getLogger().info("MineStarGuard wlaczony - autor: n_2_");
    }

    private int clearItems() {
        Set<Material> keep = new HashSet<>();
        for (String s : getConfig().getStringList("clear-items.keep")) {
            Material m = Material.matchMaterial(s);
            if (m != null) keep.add(m);
        }
        int n = 0;
        for (World w : Bukkit.getWorlds()) {
            for (Item it : w.getEntitiesByClass(Item.class)) {
                if (keep.contains(it.getItemStack().getType())) continue;
                it.remove();
                n++;
            }
        }
        return n;
    }

    // ---------- limit mobow na chunk ----------
    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        int limit = getConfig().getInt("entity-limit-per-chunk", 40);
        if (limit <= 0) return;
        Chunk c = e.getLocation().getChunk();
        int count = 0;
        for (Entity en : c.getEntities()) if (en instanceof LivingEntity && !(en instanceof Player)) count++;
        if (count >= limit) e.setCancelled(true);
    }

    // ---------- czat ----------
    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();
        if (p.hasPermission("minestar.guard.bypass")) return;
        String msg = Text.plain(e.message());
        long now = System.currentTimeMillis();
        Long last = lastChat.put(p.getUniqueId(), now);
        if (last != null && now - last < getConfig().getLong("chat.spam-delay-ms", 1200)) {
            e.setCancelled(true);
            p.sendMessage(Text.c("&cNie spamuj! Pisz wolniej."));
            return;
        }
        if (getConfig().getBoolean("chat.block-ads", true) && adPattern.matcher(msg).find()) {
            e.setCancelled(true);
            p.sendMessage(Text.c("&cReklamy sa zabronione."));
            return;
        }
        if (msg.length() >= 8) {
            long caps = msg.chars().filter(Character::isUpperCase).count();
            long letters = msg.chars().filter(Character::isLetter).count();
            if (letters > 0 && caps * 100 / letters > getConfig().getInt("chat.max-caps-percent", 70)) {
                e.setCancelled(true);
                p.sendMessage(Text.c("&cZbyt duzo wielkich liter."));
            }
        }
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { lastChat.remove(e.getPlayer().getUniqueId()); }

    // ---------- anty-bot ----------
    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent e) {
        long now = System.currentTimeMillis();
        long win = getConfig().getInt("antibot.per-seconds", 10) * 1000L;
        while (!joins.isEmpty() && now - joins.peekFirst() > win) joins.pollFirst();
        if (joins.size() >= getConfig().getInt("antibot.join-limit", 6)) {
            e.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, Text.c("&cSerwer jest chwilowo chroniony przed botami.\n&7Sprobuj za kilka sekund."));
            return;
        }
        joins.addLast(now);
    }

    // ---------- komendy ----------
    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (c.getName().equals("clearlag")) {
            if (!s.hasPermission("minestar.admin")) { s.sendMessage(Text.c("&cBrak uprawnien.")); return true; }
            s.sendMessage(Text.c("&aWyczyszczono &f" + clearItems() + " &aprzedmiotow."));
            return true;
        }
        Runtime r = Runtime.getRuntime();
        double[] tps = Bukkit.getTPS();
        s.sendMessage(Text.c("&bTPS: &f" + String.format(Locale.US, "%.2f", Math.min(20, tps[0]))
                + " &7| RAM: &f" + (r.totalMemory() - r.freeMemory()) / 1048576 + "/" + r.maxMemory() / 1048576 + " MB"));
        return true;
    }
}
