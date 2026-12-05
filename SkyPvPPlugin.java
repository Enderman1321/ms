package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import pl.minestar.core.MineStarCore;

/** MineStarSkyPvP - glowny plugin SkyPvP. Autor: n_2_ */
public final class SkyPvPPlugin extends JavaPlugin {

    private MineStarCore core;
    private Zones zones;
    private CombatManager combat;
    private BoardManager board;
    private Gui gui;
    private PlayerData data;
    private ChestRefill refill;
    private SkyListener listener;

    @Override
    public void onEnable() {
        core = MineStarCore.get();
        saveDefaultConfig();
        data = new PlayerData(this);
        zones = new Zones(this);
        combat = new CombatManager(this);
        board = new BoardManager(this);
        gui = new Gui(this);
        refill = new ChestRefill(this);
        listener = new SkyListener(this);
        core.setCombatCheck(combat::isTagged);

        getServer().getPluginManager().registerEvents(listener, this);
        SkyCommands cmds = new SkyCommands(this);
        for (String n : new String[]{"spawn", "setspawn", "arena", "kit", "shop", "stats", "coins", "pay", "top",
                "bounty", "daily", "ms"}) {
            PluginCommand pc = getCommand(n);
            if (pc != null) {
                pc.setExecutor(cmds);
                pc.setTabCompleter(cmds);
            }
        }
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) board.update(p);
        }, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, data::saveAsync, 6000L, 6000L);
        refill.start();
        for (Player p : Bukkit.getOnlinePlayers()) board.create(p);
        getLogger().info("MineStarSkyPvP wlaczony - autor: n_2_");
    }

    @Override
    public void onDisable() {
        if (data != null) data.saveNow();
    }

    MineStarCore core() { return core; }
    Zones zones() { return zones; }
    CombatManager combat() { return combat; }
    BoardManager board() { return board; }
    Gui gui() { return gui; }
    PlayerData data() { return data; }
    ChestRefill refill() { return refill; }
    SkyListener listener() { return listener; }
}
