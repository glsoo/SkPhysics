package dev.glso.skphysics.engine;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SkinVoxelsTest {
    @Test
    void torsoFaces() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int u = 0; u < 64; u++) for (int v = 0; v < 64; v++) img.setRGB(u, v, 0xFF2D2F8F); // blue everywhere
        for (int u = 0; u < 64; u++) for (int v = 32; v < 48; v++) img.setRGB(u, v, 0); // empty jacket layer
        // torso front face (20..28, 20..32): red; top-left 2x2 of it (player's right shoulder) yellow
        for (int u = 20; u < 28; u++) for (int v = 20; v < 32; v++) img.setRGB(u, v, 0xFF8E2121);
        for (int u = 20; u < 22; u++) for (int v = 20; v < 22; v++) img.setRGB(u, v, 0xFFF1AF15);
        Material[][][] g = SkinVoxels.voxelize(new SkinVoxels.Skin(img, false, false, "t"), SkinVoxels.Limb.TORSO);
        assertEquals(4, g.length);
        assertEquals(Material.RED_CONCRETE, g[2][2][1]);
        assertEquals(Material.YELLOW_CONCRETE, g[0][5][1]);   // x=0 is the player's right, y=5 the top
        assertEquals(Material.BLUE_CONCRETE, g[0][5][0]);     // back face untouched

        Material[][][] f = SkinVoxels.voxelize(new SkinVoxels.Skin(img, false, true, "t"), SkinVoxels.Limb.TORSO);
        assertEquals(8, f.length);
        assertEquals(Material.YELLOW_CONCRETE, f[0][11][3]);  // 1px: front top-right pixel
        assertEquals(Material.RED_CONCRETE, f[2][11][3]);
        assertEquals(Material.BLUE_CONCRETE, f[0][11][0]);
        assertEquals(null, f[3][5][1]);                       // hollow inside

        // heads mode: segment 0 = rows 0..8 of the limb, head front at (8..16, 8..16)
        BufferedImage h0 = SkinHeads.headTexture(new SkinVoxels.Skin(img, false, false, "t"), SkinVoxels.Limb.TORSO, 0, 8);
        assertEquals(0xFFF1AF15, h0.getRGB(8, 8));    // top-left texel = yellow shoulder
        assertEquals(0xFF8E2121, h0.getRGB(15, 15));
        assertEquals(0xFF2D2F8F, h0.getRGB(24, 8));   // back face
        assertEquals(0, h0.getRGB(40, 8) >>> 24);     // hat layer left transparent
        BufferedImage h1 = SkinHeads.headTexture(new SkinVoxels.Skin(img, false, false, "t"), SkinVoxels.Limb.TORSO, 8, 4);
        assertEquals(0xFF8E2121, h1.getRGB(8, 8));    // lower segment starts below the yellow
    }
}
