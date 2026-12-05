package pl.minestar.skypvp;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

/**
 * Format: MATERIAL:ILOSC:ENCHANT=POZIOM,ENCHANT=POZIOM
 * Autor: n_2_
 */
final class ItemParser {

    private ItemParser() {}

    static ItemStack parse(String s) {
        String[] p = s.split(":");
        Material m = Material.matchMaterial(p[0].trim());
        if (m == null || m.isAir()) return null;
        int amt = 1;
        if (p.length > 1) {
            try {
                amt = Integer.parseInt(p[1].trim());
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack it = new ItemStack(m, Math.max(1, Math.min(amt, m.getMaxStackSize())));
        if (p.length > 2) enchant(it, p[2]);
        return it;
    }

    static void enchant(ItemStack it, String spec) {
        if (spec == null || spec.isBlank()) return;
        for (String e : spec.split(",")) {
            String[] kv = e.split("=");
            Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(kv[0].trim().toLowerCase()));
            if (en == null) continue;
            int lvl = 1;
            if (kv.length > 1) {
                try {
                    lvl = Integer.parseInt(kv[1].trim());
                } catch (NumberFormatException ignored) {
                }
            }
            it.addUnsafeEnchantment(en, lvl);
        }
    }
}
