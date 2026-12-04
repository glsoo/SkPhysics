package dev.glso.skphysics.format;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FormatSlugTest {

    @Test
    void slugStrips() {
        assertEquals("spawned-40-bodies", Format.slug("§aSpawned §f40§a bodies"));
        assertEquals("engine-stopped", Format.slug("<red>Engine stopped</red>"));
    }

    @Test
    void slugLength() {
        String slug = Format.slug("x".repeat(60) + " tail");
        assertTrue(slug.length() <= 48);
        assertTrue(!slug.startsWith("-") && !slug.endsWith("-"));
    }
}
