package pl.minestar.essentials;

import org.bukkit.Location;

import java.util.*;

/**
 * Stan w pamieci (reset po restarcie).
 * Autor: n_2_
 */
public final class PlayerState {
    public final Set<UUID> god = new HashSet<>();
    public final Set<UUID> vanish = new HashSet<>();
    public final Map<UUID, UUID> reply = new HashMap<>();
    public final Map<UUID, Location> back = new HashMap<>();
}
