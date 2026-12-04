package dev.glso.skphysics.engine.api;

public final class PhysicsConfig {
    private float gravityX = 0.0f;
    private float gravityY = -9.81f;
    private float gravityZ = 0.0f;

    private int terrainRadius = 3;
    private int subSteps = 4;
    private int maxBodies = 60;

    private float restitution = 0.2f;
    private float friction = 0.8f;

    private boolean playerPush = false;
    private boolean playerWalk = false;

    private float waterDensity = 3.0f;

    private boolean airPockets = true;

    private float liftForce = 12.0f;

    public PhysicsConfig() {
    }

    public PhysicsConfig gravity(float x, float y, float z) {
        this.gravityX = x;
        this.gravityY = y;
        this.gravityZ = z;
        return this;
    }

    public PhysicsConfig terrainRadius(int terrainRadius) {
        this.terrainRadius = terrainRadius;
        return this;
    }

    public PhysicsConfig subSteps(int subSteps) {
        this.subSteps = subSteps;
        return this;
    }

    public PhysicsConfig maxBodies(int maxBodies) {
        this.maxBodies = maxBodies;
        return this;
    }

    public PhysicsConfig restitution(float restitution) {
        this.restitution = restitution;
        return this;
    }

    public PhysicsConfig friction(float friction) {
        this.friction = friction;
        return this;
    }

    public PhysicsConfig playerPush(boolean playerPush) {
        this.playerPush = playerPush;
        return this;
    }

    public PhysicsConfig playerWalk(boolean playerWalk) {
        this.playerWalk = playerWalk;
        return this;
    }

    public PhysicsConfig waterDensity(float waterDensity) {
        this.waterDensity = waterDensity;
        return this;
    }

    public PhysicsConfig airPockets(boolean airPockets) {
        this.airPockets = airPockets;
        return this;
    }

    public PhysicsConfig liftForce(float liftForce) {
        this.liftForce = liftForce;
        return this;
    }

    public float getGravityX() { return gravityX; }
    public float getGravityY() { return gravityY; }
    public float getGravityZ() { return gravityZ; }
    public int getTerrainRadius() { return terrainRadius; }
    public int getSubSteps() { return subSteps; }

    public int getMaxBodies() { return maxBodies; }
    public float getRestitution() { return restitution; }
    public float getFriction() { return friction; }
    public boolean isPlayerPush() { return playerPush; }
    public boolean isPlayerWalk() { return playerWalk; }
    public float getWaterDensity() { return waterDensity; }
    public boolean isAirPockets() { return airPockets; }
    public float getLiftForce() { return liftForce; }

    public PhysicsConfig copy() {
        return new PhysicsConfig()
                .gravity(gravityX, gravityY, gravityZ)
                .terrainRadius(terrainRadius)
                .subSteps(subSteps)
                .maxBodies(maxBodies)
                .restitution(restitution)
                .friction(friction)
                .playerPush(playerPush)
                .playerWalk(playerWalk)
                .waterDensity(waterDensity)
                .airPockets(airPockets)
                .liftForce(liftForce);
    }

    public PhysicsConfig normalize() {
        return new PhysicsConfig()
                .gravity(gravityX, gravityY, gravityZ)
                .terrainRadius(Math.max(1, terrainRadius))
                .subSteps(Math.max(1, subSteps))
                .maxBodies(Math.max(0, maxBodies))
                .restitution(clamp(restitution, 0.0f, 1.0f))
                .friction(Math.max(0.0f, friction))
                .playerPush(playerPush)
                .playerWalk(playerWalk)
                .waterDensity(Math.max(0.0f, waterDensity))
                .airPockets(airPockets)
                .liftForce(Math.max(0.0f, liftForce));
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
