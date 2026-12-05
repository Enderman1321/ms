package pl.minestar.skypvp;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.*;
import pl.minestar.core.StatsService;
import pl.minestar.core.Text;

import java.util.*;

/**
 * Scoreboard z konfiguracji + naglowek/stopka taba.
 * Autor: n_2_
 */
final class BoardManager {

    private final SkyPvPPlugin plugin;
    private final Map<UUID, Scoreboard> boards = new HashMap<>();

    BoardManager(SkyPvPPlugin plugin) {
        this.plugin = plugin;
    }

    void create(Player p) {
        Scoreboard sb = Bukkit.getScoreboardManager().getNewScoreboard();
        Objective obj = sb.registerNewObjective("minestar", Criteria.DUMMY,
                Text.c(plugin.getConfig().getString("scoreboard.title", "&b&lMINESTAR")));
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);
        int n = Math.min(plugin.getConfig().getStringList("scoreboard.lines").size(), 15);
        for (int i = 0; i < n; i++) {
            Team t = sb.registerNewTeam("l" + i);
            String entry = "§" + Integer.toHexString(i) + "§r";
            t.addEntry(entry);
            obj.getScore(entry).setScore(n - i);
        }
        boards.put(p.getUniqueId(), sb);
        p.setScoreboard(sb);
        update(p);
    }

    void remove(Player p) {
        boards.remove(p.getUniqueId());
    }

    void rebuildAll() {
        boards.clear();
        for (Player p : Bukkit.getOnlinePlayers()) create(p);
    }

    void update(Player p) {
        Scoreboard sb = boards.get(p.getUniqueId());
        if (sb == null) {
            create(p);
            return;
        }
        List<String> lines = plugin.getConfig().getStringList("scoreboard.lines");
        StatsService st = plugin.core().stats();
        UUID id = p.getUniqueId();
        int kills = st.get(id, "kills");
        int deaths = st.get(id, "deaths");
        Map<String, String> ph = new HashMap<>();
        ph.put("%player%", p.getName());
        ph.put("%coins%", String.valueOf(st.get(id, "coins")));
        ph.put("%kills%", String.valueOf(kills));
        ph.put("%deaths%", String.valueOf(deaths));
        ph.put("%kdr%", String.format(Locale.US, "%.2f", st.kdr(id)));
        ph.put("%streak%", String.valueOf(st.get(id, "streak")));
        ph.put("%online%", String.valueOf(Bukkit.getOnlinePlayers().size()));
        ph.put("%combat%", plugin.combat().isTagged(p) ? "&c" + plugin.combat().remaining(p) + "s" : "&aBrak");
        ph.put("%zone%", plugin.zones().isSafe(p.getLocation()) ? "&aSpawn" : plugin.zones().isArena(p.getLocation()) ? "&cArena" : "&7-");
        int bounty = plugin.data().bounty(id);
        ph.put("%bounty%", bounty > 0 ? "&e" + bounty : "&7brak");
        ph.put("%ping%", String.valueOf(p.getPing()));

        for (int i = 0; i < Math.min(lines.size(), 15); i++) {
            Team t = sb.getTeam("l" + i);
            if (t == null) continue;
            t.prefix(Text.c(apply(lines.get(i), ph)));
        }

        String header = plugin.getConfig().getString("tab.header", "");
        String footer = plugin.getConfig().getString("tab.footer", "");
        if (!header.isEmpty() || !footer.isEmpty()) {
            p.sendPlayerListHeaderAndFooter(Text.c(apply(header, ph).replace("\\n", "\n")),
                    Text.c(apply(footer, ph).replace("\\n", "\n")));
        }
    }

    private static String apply(String s, Map<String, String> ph) {
        for (Map.Entry<String, String> e : ph.entrySet()) s = s.replace(e.getKey(), e.getValue());
        return s;
    }
}
