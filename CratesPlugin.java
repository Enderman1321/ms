package pl.minestar.crates;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import pl.minestar.core.MineStarCore;
import pl.minestar.core.StatsService;
import pl.minestar.core.Text;

import java.util.*;

/** MineStarCrates - skrzynki z kluczami i losowaniem wazonym. Autor: n_2_ */
public final class CratesPlugin extends JavaPlugin implements Listener, TabExecutor {

    private final Random rnd = new Random();
    private final Map<String, String> byBlock = new HashMap<>(); // "world;x;y;z" -> crate

    private static String key(Block b) { return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ(); }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadLocations();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("crate").setExecutor(this);
        getCommand("crate").setTabCompleter(this);
    }

    private void reloadLocations() {
        byBlock.clear();
        var sec = getConfig().getConfigurationSection("locations");
        if (sec != null) for (String k : sec.getKeys(false)) byBlock.put(sec.getString(k + ".key"), sec.getString(k + ".crate"));
    }

    private void persist() {
        getConfig().set("locations", null);
        int i = 0;
        for (Map.Entry<String, String> e : byBlock.entrySet()) {
            getConfig().set("locations.l" + i + ".key", e.getKey());
            getConfig().set("locations.l" + i + ".crate", e.getValue());
            i++;
        }
        saveConfig();
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND || e.getClickedBlock() == null) return;
        String crate = byBlock.get(key(e.getClickedBlock()));
        if (crate == null) return;
        e.setCancelled(true);
        open(e.getPlayer(), crate, e.getClickedBlock());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (byBlock.containsKey(key(e.getBlock()))) {
            e.setCancelled(true);
            if (e.getPlayer().hasPermission("minestar.admin")) MineStarCore.get().send(e.getPlayer(), "&7To skrzynka. Usun: &f/crate remove");
        }
    }

    private void open(Player p, String crate, Block at) {
        StatsService st = MineStarCore.get().stats();
        String kn = "key_" + crate;
        if (st.get(p.getUniqueId(), kn) < 1) {
            MineStarCore.get().send(p, "&cNie masz klucza do tej skrzynki.");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        List<String> rewards = getConfig().getStringList("crates." + crate + ".rewards");
        int total = 0;
        for (String r : rewards) total += weight(r);
        if (total <= 0) return;
        int roll = rnd.nextInt(total);
        String won = null;
        for (String r : rewards) { roll -= weight(r); if (roll < 0) { won = r; break; } }
        if (won == null) return;
        if (!give(p, won)) { MineStarCore.get().send(p, "&cBlad nagrody - klucz nie zostal zuzyty."); return; }
        st.add(p.getUniqueId(), kn, -1);
        p.getWorld().spawnParticle(Particle.FIREWORK, at.getLocation().add(0.5, 1.2, 0.5), 30, 0.3, 0.3, 0.3, 0.05);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    private int weight(String r) {
        String[] s = r.split(":");
        try { return Integer.parseInt(s[s.length - 1]); } catch (NumberFormatException e) { return 0; }
    }

    private boolean give(Player p, String r) {
        String[] s = r.split(":");
        try {
            switch (s[0].toLowerCase()) {
                case "coins" -> {
                    int n = Integer.parseInt(s[1]);
                    MineStarCore.get().stats().deposit(p.getUniqueId(), n);
                    MineStarCore.get().send(p, "&aWygrana: &e" + n + " monet");
                }
                case "item" -> {
                    Material m = Material.matchMaterial(s[1]);
                    if (m == null) return false;
                    int n = Integer.parseInt(s[2]);
                    var left = p.getInventory().addItem(new ItemStack(m, n));
                    for (ItemStack it : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), it);
                    MineStarCore.get().send(p, "&aWygrana: &f" + n + "x " + m.name());
                }
                case "cmd" -> {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), s[1].replace("%player%", p.getName()));
                    MineStarCore.get().send(p, "&aWygrales nagrode specjalna!");
                }
                default -> { return false; }
            }
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        String sub = a.length == 0 ? "keys" : a[0].toLowerCase();
        StatsService st = MineStarCore.get().stats();
        switch (sub) {
            case "keys" -> {
                if (!(s instanceof Player p)) return true;
                MineStarCore.get().send(p, "&7Twoje klucze:");
                var sec = getConfig().getConfigurationSection("crates");
                if (sec != null) for (String k : sec.getKeys(false))
                    p.sendMessage(Text.c(" " + sec.getString(k + ".name", k) + " &8- &f" + st.get(p.getUniqueId(), "key_" + k)));
            }
            case "give" -> {
                if (!s.hasPermission("minestar.admin")) { s.sendMessage(Text.c("&cBrak uprawnien.")); return true; }
                if (a.length < 4 || !getConfig().contains("crates." + a[2])) { s.sendMessage(Text.c("&7/crate give <gracz> <skrzynka> <ilosc>")); return true; }
                UUID id = MineStarCore.get().stats().findByName(a[1]);
                Player t = Bukkit.getPlayerExact(a[1]);
                if (t != null) id = t.getUniqueId();
                if (id == null) { s.sendMessage(Text.c("&cNie znam gracza.")); return true; }
                try { st.add(id, "key_" + a[2], Integer.parseInt(a[3])); } catch (NumberFormatException e) { return true; }
                s.sendMessage(Text.c("&aDano klucze."));
                if (t != null) MineStarCore.get().send(t, "&aOtrzymales klucze: &f" + a[3] + "x " + a[2]);
            }
            case "set", "remove" -> {
                if (!(s instanceof Player p) || !s.hasPermission("minestar.admin")) { s.sendMessage(Text.c("&cBrak uprawnien.")); return true; }
                Block b = p.getTargetBlockExact(6);
                if (b == null) { s.sendMessage(Text.c("&cPatrz na blok.")); return true; }
                if (sub.equals("remove")) byBlock.remove(key(b));
                else if (a.length > 1 && getConfig().contains("crates." + a[1])) byBlock.put(key(b), a[1]);
                else { s.sendMessage(Text.c("&7/crate set <skrzynka>")); return true; }
                persist();
                s.sendMessage(Text.c("&aZapisano."));
            }
            default -> s.sendMessage(Text.c("&7/crate keys|give|set|remove"));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        if (a.length == 1) return List.of("keys", "give", "set", "remove");
        var sec = getConfig().getConfigurationSection("crates");
        if (sec != null && ((a.length == 2 && a[0].equals("set")) || (a.length == 3 && a[0].equals("give")))) return new ArrayList<>(sec.getKeys(false));
        return null;
    }
}
