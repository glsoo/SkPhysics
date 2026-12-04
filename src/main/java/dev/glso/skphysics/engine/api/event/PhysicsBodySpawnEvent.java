package dev.glso.skphysics.engine.api.event;

import dev.glso.skphysics.engine.api.PhysicsBody;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public class PhysicsBodySpawnEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final PhysicsBody body;

    public PhysicsBodySpawnEvent(PhysicsBody body) {
        this.body = body;
    }

    public PhysicsBody getBody() {
        return body;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
