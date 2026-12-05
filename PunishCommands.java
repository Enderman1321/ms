package pl.minestar.essentials;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.minestar.core.Text;

import java.util.List;
import java.util.UUID;

/**
 * kick, ban, unban, mute, unmute, check. Uzycie: /ban gracz [czas|perm] [powod]
 * Autor: n_2_
 */
final class PunishCommands extends BaseCommand {

    PunishCommands(EssentialsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected boolean run(CommandSender s, String name, String[] a) {
        switch (name) {
            case "kick": return kick(s, a);
            case "ban": return punish(s, a, "ban");
            case "mute": return punish(s, a, "mute");
            case "unban": return remove(s, a, "ban");
            case "unmute": return remove(s, a, "mute");
            case "check": return check(s, a);
            default: return false;
        }
    }

    @SuppressWarnings("deprecation")
    private OfflinePlayer offline(String name) {
        OfflinePlayer o = Bukkit.getOfflinePlayerIfCached(name);
        return o != null ? o : Bukkit.getOfflinePlayer(name);
    }

    private boolean kick(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        Player t = online(s, a[0]);
        if (t == null) return true;
        String reason = a.length > 1 ? join(a, 1) : "Wyrzucony przez administracje";
        t.kick(Text.c("&cZostales wyrzucony!\n&7Powod: &f" + reason));
        plugin.core().broadcast("&f" + t.getName() + " &7zostal wyrzucony. Powod: &f" + reason);
        return true;
    }

    private boolean punish(CommandSender s, String[] a, String type) {
        if (a.length < 1) return false;
        OfflinePlayer t = offline(a[0]);
        if (t.getName() == null || (!t.hasPlayedBefore() && !t.isOnline())) {
            plugin.msg(s, "&cNie znam takiego gracza.");
            return true;
        }
        if (t.isOnline() && t.getPlayer() != null && t.getPlayer().hasPermission("minestar.essentials.punish.exempt")) {
            plugin.msg(s, "&cNie mozna ukarac tego gracza.");
            return true;
        }
        long secs = 0;
        int reasonFrom = 1;
        if (a.length > 1) {
            long d = Text.parseDuration(a[1]);
            if (d >= 0) {
                secs = d;
                reasonFrom = 2;
            }
        }
        String reason = a.length > reasonFrom ? join(a, reasonFrom) : "Brak powodu";
        plugin.data().punish(type, t.getUniqueId(), t.getName(), secs, reason, s.getName());
        String dur = secs == 0 ? "na zawsze" : "na " + Text.time(secs);
        boolean ban = type.equals("ban");
        plugin.core().broadcast("&f" + t.getName() + " &7zostal " + (ban ? "zbanowany" : "wyciszony") + " &c" + dur
                + " &7przez &f" + s.getName() + "&7. Powod: &f" + reason);
        if (ban && t.isOnline() && t.getPlayer() != null) {
            t.getPlayer().kick(banScreen(plugin.data().getPunishment("ban", t.getUniqueId())));
        }
        return true;
    }

    static net.kyori.adventure.text.Component banScreen(DataStore.Punishment p) {
        String left = p.permanent() ? "&cNa zawsze" : "&e" + Text.time(p.remainingSeconds());
        return Text.c("&c&lZOSTALES ZBANOWANY\n\n&7Powod: &f" + p.reason() + "\n&7Czas: " + left
                + "\n&7Przez: &f" + p.by() + "\n\n&8MineStar");
    }

    private boolean remove(CommandSender s, String[] a, String type) {
        if (a.length < 1) return false;
        OfflinePlayer t = offline(a[0]);
        UUID id = t.getUniqueId();
        boolean ok = plugin.data().removePunishment(type, id);
        plugin.msg(s, ok ? "&aZdjeto kare z gracza &f" + a[0] : "&cTen gracz nie ma takiej kary.");
        if (ok && type.equals("mute") && t.isOnline() && t.getPlayer() != null) plugin.msg(t.getPlayer(), "&aMozesz znowu pisac na czacie.");
        return true;
    }

    private boolean check(CommandSender s, String[] a) {
        if (a.length < 1) return false;
        OfflinePlayer t = offline(a[0]);
        DataStore.Punishment ban = plugin.data().getPunishment("ban", t.getUniqueId());
        DataStore.Punishment mute = plugin.data().getPunishment("mute", t.getUniqueId());
        plugin.msg(s, "&7Gracz &f" + a[0] + "&7:");
        plugin.msg(s, " &7Ban: " + describe(ban));
        plugin.msg(s, " &7Mute: " + describe(mute));
        return true;
    }

    private String describe(DataStore.Punishment p) {
        if (p == null) return "&abrak";
        return "&c" + (p.permanent() ? "permanentny" : Text.time(p.remainingSeconds())) + " &7(" + p.reason() + ", przez " + p.by() + ")";
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length == 1) return players(a[0]);
        if (a.length == 2 && (cmd.getName().equals("ban") || cmd.getName().equals("mute"))) {
            return filter(List.of("30m", "1h", "1d", "7d", "30d", "perm"), a[1]);
        }
        return List.of();
    }
}
