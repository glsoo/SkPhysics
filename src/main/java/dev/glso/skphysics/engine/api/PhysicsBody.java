package dev.glso.skphysics.engine.api;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Vector;

import java.util.UUID;

public interface PhysicsBody {
    UUID id();

    World world();

    BlockData block();

    BlockDisplay display();

    Location location();

    Vector velocity();

    void setVelocity(Vector velocity);

    Vector angularVelocity();

    void setAngularVelocity(Vector angularVelocity);

    double mass();

    void applyImpulse(Vector impulse);

    void applyImpulse(Vector impulse, Vector relativePosition);

    void applyForce(Vector force);

    void applyTorque(Vector torque);

    void wake();

    boolean isRemoved();

    void remove();
}
