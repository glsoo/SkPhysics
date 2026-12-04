package dev.glso.skphysics.engine;

import dev.glso.skphysics.engine.api.PhysicsBody;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.util.Vector;

import java.io.File;
import java.util.List;
import java.util.function.Consumer;

public final class Ragdolls {
    public enum Look { HEADS, VOXELS, BLOCKS }

    public static final String[] LIMBS = {"torso", "head", "left arm", "right arm", "left leg", "right leg"};

    private final EnginePlugin plugin;
    private final PhysicsManager engine;
    private volatile List<PhysicsBody> last = List.of();

    public Ragdolls(EnginePlugin plugin, PhysicsManager engine) {
        this.plugin = plugin;
        this.engine = engine;
    }

    public static int limbIndex(String name) {
        String n = name == null ? "" : name.trim().toLowerCase().replace('_', ' ');
        for (int i = 0; i < LIMBS.length; i++) if (LIMBS[i].equals(n)) return i;
        return switch (n) {
            case "body", "chest" -> 0;
            case "skull" -> 1;
            case "larm" -> 2;
            case "rarm" -> 3;
            case "lleg" -> 4;
            case "rleg" -> 5;
            default -> -1;
        };
    }

    public String mineskinKey() {
        return plugin.getConfig().getString("ragdoll.mineskin-key", "").trim();
    }

    public void setMineskinKey(String key) {
        plugin.getConfig().set("ragdoll.mineskin-key", key == null ? "" : key.trim());
        plugin.saveConfig();
    }

    public boolean hasMineskinKey() {
        return !mineskinKey().isEmpty();
    }

    public List<PhysicsBody> lastSpawned() {
        return last;
    }

    public Look defaultLook() {
        String want = plugin.getConfig().getString("ragdoll.default-look", "auto").trim().toLowerCase();
        return switch (want) {
            case "heads" -> Look.HEADS;
            case "voxels" -> Look.VOXELS;
            case "blocks" -> Look.BLOCKS;
            default -> hasMineskinKey() ? Look.HEADS : Look.BLOCKS;
        };
    }

    public void spawn(OfflinePlayer skinOf, Location feet, Vector velocity, Look look,
                      Consumer<List<PhysicsBody>> done) {
        Look mode = look == null ? defaultLook() : look;
        if (mode == Look.HEADS && !hasMineskinKey()) mode = Look.BLOCKS;
        if (mode == Look.BLOCKS || skinOf == null) {
            finish(engine.spawnRagdoll(skinOf, feet, velocity, null, null), done);
            return;
        }
        Look resolved = mode;
        File cache = new File(plugin.getDataFolder(), "skins");
        var profile = skinOf.getPlayerProfile();
        String key = mineskinKey();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            SkinVoxels.Skin skin = SkinVoxels.download(profile, resolved == Look.VOXELS, cache);
            List<String> heads = null;
            if (skin != null && resolved == Look.HEADS) {
                try {
                    heads = SkinHeads.heads(skin, key, cache);
                } catch (Exception e) {
                    plugin.getLogger().warning("Couldn't build MineSkin heads for "
                            + skinOf.getName() + ": " + e.getMessage());
                }
            }
            List<String> h = heads;
            Bukkit.getScheduler().runTask(plugin, () ->
                    finish(engine.spawnRagdoll(skinOf, feet, velocity, skin, h), done));
        });
    }

    private void finish(List<PhysicsBody> parts, Consumer<List<PhysicsBody>> done) {
        last = parts == null ? List.of() : parts;
        engine.setRunning(true);
        if (done != null) done.accept(last);
    }
}
