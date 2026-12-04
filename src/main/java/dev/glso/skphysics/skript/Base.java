package dev.glso.skphysics.skript;

import dev.glso.skphysics.SkPhysics;
import dev.glso.skphysics.engine.Physics;
import dev.glso.skphysics.engine.PhysicsManager;
import dev.glso.skphysics.engine.Ragdolls;
import dev.glso.skphysics.format.Format;

public abstract class Base {
    public static SkPhysics plugin() {
        return SkPhysics.get();
    }

    public static PhysicsManager engine() {
        return plugin().engine();
    }

    public static Physics bridge() {
        return plugin().bridge();
    }

    public static Ragdolls ragdolls() {
        return plugin().ragdolls();
    }

    public static Format format() {
        return plugin().format();
    }
}
