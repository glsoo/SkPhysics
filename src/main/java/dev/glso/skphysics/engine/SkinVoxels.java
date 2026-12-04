package dev.glso.skphysics.engine;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.bukkit.Material;
import org.bukkit.profile.PlayerTextures;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.net.URL;
import java.net.URLConnection;

final class SkinVoxels {
    static final float VOXEL = 0.125f;

    record Skin(BufferedImage img, boolean slim, boolean full, String id) {}

    enum Limb {
        TORSO(16, 16, 16, 32, 8),
        RIGHT_ARM(40, 16, 40, 32, 4),
        LEFT_ARM(32, 48, 48, 48, 4),
        RIGHT_LEG(0, 16, 0, 32, 4),
        LEFT_LEG(16, 48, 0, 48, 4);

        final int u, v, ou, ov, w;
        Limb(int u, int v, int ou, int ov, int w) { this.u = u; this.v = v; this.ou = ou; this.ov = ov; this.w = w; }

        int nx() { return w / 2; }
    }

    static final int NY = 6, NZ = 2, H = 12, D = 4;

    static Skin download(PlayerProfile profile, boolean full, File cacheDir) {
        try {
            if (!profile.hasTextures()) profile.complete(true);
            PlayerTextures t = profile.getTextures();
            URL url = t.getSkin();
            if (url == null || !url.getHost().endsWith(".minecraft.net")) return null;
            String id = url.getPath().substring(url.getPath().lastIndexOf('/') + 1);
            if (!id.matches("[0-9a-fA-F]{1,128}")) return null;
            File cached = new File(cacheDir, id + ".png");
            byte[] png;
            if (cached.isFile()) {
                png = Files.readAllBytes(cached.toPath());
            } else {
                URLConnection c = url.openConnection();
                c.setConnectTimeout(5000);
                c.setReadTimeout(5000);
                try (InputStream in = c.getInputStream()) { png = in.readNBytes(1 << 20); }
            }
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
            if (img == null || img.getWidth() != 64 || (img.getHeight() != 64 && img.getHeight() != 32)) return null;
            if (!cached.isFile()) { cacheDir.mkdirs(); Files.write(cached.toPath(), png); }
            return new Skin(img, t.getSkinModel() == PlayerTextures.SkinModel.SLIM, full, id);
        } catch (Exception e) {
            return null;
        }
    }

    static Limb source(Skin skin, Limb limb) {
        if (skin.img().getHeight() != 32) return limb;
        if (limb == Limb.LEFT_ARM) return Limb.RIGHT_ARM;
        if (limb == Limb.LEFT_LEG) return Limb.RIGHT_LEG;
        return limb;
    }

    static int width(Skin skin, Limb limb) {
        return (limb == Limb.RIGHT_ARM || limb == Limb.LEFT_ARM) && skin.slim() ? 3 : limb.w;
    }

    static Material[][][] voxelize(Skin skin, Limb limb) {
        BufferedImage img = skin.img();
        boolean legacy = img.getHeight() == 32;
        Limb src = source(skin, limb);
        int w = width(skin, limb);
        if (skin.full()) return full(img, src, !legacy, w);
        int nx = limb.nx();
        Material[][][] out = new Material[nx][NY][NZ];
        for (int i = 0; i < nx; i++) {
            int a = i * w / nx, b = Math.max(a + 1, (i + 1) * w / nx);
            for (int j = 0; j < NY; j++) {
                int row = (NY - 1 - j) * 2;

                out[i][j][1] = nearest(avg(img, src, !legacy, D + a, D + b, D + row, D + row + 2));
                int ba = w - b, bb = w - a;
                out[i][j][0] = nearest(avg(img, src, !legacy, 2 * D + w + ba, 2 * D + w + bb, D + row, D + row + 2));
            }
        }
        return out;
    }

    private static Material[][][] full(BufferedImage img, Limb l, boolean overlay, int w) {
        Material[][][] out = new Material[w][H][D];
        for (int i = 0; i < w; i++)
            for (int j = 0; j < H; j++)
                for (int k = 0; k < D; k++) {
                    int row = D + H - 1 - j, u, v;
                    if (k == D - 1)      { u = D + i;                 v = row; }
                    else if (k == 0)     { u = 2 * D + w + (w - 1 - i); v = row; }
                    else if (i == 0)     { u = k;                     v = row; }
                    else if (i == w - 1) { u = D + w + (D - 1 - k);   v = row; }
                    else if (j == H - 1) { u = D + i;                 v = k; }
                    else if (j == 0)     { u = D + w + i;             v = D - 1 - k; }
                    else continue;
                    out[i][j][k] = nearest(pixel(img, l, overlay, u, v));
                }
        return out;
    }

    static int pixel(BufferedImage img, Limb l, boolean overlay, int u, int v) {
        int px = img.getRGB(l.u + u, l.v + v);
        if (overlay) {
            int o = img.getRGB(l.ou + u, l.ov + v);
            if ((o >>> 24) > 127) px = o;
        }
        return px;
    }

    private static int avg(BufferedImage img, Limb l, boolean overlay, int u0, int u1, int v0, int v1) {
        long r = 0, g = 0, bl = 0; int n = 0;
        for (int u = u0; u < u1; u++) {
            for (int v = v0; v < v1; v++) {
                int px = pixel(img, l, overlay, u, v);
                r += (px >> 16) & 0xFF; g += (px >> 8) & 0xFF; bl += px & 0xFF; n++;
            }
        }
        return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (bl / n);
    }

    private static final Object[][] PALETTE = {
            {Material.WHITE_CONCRETE, 0xCFD5D6}, {Material.ORANGE_CONCRETE, 0xE06101},
            {Material.MAGENTA_CONCRETE, 0xA9309F}, {Material.LIGHT_BLUE_CONCRETE, 0x2489C7},
            {Material.YELLOW_CONCRETE, 0xF1AF15}, {Material.LIME_CONCRETE, 0x5EA918},
            {Material.PINK_CONCRETE, 0xD6658F}, {Material.GRAY_CONCRETE, 0x373A3E},
            {Material.LIGHT_GRAY_CONCRETE, 0x7D7D73}, {Material.CYAN_CONCRETE, 0x157788},
            {Material.PURPLE_CONCRETE, 0x64209C}, {Material.BLUE_CONCRETE, 0x2D2F8F},
            {Material.BROWN_CONCRETE, 0x603C20}, {Material.GREEN_CONCRETE, 0x495B24},
            {Material.RED_CONCRETE, 0x8E2121}, {Material.BLACK_CONCRETE, 0x080A0F},
            {Material.TERRACOTTA, 0x985E44}, {Material.WHITE_TERRACOTTA, 0xD2B2A1},
            {Material.ORANGE_TERRACOTTA, 0xA25426}, {Material.MAGENTA_TERRACOTTA, 0x96586D},
            {Material.LIGHT_BLUE_TERRACOTTA, 0x716D8A}, {Material.YELLOW_TERRACOTTA, 0xBA8523},
            {Material.LIME_TERRACOTTA, 0x687635}, {Material.PINK_TERRACOTTA, 0xA24E4F},
            {Material.GRAY_TERRACOTTA, 0x3A2A24}, {Material.LIGHT_GRAY_TERRACOTTA, 0x876B62},
            {Material.CYAN_TERRACOTTA, 0x575B5B}, {Material.PURPLE_TERRACOTTA, 0x764656},
            {Material.BLUE_TERRACOTTA, 0x4A3C5B}, {Material.BROWN_TERRACOTTA, 0x4D3324},
            {Material.GREEN_TERRACOTTA, 0x4C532A}, {Material.RED_TERRACOTTA, 0x8F3D2F},
            {Material.BLACK_TERRACOTTA, 0x251710},
            {Material.WHITE_WOOL, 0xEAECED}, {Material.LIGHT_GRAY_WOOL, 0x8E8E87},
            {Material.LIGHT_BLUE_WOOL, 0x3AAFD9}, {Material.YELLOW_WOOL, 0xF8C527},
            {Material.LIME_WOOL, 0x70B919}, {Material.PINK_WOOL, 0xED8DAC},
            {Material.SMOOTH_SANDSTONE, 0xE0D6AA}, {Material.BIRCH_PLANKS, 0xC0AF79},
            {Material.OAK_PLANKS, 0xA2834F}, {Material.SPRUCE_PLANKS, 0x735531},
            {Material.DARK_OAK_PLANKS, 0x432B14}, {Material.JUNGLE_PLANKS, 0xA07351},
            {Material.ACACIA_PLANKS, 0xA85A32}, {Material.MUSHROOM_STEM, 0xCBC4B9},
            {Material.SMOOTH_QUARTZ, 0xECE6DF},
    };

    static Material nearest(int rgb) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        Material best = Material.WHITE_CONCRETE; long bestD = Long.MAX_VALUE;
        for (Object[] e : PALETTE) {
            int c = (int) e[1];
            long dr = r - ((c >> 16) & 0xFF), dg = g - ((c >> 8) & 0xFF), db = b - (c & 0xFF);
            long d = 2 * dr * dr + 4 * dg * dg + 3 * db * db;
            if (d < bestD) { bestD = d; best = (Material) e[0]; }
        }
        return best;
    }
}
