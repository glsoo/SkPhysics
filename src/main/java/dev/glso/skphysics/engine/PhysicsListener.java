package dev.glso.skphysics.engine;

import dev.glso.skphysics.format.Format;
import dev.glso.skphysics.engine.api.PhysicsBody;
import dev.glso.skphysics.engine.api.SpawnOptions;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class PhysicsListener implements Listener {
    private final EnginePlugin plugin;
    private final PhysicsManager physics;
    private final Selections selections;

    private final Map<UUID, UUID> gluePrimary = new HashMap<>();

    private final Map<UUID, Pending> pending = new HashMap<>();

    private record Pending(String type, UUID bodyId, double x, double y, double z) {}

    private final Map<UUID, long[]> lastBuild = new HashMap<>();
    private static final long BUILD_COOLDOWN_MS = 110;

    private final Map<UUID, long[]> lastToolClick = new HashMap<>();
    private static final long TOOL_DEBOUNCE_MS = 120;

    private static final float SCROLL_STEP = 1.0f;

    private static final double LAUNCH_STRENGTH = 18.0;
    private static final double WELD_RANGE = 12.0;
    private static final double GLUE_RANGE = 14.0;
    private static final double GLUE_RADIUS = 1.6;
    private static final double GRAB_RANGE = 24.0;
    private static final double GRAB_RADIUS = 1.6;
    private static final double CONNECT_RANGE = 24.0;
    private static final double BUILD_RANGE = 8.0;
    private static final double MAGNET_RANGE = 20.0;
    private static final double MAGNET_STRENGTH = 6.0;
    private static final double MAGNET_HOLD_DIST = 3.0;

    private static final Material[] PAINT_PALETTE = {
            Material.RED_STAINED_GLASS, Material.ORANGE_STAINED_GLASS, Material.YELLOW_STAINED_GLASS,
            Material.LIME_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS, Material.PURPLE_STAINED_GLASS,
            Material.PINK_STAINED_GLASS, Material.WHITE_CONCRETE, Material.GLOWSTONE, Material.SEA_LANTERN
    };

    public PhysicsListener(EnginePlugin plugin, PhysicsManager physics, Selections selections) {
        this.plugin = plugin;
        this.physics = physics;
        this.selections = selections;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Player player = event.getPlayer();
        Action action = event.getAction();
        String tool = PhysicsItems.toolOf(plugin, event.getItem());
        if (tool == null) {
            noTool(player, action, event);
            return;
        }

        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;

        if ((left || right) && toolDoubleFire(player.getUniqueId(), right)) {
            event.setCancelled(true);
            return;
        }

        if (PhysicsItems.SEAT.equals(tool)) {
            if (!right) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPartAimed(player, WELD_RANGE);
            if (hit == null) actionBar(player, plugin.format().raw("tool.aim-at-block"));
            else actionBar(player, physics.toggleManualSeat(hit.body(), hit.index())
                    ? "§amade a seat, §fright-click it to ride"
                    : "§7seat removed");
            return;
        }

        if (PhysicsItems.WAND.equals(tool)) {
            Block block = event.getClickedBlock();
            if (block == null) return;
            event.setCancelled(true);
            if (action == Action.LEFT_CLICK_BLOCK) {
                int[] c = selections.setCorner1(player.getUniqueId(), block);
                actionBar(player, "§bpos1 §7set to §f" + c[0] + ", " + c[1] + ", " + c[2]);
            } else if (action == Action.RIGHT_CLICK_BLOCK) {
                int[] c = selections.setCorner2(player.getUniqueId(), block);
                actionBar(player, "§bpos2 §7set to §f" + c[0] + ", " + c[1] + ", " + c[2]);
            }
            return;
        }

        if (PhysicsItems.WELD.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPartAimed(player, WELD_RANGE);
            if (hit == null) {
                actionBar(player, plugin.format().raw("tool.aim-at-block"));
            } else if (left) {
                int placed = physics.landToGrid(hit.body());
                actionBar(player, placed > 0
                        ? "§alanded §f" + placed + "§a block(s) to the grid"
                        : plugin.format().raw("tool.land-failed"));
            } else if (physics.unweldPart(hit.body(), hit.index())) {
                actionBar(player, plugin.format().raw("tool.detached"));
            } else {
                actionBar(player, plugin.format().raw("tool.single-block"));
            }
            return;
        }

        if (PhysicsItems.GLUE.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            glue(player, right);
            return;
        }

        if (PhysicsItems.FREEZE_RAY.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPart(player, GRAB_RANGE, GRAB_RADIUS);
            if (hit == null) {
                actionBar(player, plugin.format().raw("tool.aim-at-block"));
            } else {
                boolean frozen = physics.freezeToggle(hit.body());
                physics.blueTint(hit.body());
                actionBar(player, frozen ? plugin.format().raw("tool.frozen") : plugin.format().raw("tool.thawed"));
            }
            return;
        }

        if (PhysicsItems.DUPLICATOR.equals(tool)) {
            if (!right) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPart(player, GRAB_RANGE, GRAB_RADIUS);
            if (hit == null) {
                actionBar(player, plugin.format().raw("tool.aim-at-block"));
            } else {
                physics.duplicate(hit.body());
                physics.setRunning(true);
                actionBar(player, plugin.format().raw("tool.duplicated"));
            }
            return;
        }

        if (PhysicsItems.PAINTER.equals(tool)) {
            if (!right) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPartAimed(player, GRAB_RANGE);
            if (hit == null) {
                actionBar(player, plugin.format().raw("tool.aim-at-block"));
            } else {
                ItemStack off = player.getInventory().getItemInOffHand();
                BlockData bd = (off.getType().isBlock() && !off.getType().isAir())
                        ? off.getType().createBlockData()
                        : PAINT_PALETTE[(int) (Math.random() * PAINT_PALETTE.length)].createBlockData();
                physics.paint(hit.body(), hit.index(), bd);
                actionBar(player, "§epainted");
            }
            return;
        }

        if (PhysicsItems.ANTIGRAV.equals(tool)) {
            if (!right) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPartAimed(player, GRAB_RANGE);
            if (hit == null) {
                actionBar(player, plugin.format().raw("tool.aim-at-block"));
            } else {
                boolean floating = physics.toggleFloat(hit.body());
                physics.setRunning(true);
                actionBar(player, floating ? "§bfloating" : "§7gravity restored");
            }
            return;
        }

        if (PhysicsItems.MAGNET.equals(tool)) {
            if (!right) return;
            event.setCancelled(true);
            int n = magnetPull(player);
            actionBar(player, n > 0 ? "§cpulled §f" + n + "§c block(s)" : "§7nothing in range");
            return;
        }

        if (PhysicsItems.ROPE.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            connectTool(player, "rope", right, left);
            return;
        }
        if (PhysicsItems.HINGE.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            connectTool(player, "hinge", right, left);
            return;
        }
        if (PhysicsItems.PISTON.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            connectTool(player, "slider", right, left);
            return;
        }
        if (PhysicsItems.THRUSTER.equals(tool)) {
            if (!right) return;
            event.setCancelled(true);
            PhysicsManager.PartHit hit = physics.pickPartAimed(player, GRAB_RANGE);
            if (hit == null) {
                actionBar(player, plugin.format().raw("tool.aim-at-block"));
            } else {
                boolean on = physics.toggleThruster(hit.body(), player.getEyeLocation().getDirection());
                physics.setRunning(true);
                actionBar(player, on ? "§6thruster ON §7(aim direction)" : "§7thruster off");
            }
            return;
        }

        if (PhysicsItems.GUN.equals(tool)) {
            if (!right && !left) return;
            event.setCancelled(true);
            gun(player, right, event.getClickedBlock());
        }
    }

    private void connectTool(Player player, String type, boolean right, boolean left) {
        UUID pid = player.getUniqueId();
        if (left) {
            if (pending.remove(pid) != null) actionBar(player, "§7connection cancelled");
            return;
        }
        if (!right) return;

        PhysicsManager.Hit hit = physics.pickHit(player, CONNECT_RANGE);
        if (hit == null) {
            actionBar(player, plugin.format().raw("tool.aim-at-block"));
            return;
        }
        Pending p = pending.get(pid);
        if (p == null || !p.type().equals(type) || !physics.exists(p.bodyId())) {
            pending.put(pid, new Pending(type, hit.body().id(),
                    hit.point().x, hit.point().y, hit.point().z));
            actionBar(player, plugin.format().raw("tool.connect-first"));
            return;
        }
        if (p.bodyId().equals(hit.body().id())) {
            actionBar(player, "§cpick a different block");
            return;
        }
        Vector axis = nearestAxis(player.getEyeLocation().getDirection());
        boolean motor = type.equals("hinge") && player.isSneaking();
        boolean ok = physics.connect(type, p.bodyId(), hit.body().id(),
                p.x(), p.y(), p.z(), hit.point().x, hit.point().y, hit.point().z, axis, motor);
        pending.remove(pid);
        physics.setRunning(true);
        actionBar(player, ok
                ? "§a" + type + (motor ? " §6+motor" : "") + " §aconnected!"
                : "§ccouldn't connect those");
    }

    private static Vector nearestAxis(Vector v) {
        double ax = Math.abs(v.getX()), ay = Math.abs(v.getY()), az = Math.abs(v.getZ());
        if (ax >= ay && ax >= az) return new Vector(Math.signum(v.getX()), 0, 0);
        if (ay >= az) return new Vector(0, Math.signum(v.getY()), 0);
        return new Vector(0, 0, Math.signum(v.getZ()));
    }

    private int magnetPull(Player player) {
        Location eye = player.getEyeLocation();
        Location target = eye.clone().add(eye.getDirection().multiply(MAGNET_HOLD_DIST));
        int n = 0;
        for (PhysicsBody b : physics.bodies()) {
            if (b.world() == null || !b.world().equals(eye.getWorld())) continue;
            Vector to = target.toVector().subtract(b.location().toVector());
            double dist = to.length();
            if (dist > MAGNET_RANGE || dist < 0.05) continue;
            b.applyImpulse(to.normalize().multiply(MAGNET_STRENGTH));
            n++;
        }
        if (n > 0) physics.setRunning(true);
        return n;
    }

    private void gun(Player player, boolean right, Block clicked) {
        if (right && player.isSneaking()) {
            if (clicked != null && !clicked.getType().isAir() && clicked.getType().isSolid()) {
                if (physics.spawn(SpawnOptions.of(
                        clicked.getLocation().add(0.5, 0.5, 0.5), clicked.getBlockData())
                        .velocity(new Vector(0, 0, 0))) == null) {
                    actionBar(player, "§c" + physics.capacityRefusal(1));
                    return;
                }
                clicked.setType(Material.AIR, false);
                physics.setRunning(true);
                actionBar(player, "§bconverted to a physics block");
            } else {
                actionBar(player, "§caim at a solid block to convert");
            }
            return;
        }
        if (right) {
            if (physics.isGrabbing(player)) {
                physics.release(player);
                actionBar(player, "§7released");
            } else if (physics.grabLooked(player)) {
                actionBar(player, plugin.format().raw("tool.grabbed"));
            } else {
                actionBar(player, "§cno physics block in your sights");
            }
            return;
        }

        if (physics.isGrabbing(player)) {
            physics.launch(player, LAUNCH_STRENGTH);
            actionBar(player, "§6launched!");
            return;
        }
        PhysicsManager.PartHit hit = physics.pickPart(player, GRAB_RANGE, GRAB_RADIUS);
        if (hit == null) {
            actionBar(player, "§cnothing to freeze");
        } else {
            boolean frozen = physics.freezeToggle(hit.body());
            physics.blueTint(hit.body());
            actionBar(player, frozen ? plugin.format().raw("tool.frozen") : plugin.format().raw("tool.thawed"));
        }
    }

    private void noTool(Player player, Action action, PlayerInteractEvent event) {
        boolean right = action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
        boolean left = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        if (!right && !left) return;

        UUID pid = player.getUniqueId();
        if (!physics.isBuildMode(pid)) return;

        event.setCancelled(true);
        if (buildOnCooldown(pid, right)) return;

        PhysicsManager.BuildTarget tgt = physics.pickBuildTarget(player, BUILD_RANGE);
        if (tgt == null) {
            actionBar(player, plugin.format().raw("build.aim"));
            return;
        }

        if (left) {
            physics.removeCell(tgt.body(), tgt.index());
            player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_STONE_BREAK, 0.7f, 1.1f);
            actionBar(player, plugin.format().raw("build.broke"));
            return;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        BlockData bd = (held.getType().isBlock() && !held.getType().isAir())
                ? held.getType().createBlockData() : null;
        if (bd != null) bd = physics.orientPlacement(tgt.body(), tgt.normal(), bd, player);
        boolean ok = physics.addCell(tgt.body(), tgt.index(), tgt.normal(), bd);
        if (ok) {
            player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_STONE_PLACE, 0.7f, 1.0f);
            actionBar(player, plugin.format().raw("build.added"));
        } else {
            actionBar(player, plugin.format().raw("build.taken"));
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        for (org.bukkit.entity.Entity e : event.getChunk().getEntities()) {
            if (e instanceof org.bukkit.entity.Display && physics.isOurLeftover(e)) e.remove();
        }
        physics.restoreChunk(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        physics.dormantizeChunk(event.getWorld(), event.getChunk().getX(), event.getChunk().getZ());
    }

    @EventHandler(ignoreCancelled = true)
    public void onWorldBreak(BlockBreakEvent event) {
        physics.worldBlockChanged(event.getBlock().getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onWorldPlace(BlockPlaceEvent event) {
        physics.worldBlockChanged(event.getBlock().getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        for (Block b : event.blockList()) physics.worldBlockChanged(b.getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        for (Block b : event.blockList()) physics.worldBlockChanged(b.getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        for (Block b : event.getBlocks()) physics.worldBlockChanged(b.getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        for (Block b : event.getBlocks()) physics.worldBlockChanged(b.getLocation());
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        if (physics.isBuildMode(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    private boolean toolDoubleFire(UUID pid, boolean right) {
        long now = System.currentTimeMillis();
        long[] t = lastToolClick.computeIfAbsent(pid, k -> new long[2]);
        int i = right ? 1 : 0;
        if (now - t[i] < TOOL_DEBOUNCE_MS) return true;
        t[i] = now;
        return false;
    }

    private boolean buildOnCooldown(UUID pid, boolean placing) {
        long now = System.currentTimeMillis();
        long[] t = lastBuild.computeIfAbsent(pid, k -> new long[2]);
        int i = placing ? 1 : 0;
        if (now - t[i] < BUILD_COOLDOWN_MS) return true;
        t[i] = now;
        return false;
    }

    private void glue(Player player, boolean right) {
        UUID pid = player.getUniqueId();
        if (!right) {
            UUID sel = gluePrimary.remove(pid);
            if (sel != null) physics.highlight(sel, false);
            actionBar(player, "§7glue selection cleared");
            return;
        }

        PhysicsManager.PartHit hit = physics.pickPart(player, GLUE_RANGE, GLUE_RADIUS);
        if (hit == null) {
            actionBar(player, plugin.format().raw("tool.aim-at-block"));
            return;
        }
        UUID target = hit.body().id();
        UUID sel = gluePrimary.get(pid);

        if (sel == null || !physics.exists(sel)) {
            gluePrimary.put(pid, target);
            physics.highlight(target, true);
            actionBar(player, plugin.format().raw("tool.glue-selected"));
        } else if (sel.equals(target)) {
            gluePrimary.remove(pid);
            physics.highlight(sel, false);
            actionBar(player, "§7deselected");
        } else {
            PhysicsBody combined = physics.glue(sel, target);
            if (combined == null) {
                actionBar(player, "§ccouldn't glue those together");
            } else {
                gluePrimary.put(pid, combined.id());
                physics.highlight(combined.id(), true);
                actionBar(player, plugin.format().raw("tool.glue-done"));
            }
        }
    }

    @EventHandler
    public void onEntityDamage(EntityDamageEvent event) {
        if (event.getEntity().getPersistentDataContainer()
                .has(physics.colliderKey(), PersistentDataType.BYTE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onScroll(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!physics.isGrabbing(player)) return;

        ItemStack gun = player.getInventory().getItem(event.getPreviousSlot());
        if (!PhysicsItems.GUN.equals(PhysicsItems.toolOf(plugin, gun))) return;

        int delta = event.getNewSlot() - event.getPreviousSlot();
        if (delta == 8) delta = -1;
        else if (delta == -8) delta = 1;

        float dist = physics.adjustGrab(player, -delta * SCROLL_STEP);
        if (dist >= 0) {
            event.setCancelled(true);
            actionBar(player, String.format("§7hold distance: §f%.1f", dist));
        }
    }

    @EventHandler
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof org.bukkit.entity.Interaction ent)) return;

        String used = physics.interactOnInteraction(event.getPlayer(), ent);
        if (used != null) {
            event.setCancelled(true);
            actionBar(event.getPlayer(), used);
            return;
        }
        int result = physics.seatOnInteraction(event.getPlayer(), ent);
        if (result == 0) return;
        event.setCancelled(true);
        switch (result) {
            case 2 -> actionBar(event.getPlayer(),
                    plugin.format().raw("ride.driving"));
            case 3 -> actionBar(event.getPlayer(), plugin.format().raw("ride.seat-taken"));
            case 5 -> actionBar(event.getPlayer(),
                    plugin.format().raw("ride.not-owner"));
            case 4 -> actionBar(event.getPlayer(),
                    plugin.format().raw("ride.sit-first"));
            default -> actionBar(event.getPlayer(), plugin.format().raw("ride.riding"));
        }
    }

    @EventHandler
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (!physics.isHoldMode(player.getUniqueId())) return;
        boolean wasHolding = physics.isHolding(player);
        event.setCancelled(true);
        boolean picked = physics.toggleHold(player);
        if (picked) actionBar(player, plugin.format().raw("hold.picked-up"));
        else if (wasHolding) actionBar(player, plugin.format().raw("hold.dropped"));
        else actionBar(player, plugin.format().raw("hold.nothing"));
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking() && physics.isSeated(event.getPlayer())) {
            physics.unseat(event.getPlayer());
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        physics.release(player);
        physics.unseat(player);
        physics.clearBuild(player.getUniqueId());
        lastBuild.remove(player.getUniqueId());
        lastToolClick.remove(player.getUniqueId());
        pending.remove(player.getUniqueId());
        selections.clear(player.getUniqueId());
        UUID sel = gluePrimary.remove(player.getUniqueId());
        if (sel != null) physics.highlight(sel, false);
    }

    private static void actionBar(Player player, String legacy) {
        Format.bar(player, LegacyComponentSerializer.legacySection().deserialize(legacy));
    }
}
