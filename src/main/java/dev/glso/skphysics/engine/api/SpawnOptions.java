package dev.glso.skphysics.engine.api;

import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

import java.util.Objects;

public final class SpawnOptions {
    private final Location location;
    private final BlockData block;

    private Vector velocity;
    private Vector angularVelocity;
    private Double mass;
    private Double restitution;
    private Double friction;

    private SpawnOptions(Location location, BlockData block) {
        this.location = Objects.requireNonNull(location, "location").clone();
        this.block = Objects.requireNonNull(block, "block").clone();
        if (this.location.getWorld() == null) {
            throw new IllegalArgumentException("location must have a world");
        }
    }

    public static SpawnOptions of(Location location, BlockData block) {
        return new SpawnOptions(location, block);
    }

    public SpawnOptions velocity(Vector velocity) {
        this.velocity = velocity == null ? null : velocity.clone();
        return this;
    }

    public SpawnOptions angularVelocity(Vector angularVelocity) {
        this.angularVelocity = angularVelocity == null ? null : angularVelocity.clone();
        return this;
    }

    public SpawnOptions mass(double mass) {
        if (mass <= 0) {
            throw new IllegalArgumentException("mass must be positive");
        }
        this.mass = mass;
        return this;
    }

    public SpawnOptions restitution(double restitution) {
        this.restitution = restitution;
        return this;
    }

    public SpawnOptions friction(double friction) {
        this.friction = friction;
        return this;
    }

    public Location getLocation() { return location.clone(); }
    public BlockData getBlock() { return block.clone(); }
    public Vector getVelocity() { return velocity == null ? null : velocity.clone(); }
    public Vector getAngularVelocity() { return angularVelocity == null ? null : angularVelocity.clone(); }

    public Double getMass() { return mass; }
    public Double getRestitution() { return restitution; }
    public Double getFriction() { return friction; }
}
