package pl.minestar.clans;

import org.bukkit.Bukkit;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import pl.minestar.core.MineStarCore;
import pl.minestar.core.StatsService;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** MineStarClans - klany: tworzenie, zaproszenia, ranking, friendly-fire. Autor: n_2_ */
public final class ClansPlugin extends JavaPlugin implements Listener, TabExecutor {

    private static final class Clan {
        String tag, name; UUID owner;
        final Set<UUID> members = new LinkedHashSet<>();
    }

    private final Map<String, Clan> clans = new HashMap<>();          // tag(lower) -> klan
    private final Map<UUID, String> byPlayer = new HashMap<>();       // gracz -> tag(lower)
    private final Map<UUID, String> invites = new HashMap<>();        // gracz -> tag
    private final Set<UUID> chat = new HashSet<>();
    private File file;
    private YamlConfiguration yml;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        file = new File(getDataFolder(), "clans.yml");
        yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection sec = yml.getConfigurationSection("clans");
        if (sec != null) for (String k : sec.getKeys(false)) {
            Clan c = new Clan();
            c.tag = sec.getString(k + ".tag", k); c.name = sec.getString(k + ".name", k);
            c.owner = UUID.fromString(sec.getString(k + ".owner"));
            for (String m : sec.getStringList(k + ".members")) { UUID u = UUID.fromString(m); c.members.add(u); byPlayer.put(u, k); }
            clans.put(k, c);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("clan").setExecutor(this);
        getCommand("clan").setTabCompleter(this);
    }

    @Override public void onDisable() { save(); }

    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<String, Clan> e : clans.entrySet()) {
            String p = "clans." + e.getKey();
            Clan c = e.getValue();
            y.set(p + ".tag", c.tag); y.set(p + ".name", c.name); y.set(p + ".owner", c.owner.toString());
            y.set(p + ".members", c.members.stream().map(UUID::toString).toList());
        }
        final String data = y.saveToString();
        try { java.nio.file.Files.writeString(file.toPath(), data); } catch (IOException ex) { getLogger().warning("Zapis klanow: " + ex.getMessage()); }
    }

    private void msg(CommandSender s, String m) { MineStarCore.get().send(s, m); }

    private int points(Clan c) {
        StatsService st = MineStarCore.get().stats();
        int sum = 0;
        for (UUID u : c.members) sum += st.get(u, "kills");
        return sum;
    }

    private void tell(Clan c, String m) {
        for (UUID u : c.members) { Player p = Bukkit.getPlayer(u); if (p != null) msg(p, m); }
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String l, String[] a) {
        if (!(s instanceof Player p)) { s.sendMessage("Tylko gracz."); return true; }
        UUID id = p.getUniqueId();
        String mine = byPlayer.get(id);
        Clan my = mine == null ? null : clans.get(mine);
        String sub = a.length == 0 ? "info" : a[0].toLowerCase();
        switch (sub) {
            case "create" -> {
                if (my != null) { msg(p, "&cJestes juz w klanie."); return true; }
                if (a.length < 3) { msg(p, "&7/clan create <tag> <nazwa>"); return true; }
                String tag = a[1];
                if (tag.length() < getConfig().getInt("tag-min", 2) || tag.length() > getConfig().getInt("tag-max", 4) || !tag.matches("[A-Za-z0-9]+")) {
                    msg(p, "&cTag: " + getConfig().getInt("tag-min", 2) + "-" + getConfig().getInt("tag-max", 4) + " znaki (litery/cyfry)."); return true; }
                if (clans.containsKey(tag.toLowerCase())) { msg(p, "&cTaki tag juz istnieje."); return true; }
                int cost = getConfig().getInt("create-cost", 500);
                if (!MineStarCore.get().stats().withdraw(id, cost)) { msg(p, "&cPotrzebujesz &e" + cost + " &cmonet."); return true; }
                Clan c = new Clan(); c.tag = tag.toUpperCase(); c.name = String.join(" ", Arrays.copyOfRange(a, 2, a.length)); c.owner = id; c.members.add(id);
                clans.put(tag.toLowerCase(), c); byPlayer.put(id, tag.toLowerCase()); save();
                MineStarCore.get().broadcast("&7Powstal klan &b[" + c.tag + "] &f" + c.name + " &7(zalozyciel: &f" + p.getName() + "&7)");
            }
            case "invite" -> {
                if (my == null || !my.owner.equals(id)) { msg(p, "&cTylko lider moze zapraszac."); return true; }
                Player t = a.length > 1 ? Bukkit.getPlayerExact(a[1]) : null;
                if (t == null) { msg(p, "&cGracz offline."); return true; }
                if (my.members.size() >= getConfig().getInt("max-members", 10)) { msg(p, "&cKlan jest pelny."); return true; }
                invites.put(t.getUniqueId(), mine);
                msg(p, "&7Zaproszono &f" + t.getName()); msg(t, "&7Zaproszenie do klanu &b[" + my.tag + "]&7: &f/clan join " + my.tag);
            }
            case "join" -> {
                String tag = invites.get(id);
                if (my != null) { msg(p, "&cJestes juz w klanie."); return true; }
                if (tag == null || (a.length > 1 && !tag.equalsIgnoreCase(a[1])) || !clans.containsKey(tag)) { msg(p, "&cBrak zaproszenia."); return true; }
                Clan c = clans.get(tag); invites.remove(id);
                if (c.members.size() >= getConfig().getInt("max-members", 10)) { msg(p, "&cKlan jest pelny."); return true; }
                c.members.add(id); byPlayer.put(id, tag); save(); tell(c, "&f" + p.getName() + " &7dolaczyl do klanu!");
            }
            case "leave" -> {
                if (my == null) { msg(p, "&cNie masz klanu."); return true; }
                if (my.owner.equals(id)) { msg(p, "&cLider musi uzyc &f/clan disband&c."); return true; }
                my.members.remove(id); byPlayer.remove(id); save(); tell(my, "&f" + p.getName() + " &7opuscil klan."); msg(p, "&7Opuszczono klan.");
            }
            case "kick" -> {
                if (my == null || !my.owner.equals(id)) { msg(p, "&cTylko lider."); return true; }
                UUID t = a.length > 1 ? MineStarCore.get().stats().findByName(a[1]) : null;
                if (t == null || !my.members.contains(t) || t.equals(id)) { msg(p, "&cNie ma takiego czlonka."); return true; }
                my.members.remove(t); byPlayer.remove(t); save(); tell(my, "&f" + a[1] + " &7zostal wyrzucony z klanu.");
            }
            case "disband" -> {
                if (my == null || !my.owner.equals(id)) { msg(p, "&cTylko lider."); return true; }
                for (UUID u : my.members) byPlayer.remove(u);
                clans.remove(mine); save();
                MineStarCore.get().broadcast("&7Klan &b[" + my.tag + "] &7zostal rozwiazany.");
            }
            case "chat", "c" -> {
                if (my == null) { msg(p, "&cNie masz klanu."); return true; }
                if (a.length > 1) { tell(my, "&b[" + my.tag + "] &f" + p.getName() + "&7: &f" + String.join(" ", Arrays.copyOfRange(a, 1, a.length))); }
                else msg(p, "&7/clan chat <wiadomosc>");
            }
            case "top" -> {
                List<Clan> list = new ArrayList<>(clans.values());
                list.sort((x, y) -> Integer.compare(points(y), points(x)));
                msg(p, "&bTop klanow (zabojstwa):");
                for (int i = 0; i < Math.min(10, list.size()); i++)
                    p.sendMessage(pl.minestar.core.Text.c("&7" + (i + 1) + ". &b[" + list.get(i).tag + "] &f" + list.get(i).name + " &8- &a" + points(list.get(i))));
            }
            default -> {
                Clan c = a.length > 1 ? clans.get(a[1].toLowerCase()) : my;
                if (c == null) { msg(p, "&cNie masz klanu. &7/clan create <tag> <nazwa>"); return true; }
                StringBuilder sb = new StringBuilder();
                for (UUID u : c.members) sb.append(Bukkit.getPlayer(u) != null ? "&a" : "&7").append(MineStarCore.get().stats().getName(u)).append("&8, ");
                msg(p, "&b[" + c.tag + "] &f" + c.name + " &7| zabojstwa: &a" + points(c) + " &7| czlonkowie (" + c.members.size() + "): " + sb);
            }
        }
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (getConfig().getBoolean("friendly-fire", false) || !(e.getEntity() instanceof Player v)) return;
        Player a = e.getDamager() instanceof Player pl ? pl : (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player sp ? sp : null);
        if (a == null || a.equals(v)) return;
        String t = byPlayer.get(a.getUniqueId());
        if (t != null && t.equals(byPlayer.get(v.getUniqueId()))) { e.setCancelled(true); msg(a, "&cNie bijesz czlonkow swojego klanu."); }
    }

    @EventHandler public void onQuit(PlayerQuitEvent e) { invites.remove(e.getPlayer().getUniqueId()); }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("create", "invite", "join", "leave", "kick", "disband", "info", "top", "chat") : null;
    }
}
