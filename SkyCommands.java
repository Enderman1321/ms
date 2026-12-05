package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import pl.minestar.core.StatsService;
import pl.minestar.core.Text;

import java.util.*;

final class SkyCommands implements CommandExecutor, TabCompleter {

    private final SkyPvPPlugin plugin;

    SkyCommands(SkyPvPPlugin plugin) {
        this.plugin = plugin;
    }

    private void msg(CommandSender s, String m) {
        plugin.core().send(s, m);
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String name = cmd.getName().toLowerCase();
        StatsService st = plugin.core().stats();
        switch (name) {
            case "top": {
                String key = a.length > 0 ? a[0].toLowerCase() : "kills";
                String real = switch (key) {
                    case "kills", "zabojstwa" -> "kills";
                    case "deaths", "smierci" -> "deaths";
                    case "streak", "killstreak" -> "beststreak";
                    case "coins", "monety" -> "coins";
                    default -> null;
                };
                if (real == null) return false;
                s.sendMessage(Text.c("&b&lTOP 10 &8- &7" + key));
                int i = 1;
                for (Map.Entry<String, Integer> en : st.top(real, 10)) {
                    s.sendMessage(Text.c("&e" + i++ + ". &f" + en.getKey() + " &8- &a" + en.getValue()));
                }
                return true;
            }
            case "ms": return admin(s, a);
            case "stats": {
                UUID id;
                if (a.length > 0) {
                    id = st.findByName(a[0]);
                    if (id == null) { msg(s, "&cNie znaleziono gracza."); return true; }
                } else if (s instanceof Player p) {
                    id = p.getUniqueId();
                } else { msg(s, "Podaj gracza."); return true; }
                s.sendMessage(Text.c("&b&lStatystyki &f" + st.getName(id)));
                s.sendMessage(Text.c("&7Zabojstwa: &a" + st.get(id, "kills") + " &7Smierci: &c" + st.get(id, "deaths")
                        + " &7K/D: &f" + String.format(Locale.US, "%.2f", st.kdr(id)) + " &7Asysty: &b" + st.get(id, "assists")));
                s.sendMessage(Text.c("&7Killstreak: &6" + st.get(id, "streak") + " &7(rekord: &6" + st.get(id, "beststreak")
                        + "&7) Monety: &e" + st.get(id, "coins")));
                return true;
            }
        }
        if (!(s instanceof Player p)) { msg(s, "Tylko dla graczy."); return true; }
        switch (name) {
            case "spawn":
                if (plugin.combat().isTagged(p)) { msg(p, "&cNie mozesz uzyc /spawn podczas walki!"); return true; }
                p.teleportAsync(plugin.zones().spawn());
                msg(p, "&aPrzeniesiono na spawn.");
                return true;
            case "setspawn":
                if (!p.hasPermission("minestar.admin")) { msg(p, "&cBrak uprawnien."); return true; }
                plugin.zones().setSpawn(p.getLocation());
                msg(p, "&aUstawiono spawn.");
                return true;
            case "arena":
                if (plugin.combat().isTagged(p)) { msg(p, "&cJestes w walce!"); return true; }
                plugin.listener().enterArena(p);
                return true;
            case "kit":
                if (a.length > 0) plugin.gui().giveKit(p, a[0].toLowerCase()); else plugin.gui().openKits(p);
                return true;
            case "shop": plugin.gui().openShop(p); return true;
            case "daily": plugin.gui().daily(p); return true;
            case "coins": msg(p, "Masz &e" + st.get(p.getUniqueId(), "coins") + " &7monet."); return true;
            case "pay": {
                if (a.length < 2) return false;
                Player t = Bukkit.getPlayerExact(a[0]);
                if (t == null || t.equals(p)) { msg(p, "&cNieprawidlowy gracz."); return true; }
                int n = num(a[1]);
                if (n <= 0 || !st.withdraw(p.getUniqueId(), n)) { msg(p, "&cNieprawidlowa kwota lub brak monet."); return true; }
                st.deposit(t.getUniqueId(), n);
                msg(p, "&aPrzelano &e" + n + " &ado &f" + t.getName());
                msg(t, "&aOtrzymales &e" + n + " &amonet od &f" + p.getName());
                return true;
            }
            case "bounty": {
                if (a.length < 2) return false;
                Player t = Bukkit.getPlayerExact(a[0]);
                int n = num(a[1]);
                int min = plugin.getConfig().getInt("bounty-min", 50);
                if (t == null || t.equals(p)) { msg(p, "&cNieprawidlowy gracz."); return true; }
                if (n < min) { msg(p, "&cMinimalna nagroda: &e" + min); return true; }
                if (!st.withdraw(p.getUniqueId(), n)) { msg(p, "&cNie masz tylu monet."); return true; }
                plugin.data().setBounty(t.getUniqueId(), plugin.data().bounty(t.getUniqueId()) + n);
                plugin.core().broadcast("&f" + p.getName() + " &7wyznaczyl nagrode &e" + n + " monet &7za glowe &c" + t.getName()
                        + " &8(lacznie: &e" + plugin.data().bounty(t.getUniqueId()) + "&8)");
                return true;
            }
        }
        return false;
    }

    private static int num(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return -1; }
    }

    private boolean admin(CommandSender s, String[] a) {
        if (a.length > 0 && a[0].equalsIgnoreCase("about")) {
            s.sendMessage(Text.c("&b&lMineStar SkyPvP &7v2 &8| &7autor: &fn_2_"));
            return true;
        }
        if (!s.hasPermission("minestar.admin")) { msg(s, "&cBrak uprawnien."); return true; }
        if (a.length == 0) { msg(s, "/ms reload | about | refill | givecoins <gracz> <n> | setcoins <gracz> <n>"); return true; }
        switch (a[0].toLowerCase()) {
            case "reload":
                plugin.reloadConfig();
                plugin.board().rebuildAll();
                msg(s, "&aPrzeladowano konfiguracje.");
                return true;
            case "refill":
                msg(s, "&aOdnowiono skrzynek: &f" + plugin.refill().refillAll());
                return true;
            case "givecoins":
            case "setcoins": {
                if (a.length < 3) return false;
                Player t = Bukkit.getPlayerExact(a[1]);
                int n = num(a[2]);
                if (t == null || n < 0) { msg(s, "&cZly gracz lub liczba."); return true; }
                StatsService st = plugin.core().stats();
                if (a[0].equalsIgnoreCase("givecoins")) st.deposit(t.getUniqueId(), n); else st.set(t.getUniqueId(), "coins", n);
                msg(s, "&aGotowe.");
                return true;
            }
        }
        msg(s, "&cNieznana podkomenda.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase();
        List<String> out = new ArrayList<>();
        if (n.equals("kit") && a.length == 1) {
            ConfigurationSection ks = plugin.getConfig().getConfigurationSection("kits");
            if (ks != null) out.addAll(ks.getKeys(false));
        } else if (n.equals("top") && a.length == 1) {
            out.addAll(List.of("kills", "deaths", "streak", "coins"));
        } else if (n.equals("ms") && a.length == 1) {
            out.addAll(List.of("reload", "about", "refill", "givecoins", "setcoins"));
        } else if ((n.equals("ms") && a.length == 2) || ((n.equals("stats") || n.equals("pay") || n.equals("bounty")) && a.length == 1)) {
            for (Player p : Bukkit.getOnlinePlayers()) out.add(p.getName());
        }
        String last = a.length == 0 ? "" : a[a.length - 1].toLowerCase();
        out.removeIf(x -> !x.toLowerCase().startsWith(last));
        return out;
    }
}
