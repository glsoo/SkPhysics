package dev.glso.skphysics.engine;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class Materials {
    private final Map<Material, Double> weights = new EnumMap<>(Material.class);

    private final Set<Material> slippery;
    private final Set<Material> bouncy;
    private final Set<Material> sticky;
    private final Set<Material> lift;
    private final float slipperyFriction;
    private final float stickyFriction;
    private final float bouncyRestitution;

    public Materials(JavaPlugin plugin,
                     List<String> slippery, List<String> bouncy, List<String> sticky, List<String> lift,
                     float slipperyFriction, float stickyFriction, float bouncyRestitution) {
        this.slippery = parse(plugin, "slippery", slippery);
        this.bouncy = parse(plugin, "bouncy", bouncy);
        this.sticky = parse(plugin, "sticky", sticky);
        this.lift = parse(plugin, "lift", lift);
        this.slipperyFriction = slipperyFriction;
        this.stickyFriction = stickyFriction;
        this.bouncyRestitution = bouncyRestitution;
        loadWeights(plugin);
    }

    public boolean isLift(Material m) {
        return lift.contains(m);
    }

    public Float frictionOverride(Material m) {
        if (slippery.contains(m)) return slipperyFriction;
        if (sticky.contains(m)) return stickyFriction;
        return null;
    }

    public Float restitutionOverride(Material m) {
        if (bouncy.contains(m)) return bouncyRestitution;
        return null;
    }

    public double baseMass(Material m) {
        Double v = weights.get(m);
        return v != null ? v : defaultBaseMass(m);
    }

    private void loadWeights(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "weights.yml");
        if (!file.exists()) {
            writeDefaultWeights(plugin, file);
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("weights");
        if (section == null) {
            plugin.getLogger().warning("weights.yml has no 'weights:' section; using built-in defaults.");
            return;
        }
        int loaded = 0;
        for (String key : section.getKeys(false)) {
            Material m = Material.matchMaterial(key);
            if (m == null) {
                plugin.getLogger().warning("weights.yml: unknown material '" + key + "' (skipped)");
                continue;
            }
            weights.put(m, Math.max(0.05, section.getDouble(key)));
            loaded++;
        }
        plugin.getLogger().info("Loaded " + loaded + " block weights.");
    }

    private void writeDefaultWeights(JavaPlugin plugin, File file) {
        List<Material> blocks = Arrays.stream(Material.values())
                .filter(m -> !m.isLegacy() && m.isBlock())
                .sorted(Comparator.comparing(Material::name))
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("# EnginePlugin block weights (generated on first run).\n");
        sb.append("#\n");
        sb.append("# Each value is the mass (kg) of a FULL 1x1x1 block of that material. The\n");
        sb.append("# engine scales it by the block's real solid volume, so slabs, stairs and\n");
        sb.append("# fences automatically weigh proportionally less. Edit freely and restart;\n");
        sb.append("# any block missing here falls back to a built-in heuristic.\n");
        sb.append("weights:\n");
        for (Material m : blocks) {
            sb.append("  ").append(m.name()).append(": ").append(fmt(defaultBaseMass(m))).append('\n');
        }
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            Files.writeString(file.toPath(), sb.toString());
            plugin.getLogger().info("Generated weights.yml for " + blocks.size() + " blocks.");
        } catch (IOException e) {
            plugin.getLogger().warning("Could not write weights.yml: " + e + " (using built-in defaults).");
        }
    }

    private Set<Material> parse(JavaPlugin plugin, String label, List<String> names) {
        Set<Material> out = EnumSet.noneOf(Material.class);
        if (names == null) return out;
        for (String name : names) {
            Material m = Material.matchMaterial(name);
            if (m == null) {
                plugin.getLogger().warning("Unknown material in '" + label + "' list: " + name);
                continue;
            }
            out.add(m);
        }
        return out;
    }

    private static String fmt(double d) {
        if (d == Math.floor(d)) return String.valueOf((int) d);
        return String.valueOf(Math.round(d * 100.0) / 100.0);
    }

    public static double defaultBaseMass(Material m) {
        String n = m.name().toUpperCase(Locale.ROOT);
        if (n.contains("OBSIDIAN") || n.equals("ANCIENT_DEBRIS")
                || n.equals("NETHERITE_BLOCK") || n.equals("REINFORCED_DEEPSLATE")) return 20;
        if (n.endsWith("ANVIL")) return 18;
        if (n.endsWith("_ORE")) return 6;
        if (isMetalBlock(n)) return 12;
        if (n.contains("ICE")) return 0.9;
        if (n.equals("SLIME_BLOCK")) return 1.1;
        if (n.equals("HONEY_BLOCK")) return 1.3;
        if (n.contains("GLASS")) return 1.0;
        if (n.contains("CARPET")) return 0.3;
        if (n.contains("WOOL")) return 0.6;
        if (n.contains("LEAVES") || n.contains("SAPLING") || n.endsWith("_FLOWER")
                || n.contains("FERN") || n.contains("VINE") || n.contains("ROOTS")
                || n.contains("PETALS") || n.equals("SHORT_GRASS") || n.equals("TALL_GRASS")) return 0.4;
        if (n.contains("PLANKS") || n.contains("LOG") || n.endsWith("_WOOD")
                || n.contains("STEM") || n.contains("HYPHAE") || n.contains("FENCE")
                || n.contains("_DOOR") || n.contains("_GATE") || n.contains("BAMBOO")) return 2.0;
        if (n.contains("SAND") || n.contains("GRAVEL")) return 2.6;
        if (n.contains("SNOW")) return 0.5;
        if (n.contains("DIRT") || n.equals("GRASS_BLOCK") || n.contains("PODZOL")
                || n.contains("MYCELIUM") || n.contains("CLAY") || n.contains("MUD")
                || n.startsWith("SOUL_") || n.contains("FARMLAND") || n.contains("MOSS")) return 1.8;
        if (n.contains("SPONGE") || n.contains("MELON") || n.contains("PUMPKIN")
                || n.contains("HAY") || n.contains("WART_BLOCK")) return 0.8;
        if (isStoneFamily(n)) return 4.0;
        return 2.5;
    }

    private static boolean isMetalBlock(String n) {
        return n.equals("IRON_BLOCK") || n.equals("GOLD_BLOCK") || n.equals("DIAMOND_BLOCK")
                || n.equals("EMERALD_BLOCK") || n.equals("LAPIS_BLOCK") || n.equals("REDSTONE_BLOCK")
                || n.endsWith("COPPER_BLOCK") || n.equals("COPPER_BLOCK")
                || (n.startsWith("RAW_") && n.endsWith("_BLOCK"))
                || n.contains("COPPER_GRATE") || n.contains("COPPER_BULB");
    }

    private static boolean isStoneFamily(String n) {
        String[] keys = {"STONE", "COBBLE", "DEEPSLATE", "GRANITE", "DIORITE", "ANDESITE",
                "BASALT", "BLACKSTONE", "TUFF", "CALCITE", "BRICK", "CONCRETE", "TERRACOTTA",
                "PRISMARINE", "QUARTZ", "SANDSTONE", "PURPUR", "NETHER", "DRIPSTONE",
                "AMETHYST", "END_STONE", "MAGMA", "GLAZED"};
        for (String k : keys) if (n.contains(k)) return true;
        return false;
    }
}
