package pl.minestar.essentials;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;
import pl.minestar.core.MineStarCore;

import java.util.Map;

/** MineStarEssentials - wlasny odpowiednik EssentialsX pod SkyPvP. Autor: n_2_ */
public final class EssentialsPlugin extends JavaPlugin {

    private static EssentialsPlugin instance;
    private MineStarCore core;
    private DataStore data;
    private TeleportService teleports;
    private PlayerState state;

    @Override
    public void onEnable() {
        instance = this;
        core = MineStarCore.get();
        saveDefaultConfig();
        data = new DataStore(this);
        state = new PlayerState();
        teleports = new TeleportService(this);

        PlayerCommands pc = new PlayerCommands(this);
        TeleportCommands tc = new TeleportCommands(this);
        ChatCommands cc = new ChatCommands(this);
        PunishCommands pu = new PunishCommands(this);

        bind(pc, "gm", "fly", "heal", "feed", "god", "vanish", "speed", "clear", "repair", "hat",
                "invsee", "ec", "day", "night", "ping");
        bind(tc, "sethome", "home", "delhome", "homes", "setwarp", "warp", "delwarp", "warps",
                "tpa", "tpahere", "tpaccept", "tpdeny", "tpcancel", "back", "tp", "tphere");
        bind(cc, "msg", "r", "bc", "ignore");
        bind(pu, "kick", "ban", "unban", "mute", "unmute", "check");

        getServer().getPluginManager().registerEvents(new EssentialsListener(this), this);
        getLogger().info("MineStarEssentials wlaczony - autor: n_2_");
    }

    @Override
    public void onDisable() {
        if (data != null) data.saveAll();
    }

    private <T extends CommandExecutor & TabCompleter> void bind(T handler, String... names) {
        for (String n : names) {
            PluginCommand c = getCommand(n);
            if (c == null) {
                getLogger().warning("Brak komendy w plugin.yml: " + n);
                continue;
            }
            c.setExecutor(handler);
            c.setTabCompleter(handler);
        }
    }

    public static EssentialsPlugin get() { return instance; }
    public MineStarCore core() { return core; }
    public DataStore data() { return data; }
    public TeleportService teleports() { return teleports; }
    public PlayerState state() { return state; }

    public void msg(org.bukkit.command.CommandSender to, String s) {
        core.send(to, s);
    }

    public static Map<String, String> gamemodes() {
        return Map.of("s", "SURVIVAL", "0", "SURVIVAL", "survival", "SURVIVAL",
                "c", "CREATIVE", "1", "CREATIVE", "creative", "CREATIVE",
                "a", "ADVENTURE", "2", "ADVENTURE", "adventure", "ADVENTURE",
                "sp", "SPECTATOR", "3", "SPECTATOR", "spectator", "SPECTATOR");
    }

    public static void runLater(Runnable r, long ticks) {
        Bukkit.getScheduler().runTaskLater(instance, r, ticks);
    }
}
