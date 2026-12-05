package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import pl.minestar.core.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Cykliczne odnawianie skrzynek z lootem na arenie.
 * Autor: n_2_
 */
final class ChestRefill {

    private record Loot(Material m, int min, int max, int weight, String ench) {}

    private final SkyPvPPlugin plugin;
    private final Random rnd = new Random();
    private int countdown;

    ChestRefill(SkyPvPPlugin plugin) {
        this.plugin = plugin;
        this.countdown = plugin.getConfig().getInt("chests.refill-seconds", 300);
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!plugin.getConfig().getBoolean("chests.enabled", true)) return;
            countdown--;
            int warn = plugin.getConfig().getInt("chests.warn-seconds", 10);
            if (countdown == warn && !plugin.core().points("lootchests").isEmpty()) {
                broadcastArena("&eSkrzynki na arenie odnowia sie za &f" + warn + "s&e!");
            }
            if (countdown <= 0) {
                refillAll();
                countdown = plugin.getConfig().getInt("chests.refill-seconds", 300);
            }
        }, 20L, 20L);
    }

    int secondsLeft() {
        return Math.max(0, countdown);
    }

    int refillAll() {
        List<Loot> table = loadTable();
        if (table.isEmpty()) return 0;
        int n = 0;
        for (Location loc : plugin.core().points("lootchests")) {
            if (loc.getWorld() == null) continue;
            Block b = loc.getBlock();
            if (b.getType() != Material.CHEST && b.getType() != Material.TRAPPED_CHEST) {
                b.setType(Material.CHEST);
            }
            if (b.getState() instanceof Chest chest) {
                fill(chest.getBlockInventory(), table);
                n++;
            }
        }
        if (n > 0) broadcastArena("&aSkrzynki na arenie zostaly odnowione! &7(" + n + ")");
        return n;
    }

    private void fill(Inventory inv, List<Loot> table) {
        inv.clear();
        int min = plugin.getConfig().getInt("chests.items-min", 3);
        int max = plugin.getConfig().getInt("chests.items-max", 7);
        int count = min + rnd.nextInt(Math.max(1, max - min + 1));
        int total = 0;
        for (Loot l : table) total += l.weight();
        for (int i = 0; i < count; i++) {
            int r = rnd.nextInt(Math.max(1, total));
            Loot pick = table.get(0);
            for (Loot l : table) {
                r -= l.weight();
                if (r < 0) {
                    pick = l;
                    break;
                }
            }
            int amt = pick.min() + rnd.nextInt(Math.max(1, pick.max() - pick.min() + 1));
            ItemStack it = new ItemStack(pick.m(), Math.max(1, Math.min(amt, pick.m().getMaxStackSize())));
            ItemParser.enchant(it, pick.ench());
            inv.setItem(rnd.nextInt(inv.getSize()), it);
        }
    }

    private List<Loot> loadTable() {
        List<Loot> out = new ArrayList<>();
        for (String s : plugin.getConfig().getStringList("chests.loot")) {
            // MATERIAL:min-max:waga[:ENCH=LV,...]
            String[] p = s.split(":");
            if (p.length < 3) continue;
            Material m = Material.matchMaterial(p[0].trim());
            if (m == null) continue;
            try {
                String[] range = p[1].split("-");
                int min = Integer.parseInt(range[0].trim());
                int max = range.length > 1 ? Integer.parseInt(range[1].trim()) : min;
                int w = Integer.parseInt(p[2].trim());
                out.add(new Loot(m, min, Math.max(min, max), Math.max(1, w), p.length > 3 ? p[3] : ""));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private void broadcastArena(String msg) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (plugin.zones().isArena(p.getLocation())) {
                p.sendMessage(Text.c(plugin.core().prefix() + msg));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.4f);
            }
        }
    }
}
