package dev.glso.skphysics;

import ch.njol.skript.Skript;
import ch.njol.skript.SkriptAddon;
import dev.glso.skphysics.engine.EnginePlugin;
import dev.glso.skphysics.engine.Physics;
import dev.glso.skphysics.engine.Ragdolls;
import dev.glso.skphysics.skript.SkriptLayer;

public final class SkPhysics extends EnginePlugin {
    private static SkPhysics instance;

    private Physics physics;
    private Ragdolls ragdolls;
    private SkriptAddon addon;

    public static SkPhysics get() {
        return instance;
    }

    @Override
    public void onEnable() {
        super.onEnable();
        if (!isEnabled()) return;

        instance = this;
        physics = new Physics(engine());
        ragdolls = new Ragdolls(this, engine());

        if (getServer().getPluginManager().getPlugin("Skript") == null) {
            getLogger().warning("Skript isn't here, so the syntax stayed home. "
                    + "The /skp command and the Java API still work.");
            return;
        }
        addon = Skript.registerAddon(this);
        SkriptLayer.register(this);
        getLogger().info("Skript syntax registered.");
    }

    @Override
    public void onDisable() {
        if (format() != null) format().dumpHarvested();
        super.onDisable();
    }

    public Physics bridge() {
        return physics;
    }

    public Ragdolls ragdolls() {
        return ragdolls;
    }

    public SkriptAddon addon() {
        return addon;
    }
}
