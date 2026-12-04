package dev.glso.skphysics.format;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class Format {
    private static volatile Format active;

    private final Plugin plugin;
    private final Map<String, String> messages = new HashMap<>();
    private final Map<String, String> defaults = new HashMap<>();

    private final Map<String, String> harvested = new ConcurrentHashMap<>();

    private String prefix = "";
    private final Map<String, String> palette = new LinkedHashMap<>();

    public Format(Plugin plugin) {
        this.plugin = plugin;
        reload();
        active = this;
    }

    public static Format get() {
        return active;
    }

    public void reload() {
        messages.clear();
        defaults.clear();

        try (var in = plugin.getResource("lang.yml")) {
            if (in != null) load(YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8)), defaults);
        } catch (Exception e) {
            plugin.getLogger().warning("Could not read the bundled lang.yml: " + e);
        }

        File file = new File(plugin.getDataFolder(), "lang.yml");
        if (!file.exists()) plugin.saveResource("lang.yml", false);
        if (file.exists()) load(YamlConfiguration.loadConfiguration(file), messages);

        var cfg = plugin.getConfig();
        prefix = cfg.getString("format.prefix", "");
        palette.clear();
        var sec = cfg.getConfigurationSection("format.colors");
        if (sec != null) for (String k : sec.getKeys(false)) palette.put(k, sec.getString(k, ""));
    }

    private static void load(YamlConfiguration cfg, Map<String, String> into) {
        for (String key : cfg.getKeys(true)) {
            if (!cfg.isConfigurationSection(key)) into.put(key, cfg.getString(key));
        }
    }

    public String raw(String key, Object... placeholders) {
        String s = messages.get(key);
        if (s == null) s = defaults.get(key);
        if (s == null) return key;
        return fill(s, placeholders);
    }

    public Component component(String key, Object... placeholders) {
        return parse(raw(key, placeholders));
    }

    public void send(Audience to, String key, Object... placeholders) {
        String s = raw(key, placeholders);
        if (!s.isEmpty()) to.sendMessage(parse(prefix + s));
    }

    public void bar(Audience to, String key, Object... placeholders) {
        String s = raw(key, placeholders);
        if (!s.isEmpty()) to.sendActionBar(parse(s));
    }

    public String line(String text) {
        return line(text, true);
    }

    public String line(String text, boolean withPrefix) {
        if (text == null || text.isEmpty()) return text;
        String slug = slug(text);
        String over = messages.get("auto." + slug);
        if (over == null) {
            harvested.putIfAbsent(slug, text.replace('§', '&'));
            return withPrefix ? theme(text) : fill(text);
        }
        return over.isEmpty() ? null : withPrefix ? theme(over) : fill(over);
    }

    public static String slug(String text) {
        String plain = text.replaceAll("[§&][0-9a-fk-orA-FK-OR]", "")
                .replaceAll("<[^>]{1,32}>", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-|-$)", "");

        return plain.length() > 48 ? plain.substring(0, 48).replaceAll("-$", "") : plain;
    }

    public void dumpHarvested() {
        if (harvested.isEmpty()) return;
        var out = new YamlConfiguration();
        harvested.forEach((k, v) -> out.set("auto." + k, v));
        try {
            out.save(new File(plugin.getDataFolder(), "lang-auto.yml"));
        } catch (Exception e) {
            plugin.getLogger().warning("Could not write lang-auto.yml: " + e);
        }
    }

    public String fill(String s, Object... placeholders) {
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            s = s.replace("{" + placeholders[i] + "}", String.valueOf(placeholders[i + 1]));
        }
        for (var e : palette.entrySet()) s = s.replace("{c:" + e.getKey() + "}", e.getValue());
        return s;
    }

    private String theme(String s) {
        return prefix + fill(s);
    }

    public static Component parse(String s) {
        if (s.indexOf('<') >= 0 && s.indexOf('>') > s.indexOf('<')) {
            try {
                return MiniMessage.miniMessage().deserialize(s.replace('§', '&'));
            } catch (Exception ignored) {
            }
        }
        return LegacyComponentSerializer.legacySection().deserialize(s.replace('&', '§'));
    }

    public static String plain(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    public static void send(Audience to, String text) {
        Format f = active;
        if (f == null) { to.sendMessage(parse(text)); return; }
        String s = f.line(text);
        if (s != null) to.sendMessage(parse(s));
    }

    public static void send(Audience to, Component text) {
        Format f = active;
        if (f == null || f.prefix.isEmpty()) { to.sendMessage(text); return; }
        to.sendMessage(parse(f.prefix).append(text));
    }

    public static void bar(Audience to, String text) {
        Format f = active;
        String s = f == null ? text : f.line(text, false);
        if (s != null) to.sendActionBar(parse(s));
    }

    public static void bar(Audience to, Component text) {
        to.sendActionBar(text);
    }

    public static String msg(String key, Object... placeholders) {
        Format f = active;
        return f == null ? key : f.raw(key, placeholders);
    }
}
