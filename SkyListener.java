package pl.minestar.skypvp;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.*;
import org.bukkit.util.Vector;
import pl.minestar.core.StatsService;
import pl.minestar.core.Text;

import java.time.Duration;
import java.util.*;

/**
 * Wszystkie zdarzenia SkyPvP: walka, smierc, ochrona spawnu i areny, pady, GUI.
 * Autor: n_2_
 */
final class SkyListener implements Listener {

    private final SkyPvPPlugin plugin;
    private final Map<UUID, Set<Long>> placed = new HashMap<>();
    private final Map<UUID, Long> padCooldown = new HashMap<>();
    /** ofiara -> (zabojca, czas) do anty-farmy */
    private final Map<UUID, Map.Entry<UUID, Long>> lastKill = new HashMap<>();

    SkyListener(SkyPvPPlugin plugin) {
        this.plugin = plugin;
    }

    private StatsService stats() {
        return plugin.core().stats();
    }

    // ================= wejscie / wyjscie =================
    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        StatsService st = stats();
        boolean first = !st.exists(p.getUniqueId());
        if (first) st.set(p.getUniqueId(), "coins", plugin.getConfig().getInt("start-coins", 100));
        st.setName(p.getUniqueId(), p.getName());
        if (plugin.getConfig().getBoolean("teleport-on-join", true)) p.teleportAsync(plugin.zones().spawn());
        plugin.board().create(p);
        p.showTitle(Title.title(Text.c(plugin.getConfig().getString("join-title", "&b&lMINESTAR")),
                Text.c(plugin.getConfig().getString("join-subtitle", "&7SkyPvP")),
                Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(3), Duration.ofMillis(500))));
        if (first) {
            String kit = plugin.getConfig().getString("first-join-kit", "");
            if (!kit.isEmpty()) Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.gui().giveKit(p, kit), 10L);
            plugin.core().broadcast("&f" + p.getName() + " &7dolaczyl do MineStar po raz pierwszy! &8(#" + Bukkit.getOfflinePlayers().length + ")");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        if (plugin.combat().isTagged(p) && p.getHealth() > 0) {
            plugin.core().broadcast("&c" + p.getName() + " &7wylogowal sie podczas walki!");
            p.setHealth(0.0);
        }
        plugin.combat().clear(p);
        plugin.board().remove(p);
        placed.remove(p.getUniqueId());
    }

    // ================= walka =================
    private Player resolve(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player sp) return sp;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Player attacker = resolve(e.getDamager());
        if (attacker == null || attacker.equals(victim)) return;
        if (plugin.zones().isSafe(victim.getLocation()) || plugin.zones().isSafe(attacker.getLocation())) {
            e.setCancelled(true);
            plugin.core().send(attacker, "&cPvP na spawnie jest wylaczone.");
            return;
        }
        if (plugin.combat().isProtected(victim)) {
            e.setCancelled(true);
            plugin.core().send(attacker, "&cTen gracz ma jeszcze ochrone po wejsciu na arene.");
            return;
        }
        plugin.combat().unprotect(attacker);
        plugin.combat().tag(attacker, victim);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        boolean safe = plugin.zones().isSafe(p.getLocation());
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID && (safe || !plugin.zones().isArena(p.getLocation()))) {
            e.setCancelled(true);
            p.setFallDistance(0f);
            p.teleportAsync(plugin.zones().spawn());
            return;
        }
        if (safe || plugin.combat().isProtected(p)) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!plugin.combat().isTagged(p) || p.hasPermission("minestar.admin")) return;
        String cmd = e.getMessage().substring(1).split(" ")[0].toLowerCase();
        int colon = cmd.indexOf(':');
        if (colon >= 0) cmd = cmd.substring(colon + 1);
        if (!plugin.getConfig().getStringList("combat-allowed-commands").contains(cmd)) {
            e.setCancelled(true);
            plugin.core().send(p, "&cNie mozesz uzywac komend podczas walki! (&f" + plugin.combat().remaining(p) + "s&c)");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPearl(PlayerTeleportEvent e) {
        if (e.getCause() == PlayerTeleportEvent.TeleportCause.ENDER_PEARL && plugin.zones().isSafe(e.getFrom())) {
            e.setCancelled(true);
            plugin.core().send(e.getPlayer(), "&cPerel nie mozna uzywac na spawnie.");
        }
    }

    // ================= smierc =================
    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player v = e.getEntity();
        Player k = v.getKiller();
        if (k == null) k = plugin.combat().opponent(v);
        e.deathMessage(null);
        if (!plugin.getConfig().getBoolean("drop-items-on-death", true)) {
            e.setKeepInventory(true);
            e.getDrops().clear();
            e.setKeepLevel(true);
            e.setDroppedExp(0);
        }
        StatsService st = stats();
        UUID vid = v.getUniqueId();
        st.add(vid, "deaths", 1);
        int lostStreak = st.get(vid, "streak");
        st.set(vid, "streak", 0);
        List<Player> assists = plugin.combat().assists(v, k);
        plugin.combat().clear(v);

        if (k == null || k.equals(v)) {
            plugin.core().broadcast("&c" + v.getName() + " &7zginal.");
            return;
        }
        plugin.combat().untag(k);

        // anty-farma
        long window = plugin.getConfig().getInt("anti-farm-seconds", 120) * 1000L;
        Map.Entry<UUID, Long> lk = lastKill.get(vid);
        boolean farm = lk != null && lk.getKey().equals(k.getUniqueId()) && System.currentTimeMillis() - lk.getValue() < window;
        lastKill.put(vid, new AbstractMap.SimpleEntry<>(k.getUniqueId(), System.currentTimeMillis()));

        st.add(k.getUniqueId(), "kills", farm ? 0 : 1);
        if (!farm) st.add(k.getUniqueId(), "streak", 1);
        int streak = st.get(k.getUniqueId(), "streak");
        if (streak > st.get(k.getUniqueId(), "beststreak")) st.set(k.getUniqueId(), "beststreak", streak);

        String msg = "&a" + k.getName() + " &7zabil &c" + v.getName()
                + (lostStreak >= 3 ? " &8(przerwal killstreak &6" + lostStreak + "&8)" : "");
        plugin.core().broadcast(msg);

        if (farm) {
            plugin.core().send(k, "&cTen sam gracz byl niedawno zabity - brak nagrody (anty-farma).");
            return;
        }

        int reward = plugin.getConfig().getInt("kill-reward", 25);
        int bonus = Math.min(plugin.getConfig().getInt("killstreak-bonus-max", 30),
                Math.max(0, streak - 1) * plugin.getConfig().getInt("killstreak-bonus-per-kill", 2));
        int bounty = plugin.data().bounty(vid);
        if (bounty > 0) {
            plugin.data().setBounty(vid, 0);
            plugin.core().broadcast("&6" + k.getName() + " &7odebral nagrode &e" + bounty + " monet &7za glowe &c" + v.getName() + "&7!");
        }
        int total = reward + bonus + bounty;
        st.deposit(k.getUniqueId(), total);
        plugin.core().send(k, "&aZabojstwo! &e+" + total + " monet &7(killstreak: &6" + streak + "&7)");
        k.playSound(k.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);

        int assistReward = plugin.getConfig().getInt("assist-reward", 8);
        for (Player a : assists) {
            st.deposit(a.getUniqueId(), assistReward);
            st.add(a.getUniqueId(), "assists", 1);
            plugin.core().send(a, "&7Asysta przy zabiciu &c" + v.getName() + "&7: &e+" + assistReward + " monet");
        }

        int every = plugin.getConfig().getInt("killstreak-broadcast-every", 5);
        if (every > 0 && streak % every == 0) {
            plugin.core().broadcast("&6" + k.getName() + " &7ma killstreak &6" + streak + "&7!");
        }
        if (plugin.getConfig().getBoolean("heal-on-kill", true)) {
            var max = k.getAttribute(Attribute.MAX_HEALTH);
            k.setHealth(max == null ? 20.0 : max.getValue());
            k.setFoodLevel(20);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        e.setRespawnLocation(plugin.zones().spawn());
        Player p = e.getPlayer();
        String kit = plugin.getConfig().getString("respawn-kit", "");
        if (!kit.isEmpty()) Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.gui().giveKit(p, kit), 5L);
    }

    // ================= ochrona =================
    private long key(Block b) {
        return b.getBlockKey();
    }

    private boolean isPlaced(Block b) {
        Set<Long> s = placed.get(b.getWorld().getUID());
        return s != null && s.contains(key(b));
    }

    private void markPlaced(Block b) {
        placed.computeIfAbsent(b.getWorld().getUID(), k -> new HashSet<>()).add(key(b));
    }

    private void unmark(Block b) {
        Set<Long> s = placed.get(b.getWorld().getUID());
        if (s != null) s.remove(key(b));
    }

    private void scheduleDecay(Block b, Material original) {
        int life = plugin.getConfig().getInt("arena.block-lifetime-seconds", 45);
        if (life <= 0) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isPlaced(b) && b.getType() == original) {
                b.setType(Material.AIR, false);
            }
            unmark(b);
        }, life * 20L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        boolean build = p.hasPermission("minestar.build");
        if (plugin.zones().isSafe(b.getLocation()) && !build) {
            e.setCancelled(true);
            return;
        }
        if (plugin.zones().isArena(b.getLocation())) {
            int maxY = plugin.getConfig().getInt("arena.max-build-y", 320);
            if (b.getY() > maxY && !build) {
                e.setCancelled(true);
                plugin.core().send(p, "&cNie mozesz budowac tak wysoko.");
                return;
            }
            if (!build || plugin.getConfig().getBoolean("arena.decay-for-builders", false)) {
                markPlaced(b);
                scheduleDecay(b, b.getType());
            } else {
                markPlaced(b);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        boolean build = p.hasPermission("minestar.build");
        if (plugin.zones().isSafe(b.getLocation()) && !build) {
            e.setCancelled(true);
            return;
        }
        if (plugin.zones().isArena(b.getLocation()) && !build) {
            if (plugin.getConfig().getBoolean("arena.only-break-placed", true) && !isPlaced(b)) {
                e.setCancelled(true);
                return;
            }
            unmark(b);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucket(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        boolean build = p.hasPermission("minestar.build");
        if (plugin.zones().isSafe(b.getLocation()) && !build) {
            e.setCancelled(true);
            return;
        }
        if (plugin.zones().isArena(b.getLocation()) && !build) {
            int life = plugin.getConfig().getInt("arena.block-lifetime-seconds", 45);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (b.isLiquid()) b.setType(Material.AIR, false);
            }, Math.max(20, life * 20L / 2));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        Location l = e.getLocation();
        if (plugin.zones().isSafe(l)) {
            e.blockList().clear();
            return;
        }
        if (plugin.zones().isArena(l)) {
            e.blockList().removeIf(b -> !isPlaced(b) || b.getType() == Material.CHEST);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (plugin.zones().isSafe(e.getBlock().getLocation())) e.blockList().clear();
        else if (plugin.zones().isArena(e.getBlock().getLocation())) e.blockList().removeIf(b -> !isPlaced(b));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        if (plugin.zones().isSafe(e.getBlock().getLocation()) || plugin.zones().isArena(e.getBlock().getLocation())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent e) {
        if (e.getEntity() instanceof Player p && plugin.zones().isSafe(p.getLocation())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) return;
        Location l = e.getLocation();
        if (plugin.zones().isSafe(l) || plugin.zones().isArena(l)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        // farmland / frames itp. na spawnie
        if (e.getClickedBlock() == null) return;
        if (e.getAction() == org.bukkit.event.block.Action.PHYSICAL
                && plugin.zones().isSafe(e.getClickedBlock().getLocation())
                && !e.getPlayer().hasPermission("minestar.build")) {
            Material m = e.getClickedBlock().getType();
            if (m == Material.FARMLAND) e.setCancelled(true);
        }
    }

    // ================= pady (portal na arene / jump pad) =================
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        Player p = e.getPlayer();
        Location to = e.getTo();
        Material below = to.clone().subtract(0, 1, 0).getBlock().getType();
        Material pad = Material.matchMaterial(plugin.getConfig().getString("pads.jump-block", "SLIME_BLOCK"));
        Material portal = Material.matchMaterial(plugin.getConfig().getString("pads.arena-block", "EMERALD_BLOCK"));

        if (pad != null && below == pad && plugin.zones().isSafe(to)) {
            Vector dir = p.getLocation().getDirection().setY(0);
            if (dir.lengthSquared() > 0.0001) dir.normalize().multiply(plugin.getConfig().getDouble("pads.jump-forward", 1.2));
            dir.setY(plugin.getConfig().getDouble("pads.jump-up", 0.9));
            p.setVelocity(dir);
            p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.6f, 1f);
            return;
        }
        if (portal != null && below == portal && plugin.zones().isSafe(to)) {
            long now = System.currentTimeMillis();
            Long last = padCooldown.get(p.getUniqueId());
            if (last != null && now - last < 3000) return;
            padCooldown.put(p.getUniqueId(), now);
            enterArena(p);
        }
    }

    void enterArena(Player p) {
        Location dest = plugin.zones().arenaEntry();
        if (dest == null) {
            plugin.core().send(p, "&cArena nie jest jeszcze zbudowana. Admin: &f/mapbuild all");
            return;
        }
        int prot = plugin.getConfig().getInt("arena.entry-protection-seconds", 5);
        p.teleportAsync(dest).thenAccept(ok -> {
            if (!ok) return;
            plugin.combat().protect(p, prot);
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 1f);
            p.sendActionBar(Text.c("&aWchodzisz na arene! &7Ochrona: &f" + prot + "s"));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (plugin.combat().isProtected(p)) plugin.combat().unprotect(p);
            }, prot * 20L + 5L);
        });
    }

    // ================= GUI =================
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui.Holder h)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(e.getView().getTopInventory())) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        String id = h.slots.get(e.getSlot());
        if (id == null) return;
        switch (h.type) {
            case "kits" -> {
                if (e.getClick().isRightClick()) plugin.gui().previewKit(p, id);
                else plugin.gui().giveKit(p, id);
            }
            case "shop" -> plugin.gui().buy(p, id);
            default -> { }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof Gui.Holder) e.setCancelled(true);
    }
}
