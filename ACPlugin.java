package pl.minestar.ac;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import pl.minestar.core.MineStarCore;
import pl.minestar.core.Text;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** MineStarAC - wlasny anticheat. Lekki (zero alokacji w petli ruchu poza stanem gracza). Autor: n_2_ */
public final class ACPlugin extends JavaPlugin implements Listener, TabExecutor {

    /** Stan jednego gracza. */
    private static final class St {
        final Map<String, Double> vl = new HashMap<>();
        final Map<String, Integer> buf = new HashMap<>();
        Location lastSafe;
        int airTicks;
        long lastVelocity, lastDamage, lastTeleport, lastJoin = System.currentTimeMillis();
        final ArrayDeque<Long> clicks = new ArrayDeque<>();
        final ArrayDeque<Object[]> hits = new ArrayDeque<>(); // {czas, uuid ofiary}
    }

    private final Map<UUID, St> states = new ConcurrentHashMap<>();
    private final Set<UUID> alertsOff = ConcurrentHashMap.newKeySet();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("ac").setExecutor(this);
        getCommand("ac").setTabCompleter(this);
        // wygaszanie punktow VL
        long period = 20L * 60;
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            double dec = getConfig().getDouble("vl-decay-per-minute", 5);
            for (St s : states.values()) s.vl.replaceAll((k, v) -> Math.max(0, v - dec));
        }, period, period);
        getLogger().info("MineStarAC wlaczony - autor: n_2_");
    }

    private St st(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new St());
    }

    private boolean exempt(Player p) {
        GameMode g = p.getGameMode();
        return p.hasPermission("minestar.ac.bypass") || g == GameMode.CREATIVE || g == GameMode.SPECTATOR;
    }

    // ---------------- naruszenia ----------------
    private void flag(Player p, String check, double add, String info) {
        St s = st(p);
        double v = s.vl.merge(check, add, Double::sum);
        double total = s.vl.values().stream().mapToDouble(Double::doubleValue).sum();
        String msg = "&c&lAC &8» &f" + p.getName() + " &7" + check + " &8(" + info + ") &cVL " + String.format(Locale.US, "%.1f", v);
        for (Player a : Bukkit.getOnlinePlayers()) {
            if (a.hasPermission("minestar.ac.alerts") && !alertsOff.contains(a.getUniqueId())) a.sendMessage(Text.c(msg));
        }
        getLogger().info(Text.plain(Text.c(msg)));
        if (total >= getConfig().getDouble("punish-vl", 40)) {
            s.vl.clear();
            String cmd = getConfig().getString("punish-command", "kick %player%").replace("%player%", p.getName());
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), Text.legacy(cmd).replace('§', '&').replaceAll("&[0-9a-fk-or]", ""));
        }
    }

    private boolean buffered(St s, String key, boolean bad, int limit) {
        if (!bad) { s.buf.merge(key, -1, (a, b) -> Math.max(0, a + b)); return false; }
        int n = s.buf.merge(key, 1, Integer::sum);
        if (n >= limit) { s.buf.put(key, 0); return true; }
        return false;
    }

    private void setback(Player p, St s) {
        if (getConfig().getBoolean("setback", true) && s.lastSafe != null && s.lastSafe.getWorld() == p.getWorld()) {
            s.lastTeleport = System.currentTimeMillis();
            p.teleport(s.lastSafe);
        }
    }

    // ---------------- ruch: speed + fly ----------------
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom(), to = e.getTo();
        if (to == null || (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ())) return;
        Player p = e.getPlayer();
        if (exempt(p) || p.getAllowFlight() || p.isFlying() || p.isGliding() || p.isInsideVehicle() || p.isDead()) {
            st(p).airTicks = 0;
            return;
        }
        St s = st(p);
        long now = System.currentTimeMillis();
        boolean grace = now - s.lastVelocity < 1500 || now - s.lastDamage < 1000 || now - s.lastTeleport < 1500 || now - s.lastJoin < 3000;
        boolean onGround = p.isOnGround();

        if (onGround && !grace) s.lastSafe = from.clone();
        if (grace || from.getWorld() != to.getWorld()) { s.airTicks = 0; return; }

        // SPEED
        if (getConfig().getBoolean("speed.enabled", true)) {
            double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
            double h = Math.sqrt(dx * dx + dz * dz);
            double max = getConfig().getDouble("speed.max-horizontal", 0.75);
            PotionEffect sp = p.getPotionEffect(PotionEffectType.SPEED);
            if (sp != null) max += 0.2 * (sp.getAmplifier() + 1);
            if (p.isInWater() || p.getLocation().getBlock().getType().name().contains("ICE")) max += 0.3;
            if (buffered(s, "speed", h > max, getConfig().getInt("speed.buffer", 6))) {
                flag(p, "Speed", 2, String.format(Locale.US, "%.2f>%.2f", h, max));
                setback(p, s);
                return;
            }
        }
        // FLY (zawis / unoszenie sie)
        if (getConfig().getBoolean("fly.enabled", true)) {
            boolean exemptFly = p.hasPotionEffect(PotionEffectType.LEVITATION) || p.hasPotionEffect(PotionEffectType.SLOW_FALLING)
                    || p.isInWater() || p.isClimbing() || p.isSwimming();
            if (!onGround && !exemptFly) {
                double dy = to.getY() - from.getY();
                if (dy > -0.05 && dy < 0.42 && from.clone().subtract(0, 0.5, 0).getBlock().isEmpty()) s.airTicks++;
                else if (dy < -0.08) s.airTicks = Math.max(0, s.airTicks - 2);
                if (s.airTicks > getConfig().getInt("fly.max-air-ticks", 24)) {
                    s.airTicks = 0;
                    flag(p, "Fly", 3, "hover");
                    setback(p, s);
                }
            } else s.airTicks = 0;
        }
    }

    @EventHandler public void onVel(PlayerVelocityEvent e) { st(e.getPlayer()).lastVelocity = System.currentTimeMillis(); }
    @EventHandler public void onTp(PlayerTeleportEvent e) { st(e.getPlayer()).lastTeleport = System.currentTimeMillis(); }
    @EventHandler public void onRespawn(PlayerRespawnEvent e) { st(e.getPlayer()).lastTeleport = System.currentTimeMillis(); }
    @EventHandler public void onJoin(PlayerJoinEvent e) { st(e.getPlayer()).lastJoin = System.currentTimeMillis(); }
    @EventHandler public void onQuit(PlayerQuitEvent e) { states.remove(e.getPlayer().getUniqueId()); }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHurt(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) st(p).lastDamage = System.currentTimeMillis();
    }

    // ---------------- walka: reach + killaura ----------------
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || e.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (exempt(p)) return;
        Entity v = e.getEntity();
        if (v.getWorld() != p.getWorld()) return;
        St s = st(p);

        // REACH: odleglosc oka do najblizszego punktu hitboxa
        if (getConfig().getBoolean("reach.enabled", true)) {
            BoundingBox bb = v.getBoundingBox();
            Location eye = p.getEyeLocation();
            double cx = Math.max(bb.getMinX(), Math.min(eye.getX(), bb.getMaxX()));
            double cy = Math.max(bb.getMinY(), Math.min(eye.getY(), bb.getMaxY()));
            double cz = Math.max(bb.getMinZ(), Math.min(eye.getZ(), bb.getMaxZ()));
            double d = eye.toVector().distance(new Vector(cx, cy, cz));
            double max = getConfig().getDouble("reach.max", 3.6) + Math.min(0.6, p.getPing() / 400.0);
            if (d > max) {
                flag(p, "Reach", 2, String.format(Locale.US, "%.2f>%.2f", d, max));
                e.setCancelled(true);
                return;
            }
        }
        if (getConfig().getBoolean("aura.enabled", true)) {
            // KILLAURA: kat miedzy spojrzeniem a celem
            Vector look = p.getEyeLocation().getDirection();
            Vector toV = v.getBoundingBox().getCenter().subtract(p.getEyeLocation().toVector());
            if (toV.lengthSquared() > 2.25) { // ignoruj bardzo bliski kontakt
                double ang = Math.toDegrees(look.angle(toV));
                if (ang > getConfig().getDouble("aura.max-angle", 95)) {
                    flag(p, "KillAura", 3, "kat " + (int) ang);
                    e.setCancelled(true);
                    return;
                }
            }
            // multi-aura: wielu roznych celow w 250 ms
            long now = System.currentTimeMillis();
            s.hits.addLast(new Object[]{now, v.getUniqueId()});
            while (!s.hits.isEmpty() && now - (Long) s.hits.peekFirst()[0] > 250) s.hits.pollFirst();
            Set<Object> uniq = new HashSet<>();
            for (Object[] h : s.hits) uniq.add(h[1]);
            if (uniq.size() >= getConfig().getInt("aura.multi-targets", 3)) {
                s.hits.clear();
                flag(p, "KillAura", 4, "multi " + uniq.size());
                e.setCancelled(true);
            }
        }
    }

    // ---------------- autoclicker ----------------
    @EventHandler(ignoreCancelled = false)
    public void onClick(PlayerAnimationEvent e) {
        Player p = e.getPlayer();
        if (!getConfig().getBoolean("clicker.enabled", true) || exempt(p)) return;
        St s = st(p);
        long now = System.currentTimeMillis();
        s.clicks.addLast(now);
        while (!s.clicks.isEmpty() && now - s.clicks.peekFirst() > 1000) s.clicks.pollFirst();
        int max = getConfig().getInt("clicker.max-cps", 21);
        if (s.clicks.size() > max) {
            s.clicks.clear();
            flag(p, "AutoClicker", 2, "CPS>" + max);
        }
    }

    // ---------------- komenda ----------------
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] a) {
        if (!sender.hasPermission("minestar.admin")) { sender.sendMessage(Text.c("&cBrak uprawnien.")); return true; }
        if (a.length == 0) { sender.sendMessage(Text.c("&7/ac alerts | vl <gracz> | reset <gracz>")); return true; }
        switch (a[0].toLowerCase()) {
            case "alerts" -> {
                if (sender instanceof Player p) {
                    boolean off = alertsOff.add(p.getUniqueId());
                    if (!off) alertsOff.remove(p.getUniqueId());
                    sender.sendMessage(Text.c("&7Alerty AC: " + (off ? "&cwylaczone" : "&awlaczone")));
                }
            }
            case "vl", "reset" -> {
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { sender.sendMessage(Text.c("&cGracz offline.")); return true; }
                St s = st(t);
                if (a[0].equalsIgnoreCase("reset")) { s.vl.clear(); sender.sendMessage(Text.c("&aZresetowano VL.")); }
                else sender.sendMessage(Text.c("&7VL " + t.getName() + ": &f" + s.vl));
            }
            default -> sender.sendMessage(Text.c("&7/ac alerts | vl <gracz> | reset <gracz>"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] a) {
        if (a.length == 1) return List.of("alerts", "vl", "reset");
        return null;
    }
}
