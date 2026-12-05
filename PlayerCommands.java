package pl.minestar.essentials;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.potion.PotionEffect;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * gm, fly, heal, feed, god, vanish, speed, clear, repair, hat, invsee, ec, day, night, ping.
 * Autor: n_2_
 */
final class PlayerCommands extends BaseCommand {

    PlayerCommands(EssentialsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected boolean run(CommandSender s, String name, String[] a) {
        switch (name) {
            case "gm": return gm(s, a);
            case "fly": return fly(s, a);
            case "heal": return heal(s, a);
            case "feed": return feed(s, a);
            case "god": return god(s, a);
            case "vanish": return vanish(s);
            case "speed": return speed(s, a);
            case "clear": return clear(s, a);
            case "repair": return repair(s, a);
            case "hat": return hat(s);
            case "invsee": return invsee(s, a);
            case "ec": return ec(s, a);
            case "day": return time(s, 1000L, "dzien");
            case "night": return time(s, 13000L, "noc");
            case "ping": return ping(s, a);
            default: return false;
        }
    }

    private Player targetOrSelf(CommandSender s, String[] a, int idx, String perm) {
        if (a.length > idx) {
            if (!others(s, perm)) return null;
            return online(s, a[idx]);
        }
        return player(s);
    }

    private boolean gm(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        String mode = EssentialsPlugin.gamemodes().get(a[0].toLowerCase());
        if (mode == null) return false;
        Player t = targetOrSelf(s, a, 1, "gm");
        if (t == null) return true;
        t.setGameMode(GameMode.valueOf(mode));
        plugin.msg(t, "&aTryb gry: &f" + mode.toLowerCase());
        if (t != s) plugin.msg(s, "&aZmieniono tryb gry gracza &f" + t.getName() + " &ana &f" + mode.toLowerCase());
        return true;
    }

    private boolean fly(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0, "fly");
        if (t == null) return true;
        boolean now = !t.getAllowFlight();
        t.setAllowFlight(now);
        if (!now) t.setFlying(false);
        plugin.msg(t, "&7Latanie: " + (now ? "&awlaczone" : "&cwylaczone"));
        if (t != s) plugin.msg(s, "&7Latanie &f" + t.getName() + "&7: " + (now ? "&awlaczone" : "&cwylaczone"));
        return true;
    }

    private boolean heal(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0, "heal");
        if (t == null) return true;
        var max = t.getAttribute(Attribute.MAX_HEALTH);
        t.setHealth(max == null ? 20.0 : max.getValue());
        t.setFoodLevel(20);
        t.setSaturation(20f);
        t.setFireTicks(0);
        for (PotionEffect e : new ArrayList<>(t.getActivePotionEffects())) t.removePotionEffect(e.getType());
        plugin.msg(t, "&aUleczono.");
        if (t != s) plugin.msg(s, "&aUleczono gracza &f" + t.getName());
        return true;
    }

    private boolean feed(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0, "feed");
        if (t == null) return true;
        t.setFoodLevel(20);
        t.setSaturation(20f);
        plugin.msg(t, "&aNakarmiono.");
        if (t != s) plugin.msg(s, "&aNakarmiono gracza &f" + t.getName());
        return true;
    }

    private boolean god(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0, "god");
        if (t == null) return true;
        UUID id = t.getUniqueId();
        boolean now = plugin.state().god.add(id);
        if (!now) plugin.state().god.remove(id);
        plugin.msg(t, "&7God mode: " + (now ? "&awlaczony" : "&cwylaczony"));
        if (t != s) plugin.msg(s, "&7God mode &f" + t.getName() + "&7: " + (now ? "&awlaczony" : "&cwylaczony"));
        return true;
    }

    private boolean vanish(CommandSender s) {
        Player p = player(s);
        if (p == null) return true;
        boolean now = plugin.state().vanish.add(p.getUniqueId());
        if (!now) plugin.state().vanish.remove(p.getUniqueId());
        for (Player o : Bukkit.getOnlinePlayers()) {
            if (o.equals(p)) continue;
            if (now && !o.hasPermission("minestar.essentials.vanish.see")) o.hidePlayer(plugin, p);
            else o.showPlayer(plugin, p);
        }
        plugin.msg(p, "&7Vanish: " + (now ? "&awlaczony" : "&cwylaczony"));
        return true;
    }

    private boolean speed(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        float v;
        try {
            v = Float.parseFloat(a[0]);
        } catch (NumberFormatException e) {
            return false;
        }
        if (v < 1 || v > 10) {
            plugin.msg(s, "&cPredkosc: 1-10.");
            return true;
        }
        Player t = targetOrSelf(s, a, 1, "speed");
        if (t == null) return true;
        float val = v <= 1 ? 0.2f : 0.2f + (v - 1) / 9f * 0.8f;
        if (t.isFlying()) t.setFlySpeed(Math.min(1f, val));
        else t.setWalkSpeed(Math.min(1f, val));
        plugin.msg(t, "&aPredkosc ustawiona na &f" + a[0]);
        return true;
    }

    private boolean clear(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0, "clear");
        if (t == null) return true;
        t.getInventory().clear();
        plugin.msg(t, "&aWyczyszczono ekwipunek.");
        if (t != s) plugin.msg(s, "&aWyczyszczono ekwipunek &f" + t.getName());
        return true;
    }

    private boolean repair(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return true;
        boolean all = a.length > 0 && a[0].equalsIgnoreCase("all");
        int n = 0;
        List<ItemStack> items = new ArrayList<>();
        if (all) {
            for (ItemStack it : p.getInventory().getContents()) items.add(it);
            for (ItemStack it : p.getInventory().getArmorContents()) items.add(it);
        } else {
            items.add(p.getInventory().getItemInMainHand());
        }
        for (ItemStack it : items) {
            if (it == null || it.getType().isAir()) continue;
            if (it.getItemMeta() instanceof Damageable d && d.hasDamage()) {
                d.setDamage(0);
                it.setItemMeta(d);
                n++;
            }
        }
        plugin.msg(p, n == 0 ? "&cNic do naprawienia." : "&aNaprawiono przedmiotow: &f" + n);
        return true;
    }

    private boolean hat(CommandSender s) {
        Player p = player(s);
        if (p == null) return true;
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (hand.getType().isAir()) {
            plugin.msg(p, "&cTrzymaj przedmiot w rece.");
            return true;
        }
        ItemStack old = p.getInventory().getHelmet();
        p.getInventory().setHelmet(hand.clone());
        p.getInventory().setItemInMainHand(old == null ? new ItemStack(org.bukkit.Material.AIR) : old);
        plugin.msg(p, "&aMasz nowy kapelusz.");
        return true;
    }

    private boolean invsee(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return true;
        if (a.length < 1) return false;
        Player t = online(s, a[0]);
        if (t == null) return true;
        p.openInventory(t.getInventory());
        return true;
    }

    private boolean ec(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return true;
        if (a.length > 0) {
            if (!others(s, "ec")) return true;
            Player t = online(s, a[0]);
            if (t == null) return true;
            p.openInventory(t.getEnderChest());
        } else {
            p.openInventory(p.getEnderChest());
        }
        return true;
    }

    private boolean time(CommandSender s, long ticks, String label) {
        Player p = player(s);
        if (p == null) return true;
        p.getWorld().setTime(ticks);
        plugin.msg(s, "&aUstawiono: &f" + label);
        return true;
    }

    private boolean ping(CommandSender s, String[] a) {
        Player t = targetOrSelf(s, a, 0, "ping");
        if (t == null) return true;
        plugin.msg(s, "&7Ping &f" + t.getName() + "&7: &a" + t.getPing() + "ms");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase();
        if (n.equals("gm") && a.length == 1) return filter(List.of("survival", "creative", "adventure", "spectator"), a[0]);
        if (n.equals("gm") && a.length == 2) return players(a[1]);
        if (n.equals("speed") && a.length == 2) return players(a[1]);
        if (n.equals("repair") && a.length == 1) return filter(List.of("all"), a[0]);
        if (n.equals("speed") && a.length == 1) return List.of();
        return a.length == 1 && !n.equals("speed") && !n.equals("gm") ? players(a[0]) : List.of();
    }
}
