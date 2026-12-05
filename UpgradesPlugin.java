package pl.minestar.upgrades;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import pl.minestar.core.MineStarCore;
import pl.minestar.core.StatsService;
import pl.minestar.core.Text;

import java.util.*;

/** MineStarUpgrades - poziomy ulepszen z automatycznie tworzonymi setami MineStar. Autor: n_2_ */
public final class UpgradesPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private static final class Gui implements InventoryHolder {
        final Map<Integer, Integer> slots = new HashMap<>();
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("ulepszenia").setExecutor(this);
    }

    private ConfigurationSection levels() { return getConfig().getConfigurationSection("levels"); }

    private List<Integer> levelIds() {
        List<Integer> ids = new ArrayList<>();
        ConfigurationSection s = levels();
        if (s != null) for (String k : s.getKeys(false)) { try { ids.add(Integer.parseInt(k)); } catch (NumberFormatException ignored) { } }
        Collections.sort(ids);
        return ids;
    }

    /** Aktualny poziom gracza (0 = brak). */
    private int level(Player p) { return MineStarCore.get().stats().get(p.getUniqueId(), "upg_level"); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (s instanceof Player p) open(p);
        return true;
    }

    private void open(Player p) {
        Gui h = new Gui();
        List<Integer> ids = levelIds();
        int size = 27;
        Inventory inv = Bukkit.createInventory(h, size, Text.c(getConfig().getString("title", "&8Ulepszenia")));
        h.inv = inv;
        int cur = level(p);
        int start = 9 + Math.max(0, (9 - ids.size()) / 2);
        for (int i = 0; i < ids.size() && i < 9; i++) {
            int id = ids.get(i);
            ConfigurationSection sec = levels().getConfigurationSection(String.valueOf(id));
            Material ic = Material.matchMaterial(sec.getString("icon", "IRON_CHESTPLATE"));
            ItemStack it = new ItemStack(ic == null ? Material.IRON_CHESTPLATE : ic);
            ItemMeta m = it.getItemMeta();
            m.displayName(Text.item(sec.getString("name", "Poziom " + id)));
            List<String> lore = new ArrayList<>();
            lore.add("&8Poziom " + id);
            lore.add("");
            for (String line : sec.getStringList("items")) {
                String[] parts = line.split(":", 4);
                String nm = parts.length > 3 ? parts[3] : "&f" + parts[0].toLowerCase().replace('_', ' ');
                lore.add("&7 - " + nm + (parts.length > 1 && !parts[1].equals("1") ? " &8x" + parts[1] : ""));
            }
            lore.add("");
            int price = sec.getInt("price", 0);
            if (id <= cur) lore.add("&aOdblokowany &7- kliknij, aby odebrac set");
            else if (id == cur + 1 || (cur == 0 && id == ids.get(0))) lore.add("&eCena: " + price + " monet &7- kliknij, aby kupic");
            else lore.add("&cZablokowany &7(kup poprzedni poziom)");
            m.lore(Text.items(lore));
            it.setItemMeta(m);
            inv.setItem(start + i, it);
            h.slots.put(start + i, id);
        }
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        Integer id = h.slots.get(e.getSlot());
        if (id == null) return;
        int cur = level(p);
        StatsService st = MineStarCore.get().stats();
        List<Integer> ids = levelIds();
        int next = ids.stream().filter(x -> x > cur).findFirst().orElse(-1);
        if (id <= cur) { claim(p, id); return; }
        if (id != next) { MineStarCore.get().send(p, "&cNajpierw kup poprzedni poziom."); return; }
        int price = levels().getInt(id + ".price", 0);
        if (!st.withdraw(p.getUniqueId(), price)) { MineStarCore.get().send(p, "&cPotrzebujesz &e" + price + " &cmonet."); return; }
        st.set(p.getUniqueId(), "upg_level", id);
        MineStarCore.get().broadcast("&f" + p.getName() + " &7kupil ulepszenie: " + levels().getString(id + ".name", "Poziom " + id) + "&7!");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        giveSet(p, id); // set tworzy sie automatycznie po zakupie
        open(p);
    }

    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Gui) e.setCancelled(true); }

    private void claim(Player p, int id) {
        int cd = getConfig().getInt("claim-cooldown-seconds", 600);
        StatsService st = MineStarCore.get().stats();
        int now = (int) (System.currentTimeMillis() / 1000L);
        int ready = st.get(p.getUniqueId(), "upg_claim");
        if (cd > 0 && ready > now && !p.hasPermission("minestar.upgrades.admin")) {
            MineStarCore.get().send(p, "&cSet mozesz odebrac za &f" + Text.time(ready - now) + "&c.");
            return;
        }
        giveSet(p, id);
        st.set(p.getUniqueId(), "upg_claim", now + cd);
    }

    private void giveSet(Player p, int id) {
        for (String line : levels().getStringList(id + ".items")) {
            ItemStack it = parse(line);
            if (it == null) continue;
            for (ItemStack rest : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
        }
        MineStarCore.get().send(p, "&aOdebrano set: " + levels().getString(id + ".name", "Poziom " + id));
    }

    private ItemStack parse(String line) {
        String[] s = line.split(":", 4);
        Material m = Material.matchMaterial(s[0]);
        if (m == null) { getLogger().warning("Zly material: " + s[0]); return null; }
        int amt = 1;
        if (s.length > 1) { try { amt = Math.max(1, Integer.parseInt(s[1])); } catch (NumberFormatException ignored) { } }
        ItemStack it = new ItemStack(m, amt);
        ItemMeta meta = it.getItemMeta();
        if (s.length > 2 && !s[2].isEmpty()) {
            for (String e : s[2].split(",")) {
                String[] kv = e.split("=");
                Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(kv[0].toLowerCase()));
                if (en == null) continue;
                int lv = 1;
                if (kv.length > 1) { try { lv = Integer.parseInt(kv[1]); } catch (NumberFormatException ignored) { } }
                meta.addEnchant(en, lv, true);
            }
        }
        if (s.length > 3 && !s[3].isEmpty()) meta.displayName(Text.item(s[3]));
        it.setItemMeta(meta);
        return it;
    }
}
