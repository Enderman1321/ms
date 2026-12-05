package pl.minestar.coinflip;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import pl.minestar.core.MineStarCore;
import pl.minestar.core.StatsService;
import pl.minestar.core.Text;

import java.util.*;

/** MineStarCoinflip - gra 1v1 o monety z GUI. Autor: n_2_ */
public final class CoinflipPlugin extends JavaPlugin implements Listener, TabExecutor {

    private record Game(UUID owner, int amount) {}

    private static final class Gui implements InventoryHolder {
        final Map<Integer, UUID> slots = new HashMap<>();
        private Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private final LinkedHashMap<UUID, Game> games = new LinkedHashMap<>();
    private final Set<UUID> busy = new HashSet<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        getCommand("coinflip").setExecutor(this);
        getCommand("coinflip").setTabCompleter(this);
    }

    @Override
    public void onDisable() {
        StatsService st = MineStarCore.get().stats();
        for (Game g : games.values()) st.deposit(g.owner(), g.amount()); // zwrot
        games.clear();
    }

    private void msg(Player p, String m) { MineStarCore.get().send(p, m); }

    @Override
    public boolean onCommand(CommandSender s, Command c, String l, String[] a) {
        if (!(s instanceof Player p)) return true;
        if (a.length == 0) { openGui(p); return true; }
        StatsService st = MineStarCore.get().stats();
        switch (a[0].toLowerCase()) {
            case "stworz", "create" -> {
                if (a.length < 2) { msg(p, "&7/cf stworz <kwota>"); return true; }
                int amt;
                try { amt = Integer.parseInt(a[1]); } catch (NumberFormatException e) { msg(p, "&cPodaj liczbe."); return true; }
                if (amt < getConfig().getInt("min-bet", 50) || amt > getConfig().getInt("max-bet", 100000)) {
                    msg(p, "&cKwota: &e" + getConfig().getInt("min-bet", 50) + "-" + getConfig().getInt("max-bet", 100000)); return true; }
                if (games.containsKey(p.getUniqueId())) { msg(p, "&cMasz juz aktywna gre. &7/cf anuluj"); return true; }
                if (!st.withdraw(p.getUniqueId(), amt)) { msg(p, "&cNie masz tylu monet."); return true; }
                games.put(p.getUniqueId(), new Game(p.getUniqueId(), amt));
                msg(p, "&aUtworzono coinflip na &e" + amt + " &amonet. Czekasz na przeciwnika.");
                if (amt >= getConfig().getInt("broadcast-from", 1000))
                    MineStarCore.get().broadcast("&f" + p.getName() + " &7stworzyl coinflip na &e" + amt + " &7monet! &f/cf");
            }
            case "anuluj", "cancel" -> cancel(p);
            default -> openGui(p);
        }
        return true;
    }

    private void cancel(Player p) {
        Game g = games.remove(p.getUniqueId());
        if (g == null) { msg(p, "&cNie masz aktywnej gry."); return; }
        MineStarCore.get().stats().deposit(p.getUniqueId(), g.amount());
        msg(p, "&7Anulowano. Zwrot: &e" + g.amount());
    }

    private void openGui(Player p) {
        Gui h = new Gui();
        Inventory inv = Bukkit.createInventory(h, 54, Text.c("&8Coinflip &7(" + games.size() + ")"));
        h.inv = inv;
        int slot = 0;
        for (Game g : games.values()) {
            if (slot >= 45) break;
            ItemStack it = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta m = (SkullMeta) it.getItemMeta();
            m.setOwningPlayer(Bukkit.getOfflinePlayer(g.owner()));
            m.displayName(Text.item("&e" + MineStarCore.get().stats().getName(g.owner())));
            boolean own = g.owner().equals(p.getUniqueId());
            m.lore(Text.items(List.of("&7Stawka: &e" + g.amount() + " monet",
                    "&7Do wygrania: &a" + payout(g.amount()),
                    own ? "&cKliknij, aby anulowac" : "&aKliknij, aby zagrac")));
            it.setItemMeta(m);
            inv.setItem(slot, it);
            h.slots.put(slot++, g.owner());
        }
        ItemStack info = new ItemStack(Material.GOLD_INGOT);
        var im = info.getItemMeta();
        im.displayName(Text.item("&6Utworz gre"));
        im.lore(Text.items(List.of("&7/cf stworz <kwota>", "&7Podatek: &f" + getConfig().getInt("tax-percent", 5) + "%")));
        info.setItemMeta(im);
        inv.setItem(49, info);
        p.openInventory(inv);
    }

    private int payout(int bet) {
        int pot = bet * 2;
        return pot - pot * getConfig().getInt("tax-percent", 5) / 100;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Gui h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        UUID owner = h.slots.get(e.getSlot());
        if (owner == null) return;
        p.closeInventory();
        if (owner.equals(p.getUniqueId())) { cancel(p); return; }
        Game g = games.get(owner);
        if (g == null) { msg(p, "&cTa gra juz nie istnieje."); return; }
        Player other = Bukkit.getPlayer(owner);
        if (other == null || busy.contains(owner) || busy.contains(p.getUniqueId())) { msg(p, "&cGra niedostepna."); return; }
        if (games.containsKey(p.getUniqueId())) { msg(p, "&cNajpierw anuluj swoja gre."); return; }
        if (!MineStarCore.get().stats().withdraw(p.getUniqueId(), g.amount())) { msg(p, "&cNie masz tylu monet."); return; }
        games.remove(owner);
        flip(other, p, g.amount());
    }

    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Gui) e.setCancelled(true); }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Game g = games.remove(e.getPlayer().getUniqueId());
        if (g != null) MineStarCore.get().stats().deposit(g.owner(), g.amount());
    }

    private void flip(Player a, Player b, int bet) {
        busy.add(a.getUniqueId()); busy.add(b.getUniqueId());
        int total = getConfig().getInt("animation-ticks", 40);
        new BukkitRunnable() {
            int t = 0;
            @Override public void run() {
                t += 4;
                boolean first = (t / 4) % 2 == 0;
                Component bar = Text.c("&6Losowanie: " + (first ? "&f" + a.getName() : "&f" + b.getName()));
                if (a.isOnline()) { a.sendActionBar(bar); a.playSound(a.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f); }
                if (b.isOnline()) { b.sendActionBar(bar); b.playSound(b.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 1.2f); }
                if (t < total) return;
                cancel();
                busy.remove(a.getUniqueId()); busy.remove(b.getUniqueId());
                Player win = new Random().nextBoolean() ? a : b;
                Player lose = win == a ? b : a;
                int prize = payout(bet);
                StatsService st = MineStarCore.get().stats();
                st.deposit(win.getUniqueId(), prize);
                st.add(win.getUniqueId(), "cf_wins", 1);
                st.add(lose.getUniqueId(), "cf_losses", 1);
                if (win.isOnline()) { msg(win, "&aWygrales coinflip! &e+" + prize + " monet"); win.playSound(win.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f); }
                if (lose.isOnline()) { msg(lose, "&cPrzegrales coinflip. &e-" + bet + " monet"); lose.playSound(lose.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f); }
                if (bet >= getConfig().getInt("broadcast-from", 1000))
                    MineStarCore.get().broadcast("&a" + win.getName() + " &7wygral coinflip z &c" + lose.getName() + " &7o &e" + prize + " &7monet!");
            }
        }.runTaskTimer(this, 4L, 4L);
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String l, String[] a) {
        return a.length == 1 ? List.of("stworz", "anuluj") : null;
    }
}
