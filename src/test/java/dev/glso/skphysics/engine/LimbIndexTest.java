package dev.glso.skphysics.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LimbIndexTest {

    @Test
    void aliases() {
        assertEquals(0, Ragdolls.limbIndex("torso"));
        assertEquals(0, Ragdolls.limbIndex("Chest"));
        assertEquals(1, Ragdolls.limbIndex("skull"));
        assertEquals(2, Ragdolls.limbIndex("left_arm"));
        assertEquals(3, Ragdolls.limbIndex("rarm"));
        assertEquals(5, Ragdolls.limbIndex("right leg"));
        assertEquals(-1, Ragdolls.limbIndex("tail"));
        assertEquals(-1, Ragdolls.limbIndex(null));
    }
}
