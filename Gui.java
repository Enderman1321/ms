package pl.minestar.skypvp;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import pl.minestar.core.Text;

import java.util.*;

/**
 * GUI: kity (z podgladem PPM), sklep i nagroda dzienna.
 * Autor: n_2_
 */
final class Gui {

    static final class Holder implements InventoryHolder {
        final String type;
        final Map<Integer, String> slots = new HashMap<>();
        Inventory inv;

        Holder(String type) {
            this.type = type;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final SkyPvPPlugin plugin;

    Gui(SkyPvPPlugin plugin) {
        this.plugin = plugin;
    }

    private static String fmtTime(long sec) {
        return Text.time(sec);
    }

    private void give(Player p, ItemStack it) {
        String n = it.getType().name();
        PlayerInventory inv = p.getInventory();
        if (n.endsWith("_HELMET") && inv.getHelmet() == null) { inv.setHelmet(it); return; }
        if (n.endsWith("_CHESTPLATE") && inv.getChestplate() == null) { inv.setChestplate(it); return; }
        if (n.endsWith("_LEGGINGS") && inv.getLeggings() == null) { inv.setLeggings(it); return; }
        if (n.endsWith("_BOOTS") && inv.getBoots() == null) { inv.setBoots(it); return; }
        for (ItemStack left : inv.addItem(it).values()) p.getWorld().dropItem(p.getLocation(), left);
    }

    private ItemStack named(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Text.item(name));
        meta.lore(Text.items(lore));
        it.setItemMeta(meta);
        return it;
    }

    // ---------- KITY ----------
    void openKits(Player p) {
        ConfigurationSection ks = plugin.getConfig().getConfigurationSection("kits");
        Holder h = new Holder("kits");
        Inventory inv = Bukkit.createInventory(h, 27, Text.c("&8Zestawy MineStar"));
        h.inv = inv;
        if (ks != null) {
            int i = 0;
            for (String id : ks.getKeys(false)) {
                if (i >= 27) break;
                ConfigurationSection k = ks.getConfigurationSection(id);
                if (k == null) continue;
                Material m = Material.matchMaterial(k.getString("icon", "CHEST"));
                List<String> lore = new ArrayList<>();
                String perm = k.getString("permission", "");
                if (!perm.isEmpty() && !p.hasPermission(perm)) {
                    lore.add("&cBrak dostepu");
                } else {
                    long rem = remaining(p, id);
                    lore.add(rem > 0 ? "&cCooldown: &f" + fmtTime(rem) : "&aLPM - odbierz");
                }
                lore.add("&7PPM - podglad");
                inv.setItem(i, named(m == null ? Material.CHEST : m, k.getString("name", id), lore));
                h.slots.put(i, id);
                i++;
            }
        }
        p.openInventory(inv);
    }

    void previewKit(Player p, String id) {
        ConfigurationSection k = plugin.getConfig().getConfigurationSection("kits." + id);
        if (k == null) return;
        Holder h = new Holder("preview");
        Inventory inv = Bukkit.createInventory(h, 27, Text.c("&8Podglad: " + k.getString("name", id)));
        h.inv = inv;
        int i = 0;
        for (String s : k.getStringList("items")) {
            ItemStack it = ItemParser.parse(s);
            if (it != null && i < 27) inv.setItem(i++, it);
        }
        p.openInventory(inv);
    }

    private long remaining(Player p, String kit) {
        long t = plugin.data().kitReady(p.getUniqueId(), kit);
        return Math.max(0, (t - System.currentTimeMillis()) / 1000);
    }

    void giveKit(Player p, String id) {
        ConfigurationSection k = plugin.getConfig().getConfigurationSection("kits." + id);
        if (k == null) {
            plugin.core().send(p, "&cNie ma takiego zestawu.");
            return;
        }
        String perm = k.getString("permission", "");
        if (!perm.isEmpty() && !p.hasPermission(perm)) {
            plugin.core().send(p, "&cNie masz dostepu do tego zestawu.");
            return;
        }
        if (plugin.zones().isArena(p.getLocation()) && !p.hasPermission("minestar.admin")
                && !plugin.getConfig().getBoolean("kits-in-arena", false)) {
            plugin.core().send(p, "&cZestawow mozesz uzywac tylko na spawnie.");
            return;
        }
        long rem = remaining(p, id);
        if (rem > 0 && !p.hasPermission("minestar.admin")) {
            plugin.core().send(p, "&cZestaw bedzie dostepny za &f" + fmtTime(rem) + "&c.");
            return;
        }
        for (String s : k.getStringList("items")) {
            ItemStack it = ItemParser.parse(s);
            if (it != null) give(p, it);
        }
        plugin.data().setKitReady(p.getUniqueId(), id, System.currentTimeMillis() + k.getLong("cooldown", 0) * 1000L);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1f);
        plugin.core().send(p, "&aOdebrano zestaw " + k.getString("name", id) + "&a.");
        p.closeInventory();
    }

    // ---------- SKLEP ----------
    void openShop(Player p) {
        ConfigurationSection items = plugin.getConfig().getConfigurationSection("shop.items");
        Holder h = new Holder("shop");
        Inventory inv = Bukkit.createInventory(h, 36, Text.c(plugin.getConfig().getString("shop.title", "&8Sklep")));
        h.inv = inv;
        if (items != null) {
            for (String id : items.getKeys(false)) {
                ConfigurationSection s = items.getConfigurationSection(id);
                if (s == null) continue;
                ItemStack it = shopItem(s);
                if (it == null) continue;
                ItemMeta meta = it.getItemMeta();
                meta.lore(Text.items(List.of("&7Cena: &e" + s.getInt("price") + " monet", "&aKliknij, aby kupic")));
                it.setItemMeta(meta);
                int slot = s.getInt("slot", 0);
                if (slot >= 0 && slot < 36) {
                    inv.setItem(slot, it);
                    h.slots.put(slot, id);
                }
            }
        }
        p.openInventory(inv);
    }

    private ItemStack shopItem(ConfigurationSection s) {
        Material m = Material.matchMaterial(s.getString("material", "STONE"));
        if (m == null) return null;
        ItemStack it = new ItemStack(m, Math.max(1, s.getInt("amount", 1)));
        ItemParser.enchant(it, s.getString("enchants", ""));
        return it;
    }

    void buy(Player p, String id) {
        ConfigurationSection s = plugin.getConfig().getConfigurationSection("shop.items." + id);
        if (s == null) return;
        ItemStack it = shopItem(s);
        if (it == null) return;
        int price = s.getInt("price");
        if (!plugin.core().stats().withdraw(p.getUniqueId(), price)) {
            plugin.core().send(p, "&cNie masz wystarczajaco monet (&e" + price + "&c).");
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            return;
        }
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItem(p.getLocation(), left);
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        plugin.core().send(p, "&aKupiono za &e" + price + " &amonet.");
    }

    // ---------- NAGRODA DZIENNA ----------
    void daily(Player p) {
        long today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/Warsaw")).toEpochDay();
        long last = plugin.data().lastDaily(p.getUniqueId());
        if (last == today) {
            plugin.core().send(p, "&cNagrode dzienna juz odebrales. Wroc jutro!");
            return;
        }
        int streak = plugin.core().stats().get(p.getUniqueId(), "dailystreak");
        streak = last == today - 1 ? streak + 1 : 1;
        plugin.core().stats().set(p.getUniqueId(), "dailystreak", streak);
        int base = plugin.getConfig().getInt("daily.base", 100);
        int perDay = plugin.getConfig().getInt("daily.per-streak-day", 25);
        int max = plugin.getConfig().getInt("daily.max-bonus", 250);
        int reward = base + Math.min(max, (streak - 1) * perDay);
        plugin.core().stats().deposit(p.getUniqueId(), reward);
        plugin.data().setLastDaily(p.getUniqueId(), today);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        plugin.core().send(p, "&aNagroda dzienna: &e+" + reward + " monet &7(seria: &6" + streak + " dni&7)");
    }
}
