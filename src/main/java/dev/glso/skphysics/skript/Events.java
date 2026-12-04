package dev.glso.skphysics.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.util.SimpleEvent;
import ch.njol.skript.registrations.EventValues;
import dev.glso.skphysics.engine.api.PhysicsBody;
import dev.glso.skphysics.engine.api.event.PhysicsBodyRemoveEvent;
import dev.glso.skphysics.engine.api.event.PhysicsBodySpawnEvent;

public final class Events {
    private Events() {
    }

    public static void register() {
        Skript.registerEvent("Physics Body Spawn", SimpleEvent.class, PhysicsBodySpawnEvent.class,
                "physics body spawn[ed]", "physics (block|body) spawn");
        Skript.registerEvent("Physics Body Remove", SimpleEvent.class, PhysicsBodyRemoveEvent.class,
                "physics body remove[d]", "physics (block|body) (remove|despawn)");
        EventValues.registerEventValue(PhysicsBodySpawnEvent.class, PhysicsBody.class,
                PhysicsBodySpawnEvent::getBody, EventValues.TIME_NOW);
        EventValues.registerEventValue(PhysicsBodyRemoveEvent.class, PhysicsBody.class,
                PhysicsBodyRemoveEvent::getBody, EventValues.TIME_NOW);
    }
}
