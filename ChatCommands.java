package pl.minestar.essentials;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import pl.minestar.core.Text;

import java.util.List;
import java.util.UUID;

/**
 * msg, r, bc, ignore.
 * Autor: n_2_
 */
final class ChatCommands extends BaseCommand {

    ChatCommands(EssentialsPlugin plugin) {
        super(plugin);
    }

    @Override
    protected boolean run(CommandSender s, String name, String[] a) {
        switch (name) {
            case "msg": {
                if (a.length < 2) return false;
                Player t = online(s, a[0]);
                if (t == null) return true;
                return send(s, t, join(a, 1));
            }
            case "r": {
                if (a.length < 1) return false;
                Player p = player(s);
                if (p == null) return true;
                UUID last = plugin.state().reply.get(p.getUniqueId());
                Player t = last == null ? null : Bukkit.getPlayer(last);
                if (t == null) {
                    plugin.msg(p, "&cNie masz komu odpowiedziec.");
                    return true;
                }
                return send(s, t, join(a, 0));
            }
            case "bc": {
                if (a.length < 1) return false;
                Bukkit.broadcast(Text.c("&8[&b&lOGLOSZENIE&8] &f" + join(a, 0)));
                return true;
            }
            case "ignore": {
                Player p = player(s);
                if (p == null || a.length < 1) return p == null;
                Player t = online(s, a[0]);
                if (t == null) return true;
                if (t.hasPermission("minestar.essentials.ignore.exempt")) {
                    plugin.msg(p, "&cNie mozesz ignorowac tego gracza.");
                    return true;
                }
                boolean now = plugin.data().toggleIgnore(p.getUniqueId(), t.getUniqueId());
                plugin.msg(p, (now ? "&aOd teraz ignorujesz &f" : "&aPrzestales ignorowac &f") + t.getName());
                return true;
            }
            default: return false;
        }
    }

    private boolean send(CommandSender s, Player t, String text) {
        if (s instanceof Player p) {
            DataStore.Punishment mute = plugin.data().getPunishment("mute", p.getUniqueId());
            if (mute != null) {
                plugin.msg(p, "&cJestes wyciszony.");
                return true;
            }
            if (plugin.data().isIgnoring(t.getUniqueId(), p.getUniqueId()) && !p.hasPermission("minestar.essentials.ignore.exempt")) {
                plugin.msg(p, "&cTen gracz Cie ignoruje.");
                return true;
            }
            plugin.state().reply.put(p.getUniqueId(), t.getUniqueId());
            plugin.state().reply.put(t.getUniqueId(), p.getUniqueId());
        }
        String from = s.getName();
        s.sendMessage(Text.c("&8[&7Ja &8-> &f" + t.getName() + "&8] &7" + text));
        t.sendMessage(Text.c("&8[&f" + from + " &8-> &7Ja&8] &7" + text));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        String n = cmd.getName().toLowerCase();
        if ((n.equals("msg") || n.equals("ignore")) && a.length == 1) return players(a[0]);
        return List.of();
    }
}
