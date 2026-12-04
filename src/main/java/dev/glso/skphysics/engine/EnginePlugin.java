package dev.glso.skphysics.engine;

import dev.glso.skphysics.format.Format;
import dev.glso.skphysics.engine.api.PhysicsConfig;
import dev.glso.skphysics.engine.api.SkPhysicsApi;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;

public class EnginePlugin extends JavaPlugin {
    private PhysicsManager physics;
    private Format format;

    private static final String NATIVE_NAME = "Linux64ReleaseSp_libbulletjme.so";

    @Override
    public void onEnable() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        saveDefaultConfig();
        fillMissingConfig();
        this.format = new Format(this);

        if (!loadNative()) {
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        PhysicsConfig config = loadConfig();
        Materials materials = loadMaterials();
        this.physics = new PhysicsManager(this, config, materials);

        getServer().getServicesManager().register(
                SkPhysicsApi.class, physics, this, ServicePriority.Normal);

        Selections selections = new Selections();
        PhysicsCommand handler = new PhysicsCommand(this, physics, selections);
        getCommand("skp").setExecutor(handler);
        getCommand("skp").setTabCompleter(handler);

        getServer().getPluginManager().registerEvents(
                new PhysicsListener(this, physics, selections), this);

        getServer().getScheduler().runTaskTimer(this, physics::tick, 1L, 1L);

        getLogger().info("Physics engine online; API registered.");
    }

    @Override
    public void onDisable() {
        if (physics != null) {
            getServer().getServicesManager().unregister(SkPhysicsApi.class, physics);
            physics.shutdown();
        }
    }

    private boolean loadNative() {
        File canonical = new File(getDataFolder(), NATIVE_NAME);
        if (!canonical.exists()) {
            getLogger().severe("Bullet native not found at: " + canonical.getAbsolutePath());
            getLogger().severe("Download the Linux64 native from "
                    + "https://github.com/stephengold/Libbulletjme/releases, place it there, "
                    + "then restart.");
            return false;
        }

        File cacheDir = new File(getDataFolder(), ".natives");
        cacheDir.mkdirs();
        cleanNativeCache(cacheDir);

        File unique = new File(cacheDir, "bullet-" + System.nanoTime() + ".so");
        try {
            Files.copy(canonical.toPath(), unique.toPath(), StandardCopyOption.REPLACE_EXISTING);
            unique.deleteOnExit();
            System.load(unique.getAbsolutePath());
            return true;
        } catch (Throwable t) {
            getLogger().severe("Failed to load Bullet native: " + t);
            return false;
        }
    }

    private void cleanNativeCache(File cacheDir) {
        File[] stale = cacheDir.listFiles((dir, name) -> name.endsWith(".so"));
        if (stale == null) return;
        for (File f : stale) {
            f.delete();
        }
    }

    private PhysicsConfig loadConfig() {
        FileConfiguration cfg = getConfig();
        return new PhysicsConfig()
                .gravity(
                        (float) cfg.getDouble("physics.gravity-x", 0.0),
                        (float) cfg.getDouble("physics.gravity", -9.81),
                        (float) cfg.getDouble("physics.gravity-z", 0.0))
                .terrainRadius(cfg.getInt("physics.terrain-radius", 3))
                .subSteps(cfg.getInt("physics.sub-steps", 4))
                .maxBodies(cfg.getInt("physics.max-bodies", 0))
                .restitution((float) cfg.getDouble("physics.restitution", 0.2))
                .friction((float) cfg.getDouble("physics.friction", 0.8))
                .playerPush(cfg.getBoolean("physics.player-push", false))
                .playerWalk(cfg.getBoolean("physics.player-walk", false))
                .waterDensity((float) cfg.getDouble("physics.water-density", 3.0))
                .airPockets(cfg.getBoolean("physics.air-pockets", true))
                .liftForce((float) cfg.getDouble("physics.lift-force", 12.0))
                .normalize();
    }

    private void fillMissingConfig() {
        try (var in = getResource("config.yml")) {
            if (in == null) return;
            var defaults = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(
                    new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            FileConfiguration cfg = getConfig();

            boolean missing = false;
            for (String key : defaults.getKeys(true)) {
                if (!cfg.contains(key)) { missing = true; break; }
            }
            if (!missing) return;

            for (String key : cfg.getKeys(true)) {
                if (!cfg.isConfigurationSection(key)) defaults.set(key, cfg.get(key));
            }
            defaults.save(new File(getDataFolder(), "config.yml"));
            reloadConfig();
            getLogger().info("Wrote a complete config.yml (added missing options).");
        } catch (Exception e) {
            getLogger().warning("Could not update config.yml: " + e);
        }
    }

    private Materials loadMaterials() {
        FileConfiguration cfg = getConfig();

        List<String> slippery = cfg.contains("physics.slippery")
                ? cfg.getStringList("physics.slippery")
                : List.of("ICE", "PACKED_ICE", "BLUE_ICE", "FROSTED_ICE");
        List<String> bouncy = cfg.contains("physics.bouncy")
                ? cfg.getStringList("physics.bouncy")
                : List.of("SLIME_BLOCK");
        List<String> sticky = cfg.contains("physics.sticky")
                ? cfg.getStringList("physics.sticky")
                : List.of("HONEY_BLOCK", "SOUL_SAND");
        List<String> lift = cfg.contains("physics.lift")
                ? cfg.getStringList("physics.lift")
                : List.of("GLOWSTONE", "SEA_LANTERN", "SHROOMLIGHT");
        return new Materials(this, slippery, bouncy, sticky, lift,
                (float) cfg.getDouble("physics.slippery-friction", 0.05),
                (float) cfg.getDouble("physics.sticky-friction", 1.4),
                (float) cfg.getDouble("physics.bouncy-restitution", 0.9));
    }

    public void reloadAll() {
        reloadConfig();
        fillMissingConfig();
        format.reload();
        physics.reload(loadConfig(), loadMaterials());
    }

    public void applyConfigInMemory() {
        physics.reload(loadConfig(), loadMaterials());
    }

    public Format format() { return format; }

    public SkPhysicsApi physics() {
        return physics;
    }

    public PhysicsManager engine() {
        return physics;
    }
}
