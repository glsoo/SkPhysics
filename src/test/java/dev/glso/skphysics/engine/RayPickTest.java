package dev.glso.skphysics.engine;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RayPickTest {
    private static final float HALF = 0.5f;

    @Test
    void rayBoxMatches() {
        Vector3f[] origins = {
                new Vector3f(0, 0, -6),
                new Vector3f(3.2f, 1.1f, -4),
                new Vector3f(-2, -2, -2),
                new Vector3f(0.1f, 0.1f, 0.1f)
        };
        Vector3f[] dirs = {
                new Vector3f(0, 0, 1),
                new Vector3f(-0.4f, -0.1f, 1).normalize(),
                new Vector3f(1, 1, 1).normalize(),
                new Vector3f(0, -1, 0)
        };
        Vector3f[] boxes = {
                new Vector3f(0, 0, 0),
                new Vector3f(2, 0, 0),
                new Vector3f(0, 3, 1),
                new Vector3f(-1, -1, -1)
        };
        for (Vector3f o : origins)
            for (Vector3f d : dirs)
                for (Vector3f c : boxes) {
                    double want = PhysicsManager.rayBox(o, d, c, HALF)[0];
                    double got = PhysicsManager.rayBoxT(o, d, c, HALF);
                    assertEquals(want, got, 1e-9, "ray " + o + " -> " + d + " box " + c);
                }
    }

    @Test
    void boundKeepsHits() {
        Vector3f origin = new Vector3f(0, 0, -10);
        Vector3f dir = new Vector3f(0, 0, 1);
        Vector3f near = new Vector3f(0, 0, 0);
        Vector3f far = new Vector3f(0, 40, 0);

        assertTrue(PhysicsManager.nearRay(origin, dir, 0.87f, 32));
        assertFalse(PhysicsManager.nearRay(origin, dir, 0.87f, 5));
        assertTrue(PhysicsManager.rayBoxT(origin, dir, near, HALF) >= 0);
        assertTrue(PhysicsManager.rayBoxT(origin, dir, far, HALF) < 0);
    }

    @Test
    void boundCoversOffset() {
        Vector3f origin = new Vector3f(4.4f, 0, -10);
        Vector3f dir = new Vector3f(0, 0, 1);
        Vector3f part = new Vector3f(4, 0, 0);
        float radius = part.length() + 0.87f;

        assertTrue(PhysicsManager.rayBoxT(origin, dir, part, HALF) >= 0);
        assertTrue(PhysicsManager.nearRay(origin, dir, radius, 32));
    }
}
