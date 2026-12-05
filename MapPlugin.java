package pl.minestar.map;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import pl.minestar.core.MineStarCore;

import java.util.*;

/**
 * MineStarMap - generuje mape spawnu i areny SkyPvP w kodzie (wyspy w voidzie).
 * Swiaty: minestar_spawn (strefa bezpieczna) i minestar_arena (PvP). Autor: n_2_
 */
public final class MapPlugin extends JavaPlugin implements CommandExecutor, TabCompleter {

    static final String SPAWN_WORLD = "minestar_spawn";
    static final String ARENA_WORLD = "minestar_arena";
    static final int Y = 100;

    private MineStarCore core;
    private boolean building;

    private record Op(int x, int y, int z, Material m) {}

    @Override
    public void onEnable() {
        core = MineStarCore.get();
        saveDefaultConfig();
        getCommand("mapbuild").setExecutor(this);
        getCommand("mapbuild").setTabCompleter(this);
        getCommand("mapgo").setExecutor(this);
        getCommand("mapgo").setTabCompleter(this);

        World spawn = world(SPAWN_WORLD);
        World arena = world(ARENA_WORLD);
        registerPoints(spawn, arena);

        if (getConfig().getBoolean("auto-build", true) && !getConfig().getBoolean("built", false)) {
            getLogger().info("Pierwsze uruchomienie - buduje spawn i arene...");
            Bukkit.getScheduler().runTaskLater(this, () -> build(Bukkit.getConsoleSender(), true, true), 40L);
        }
        getLogger().info("MineStarMap wlaczony - autor: n_2_");
    }

    private World world(String name) {
        World w = Bukkit.getWorld(name);
        if (w == null) {
            w = new WorldCreator(name).generator(new VoidGenerator()).environment(World.Environment.NORMAL).createWorld();
        }
        if (w != null) {
            w.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            w.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            w.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
            w.setGameRule(GameRule.KEEP_INVENTORY, false);
            w.setTime(6000);
            w.setDifficulty(Difficulty.NORMAL);
        }
        return w;
    }

    // ---------- punkty dla innych pluginow ----------
    private void registerPoints(World spawn, World arena) {
        if (spawn != null) {
            core.setPoints("spawn", List.of(new Location(spawn, 0.5, Y + 1, 0.5, 0f, 0f)));
        }
        if (arena != null) {
            List<Location> entries = new ArrayList<>();
            List<Location> chests = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                double ang = Math.toRadians(i * 45 + 22.5);
                entries.add(new Location(arena, Math.round(Math.cos(ang) * 75) + 0.5, Y + 1, Math.round(Math.sin(ang) * 75) + 0.5,
                        (float) (Math.toDegrees(ang) + 90), 0f));
                chests.add(new Location(arena, Math.round(Math.cos(ang) * 75) + 2, Y + 1, Math.round(Math.sin(ang) * 75), 0, 0));
            }
            for (int[] c : new int[][]{{6, 6}, {-6, 6}, {6, -6}, {-6, -6}, {0, 12}, {0, -12}}) {
                chests.add(new Location(arena, c[0], surface(c[0], c[1]) + 1, c[1]));
            }
            core.setPoints("arena", entries);
            core.setPoints("lootchests", chests);
        }
    }

    // ---------- ksztalt terenu areny ----------
    /** Wysokosc powierzchni centralnej wyspy w danym punkcie. */
    static int surface(int x, int z) {
        double d = Math.sqrt(x * x + z * z);
        double bump = Math.sin(x * 0.18) * Math.cos(z * 0.15) * 2.0 + Math.sin((x + z) * 0.09) * 1.5;
        if (d < 10) bump = Math.max(bump, 0) * 0.3;
        return Y + (int) Math.round(bump);
    }

    // ---------- budowanie ----------
    private void build(CommandSender who, boolean spawnPart, boolean arenaPart) {
        if (building) {
            who.sendMessage("Budowa juz trwa.");
            return;
        }
        World spawn = world(SPAWN_WORLD);
        World arena = world(ARENA_WORLD);
        if (spawn == null || arena == null) {
            who.sendMessage("Nie udalo sie utworzyc swiatow.");
            return;
        }
        building = true;
        Map<World, List<Op>> jobs = new LinkedHashMap<>();
        if (spawnPart) jobs.put(spawn, spawnOps());
        if (arenaPart) jobs.put(arena, arenaOps());

        final Iterator<Map.Entry<World, List<Op>>> worlds = jobs.entrySet().iterator();
        final int perTick = getConfig().getInt("blocks-per-tick", 6000);
        new BukkitRunnable() {
            World cur;
            List<Op> ops;
            int idx;

            @Override
            public void run() {
                if (ops == null || idx >= ops.size()) {
                    if (!worlds.hasNext()) {
                        finish();
                        cancel();
                        return;
                    }
                    Map.Entry<World, List<Op>> e = worlds.next();
                    cur = e.getKey();
                    ops = e.getValue();
                    idx = 0;
                    who.sendMessage("Buduje " + cur.getName() + " (" + ops.size() + " blokow)...");
                }
                int end = Math.min(ops.size(), idx + perTick);
                for (; idx < end; idx++) {
                    Op o = ops.get(idx);
                    cur.getBlockAt(o.x(), o.y(), o.z()).setType(o.m(), false);
                }
            }

            private void finish() {
                building = false;
                getConfig().set("built", true);
                saveConfig();
                if (arenaPart) placeChests(arena);
                registerPoints(spawn, arena);
                who.sendMessage("Mapa gotowa! Spawn: /mapgo spawn, arena: /mapgo arena");
                getLogger().info("Mapa zbudowana.");
            }
        }.runTaskTimer(this, 1L, 1L);
    }

    private void placeChests(World arena) {
        for (Location l : core.points("lootchests")) {
            if (l.getWorld() == arena) arena.getBlockAt(l).setType(Material.CHEST, false);
        }
    }

    private static void disc(List<Op> ops, int cx, int cz, int y, int r, Material m) {
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                if (x * x + z * z <= r * r) ops.add(new Op(cx + x, y, cz + z, m));
            }
        }
    }

    /** Odwrocony stozek pod wyspa (stone + dirt na gorze). */
    private static void cone(List<Op> ops, int cx, int cz, int topY, int r, int depth, Material core, Material skin) {
        for (int d = 0; d < depth; d++) {
            int rr = (int) Math.round(r * (1.0 - (double) d / depth));
            if (rr < 1) rr = 1;
            disc(ops, cx, cz, topY - d, rr, d < 3 ? skin : core);
        }
    }

    private List<Op> spawnOps() {
        List<Op> ops = new ArrayList<>();
        cone(ops, 0, 0, Y - 1, 24, 22, Material.STONE, Material.DIRT);
        disc(ops, 0, 0, Y, 24, Material.STONE_BRICKS);
        disc(ops, 0, 0, Y, 22, Material.POLISHED_ANDESITE);
        disc(ops, 0, 0, Y, 12, Material.QUARTZ_BLOCK);
        disc(ops, 0, 0, Y, 6, Material.GOLD_BLOCK);
        disc(ops, 0, 0, Y, 4, Material.SEA_LANTERN);
        // krawedz-barierka
        for (int a = 0; a < 360; a += 2) {
            int x = (int) Math.round(Math.cos(Math.toRadians(a)) * 24), z = (int) Math.round(Math.sin(Math.toRadians(a)) * 24);
            ops.add(new Op(x, Y + 1, z, Material.STONE_BRICK_WALL));
        }
        // 4 filary swiecace
        for (int[] p : new int[][]{{14, 14}, {-14, 14}, {14, -14}, {-14, -14}}) {
            for (int h = 1; h <= 6; h++) ops.add(new Op(p[0], Y + h, p[1], Material.QUARTZ_PILLAR));
            ops.add(new Op(p[0], Y + 7, p[1], Material.SEA_LANTERN));
        }
        // pad wejscia na arene (polnoc) - EMERALD_BLOCK + oznaczenie
        disc(ops, 0, -18, Y, 3, Material.OBSIDIAN);
        disc(ops, 0, -18, Y, 2, Material.EMERALD_BLOCK);
        for (int h = 1; h <= 5; h++) {
            ops.add(new Op(-4, Y + h, -18, Material.CRYING_OBSIDIAN));
            ops.add(new Op(4, Y + h, -18, Material.CRYING_OBSIDIAN));
        }
        for (int x = -4; x <= 4; x++) ops.add(new Op(x, Y + 6, -18, Material.CRYING_OBSIDIAN));
        // jump pady (slime) na wschodzie i zachodzie, kierunek do srodka
        disc(ops, 18, 0, Y, 1, Material.SLIME_BLOCK);
        disc(ops, -18, 0, Y, 1, Material.SLIME_BLOCK);
        // sklep i kity - male altany (boki poludnie)
        for (int sx : new int[]{-8, 8}) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                ops.add(new Op(sx + dx, Y, 16 + dz, Material.SPRUCE_PLANKS));
            }
            for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
                for (int h = 1; h <= 3; h++) ops.add(new Op(sx + c[0], Y + h, 16 + c[1], Material.STRIPPED_SPRUCE_LOG));
            }
            for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) {
                ops.add(new Op(sx + dx, Y + 4, 16 + dz, Material.DARK_OAK_SLAB));
            }
        }
        return ops;
    }

    private List<Op> arenaOps() {
        List<Op> ops = new ArrayList<>();
        int R = 28;
        // centralna wyspa z falistym terenem
        for (int x = -R; x <= R; x++) {
            for (int z = -R; z <= R; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > R) continue;
                int top = surface(x, z);
                int depth = (int) Math.round((R - d) * 1.1) + 3;
                for (int y = top; y > top - depth; y--) {
                    Material m = y == top ? Material.GRASS_BLOCK : (y > top - 4 ? Material.DIRT : Material.STONE);
                    ops.add(new Op(x, y, z, m));
                }
            }
        }
        // staw
        for (int x = -4; x <= 4; x++) for (int z = 18 - 4; z <= 18 + 4; z++) {
            if (x * x + (z - 18) * (z - 18) <= 16) {
                int top = surface(x, z);
                ops.add(new Op(x, top, z, Material.WATER));
                ops.add(new Op(x, top - 1, z, Material.CLAY));
            }
        }
        // drzewa
        Random r = new Random(1337);
        for (int i = 0; i < 14; i++) {
            double ang = r.nextDouble() * Math.PI * 2, dist = 8 + r.nextDouble() * 16;
            int x = (int) Math.round(Math.cos(ang) * dist), z = (int) Math.round(Math.sin(ang) * dist);
            if (x * x + (z - 18) * (z - 18) < 36) continue;
            tree(ops, x, surface(x, z) + 1, z);
        }
        // centralna wieza
        int ty = surface(0, 0);
        for (int h = 1; h <= 8; h++) {
            for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) ops.add(new Op(c[0], ty + h, c[1], Material.STONE_BRICKS));
        }
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) ops.add(new Op(x, ty + 9, z, Material.STONE_BRICK_SLAB));

        // 8 wysp obwodowych + mosty
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45 + 22.5);
            int cx = (int) Math.round(Math.cos(ang) * 75), cz = (int) Math.round(Math.sin(ang) * 75);
            cone(ops, cx, cz, Y - 1, 9, 14, Material.STONE, Material.DIRT);
            disc(ops, cx, cz, Y, 9, Material.GRASS_BLOCK);
            tree(ops, cx - 4, Y + 1, cz - 4);
            // most z desek od krawedzi centralnej wyspy do tej wyspy
            for (int s = R - 2; s <= 66; s++) {
                int bx = (int) Math.round(Math.cos(ang) * s), bz = (int) Math.round(Math.sin(ang) * s);
                for (int w = -1; w <= 1; w++) {
                    int wx = bx + (int) Math.round(-Math.sin(ang) * w), wz = bz + (int) Math.round(Math.cos(ang) * w);
                    if (Math.sqrt(wx * wx + wz * wz) <= R && wx * wx + wz * wz < R * R) continue;
                    ops.add(new Op(wx, Y, wz, Material.OAK_PLANKS));
                }
            }
        }
        return ops;
    }

    private void tree(List<Op> ops, int x, int y, int z) {
        for (int h = 0; h < 5; h++) ops.add(new Op(x, y + h, z, Material.OAK_LOG));
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 3; dy <= 5; dy++) {
            if (Math.abs(dx) + Math.abs(dz) + (dy - 3) > 3) continue;
            if (dx == 0 && dz == 0 && dy < 5) continue;
            ops.add(new Op(x + dx, y + dy, z + dz, Material.OAK_LEAVES));
        }
    }

    // ---------- komendy ----------
    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        if (cmd.getName().equalsIgnoreCase("mapbuild")) {
            if (!s.hasPermission("minestar.admin")) { s.sendMessage("Brak uprawnien."); return true; }
            String what = a.length > 0 ? a[0].toLowerCase() : "all";
            switch (what) {
                case "spawn" -> build(s, true, false);
                case "arena" -> build(s, false, true);
                case "all" -> build(s, true, true);
                default -> { return false; }
            }
            return true;
        }
        if (!(s instanceof Player p)) { s.sendMessage("Tylko dla graczy."); return true; }
        if (!p.hasPermission("minestar.admin")) { s.sendMessage("Brak uprawnien."); return true; }
        if (a.length < 1) return false;
        Location l = a[0].equalsIgnoreCase("arena") ? core.firstPoint("arena") : core.firstPoint("spawn");
        if (l == null) { s.sendMessage("Mapa nie jest zbudowana."); return true; }
        p.teleportAsync(l);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] a) {
        if (a.length != 1) return List.of();
        List<String> opts = cmd.getName().equalsIgnoreCase("mapbuild") ? List.of("spawn", "arena", "all") : List.of("spawn", "arena");
        List<String> out = new ArrayList<>();
        for (String o : opts) if (o.startsWith(a[0].toLowerCase())) out.add(o);
        return out;
    }
}
