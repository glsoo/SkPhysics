package dev.glso.skphysics.engine;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class SkinHeads {
    static final int[][] SEGMENTS = {{0, 8}, {8, 4}};
    static final int COUNT = SkinVoxels.Limb.values().length * SEGMENTS.length;

    private static final String API = "https://api.mineskin.org";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    static BufferedImage headTexture(SkinVoxels.Skin skin, SkinVoxels.Limb limb, int r0, int segH) {
        BufferedImage img = skin.img();
        boolean overlay = img.getHeight() != 32;
        SkinVoxels.Limb src = SkinVoxels.source(skin, limb);
        int w = SkinVoxels.width(skin, limb), d = SkinVoxels.D;
        BufferedImage out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int tc = 0; tc < 8; tc++)
            for (int tr = 0; tr < 8; tr++) {
                int side = d + r0 + tr * segH / 8;
                put(out, img, src, overlay, 8 + tc, 8 + tr, d + tc * w / 8, side);
                put(out, img, src, overlay, 24 + tc, 8 + tr, 2 * d + w + tc * w / 8, side);
                put(out, img, src, overlay, tc, 8 + tr, tc * d / 8, side);
                put(out, img, src, overlay, 16 + tc, 8 + tr, d + w + tc * d / 8, side);
                put(out, img, src, overlay, 8 + tc, tr, d + tc * w / 8, tr * d / 8);
                put(out, img, src, overlay, 16 + tc, tr, d + w + tc * w / 8, tr * d / 8);
            }
        return out;
    }

    private static void put(BufferedImage out, BufferedImage img, SkinVoxels.Limb l, boolean overlay, int x, int y, int u, int v) {
        out.setRGB(x, y, SkinVoxels.pixel(img, l, overlay, u, v) | 0xFF000000);
    }

    static List<String> heads(SkinVoxels.Skin skin, String key, File cacheDir) throws IOException, InterruptedException {
        File cached = new File(cacheDir, skin.id() + "-" + (skin.slim() ? "slim" : "classic") + "-heads.txt");
        if (cached.isFile()) {
            List<String> urls = Files.readAllLines(cached.toPath());
            if (urls.size() == COUNT) return urls;
        }
        List<String> urls = new ArrayList<>();
        for (SkinVoxels.Limb limb : SkinVoxels.Limb.values())
            for (int[] seg : SEGMENTS) urls.add(upload(key, headTexture(skin, limb, seg[0], seg[1])));
        cacheDir.mkdirs();
        Files.write(cached.toPath(), urls);
        return urls;
    }

    static String upload(String key, BufferedImage img) throws IOException, InterruptedException {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(img, "png", png);
        String boundary = "skphysics" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        String head = field(boundary, "variant", "classic") + field(boundary, "visibility", "unlisted")
                + field(boundary, "name", "skphysics-ragdoll")
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\n"
                + "Content-Type: image/png\r\n\r\n";
        body.write(head.getBytes(StandardCharsets.UTF_8));
        body.write(png.toByteArray());
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        for (int attempt = 0; attempt < 10; attempt++) {
            HttpResponse<String> r = HTTP.send(request("/v2/queue", key)
                    .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                    HttpResponse.BodyHandlers.ofString());
            JsonObject j = parse(r.body());
            if (r.statusCode() == 429) { Thread.sleep(retryDelay(j)); continue; }
            if (r.statusCode() >= 400) throw new IOException("MineSkin " + r.statusCode() + ": " + r.body());
            String url = skinUrl(j);
            if (url != null) return url;
            String job = j.getAsJsonObject("job").get("id").getAsString();
            for (int poll = 0; poll < 60; poll++) {
                Thread.sleep(1000);
                HttpResponse<String> p = HTTP.send(request("/v2/queue/" + job, key).GET().build(), HttpResponse.BodyHandlers.ofString());
                JsonObject pj = parse(p.body());
                if (p.statusCode() == 429) continue;
                if (p.statusCode() >= 400) throw new IOException("MineSkin " + p.statusCode() + ": " + p.body());
                url = skinUrl(pj);
                if (url != null) return url;
                JsonObject jobObj = pj.getAsJsonObject("job");
                if (jobObj != null && "failed".equals(str(jobObj.get("status")))) throw new IOException("MineSkin job failed: " + p.body());
            }
            throw new IOException("MineSkin job " + job + " timed out");
        }
        throw new IOException("MineSkin rate limit: gave up after 10 tries");
    }

    private static HttpRequest.Builder request(String path, String key) {
        return HttpRequest.newBuilder(URI.create(API + path)).timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + key).header("User-Agent", "EnginePlugin/1.0");
    }

    private static String field(String boundary, String name, String value) {
        return "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n";
    }

    private static JsonObject parse(String s) {
        try {
            JsonElement e = JsonParser.parseString(s);
            return e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
        } catch (RuntimeException e) {
            return new JsonObject();
        }
    }

    private static long retryDelay(JsonObject j) {
        try {
            return Math.max(500, j.getAsJsonObject("rateLimit").getAsJsonObject("next").get("relative").getAsLong());
        } catch (RuntimeException e) {
            return 2000;
        }
    }

    private static String skinUrl(JsonObject j) {
        try {
            String url = j.getAsJsonObject("skin").getAsJsonObject("texture").getAsJsonObject("url").get("skin").getAsString();
            return url.startsWith("https://textures.minecraft.net/") || url.startsWith("http://textures.minecraft.net/") ? url : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String str(JsonElement e) {
        return e == null || e.isJsonNull() ? null : e.getAsString();
    }
}
