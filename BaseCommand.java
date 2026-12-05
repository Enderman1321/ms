package pl.minestar.essentials;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Wspolna baza komend.
 * Autor: n_2_
 */
abstract class BaseCommand implements CommandExecutor, TabCompleter {

    protected final EssentialsPlugin plugin;

    BaseCommand(EssentialsPlugin plugin) {
        this.plugin = plugin;
    }

    protected abstract boolean run(CommandSender s, String name, String[] a);

    @Override
    public final boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        String name = cmd.getName().toLowerCase();
        String perm = "minestar.essentials." + name;
        if (!s.hasPermission(perm) && !s.hasPermission("minestar.essentials.*")) {
            plugin.msg(s, "&cBrak uprawnien (&f" + perm + "&c).");
            return true;
        }
        try {
            if (!run(s, name, a)) plugin.msg(s, "&cUzycie: &f" + cmd.getUsage().replace("<command>", label));
        } catch (RuntimeException ex) {
            plugin.msg(s, "&cWystapil blad: " + ex.getClass().getSimpleName());
            plugin.getLogger().warning("Blad komendy /" + name + ": " + ex);
        }
        return true;
    }

    protected Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        plugin.msg(s, "&cTa komenda jest tylko dla graczy.");
        return null;
    }

    protected Player online(CommandSender s, String name) {
        Player t = Bukkit.getPlayer(name);
        if (t == null) plugin.msg(s, "&cGracz &f" + name + " &cjest offline.");
        return t;
    }

    protected boolean others(CommandSender s, String name) {
        if (s.hasPermission("minestar.essentials." + name + ".others") || s.hasPermission("minestar.essentials.*")) return true;
        plugin.msg(s, "&cBrak uprawnien do uzycia na innych graczach.");
        return false;
    }

    protected static List<String> players(String prefix) {
        List<String> out = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getName().toLowerCase().startsWith(prefix.toLowerCase())) out.add(p.getName());
        }
        return out;
    }

    protected static List<String> filter(List<String> in, String prefix) {
        List<String> out = new ArrayList<>();
        for (String s : in) if (s.toLowerCase().startsWith(prefix.toLowerCase())) out.add(s);
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 1) return players(a[0]);
        return List.of();
    }

    protected static String join(String[] a, int from) {
        return a.length <= from ? "" : String.join(" ", java.util.Arrays.copyOfRange(a, from, a.length));
    }
}
