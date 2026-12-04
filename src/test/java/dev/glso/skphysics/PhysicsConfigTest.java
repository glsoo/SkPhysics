package dev.glso.skphysics;

import dev.glso.skphysics.engine.api.PhysicsConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhysicsConfigTest {

    @Test
    void defaults() {
        PhysicsConfig config = new PhysicsConfig();

        assertEquals(0.0f, config.getGravityX(), 0.0001f);
        assertEquals(-9.81f, config.getGravityY(), 0.0001f);
        assertEquals(0.0f, config.getGravityZ(), 0.0001f);
        assertEquals(3, config.getTerrainRadius());
        assertEquals(4, config.getSubSteps());
        assertEquals(60, config.getMaxBodies());
    }

    @Test
    void normalizeClamps() {
        PhysicsConfig config = new PhysicsConfig()
                .gravity(0.0f, -20.0f, 0.0f)
                .terrainRadius(0)
                .subSteps(0)
                .maxBodies(-5);

        PhysicsConfig normalized = config.normalize();

        assertEquals(0.0f, normalized.getGravityX(), 0.0001f);
        assertEquals(-20.0f, normalized.getGravityY(), 0.0001f);
        assertEquals(0.0f, normalized.getGravityZ(), 0.0001f);
        assertTrue(normalized.getTerrainRadius() >= 1);
        assertTrue(normalized.getSubSteps() >= 1);
        // maxBodies uses 0 as the canonical "unlimited"; negatives collapse to it.
        assertEquals(0, normalized.getMaxBodies());
    }

    @Test
    void zeroIsUnlimited() {
        PhysicsConfig normalized = new PhysicsConfig().maxBodies(0).normalize();
        assertEquals(0, normalized.getMaxBodies());
    }
}
