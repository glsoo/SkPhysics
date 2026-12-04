package dev.glso.skphysics.engine;

import dev.glso.skphysics.format.Format;
import dev.glso.skphysics.engine.Selections.Region;
import dev.glso.skphysics.engine.api.PhysicsBody;
import dev.glso.skphysics.engine.api.SpawnOptions;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

public final class PhysicsCommand implements CommandExecutor, TabCompleter {
    private final EnginePlugin plugin;
    private final PhysicsManager physics;
    private final Selections selections;

    private static final double REMOVE_RANGE = 10.0;
    private static final double PUSH_RANGE = 12.0;
    private static final double PUSH_STRENGTH = 8.0;
    private static final double PULL_RANGE = 20.0;
    private static final double PULL_STRENGTH = 10.0;
    private static final double LAUNCH_RANGE = 12.0;
    private static final double LAUNCH_STRENGTH = 12.0;
    private static final double EXPLODE_RANGE = 12.0;
    private static final double EXPLODE_POWER = 14.0;
    private static final double FREEZE_RANGE = 12.0;
    private static final int TARGET_RANGE = 64;
    private static final int MAX_SUMMON = 64;

    private static final long MAX_FILL_VOLUME = 6000;

    private static volatile List<String> blockNames;

    private static final Material[] PALETTE = {
            Material.STONE, Material.OAK_PLANKS, Material.DIAMOND_BLOCK,
            Material.COBBLESTONE, Material.IRON_BLOCK, Material.GOLD_BLOCK,
            Material.BRICKS, Material.SANDSTONE, Material.MOSSY_COBBLESTONE,
            Material.PURPUR_BLOCK, Material.REDSTONE_BLOCK, Material.LAPIS_BLOCK,
            Material.EMERALD_BLOCK, Material.NETHERITE_BLOCK, Material.QUARTZ_BLOCK
    };

    private static final List<String> SUBCOMMANDS = List.of(
            "summon", "start", "stop", "info", "list", "clear", "reload",
            "push", "pull", "launch", "explode", "freeze", "thaw", "remove", "gravity",
            "scatter", "gather", "rain", "tower", "ring", "spin", "wake", "ragdoll", "float", "glow", "timescale",
            "players", "pos1", "pos2", "sel", "fill", "weld", "solidify", "tool", "build", "weightmap", "set", "clone", "verbose", "threads", "stats", "owner", "api");

    public PhysicsCommand(EnginePlugin plugin, PhysicsManager physics, Selections selections) {
        this.plugin = plugin;
        this.physics = physics;
        this.selections = selections;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("api")) {
            api(sender, args);
            return true;
        }
        if (!(sender instanceof Player player)) {
            plugin.format().send(sender, "command.player-only");
            return true;
        }
        if (args.length == 0) {
            help(player);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "summon", "spawn" -> summon(player, args);
            case "pull" -> pull(player);
            case "launch" -> launch(player);
            case "explode", "boom" -> explode(player, args);
            case "freeze" -> freeze(player);
            case "thaw", "unfreeze" -> thaw(player);
            case "gravity", "grav" -> gravity(player, args);
            case "info", "status" -> info(player);
            case "reload" -> reload(player);
            case "build" -> build(player);
            case "weightmap", "weight" -> weightMap(player);
            case "scatter" -> scatter(player, args);
            case "gather" -> gather(player, args);
            case "rain" -> rain(player, args);
            case "tower" -> tower(player, args);
            case "ring" -> ring(player, args);
            case "spin" -> spin(player, args);
            case "wake" -> wake(player);
            case "ragdoll" -> ragdoll(player, args);
            case "float", "antigravity", "antigrav" -> floatCmd(player, args);
            case "glow" -> glow(player, args);
            case "timescale", "slowmo", "speed" -> timescale(player, args);
            case "start" -> {
                physics.setRunning(true);
                plugin.format().send(player, "command.engine-started");
            }
            case "stop" -> {
                physics.setRunning(false);
                plugin.format().send(player, "command.engine-stopped");
            }
            case "push" -> {
                Optional<PhysicsBody> target = physics.nearest(player.getLocation(), PUSH_RANGE);
                if (target.isPresent()) {
                    Vector shove = player.getLocation().getDirection().normalize().multiply(PUSH_STRENGTH);
                    target.get().applyImpulse(shove);
                    Format.send(player, "§aShoved the nearest physics block");
                } else {
                    Format.send(player, "§cNo physics block within " + (int) PUSH_RANGE + " blocks");
                }
            }
            case "remove" -> {
                Optional<PhysicsBody> target = physics.nearest(player.getLocation(), REMOVE_RANGE);
                if (target.isPresent()) {
                    target.get().remove();
                    Format.send(player, "§aRemoved nearest physics block");
                } else {
                    Format.send(player, "§cNo physics block within " + (int) REMOVE_RANGE + " blocks");
                }
            }
            case "clear" -> clear(player, args);
            case "list" -> {
                String cap = physics.capacity() > 0 ? " / " + physics.capacity() : " (no limit)";
                Format.send(player, "§e" + physics.count() + cap + " active physics block(s)");
            }
            case "players" -> players(player, args);
            case "pos1" -> setCorner(player, true);
            case "pos2" -> setCorner(player, false);
            case "sel" -> showSelection(player);
            case "fill" -> fill(player);
            case "weld" -> weld(player);
            case "solidify", "land" -> solidify(player);
            case "tool" -> tool(player, args);
            case "set" -> setVar(player, args);
            case "clone", "copy" -> cloneCmd(player);
            case "verbose", "debug" -> verbose(player, args);
            case "threads", "cores" -> threads(player);
            case "stats" -> stats(player);
            case "owner" -> owner(player, args);
            default -> Format.send(player, "§cUnknown: " + args[0]);
        }
        return true;
    }

    private static final List<String> API_ACTIONS = List.of(
            "summon", "clear", "remove", "weld", "fill", "explode", "push",
            "freeze", "thaw", "gravity", "set", "count", "start", "stop", "config");

    private void api(CommandSender sender, String[] args) {
        if (args.length < 2) { apiHelp(sender); return; }
        String action = args[1].toLowerCase(Locale.ROOT);
        Map<String, String> a = new java.util.HashMap<>();
        for (int i = 2; i < args.length; i++) {
            int eq = args[i].indexOf('=');
            if (eq > 0) a.put(args[i].substring(0, eq).toLowerCase(Locale.ROOT), args[i].substring(eq + 1));
        }

        switch (action) {
            case "summon" -> {
                Material mat = Material.matchMaterial(a.getOrDefault("block", "stone"));
                if (mat == null || !mat.isBlock() || mat.isAir()) {
                    apiFail(sender, "not a block: " + a.get("block")); return;
                }
                Location at = apiLoc(sender, a, "at");
                if (at == null) { apiFail(sender, "bad or missing at=x,y,z"); return; }
                int count = (int) apiNum(a, "count", 1);
                double spread = apiNum(a, "spread", 0);
                Vector vel = apiVec(a, "velocity", new Vector(0, 0, 0));
                ThreadLocalRandom rng = ThreadLocalRandom.current();
                int made = 0;
                for (int i = 0; i < count && !physics.atCapacity(); i++) {
                    Location l = spread > 0
                            ? at.clone().add(rng.nextDouble(-spread, spread), rng.nextDouble(0, spread),
                                             rng.nextDouble(-spread, spread))
                            : at.clone();
                    physics.spawn(SpawnOptions.of(l, mat.createBlockData()).velocity(vel));
                    made++;
                }
                physics.setRunning(true);
                apiOk(sender, "summoned " + made + " " + mat.name().toLowerCase(Locale.ROOT));
            }
            case "clear" -> {
                String blk = a.get("block");
                if (blk != null) {
                    Material m = Material.matchMaterial(blk);
                    if (m == null) { apiFail(sender, "not a block: " + blk); return; }
                    apiOk(sender, "cleared " + physics.clear(m) + " loose " + blk);
                    return;
                }
                Location at = a.containsKey("at") ? apiLoc(sender, a, "at") : null;
                if (at == null) { physics.clear(); apiOk(sender, "cleared everything"); return; }
                apiOk(sender, "cleared " + physics.clearNear(at, apiNum(a, "radius", 10)) + " bodies");
            }
            case "remove" -> {
                Location at = apiLoc(sender, a, "at");
                if (at == null) { apiFail(sender, "bad or missing at=x,y,z"); return; }
                Optional<PhysicsBody> t = physics.nearest(at, apiNum(a, "radius", 8));
                if (t.isPresent()) { t.get().remove(); apiOk(sender, "removed 1"); }
                else apiFail(sender, "nothing in range");
            }
            case "weld", "fill" -> {
                Location from = apiLoc(sender, a, "from"), to = apiLoc(sender, a, "to");
                if (from == null || to == null) { apiFail(sender, "need from=x,y,z and to=x,y,z"); return; }
                World w = from.getWorld();
                int x1 = Math.min(from.getBlockX(), to.getBlockX()), x2 = Math.max(from.getBlockX(), to.getBlockX());
                int y1 = Math.min(from.getBlockY(), to.getBlockY()), y2 = Math.max(from.getBlockY(), to.getBlockY());
                int z1 = Math.min(from.getBlockZ(), to.getBlockZ()), z2 = Math.max(from.getBlockZ(), to.getBlockZ());
                if ((long) (x2 - x1 + 1) * (y2 - y1 + 1) * (z2 - z1 + 1) > MAX_FILL_VOLUME) {
                    apiFail(sender, "region too large (> " + MAX_FILL_VOLUME + ")"); return;
                }
                List<PhysicsManager.WeldCell> cells = new ArrayList<>();
                for (int x = x1; x <= x2; x++) for (int y = y1; y <= y2; y++) for (int z = z1; z <= z2; z++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (b.getType().isSolid()) cells.add(new PhysicsManager.WeldCell(x, y, z, b.getBlockData()));
                }
                if (cells.isEmpty()) { apiFail(sender, "no solid blocks in that region"); return; }
                String full = physics.capacityRefusal(cells.size());
                if (full != null) { apiFail(sender, full); return; }
                if (action.equals("weld")) {
                    if (physics.weld(w, cells) == null) {
                        apiFail(sender, physics.capacityRefusal(cells.size()) != null
                                ? physics.capacityRefusal(cells.size()) : "weld failed");
                        return;
                    }
                } else {
                    for (PhysicsManager.WeldCell c : cells) {
                        physics.spawn(SpawnOptions.of(
                                new Location(w, c.x() + 0.5, c.y() + 0.5, c.z() + 0.5), c.block())
                                .velocity(new Vector(0, 0, 0)));
                    }
                }
                for (PhysicsManager.WeldCell c : cells) w.getBlockAt(c.x(), c.y(), c.z()).setType(Material.AIR, false);
                physics.setRunning(true);
                apiOk(sender, action + "ed " + cells.size() + " blocks");
            }
            case "explode", "push" -> {
                Location at = apiLoc(sender, a, "at");
                if (at == null) { apiFail(sender, "bad or missing at=x,y,z"); return; }
                double radius = apiNum(a, "radius", 8), power = apiNum(a, "power", 12);
                Vector dir = a.containsKey("direction") ? apiVec(a, "direction", null) : null;
                int hit = 0;
                for (PhysicsBody b : physics.bodies()) {
                    Location bl = b.location();
                    if (bl.getWorld() == null || !bl.getWorld().equals(at.getWorld())) continue;
                    Vector away = bl.toVector().subtract(at.toVector());
                    double d = away.length();
                    if (d > radius) continue;
                    Vector push = dir != null ? dir.clone()
                            : (d < 0.01 ? new Vector(0, 1, 0) : away.multiply(1.0 / d));
                    b.applyImpulse(push.multiply(power * (1.0 - d / radius)));
                    hit++;
                }
                physics.setRunning(true);
                apiOk(sender, "pushed " + hit + " bodies");
            }
            case "freeze", "thaw" -> {
                if (action.equals("thaw") && !a.containsKey("at")) {
                    apiOk(sender, "thawed " + physics.thawAll()); return;
                }
                Location at = apiLoc(sender, a, "at");
                if (at == null) { apiFail(sender, "bad or missing at=x,y,z"); return; }
                apiOk(sender, "affected " + Math.abs(physics.freezeNear(at, apiNum(a, "radius", 8))) + " bodies");
            }
            case "gravity" -> {
                physics.setGravity((float) apiNum(a, "x", 0), (float) apiNum(a, "y", -9.81),
                        (float) apiNum(a, "z", 0));
                apiOk(sender, "gravity set");
            }
            case "set" -> {
                Location at = apiLoc(sender, a, "at");
                String name = a.get("property"), value = a.get("value");
                if (at == null || name == null || value == null) {
                    apiFail(sender, "need at=x,y,z property=<name> value=<v>"); return;
                }
                int n = physics.setNear(at, apiNum(a, "radius", 8), name, value);
                apiOk(sender, "set " + name + " on " + n + " bodies");
            }
            case "config" -> apiConfig(sender, a);
            case "count" -> apiOk(sender, "bodies=" + physics.count());
            case "start" -> { physics.setRunning(true); apiOk(sender, "engine started"); }
            case "stop" -> { physics.setRunning(false); apiOk(sender, "engine stopped"); }
            default -> apiHelp(sender);
        }
    }

    private void apiConfig(CommandSender sender, Map<String, String> a) {
        var cfg = plugin.getConfig();

        if (a.containsKey("reload")) {
            plugin.reloadAll();
            apiOk(sender, "config reloaded from disk");
            return;
        }
        if (a.containsKey("list")) {
            String prefix = a.get("list");
            int shown = 0;
            for (String key : cfg.getKeys(true)) {
                if (!key.startsWith(prefix) || cfg.isConfigurationSection(key)) continue;
                Format.send(sender, "§7" + key + " §8= §f" + cfg.get(key));
                if (++shown >= 60) { Format.send(sender, "§8... (truncated)"); break; }
            }
            if (shown == 0) apiFail(sender, "nothing under " + prefix);
            return;
        }

        String key = a.get("key");
        if (key == null) { apiFail(sender, "need key=<path>, list=<prefix> or reload=true"); return; }
        if (!key.startsWith("physics.")) { apiFail(sender, "only physics.* settings can be read or set"); return; }

        String value = a.get("value");
        if (value == null) {
            if (!cfg.contains(key)) { apiFail(sender, "no such setting: " + key); return; }
            apiOk(sender, key + " = " + cfg.get(key));
            return;
        }
        if (!cfg.contains(key)) {
            apiFail(sender, "no such setting: " + key + " (check the spelling; use list=)");
            return;
        }

        Object coerced = apiCoerce(value);
        cfg.set(key, coerced);
        if (Boolean.parseBoolean(a.getOrDefault("save", "false"))) {
            plugin.saveConfig();
        }

        plugin.applyConfigInMemory();
        apiOk(sender, key + " = " + coerced
                + (Boolean.parseBoolean(a.getOrDefault("save", "false")) ? " (saved)" : " (this session)"));
    }

    private static Object apiCoerce(String v) {
        if (v.equalsIgnoreCase("true") || v.equalsIgnoreCase("false")) return Boolean.parseBoolean(v);
        if (v.contains(",")) {
            List<String> list = new ArrayList<>();
            for (String part : v.replace("[", "").replace("]", "").split(",")) {
                String t = part.trim();
                if (!t.isEmpty()) list.add(t.toUpperCase(Locale.ROOT));
            }
            return list;
        }
        try {
            if (!v.contains(".")) return Integer.parseInt(v);
            return Double.parseDouble(v);
        } catch (NumberFormatException ignored) {
            return v;
        }
    }

    private void apiHelp(CommandSender s) {
        Format.send(s, "§6/skp api <action> key=value ...");
        Format.send(s, "§7actions: §f" + String.join(", ", API_ACTIONS));
        Format.send(s, "§7e.g. §f/skp api summon block=stone count=40 at=100,70,-20 spread=2");
        Format.send(s, "§7    §f/skp api weld from=~-5,~,~-5 to=~5,~3,~5");
        Format.send(s, "§7    §f/skp api explode at=~,~,~ radius=10 power=20");
        Format.send(s, "§7coords accept §f~§7 relative notation; add §fworld=name§7 to target another world");
        Format.send(s, "§7settings: §f/skp api config key=physics.driving.max-speed value=40 [save=true]");
        Format.send(s, "§7         §f/skp api config list=physics.rotor§7 · §freload=true");
    }

    private void apiOk(CommandSender s, String msg) { Format.send(s, "§a[api] §f" + msg); }

    private void apiFail(CommandSender s, String msg) { Format.send(s, "§c[api] " + msg); }

    private double apiNum(Map<String, String> a, String key, double def) {
        try { return a.containsKey(key) ? Double.parseDouble(a.get(key)) : def; }
        catch (NumberFormatException e) { return def; }
    }

    private Vector apiVec(Map<String, String> a, String key, Vector def) {
        String v = a.get(key);
        if (v == null) return def;
        String[] p = v.split(",");
        if (p.length != 3) return def;
        try {
            return new Vector(Double.parseDouble(p[0]), Double.parseDouble(p[1]), Double.parseDouble(p[2]));
        } catch (NumberFormatException e) { return def; }
    }

    private Location apiLoc(CommandSender sender, Map<String, String> a, String key) {
        Location base = apiBase(sender);
        World world = base == null ? null : base.getWorld();
        if (a.containsKey("world")) {
            World w = Bukkit.getWorld(a.get("world"));
            if (w == null) return null;
            world = w;
            if (base == null) base = new Location(w, 0, 0, 0);
        }
        if (world == null) return null;
        String v = a.get(key);
        if (v == null) return base == null ? null : base.clone();
        String[] p = v.split(",");
        if (p.length != 3) return null;
        try {
            return new Location(world,
                    apiCoord(p[0], base.getX()), apiCoord(p[1], base.getY()), apiCoord(p[2], base.getZ()));
        } catch (NumberFormatException e) { return null; }
    }

    private static double apiCoord(String tok, double base) {
        tok = tok.trim();
        if (tok.startsWith("~")) {
            String rest = tok.substring(1);
            return rest.isEmpty() ? base : base + Double.parseDouble(rest);
        }
        return Double.parseDouble(tok);
    }

    private Location apiBase(CommandSender sender) {
        if (sender instanceof Player p) return p.getLocation();
        if (sender instanceof org.bukkit.command.BlockCommandSender b) {
            return b.getBlock().getLocation().add(0.5, 0, 0.5);
        }
        World w = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        return w == null ? null : w.getSpawnLocation();
    }

    private void players(Player player, String[] args) {
        if (args.length < 2) {
            Format.send(player, "§epush: " + onOff(physics.isPlayerPush())
                    + " §ewalk: " + onOff(physics.isPlayerWalk())
                    + " §esolid: " + onOff(physics.isSolidMode())
                    + " §ehybrid: " + onOff(physics.isHybridMode())
                    + " §ecarry: " + onOff(physics.isCarryMode()));
            Format.send(player, "§7/skp players <push|walk|solid|hybrid|carry|carry_velocity|hold> [on|off]");
            return;
        }
        String which = args[1].toLowerCase();
        boolean current;
        switch (which) {
            case "push" -> current = physics.isPlayerPush();
            case "walk" -> current = physics.isPlayerWalk();
            case "solid" -> current = physics.isSolidMode();
            case "hybrid" -> current = physics.isHybridMode();
            case "carry" -> current = physics.isCarryMode();
            case "hold" -> current = physics.isHoldMode(player.getUniqueId());
            case "carry_velocity", "carryvelocity" -> current = physics.isCarryVelocity();
            default -> {
                Format.send(player, "§cUse: /skp players <push|walk|solid|hybrid|carry|carry_velocity|hold> [on|off]");
                return;
            }
        }
        boolean on = args.length >= 3 ? parseOnOff(args[2], !current) : !current;

        switch (which) {
            case "push" -> {
                physics.setPlayerPush(on);
                Format.send(player, "§7Players push blocks: " + onOff(on));
            }
            case "walk" -> {
                physics.setPlayerWalk(on);
                Format.send(player, "§7Stand-on shulker colliders: " + onOff(on));
            }
            case "solid" -> {
                physics.setSolidMode(on);
                Format.send(player, "§7Solid mode §8(real blocks, always)§7: " + onOff(on)
                        + (on ? " §7grid-snapped; heavier while moving" : ""));
            }
            case "hybrid" -> {
                physics.setHybridMode(on);
                Format.send(player, "§7Hybrid mode §8(real blocks at rest)§7: " + onOff(on));
            }
            case "hold" -> {
                boolean now = physics.isHoldMode(player.getUniqueId()) != on
                        ? physics.toggleHoldMode(player.getUniqueId())
                        : physics.isHoldMode(player.getUniqueId());
                Format.send(player, "§7F-to-hold: " + onOff(now)
                        + " §7look at a physics block and press F to pick it up or drop it");
            }
            case "carry_velocity", "carryvelocity" -> {
                physics.setCarryVelocity(on);
                Format.send(player, "§7Velocity carry: " + onOff(on)
                        + " §7riders are pushed by velocity instead of teleported (smoother)");
            }
            case "carry" -> {
                physics.setCarryMode(on);
                Format.send(player, "§7Moving-platform carry: " + onOff(on)
                        + " §7pair with walk/solid/hybrid so you have something to stand on");
            }
        }
    }

    private void setCorner(Player player, boolean first) {
        Block block = player.getLocation().getBlock();
        int[] c = first
                ? selections.setCorner1(player.getUniqueId(), block)
                : selections.setCorner2(player.getUniqueId(), block);
        Format.send(player, "§b" + (first ? "pos1" : "pos2") + " §7set to §f"
                + c[0] + ", " + c[1] + ", " + c[2] + " §7(your position)");
    }

    private void showSelection(Player player) {
        Optional<Region> reg = selections.region(player.getUniqueId());
        if (reg.isEmpty()) {
            Format.send(player, "§cNo complete selection. Set both corners with the wand or /skp pos1|pos2.");
            return;
        }
        Region r = reg.get();
        Format.send(player, "§eSelection: §f" + r.volume() + " §eblocks in §f" + r.world().getName());
    }

    private void fill(Player player) {
        Optional<Region> reg = selections.region(player.getUniqueId());
        if (reg.isEmpty()) {
            Format.send(player, "§cSet both corners first (wand or /skp pos1|pos2).");
            return;
        }
        Region r = reg.get();
        if (r.volume() > MAX_FILL_VOLUME) {
            Format.send(player, "§cSelection too large for fill (" + r.volume() + " > "
                    + MAX_FILL_VOLUME + " blocks - each becomes its own body). Try §e/skp weld§c or select less.");
            return;
        }

        World world = r.world();
        int spawned = 0;
        boolean hitCap = false;
        for (int x = r.minX(); x <= r.maxX(); x++) {
            for (int y = r.minY(); y <= r.maxY(); y++) {
                for (int z = r.minZ(); z <= r.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.getType().isSolid()) continue;
                    if (physics.atCapacity()) { hitCap = true; break; }
                    BlockData data = block.getBlockData();
                    if (physics.spawn(SpawnOptions.of(
                            new Location(world, x + 0.5, y + 0.5, z + 0.5), data)
                            .velocity(new Vector(0, 0, 0))) == null) { hitCap = true; break; }
                    block.setType(Material.AIR, false);
                    spawned++;
                }
                if (hitCap) break;
            }
            if (hitCap) break;
        }

        physics.setRunning(true);
        Format.send(player, "§aFilled §f" + spawned + "§a block(s) into physics bodies"
                + (hitCap ? " §c(stopped at cap)" : "") + ". Engine started.");
    }

    private void solidify(Player player) {
        Optional<Region> reg = selections.region(player.getUniqueId());
        if (reg.isEmpty()) {
            Format.send(player, "§cSet a selection first (wand or /skp pos1|pos2).");
            return;
        }
        Region r = reg.get();
        int placed = physics.landRegion(r.world(),
                r.minX(), r.minY(), r.minZ(), r.maxX(), r.maxY(), r.maxZ());
        Format.send(player, placed > 0
                ? "§aSolidified §f" + placed + "§a block(s) back into the world"
                : "§7No physics blocks in the selection");
    }

    private void weld(Player player) {
        Optional<Region> reg = selections.region(player.getUniqueId());
        if (reg.isEmpty()) {
            Format.send(player, "§cSet both corners first (wand or /skp pos1|pos2).");
            return;
        }
        Region r = reg.get();
        World world = r.world();

        List<PhysicsManager.WeldCell> cells = new ArrayList<>();
        for (int x = r.minX(); x <= r.maxX(); x++) {
            for (int y = r.minY(); y <= r.maxY(); y++) {
                for (int z = r.minZ(); z <= r.maxZ(); z++) {
                    Block block = world.getBlockAt(x, y, z);
                    if (!block.getType().isSolid()) continue;
                    cells.add(new PhysicsManager.WeldCell(x, y, z, block.getBlockData()));
                }
            }
        }

        if (cells.isEmpty()) {
            Format.send(player, "§cNo solid blocks in the selection to weld.");
            return;
        }
        String refusal = physics.capacityRefusal(cells.size());
        if (refusal != null) {
            Format.send(player, "§c" + refusal);
            return;
        }

        if (physics.weld(world, cells) == null) {
            Format.send(player, "§cCouldn't weld that, nothing was changed.");
            return;
        }
        for (PhysicsManager.WeldCell c : cells) {
            world.getBlockAt(c.x(), c.y(), c.z()).setType(Material.AIR, false);
        }
        physics.setRunning(true);
        Format.send(player, "§aWelded §f" + cells.size()
                + "§a block(s) into one rigid body. Engine started.");
    }

    private static final String TOOL_LIST =
            "gun|wand|weld|glue|freezeray|dupe|painter|antigrav|magnet|rope|hinge|piston|thruster|seat";

    private void tool(Player player, String[] args) {
        if (args.length < 2) {
            Format.send(player, "§eUse: /skp tool <" + TOOL_LIST + ">");
            return;
        }
        ItemStack item;
        switch (args[1].toLowerCase()) {
            case "gun" -> item = PhysicsItems.gun(plugin);
            case "wand" -> item = PhysicsItems.wand(plugin);
            case "weld" -> item = PhysicsItems.weld(plugin);
            case "glue" -> item = PhysicsItems.glue(plugin);
            case "freezeray", "freeze" -> item = PhysicsItems.freezeRay(plugin);
            case "dupe", "duplicator" -> item = PhysicsItems.duplicator(plugin);
            case "painter", "paint" -> item = PhysicsItems.painter(plugin);
            case "antigrav", "antigravity" -> item = PhysicsItems.antigrav(plugin);
            case "magnet" -> item = PhysicsItems.magnet(plugin);
            case "rope", "pin", "chain" -> item = PhysicsItems.rope(plugin);
            case "hinge" -> item = PhysicsItems.hinge(plugin);
            case "piston", "slider" -> item = PhysicsItems.piston(plugin);
            case "thruster", "thrust" -> item = PhysicsItems.thruster(plugin);
            case "seat" -> item = PhysicsItems.seat(plugin);
            default -> {
                Format.send(player, "§cUnknown tool: " + args[1] + " (" + TOOL_LIST + ")");
                return;
            }
        }
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack drop : leftover.values()) {
            player.getWorld().dropItem(player.getLocation(), drop);
        }
        Format.send(player, "§aGave you the §f" + args[1].toLowerCase());
    }

    private static final String SET_VARS = "speed|thrust|mass|bounce|friction|lift|glow";

    private void setVar(Player player, String[] args) {
        if (args.length < 3) {
            Format.send(player, "§eUse: /skp set <" + SET_VARS + "> <value>");
            Format.send(player, "§7Aim at the physics object you want to edit, then run it.");
            return;
        }
        PhysicsManager.PartHit hit = physics.pickPartAimed(player, TARGET_RANGE);
        if (hit == null) {
            plugin.format().send(player, "command.aim-to-edit");
            return;
        }
        Format.send(player, physics.setBodyVar(hit.body(), args[1], args[2]));
    }

    private void clear(Player player, String[] args) {
        if (args.length < 2) {
            physics.clear();
            plugin.format().send(player, "command.cleared-all");
            return;
        }
        Material mat = Material.matchMaterial(args[1]);
        if (mat == null || !mat.isBlock()) {
            Format.send(player, "§cNot a block: §f" + args[1]);
            return;
        }
        int n = physics.clear(mat);
        String name = mat.name().toLowerCase(Locale.ROOT);
        Format.send(player, n > 0
                ? "§aCleared §f" + n + "§a loose " + name + " block" + (n == 1 ? "" : "s")
                        + " §7(welded builds left alone)"
                : "§7No loose " + name + " blocks to clear");
    }

    private void owner(Player player, String[] args) {
        PhysicsManager.PartHit hit = physics.pickPartAimed(player, TARGET_RANGE);
        if (hit == null) {
            plugin.format().send(player, "command.aim-to-own");
            return;
        }
        if (args.length < 2) {
            java.util.UUID cur = physics.ownerOf(hit.body());
            String name = cur == null ? "§7nobody (anyone may pilot)"
                    : "§f" + java.util.Optional.ofNullable(Bukkit.getOfflinePlayer(cur).getName()).orElse(cur.toString());
            Format.send(player, "§eOwner: " + name);
            Format.send(player, "§7/skp owner <player|me|clear>");
            return;
        }
        String who = args[1];
        if (who.equalsIgnoreCase("clear") || who.equalsIgnoreCase("none")) {
            physics.setOwner(hit.body(), null);
            plugin.format().send(player, "ride.owner-cleared");
            return;
        }
        Player target = who.equalsIgnoreCase("me") ? player : Bukkit.getPlayerExact(who);
        if (target == null) {
            Format.send(player, "§cNo online player called §f" + who);
            return;
        }
        physics.setOwner(hit.body(), target.getUniqueId());
        Format.send(player, "§aOwner set to §f" + target.getName()
                + " §f(only they can take the helm)");
    }

    private void stats(Player player) {
        for (String line : physics.statsLines()) Format.send(player, line);
    }

    private void threads(Player player) {
        boolean on = physics.toggleThreadHud(player.getUniqueId());
        if (on) {
            Format.send(player, "§a⚙ Thread bar ON. §fLive split of the per-body math across cores");
            Format.send(player, "§7threads: §f" + physics.threadCount()
                    + " batch: §f" + physics.threadBatch()
                    + " parallel: " + (physics.isParallel() ? "§aon" : "§coff")
                    + " §8(physics.threading.* in config.yml)");
        } else {
            plugin.format().send(player, "command.threads-off");
        }
    }

    private void verbose(Player player, String[] args) {
        boolean on = args.length >= 2 ? parseOnOff(args[1], !physics.isVerbose()) : !physics.isVerbose();
        physics.setVerbose(on);
        Format.send(player, on
                ? "§eVerbose native logs §aon. §fLibbulletjme will log every body it creates"
                : "§7Verbose native logs §coff. §fEngine chatter hidden (warnings still shown)");
    }

    private void cloneCmd(Player player) {
        PhysicsManager.PartHit hit = physics.pickPartAimed(player, TARGET_RANGE);
        if (hit == null) {
            plugin.format().send(player, "command.aim-to-clone");
            return;
        }
        PhysicsBody copy = physics.cloneBody(hit.body());
        if (copy == null) {
            plugin.format().send(player, "command.clone-failed");
            return;
        }
        physics.setRunning(true);
        plugin.format().send(player, "command.cloned");
    }

    private void summon(Player player, String[] args) {
        Material mat = null;
        if (args.length >= 2) {
            mat = Material.matchMaterial(args[1]);
            if (mat == null || !mat.isBlock() || mat.isAir()) {
                Format.send(player, "§cNot a placeable block: §f" + args[1]);
                return;
            }
        }
        int count = 1;
        if (args.length >= 3) {
            try {
                count = Math.max(1, Math.min(MAX_SUMMON, Integer.parseInt(args[2])));
            } catch (NumberFormatException e) {
                Format.send(player, "§cCount must be a number: " + args[2]);
                return;
            }
        }

        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int spawned = 0;
        for (int i = 0; i < count; i++) {
            if (physics.atCapacity()) break;
            Material m = mat != null ? mat : PALETTE[rng.nextInt(PALETTE.length)];

            Location loc = player.getLocation().clone()
                    .add(rng.nextDouble(-0.35, 0.35), 3.0 + i * 1.2, rng.nextDouble(-0.35, 0.35));
            physics.spawn(SpawnOptions.of(loc, m.createBlockData()));
            spawned++;
        }

        if (spawned == 0) {
            Format.send(player, "§cBlock cap reached (" + physics.capacity() + "). Clear some first.");
            return;
        }
        physics.setRunning(true);
        String what = mat != null ? mat.name().toLowerCase(Locale.ROOT) : "random";
        Format.send(player, "§aSummoned §f" + spawned + "§a " + what + " block"
                + (spawned == 1 ? "" : "s"));
    }

    private void pull(Player player) {
        Optional<PhysicsBody> target = physics.nearest(player.getEyeLocation(), PULL_RANGE);
        if (target.isEmpty()) {
            Format.send(player, "§cNo physics block within " + (int) PULL_RANGE + " blocks");
            return;
        }
        PhysicsBody b = target.get();
        Vector dir = player.getEyeLocation().toVector().subtract(b.location().toVector());
        if (dir.lengthSquared() < 1e-4) return;
        b.applyImpulse(dir.normalize().multiply(PULL_STRENGTH));
        physics.setRunning(true);
        Format.send(player, "§aPulled the nearest physics block toward you");
    }

    private void launch(Player player) {
        Optional<PhysicsBody> target = physics.nearest(player.getLocation(), LAUNCH_RANGE);
        if (target.isEmpty()) {
            Format.send(player, "§cNo physics block within " + (int) LAUNCH_RANGE + " blocks");
            return;
        }
        target.get().applyImpulse(new Vector(0, LAUNCH_STRENGTH, 0));
        physics.setRunning(true);
        Format.send(player, "§aLaunched the nearest physics block skyward");
    }

    private void explode(Player player, String[] args) {
        double power = EXPLODE_POWER;
        if (args.length >= 2) {
            try {
                power = Math.max(0.1, Math.min(100.0, Double.parseDouble(args[1])));
            } catch (NumberFormatException e) {
                Format.send(player, "§cPower must be a number: " + args[1]);
                return;
            }
        }
        Location origin = player.getLocation();
        int hit = 0;
        for (PhysicsBody b : physics.bodies()) {
            Location bl = b.location();
            if (bl.getWorld() == null || !bl.getWorld().equals(origin.getWorld())) continue;
            Vector dir = bl.toVector().subtract(origin.toVector());
            double dist = dir.length();
            if (dist > EXPLODE_RANGE) continue;
            double falloff = 1.0 - dist / EXPLODE_RANGE;
            if (dist < 0.01) {
                dir = new Vector(0, 1, 0);
            } else {
                dir.multiply(1.0 / dist);
            }
            b.applyImpulse(dir.multiply(power * falloff).add(new Vector(0, power * 0.35 * falloff, 0)));
            hit++;
        }
        physics.setRunning(true);
        Format.send(player, "§6Boom! §aBlasted §f" + hit + "§a block" + (hit == 1 ? "" : "s"));
    }

    private void freeze(Player player) {
        int result = physics.freezeNear(player.getLocation(), FREEZE_RANGE);
        if (result == 0) {
            Format.send(player, "§cNo physics blocks within " + (int) FREEZE_RANGE + " blocks");
        } else if (result > 0) {
            Format.send(player, "§bFroze §f" + result + "§b block" + (result == 1 ? "" : "s") + " around you");
        } else {
            int n = -result;
            Format.send(player, "§aThawed §f" + n + "§a block" + (n == 1 ? "" : "s") + " around you");
        }
    }

    private void thaw(Player player) {
        int n = physics.thawAll();
        Format.send(player, n > 0
                ? "§aThawed §f" + n + "§a block" + (n == 1 ? "" : "s")
                : "§cNothing is frozen");
    }

    private void gravity(Player player, String[] args) {
        if (args.length < 2) {
            showGravity(player, "§eGravity");
            Format.send(player, "§7/skp gravity <y> <x> <y> <z> reset zero");
            return;
        }
        String a = args[1].toLowerCase();
        if (a.equals("reset") || a.equals("default")) {
            physics.resetGravity();
            showGravity(player, "§aGravity reset");
            return;
        }
        if (a.equals("zero") || a.equals("off") || a.equals("none")) {
            physics.setGravity(0f, 0f, 0f);
            Format.send(player, "§aGravity set to zero - floaty mode");
            return;
        }
        try {
            if (args.length >= 4) {
                physics.setGravity(Float.parseFloat(args[1]), Float.parseFloat(args[2]), Float.parseFloat(args[3]));
            } else {
                physics.setGravity(0f, Float.parseFloat(args[1]), 0f);
            }
        } catch (NumberFormatException e) {
            Format.send(player, "§cUsage: /skp gravity <y> <x> <y> <z> reset zero");
            return;
        }
        showGravity(player, "§aGravity set");
    }

    private void showGravity(Player player, String prefix) {
        Vector g = physics.getGravity();
        Format.send(player, String.format("%s: §f%.2f, %.2f, %.2f §7(x, y, z)",
                prefix, g.getX(), g.getY(), g.getZ()));
    }

    private void reload(Player player) {
        plugin.reloadAll();
        plugin.format().send(player, "command.reloaded");
    }

    private void build(Player player) {
        boolean on = physics.toggleBuild(player.getUniqueId());
        plugin.format().send(player, on ? "build.enabled" : "build.disabled");
    }

    private void weightMap(Player player) {
        boolean on = !physics.isWeightMap();
        physics.setWeightMap(on);
        Format.send(player, on
                ? "§eWeight map ON. §fBlocks shown as glass tinted by weight (blue = light, red/black = heavy)."
                : "§7Weight map OFF. §fBlocks restored.");
    }

    private void info(Player player) {
        Vector g = physics.getGravity();
        String cap = physics.capacity() > 0 ? String.valueOf(physics.capacity()) : "∞";
        Format.send(player, "§6SkPhysics §fphysics status");
        Format.send(player, "§7engine: " + (physics.isRunning() ? "§arunning" : "§cstopped")
                + " bodies: §f" + physics.count() + "§7/§f" + cap);
        Format.send(player, String.format("§7gravity: §f%.2f, %.2f, %.2f", g.getX(), g.getY(), g.getZ()));
        Format.send(player, "§7player-push: " + onOff(physics.isPlayerPush())
                + " player-walk: " + onOff(physics.isPlayerWalk()));
    }

    private void help(Player player) {
        Format.send(player, "§6SkPhysics §7commands:");
        Format.send(player, "§esummon [block] [n], §estart, §estop, §einfo, §elist, §eclear [block]");
        Format.send(player, "§epush, §epull, §elaunch, §eexplode [power], §efreeze, §ethaw, §eremove");
        Format.send(player, "§escatter, §egather, §erain <block>, §etower <block>, §ering <block>, §espin, §ewake, §eragdoll [player] [--blocks|--full], §efloat, §eglow, §etimescale <x>");
        Format.send(player, "§7connect tools: §etool rope|hinge|piston|thruster §f(chains, doors, wheels, propulsion)");
        Format.send(player, "§egravity <y|x y z|reset|zero>, §eplayers <push|walk> <on|off>");
        Format.send(player, "§epos1, §epos2 §7(both set at your position), §esel, §efill, §eweld, §esolidify, §etool <gun|wand|weld|glue|freezeray|dupe>");
        Format.send(player, "§eset <speed|thrust|mass|bounce|friction|lift|glow> <value> §f(edits the object you're aiming at)");
        Format.send(player, "§eclone §fmakes an exact copy of the object you're aiming at, rotation and spin included");
        Format.send(player, "§ereload, §ebuild, §eweightmap, §everbose [on|off], §ethreads, §estats, §egravity");
    }

    private void scatter(Player player, String[] args) {
        double power = argDouble(args, 1, 12, 0.1, 100);
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int n = 0;
        for (PhysicsBody b : physics.bodies()) {
            b.applyImpulse(new Vector(rng.nextDouble(-1, 1), rng.nextDouble(0.2, 1), rng.nextDouble(-1, 1))
                    .normalize().multiply(power));
            n++;
        }
        physics.setRunning(true);
        Format.send(player, "§6Scattered §f" + n + "§6 block(s)");
    }

    private void gather(Player player, String[] args) {
        double power = argDouble(args, 1, 8, 0.1, 100);
        Location o = player.getEyeLocation();
        int n = 0;
        for (PhysicsBody b : physics.bodies()) {
            if (b.world() == null || !b.world().equals(o.getWorld())) continue;
            Vector dir = o.toVector().subtract(b.location().toVector());
            if (dir.lengthSquared() < 1e-4) continue;
            b.applyImpulse(dir.normalize().multiply(power));
            n++;
        }
        physics.setRunning(true);
        Format.send(player, "§bGathered §f" + n + "§b block(s) toward you");
    }

    private void rain(Player player, String[] args) {
        Material mat = parseBlock(player, args, 1);
        if (mat == null) return;
        int count = (int) argDouble(args, 2, 20, 1, MAX_SUMMON);
        World world = player.getWorld();
        Location c = player.getLocation();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int spawned = 0;
        for (int i = 0; i < count && !physics.atCapacity(); i++) {
            Location loc = new Location(world,
                    c.getX() + rng.nextDouble(-8, 8), c.getY() + rng.nextDouble(12, 22), c.getZ() + rng.nextDouble(-8, 8));
            physics.spawn(SpawnOptions.of(loc, mat.createBlockData()));
            spawned++;
        }
        physics.setRunning(true);
        Format.send(player, "§9Raining §f" + spawned + "§9 " + mat.name().toLowerCase(Locale.ROOT) + " block(s)");
    }

    private void tower(Player player, String[] args) {
        Material mat = parseBlock(player, args, 1);
        if (mat == null) return;
        int height = (int) argDouble(args, 2, 8, 1, MAX_SUMMON);
        Location base = player.getLocation().clone().add(0, 2, 0);
        int spawned = 0;
        for (int i = 0; i < height && !physics.atCapacity(); i++) {
            physics.spawn(SpawnOptions.of(base.clone().add(0, i * 1.05, 0), mat.createBlockData())
                    .velocity(new Vector(0, 0, 0)).angularVelocity(new Vector(0, 0, 0)));
            spawned++;
        }
        physics.setRunning(true);
        Format.send(player, "§eStacked a tower of §f" + spawned);
    }

    private void ring(Player player, String[] args) {
        Material mat = parseBlock(player, args, 1);
        if (mat == null) return;
        int count = (int) argDouble(args, 2, 12, 1, MAX_SUMMON);
        Location c = player.getLocation().clone().add(0, 2, 0);
        double radius = Math.max(2.0, count / 6.0);
        int spawned = 0;
        for (int i = 0; i < count && !physics.atCapacity(); i++) {
            double a = 2 * Math.PI * i / count;
            Location loc = c.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            physics.spawn(SpawnOptions.of(loc, mat.createBlockData()).velocity(new Vector(0, 0, 0)));
            spawned++;
        }
        physics.setRunning(true);
        Format.send(player, "§dSpawned a ring of §f" + spawned);
    }

    private void spin(Player player, String[] args) {
        double power = argDouble(args, 1, 8, 0.1, 40);
        Optional<PhysicsBody> target = physics.nearest(player.getLocation(), 16);
        if (target.isEmpty()) {
            Format.send(player, "§cNo physics block within 16 blocks");
            return;
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        target.get().setAngularVelocity(new Vector(rng.nextDouble(-1, 1), rng.nextDouble(-1, 1), rng.nextDouble(-1, 1))
                .normalize().multiply(power));
        physics.setRunning(true);
        Format.send(player, "§aSpun the nearest block");
    }

    private void ragdoll(Player player, String[] args) {
        org.bukkit.OfflinePlayer skin = player;
        boolean full = false, blocks = false;
        for (int i = 1; i < args.length; i++) {
            if (args[i].equalsIgnoreCase("--full")) { full = true; continue; }
            if (args[i].equalsIgnoreCase("--blocks")) { blocks = true; continue; }
            Player online = Bukkit.getPlayerExact(args[i]);
            skin = online != null ? online : Bukkit.getOfflinePlayer(args[i]);
        }
        boolean fullRes = full;
        String key = plugin.getConfig().getString("ragdoll.mineskin-key", "").trim();
        boolean useHeads = !full && !blocks && !key.isEmpty();
        boolean noKey = !full && !blocks && key.isEmpty();
        java.io.File cache = new java.io.File(plugin.getDataFolder(), "skins");
        org.bukkit.Location eye = player.getLocation();
        Vector fwd = eye.getDirection().setY(0);
        if (fwd.lengthSquared() < 1e-6) fwd = new Vector(0, 0, 1);
        org.bukkit.Location feet = eye.clone().add(fwd.normalize().multiply(2));
        feet.setYaw(eye.getYaw() + 180f);
        feet.setPitch(0f);
        org.bukkit.OfflinePlayer skinOf = skin;
        com.destroystokyo.paper.profile.PlayerProfile profile = skin.getPlayerProfile();
        Format.send(player, "§7Fetching skin of §f" + skin.getName() + "§7..."
                + (useHeads ? " §8(first use of a skin uploads 10 heads to MineSkin, ~1 min)" : ""));

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            SkinVoxels.Skin s = SkinVoxels.download(profile, fullRes, cache);
            List<String> heads = null;
            String note = s == null ? " §7(skin unavailable, using plain clothes)"
                    : noKey ? " §7(no ragdoll.mineskin-key in config.yml, using blocks)" : "";
            if (useHeads && s != null) {
                try {
                    heads = SkinHeads.heads(s, key, cache);
                } catch (Exception e) {
                    plugin.getLogger().warning("Ragdoll head generation failed: " + e.getMessage());
                    note = " §7(head generation failed, using blocks - see console)";
                }
            }
            List<String> h = heads;
            String n = note;
            Bukkit.getScheduler().runTask(plugin, () -> {
                physics.spawnRagdoll(skinOf, feet, null, s, h);
                physics.setRunning(true);
                Format.send(player, "§aSummoned a ragdoll of §f" + skinOf.getName() + n);
            });
        });
    }

    private void wake(Player player) {
        int n = 0;
        for (PhysicsBody b : physics.bodies()) { b.wake(); n++; }
        physics.setRunning(true);
        Format.send(player, "§aWoke §f" + n + "§a block(s)");
    }

    private void floatCmd(Player player, String[] args) {
        boolean on = args.length >= 2 ? parseOnOff(args[1], !physics.anyFloating()) : !physics.anyFloating();
        physics.setFloatAll(on);
        physics.setRunning(true);
        Format.send(player, on ? "§bAnti-gravity ON. §fAll blocks float" : "§7Anti-gravity OFF");
    }

    private void glow(Player player, String[] args) {
        boolean on = args.length < 2 || parseOnOff(args[1], true);
        physics.setGlowAll(on);
        Format.send(player, on ? "§eAll blocks glowing" : "§7Glow off");
    }

    private void timescale(Player player, String[] args) {
        if (args.length < 2) {
            Format.send(player, String.format("§eTime scale: §f%.2fx §7(/skp timescale <0.1-3|reset>)",
                    physics.getTimeScale()));
            return;
        }
        if (args[1].equalsIgnoreCase("reset")) {
            physics.setTimeScale(1.0f);
        } else {
            try {
                physics.setTimeScale(Float.parseFloat(args[1]));
            } catch (NumberFormatException e) {
                Format.send(player, "§cUsage: /skp timescale <0.1-3|reset>");
                return;
            }
        }
        Format.send(player, String.format("§aTime scale set to §f%.2fx", physics.getTimeScale()));
    }

    private Material parseBlock(Player player, String[] args, int idx) {
        if (args.length <= idx) {
            Format.send(player, "§cSpecify a block, e.g. §fstone");
            return null;
        }
        Material m = Material.matchMaterial(args[idx]);
        if (m == null || !m.isBlock() || m.isAir()) {
            Format.send(player, "§cNot a placeable block: §f" + args[idx]);
            return null;
        }
        return m;
    }

    private static double argDouble(String[] args, int idx, double def, double min, double max) {
        if (args.length <= idx) return def;
        try {
            return Math.max(min, Math.min(max, Double.parseDouble(args[idx])));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    private static String onOff(boolean on) {
        return on ? "§aon" : "§coff";
    }

    private static boolean parseOnOff(String s, boolean fallback) {
        String v = s.toLowerCase();
        if (v.equals("on") || v.equals("true") || v.equals("yes")) return true;
        if (v.equals("off") || v.equals("false") || v.equals("no")) return false;
        return fallback;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2) {
            String sub = args[0].toLowerCase();
            if (sub.equals("players")) {
                return filter(List.of("push", "walk", "solid", "hybrid", "carry", "carry_velocity", "hold"), args[1]);
            }
            if (sub.equals("tool")) {
                return filter(List.of("gun", "wand", "weld", "glue", "freezeray", "dupe",
                        "painter", "antigrav", "magnet", "rope", "hinge", "piston", "thruster", "seat"), args[1]);
            }
            if (sub.equals("gravity") || sub.equals("grav")) {
                return filter(List.of("reset", "zero", "-9.81", "0", "-20"), args[1]);
            }
            if (sub.equals("timescale") || sub.equals("slowmo") || sub.equals("speed")) {
                return filter(List.of("0.25", "0.5", "1", "2", "reset"), args[1]);
            }
            if (sub.equals("float") || sub.equals("glow") || sub.equals("verbose")) {
                return filter(List.of("on", "off"), args[1]);
            }
            if (sub.equals("api")) {
                return filter(API_ACTIONS, args[1]);
            }
            if (sub.equals("set")) {
                return filter(List.of("speed", "thrust", "mass", "bounce", "friction", "lift", "glow"), args[1]);
            }
            if (sub.equals("summon") || sub.equals("spawn") || sub.equals("rain")
                    || sub.equals("tower") || sub.equals("ring") || sub.equals("clear")) {
                return capped(filter(blockNames(), args[1]), 60);
            }
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("players")) {
            return filter(List.of("on", "off"), args[2]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("set") && args[1].equalsIgnoreCase("glow")) {
            return filter(List.of("on", "off"), args[2]);
        }
        return new ArrayList<>();
    }

    private static List<String> blockNames() {
        List<String> names = blockNames;
        if (names == null) {
            List<String> list = new ArrayList<>();
            for (Material m : Material.values()) {
                if (!m.isLegacy() && m.isBlock() && !m.isAir()) {
                    list.add(m.name().toLowerCase(Locale.ROOT));
                }
            }
            list.sort(null);
            blockNames = names = list;
        }
        return names;
    }

    private static List<String> filter(List<String> options, String prefix) {
        String p = prefix.toLowerCase();
        List<String> out = new ArrayList<>();
        for (String o : options) if (o.startsWith(p)) out.add(o);
        return out;
    }

    private static List<String> capped(List<String> list, int max) {
        return list.size() <= max ? list : list.subList(0, max);
    }
}
