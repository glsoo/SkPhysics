package dev.glso.skphysics.skript;

import dev.glso.skphysics.SkPhysics;

public final class SkriptLayer {
    private SkriptLayer() {
    }

    public static void register(SkPhysics plugin) {
        Types.register();
        Effects.register();
        Expressions.register();
        Conditions.register();
        Events.register();
        plugin.getLogger().info("Skript syntax is in: effects, expressions, conditions and events are all live.");
    }
}
