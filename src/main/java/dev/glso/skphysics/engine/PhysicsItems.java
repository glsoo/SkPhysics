package dev.glso.skphysics.engine;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

public final class PhysicsItems {
    public static final String GUN = "gun";
    public static final String WAND = "wand";
    public static final String WELD = "weld";
    public static final String GLUE = "glue";
    public static final String FREEZE_RAY = "freezeray";
    public static final String DUPLICATOR = "dupe";
    public static final String PAINTER = "painter";
    public static final String ANTIGRAV = "antigrav";
    public static final String MAGNET = "magnet";
    public static final String ROPE = "rope";
    public static final String HINGE = "hinge";
    public static final String PISTON = "piston";
    public static final String THRUSTER = "thruster";
    public static final String SEAT = "seat";

    private PhysicsItems() {}

    private static NamespacedKey key(Plugin plugin) {
        return new NamespacedKey(plugin, "tool");
    }

    public static ItemStack seat(Plugin plugin) {
        return tool(plugin, Material.SADDLE, SEAT,
                Component.text("Seat Tool", NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click a physics block: make it a seat"),
                        lore("Right-click a seat again: remove it"),
                        lore("Then right-click the seat to ride along.")));
    }

    public static ItemStack gun(Plugin plugin) {
        return tool(plugin, Material.BLAZE_ROD, GUN,
                Component.text("Physics Gun", NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click: grab / release a block"),
                        lore("Left-click: launch it"),
                        lore("Aim at a physics block to grab.")));
    }

    public static ItemStack wand(Plugin plugin) {
        return tool(plugin, Material.GOLDEN_AXE, WAND,
                Component.text("Physics Wand", NamedTextColor.AQUA)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Left-click a block: set pos1"),
                        lore("Right-click a block: set pos2"),
                        lore("Then /skp fill or /skp weld.")));
    }

    public static ItemStack weld(Plugin plugin) {
        return tool(plugin, Material.SHEARS, WELD,
                Component.text("Weld Tool", NamedTextColor.LIGHT_PURPLE)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click a welded piece to detach it"),
                        lore("Peels one block off a group at a time."),
                        lore("Build groups with /skp weld.")));
    }

    public static ItemStack glue(Plugin plugin) {
        return tool(plugin, Material.SLIME_BALL, GLUE,
                Component.text("Super Glue", NamedTextColor.GREEN)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click a block to select it (it glows)"),
                        lore("Right-click another to glue them together"),
                        lore("Keep clicking to add more; left-click to clear.")));
    }

    public static ItemStack freezeRay(Plugin plugin) {
        return tool(plugin, Material.PRISMARINE_SHARD, FREEZE_RAY,
                Component.text("Freeze Ray", NamedTextColor.AQUA)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(lore("Right-click a physics block to freeze/unfreeze it")));
    }

    public static ItemStack duplicator(Plugin plugin) {
        return tool(plugin, Material.AMETHYST_SHARD, DUPLICATOR,
                Component.text("Duplicator", NamedTextColor.LIGHT_PURPLE)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(lore("Right-click a physics block to copy it")));
    }

    public static ItemStack painter(Plugin plugin) {
        return tool(plugin, Material.BRUSH, PAINTER,
                Component.text("Painter", NamedTextColor.YELLOW)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click a physics block to repaint it"),
                        lore("Hold a block in your off-hand to paint with it.")));
    }

    public static ItemStack antigrav(Plugin plugin) {
        return tool(plugin, Material.PHANTOM_MEMBRANE, ANTIGRAV,
                Component.text("Anti-Gravity Tool", NamedTextColor.AQUA)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(lore("Right-click a physics block to make it float / fall")));
    }

    public static ItemStack magnet(Plugin plugin) {
        return tool(plugin, Material.HEAVY_CORE, MAGNET,
                Component.text("Magnet", NamedTextColor.RED)
                        .decoration(TextDecoration.ITALIC, false),
                List.of(lore("Right-click to pull nearby physics blocks toward you")));
    }

    public static ItemStack rope(Plugin plugin) {
        return tool(plugin, Material.LEAD, ROPE,
                Component.text("Rope / Pin", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click one block, then another, to pin them"),
                        lore("Chain small blocks for a rope. Left-click cancels.")));
    }

    public static ItemStack hinge(Plugin plugin) {
        return tool(plugin, Material.TRIPWIRE_HOOK, HINGE,
                Component.text("Hinge", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click two blocks to hinge them (door/lid)"),
                        lore("Look along the axle; sneak the 2nd click = motor (wheel/fan)"),
                        lore("Freeze one block first to make a fixed frame.")));
    }

    public static ItemStack piston(Plugin plugin) {
        return tool(plugin, Material.PISTON, PISTON,
                Component.text("Piston / Slider", NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click two blocks to link them on a slider"),
                        lore("They slide along the axis you're looking down.")));
    }

    public static ItemStack thruster(Plugin plugin) {
        return tool(plugin, Material.FIRE_CHARGE, THRUSTER,
                Component.text("Thruster", NamedTextColor.RED).decoration(TextDecoration.ITALIC, false),
                List.of(
                        lore("Right-click a block to thrust it in your aim direction"),
                        lore("Right-click again to switch it off.")));
    }

    public static String toolOf(Plugin plugin, ItemStack item) {
        if (item == null) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(key(plugin), PersistentDataType.STRING);
    }

    private static ItemStack tool(Plugin plugin, Material material, String id,
                                  Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        meta.getPersistentDataContainer().set(key(plugin), PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    private static Component lore(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }
}
