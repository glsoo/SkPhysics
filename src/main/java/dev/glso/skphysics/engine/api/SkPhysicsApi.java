package dev.glso.skphysics.engine.api;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface SkPhysicsApi {
    PhysicsBody spawn(SpawnOptions options);

    default PhysicsBody spawn(Location location, BlockData block) {
        return spawn(SpawnOptions.of(location, block));
    }

    Collection<PhysicsBody> bodies();

    Optional<PhysicsBody> body(UUID id);

    Optional<PhysicsBody> nearest(Location origin, double range);

    int count();

    int capacity();

    default boolean atCapacity() {
        int cap = capacity();
        return cap > 0 && count() >= cap;
    }

    boolean isRunning();

    void setRunning(boolean running);

    boolean isPlayerPush();

    void setPlayerPush(boolean on);

    boolean isPlayerWalk();

    void setPlayerWalk(boolean on);

    void clear();

    PhysicsConfig config();
}
