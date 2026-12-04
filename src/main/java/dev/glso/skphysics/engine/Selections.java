package dev.glso.skphysics.engine;

import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class Selections {
    public record Region(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        public long volume() {
            return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        }
    }

    private static final class Corners {
        World world;
        int[] c1;
        int[] c2;
    }

    private final Map<UUID, Corners> byPlayer = new HashMap<>();

    public int[] setCorner1(UUID player, Block block) {
        Corners c = forWorld(player, block.getWorld());
        c.c1 = new int[]{block.getX(), block.getY(), block.getZ()};
        return c.c1;
    }

    public int[] setCorner2(UUID player, Block block) {
        Corners c = forWorld(player, block.getWorld());
        c.c2 = new int[]{block.getX(), block.getY(), block.getZ()};
        return c.c2;
    }

    public Optional<Region> region(UUID player) {
        Corners c = byPlayer.get(player);
        if (c == null || c.world == null || c.c1 == null || c.c2 == null) return Optional.empty();
        return Optional.of(new Region(c.world,
                Math.min(c.c1[0], c.c2[0]), Math.min(c.c1[1], c.c2[1]), Math.min(c.c1[2], c.c2[2]),
                Math.max(c.c1[0], c.c2[0]), Math.max(c.c1[1], c.c2[1]), Math.max(c.c1[2], c.c2[2])));
    }

    public void clear(UUID player) {
        byPlayer.remove(player);
    }

    private Corners forWorld(UUID player, World world) {
        Corners c = byPlayer.computeIfAbsent(player, k -> new Corners());
        if (c.world != null && !c.world.equals(world)) {
            c.c1 = null;
            c.c2 = null;
        }
        c.world = world;
        return c;
    }
}
