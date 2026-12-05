package pl.minestar.essentials;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * home, warp, tpa, back, tp.
 * Autor: n_2_
 */
final class TeleportCommands extends BaseCommand {

    private record Request(UUID from, boolean here, long expires) {}

    private final Map<UUID, Request> requests = new HashMap<>();

    TeleportCommands(EssentialsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected boolean run(CommandSender s, String name, String[] a) {
        switch (name) {
            case "sethome": return setHome(s, a);
            case "home": return home(s, a);
            case "delhome": return delHome(s, a);
            case "homes": return homes(s);
            case "setwarp": return setWarp(s, a);
            case "warp": return warp(s, a);
            case "delwarp": return delWarp(s, a);
            case "warps": return warps(s);
            case "tpa": return tpa(s, a, false);
            case "tpahere": return tpa(s, a, true);
            case "tpaccept": return accept(s);
            case "tpdeny": return deny(s);
            case "tpcancel": return cancel(s);
            case "back": return back(s);
            case "tp": return tp(s, a);
            case "tphere": return tphere(s, a);
            default: return false;
        }
    }

    // ---------- domy ----------
    private int maxHomes(Player p) {
        int max = plugin.getConfig().getInt("homes.default", 2);
        for (int i = 50; i > max; i--) {
            if (p.hasPermission("minestar.essentials.homes." + i)) return i;
        }
        return p.hasPermission("minestar.essentials.homes.unlimited") ? 999 : max;
    }

    private boolean setHome(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return true;
        String n = a.length > 0 ? a[0].toLowerCase() : "home";
        if (!n.matches("[a-z0-9_-]{1,16}")) {
            plugin.msg(p, "&cNazwa domu: litery/cyfry/_/- (max 16).");
            return true;
        }
        Set<String> have = plugin.data().homeNames(p.getUniqueId());
        if (!have.contains(n) && have.size() >= maxHomes(p)) {
            plugin.msg(p, "&cOsiagnieto limit domow (&f" + maxHomes(p) + "&c).");
            return true;
        }
        plugin.data().setHome(p.getUniqueId(), n, p.getLocation());
        plugin.msg(p, "&aUstawiono dom &f" + n + "&a.");
        return true;
    }

    private boolean home(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return true;
        String n = a.length > 0 ? a[0].toLowerCase() : "home";
        Location l = plugin.data().home(p.getUniqueId(), n);
        if (l == null) {
            plugin.msg(p, "&cNie masz domu &f" + n + "&c. Twoje domy: &f" + String.join(", ", plugin.data().homeNames(p.getUniqueId())));
            return true;
        }
        plugin.teleports().teleport(p, l, "dom " + n);
        return true;
    }

    private boolean delHome(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null || a.length < 1) return p == null;
        plugin.msg(p, plugin.data().delHome(p.getUniqueId(), a[0]) ? "&aUsunieto dom." : "&cNie ma takiego domu.");
        return true;
    }

    private boolean homes(CommandSender s) {
        Player p = player(s);
        if (p == null) return true;
        Set<String> h = plugin.data().homeNames(p.getUniqueId());
        plugin.msg(p, "&7Domy (&f" + h.size() + "&7/&f" + maxHomes(p) + "&7): &f" + (h.isEmpty() ? "brak" : String.join(", ", h)));
        return true;
    }

    // ---------- warpy ----------
    private boolean setWarp(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null || a.length < 1) return p == null;
        if (!a[0].matches("[A-Za-z0-9_-]{1,16}")) {
            plugin.msg(p, "&cNazwa warpu: litery/cyfry/_/- (max 16).");
            return true;
        }
        plugin.data().setWarp(a[0], p.getLocation());
        plugin.msg(p, "&aUstawiono warp &f" + a[0].toLowerCase() + "&a.");
        return true;
    }

    private boolean warp(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return true;
        if (a.length < 1) return warps(s);
        Location l = plugin.data().warp(a[0]);
        if (l == null) {
            plugin.msg(p, "&cNie ma takiego warpu.");
            return true;
        }
        plugin.teleports().teleport(p, l, "warp " + a[0].toLowerCase());
        return true;
    }

    private boolean delWarp(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        plugin.msg(s, plugin.data().delWarp(a[0]) ? "&aUsunieto warp." : "&cNie ma takiego warpu.");
        return true;
    }

    private boolean warps(CommandSender s) {
        Set<String> w = plugin.data().warpNames();
        plugin.msg(s, "&7Warpy: &f" + (w.isEmpty() ? "brak" : String.join(", ", w)));
        return true;
    }

    // ---------- TPA ----------
    private boolean tpa(CommandSender s, String[] a, boolean here) {
        Player p = player(s);
        if (p == null || a.length < 1) return p == null;
        Player t = online(s, a[0]);
        if (t == null) return true;
        if (t.equals(p)) {
            plugin.msg(p, "&cNie mozesz wyslac prosby do siebie.");
            return true;
        }
        if (plugin.data().isIgnoring(t.getUniqueId(), p.getUniqueId())) {
            plugin.msg(p, "&cTen gracz nie przyjmuje od Ciebie prosb.");
            return true;
        }
        long ttl = plugin.getConfig().getLong("teleport.request-seconds", 60) * 1000L;
        requests.put(t.getUniqueId(), new Request(p.getUniqueId(), here, System.currentTimeMillis() + ttl));
        plugin.msg(p, "&aWyslano prosbe do &f" + t.getName() + "&a.");
        plugin.msg(t, "&f" + p.getName() + " &7prosi o " + (here ? "Twoj teleport do niego" : "teleport do Ciebie")
                + ". &a/tpaccept &7lub &c/tpdeny");
        return true;
    }

    private Request take(Player target) {
        Request r = requests.remove(target.getUniqueId());
        if (r == null || r.expires() < System.currentTimeMillis()) {
            plugin.msg(target, "&cBrak aktywnych prosb o teleport.");
            return null;
        }
        return r;
    }

    private boolean accept(CommandSender s) {
        Player t = player(s);
        if (t == null) return true;
        Request r = take(t);
        if (r == null) return true;
        Player from = org.bukkit.Bukkit.getPlayer(r.from());
        if (from == null) {
            plugin.msg(t, "&cGracz, ktory wyslal prosbe, jest offline.");
            return true;
        }
        plugin.msg(from, "&f" + t.getName() + " &aprzyjal Twoja prosbe.");
        plugin.msg(t, "&aPrzyjeto prosbe.");
        if (r.here()) plugin.teleports().teleport(t, from.getLocation(), from.getName());
        else plugin.teleports().teleport(from, t.getLocation(), t.getName());
        return true;
    }

    private boolean deny(CommandSender s) {
        Player t = player(s);
        if (t == null) return true;
        Request r = take(t);
        if (r == null) return true;
        Player from = org.bukkit.Bukkit.getPlayer(r.from());
        if (from != null) plugin.msg(from, "&f" + t.getName() + " &codrzucil Twoja prosbe.");
        plugin.msg(t, "&7Odrzucono prosbe.");
        return true;
    }

    private boolean cancel(CommandSender s) {
        Player p = player(s);
        if (p == null) return true;
        boolean any = requests.values().removeIf(r -> r.from().equals(p.getUniqueId()));
        plugin.msg(p, any ? "&aAnulowano wyslane prosby." : "&cNie masz wyslanych prosb.");
        return true;
    }

    // ---------- back / tp ----------
    private boolean back(CommandSender s) {
        Player p = player(s);
        if (p == null) return true;
        Location l = plugin.state().back.get(p.getUniqueId());
        if (l == null) {
            plugin.msg(p, "&cBrak poprzedniej lokalizacji.");
            return true;
        }
        plugin.teleports().teleport(p, l, "poprzednia lokalizacja");
        return true;
    }

    private boolean tp(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null || a.length < 1) return p == null;
        Player t = online(s, a[0]);
        if (t == null) return true;
        p.teleportAsync(t.getLocation());
        plugin.msg(p, "&aTeleportowano do &f" + t.getName());
        return true;
    }

    private boolean tphere(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null || a.length < 1) return p == null;
        Player t = online(s, a[0]);
        if (t == null) return true;
        t.teleportAsync(p.getLocation());
        plugin.msg(p, "&aPrzeteleportowano &f" + t.getName() + " &ado siebie.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase();
        if (a.length != 1) return List.of();
        return switch (n) {
            case "home", "delhome" -> s instanceof Player p ? filter(new ArrayList<>(plugin.data().homeNames(p.getUniqueId())), a[0]) : List.of();
            case "warp", "delwarp" -> filter(new ArrayList<>(plugin.data().warpNames()), a[0]);
            case "tpa", "tpahere", "tp", "tphere" -> players(a[0]);
            default -> List.of();
        };
    }
}
