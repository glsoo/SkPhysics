package dev.glso.skphysics.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import dev.glso.skphysics.engine.PhysicsItems;
import dev.glso.skphysics.engine.PhysicsManager;
import dev.glso.skphysics.engine.Ragdolls;
import dev.glso.skphysics.engine.api.PhysicsBody;
import dev.glso.skphysics.engine.api.SpawnOptions;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

public final class Effects {
    private Effects() {
    }

    public static void register() {
        Skript.registerEffect(SpawnBlock.class,
                "spawn [a] physics block [of] %blockdata% at %locations% [with velocity %-vector%] [with mass %-number%]");
        Skript.registerEffect(Loosen.class,
                "(make|turn) %blocks% (physical|into physics blocks)");
        Skript.registerEffect(Weld.class,
                "weld %blocks% [together] [into [a] physics body]");
        Skript.registerEffect(Impulse.class,
                "apply impulse %vector% to %physicsbodies%",
                "push %physicsbodies% with [impulse] %vector%");
        Skript.registerEffect(Force.class, "apply force %vector% to %physicsbodies%");
        Skript.registerEffect(Torque.class, "apply torque %vector% to %physicsbodies%");
        Skript.registerEffect(Wake.class, "wake [up] %physicsbodies%");
        Skript.registerEffect(Freeze.class, "freeze %physicsbodies%", "thaw %physicsbodies%");
        Skript.registerEffect(ThawAll.class, "thaw [all] physics bodies");
        Skript.registerEffect(ClearAll.class, "clear [all] physics bodies");
        Skript.registerEffect(Explode.class,
                "explode physics [bodies] (at|around) %location% [with power %-number%] [within %-number% [blocks]]");
        Skript.registerEffect(Shatter.class, "shatter %physicsbodies%");
        Skript.registerEffect(Glue.class, "glue %physicsbody% to %physicsbody%");
        Skript.registerEffect(Connect.class,
                "(connect|join) %physicsbody% to %physicsbody% with [a] (0¦rope|1¦hinge|2¦piston|3¦thruster)"
                        + " [joint] [(around|on) [axis] %-vector%] [with (4¦motor)]");
        Skript.registerEffect(SetTuning.class,
                "set physics (0¦mass|1¦bounce|1¦restitution|2¦friction|3¦thrust|4¦lift|5¦speed cap)"
                        + " of %physicsbodies% to %number%");
        Skript.registerEffect(Land.class, "land %physicsbodies% [into the world]");
        Skript.registerEffect(Paint.class, "paint %physicsbodies% [part %-number%] (with|as) %blockdata%");
        Skript.registerEffect(Duplicate.class, "duplicate %physicsbodies%", "copy %physicsbodies%");
        Skript.registerEffect(Unweld.class, "unweld part %number% of %physicsbody%");
        Skript.registerEffect(DropPart.class, "(delete|remove) part %number% of %physicsbody%");
        Skript.registerEffect(SeatPart.class, "make part %number% of %physicsbody% a seat");
        Skript.registerEffect(Highlight.class, "highlight %physicsbodies% [(1¦off)]");
        Skript.registerEffect(FloatBody.class, "toggle (float|antigravity) (on|for) %physicsbodies%");
        Skript.registerEffect(BuildMode.class, "toggle build mode (on|for) %physicsbodies%");
        Skript.registerEffect(Thruster.class,
                "toggle thruster on %physicsbodies% [(along|towards) %-vector%]");
        Skript.registerEffect(Engine.class, "(0¦start|1¦stop) [the] physics engine");
        Skript.registerEffect(GiveTool.class,
                "give [the] physics %string% tool to %players%",
                "give %players% [the] physics %string% tool");
        Skript.registerEffect(SpawnRagdoll.class,
                "spawn [a] ragdoll of %offlineplayer% at %location% [(using|with) (1¦heads|2¦voxels|3¦blocks)]"
                        + " [with velocity %-vector%]");
        Skript.registerEffect(ClearNear.class,
                "clear physics bodies (near|around) %location% [within %-number% [blocks]]");
        Skript.registerEffect(FreezeNear.class,
                "freeze physics bodies (near|around) %location% [within %-number% [blocks]]");
        Skript.registerEffect(SetNear.class,
                "set physics (0¦mass|1¦bounce|1¦restitution|2¦friction|3¦thrust|4¦lift|5¦speed cap)"
                        + " of bodies (near|around) %location% [within %-number% [blocks]] to %number%");
        Skript.registerEffect(LandNear.class,
                "land physics bodies (near|around) %location% [within %-number% [blocks]]");
        Skript.registerEffect(Grab.class,
                "make %players% grab [the] [physics] body [they are] (looking at|targeted)");
        Skript.registerEffect(Drop.class, "(drop|release) [the] [physics] (body|bodies) [held by] %players%");
        Skript.registerEffect(Sit.class,
                "make %players% sit (on|in) [the] [physics] body [they are] (looking at|targeted) [within %-number% [blocks]]");
        Skript.registerEffect(Unseat.class, "(unseat|eject) %players%");
        Skript.registerEffect(AllToggle.class,
                "toggle (0¦glow|1¦float|2¦antigravity) (on|for) all physics bodies [(4¦off)]");
        Skript.registerEffect(ReloadConfig.class, "reload [the] physics (config|engine)");
    }

    public abstract static class BodyEffect extends Effect {
        protected Expression<PhysicsBody> bodies;
        protected int mark;
        protected int pattern;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            bodies = (Expression<PhysicsBody>) args[bodyArg()];
            mark = parse.mark;
            pattern = matchedPattern;
            return read(args, matchedPattern, parse);
        }

        protected int bodyArg() {
            return 0;
        }

        protected boolean read(Expression<?>[] args, int matchedPattern, ParseResult parse) {
            return true;
        }

        @Override
        protected void execute(Event event) {
            for (PhysicsBody body : bodies.getArray(event)) {
                if (body != null && !body.isRemoved()) apply(body, event);
            }
            Base.engine().setRunning(true);
        }

        protected abstract void apply(PhysicsBody body, Event event);

        @Override
        public String toString(Event event, boolean debug) {
            return getClass().getSimpleName().toLowerCase() + " " + bodies.toString(event, debug);
        }
    }

    public static class SpawnBlock extends Effect {
        private Expression<BlockData> block;
        private Expression<Location> places;
        private Expression<Vector> velocity;
        private Expression<Number> mass;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            block = (Expression<BlockData>) args[0];
            places = (Expression<Location>) args[1];
            velocity = (Expression<Vector>) args[2];
            mass = (Expression<Number>) args[3];
            return true;
        }

        @Override
        protected void execute(Event event) {
            BlockData data = block.getSingle(event);
            if (data == null) return;
            Vector push = velocity == null ? null : velocity.getSingle(event);
            Number weight = mass == null ? null : mass.getSingle(event);
            for (Location where : places.getArray(event)) {
                SpawnOptions options = SpawnOptions.of(where, data);
                if (push != null) options.velocity(push);
                if (weight != null && weight.doubleValue() > 0) options.mass(weight.doubleValue());
                Bodies.remember(Base.engine().spawn(options));
            }
            Base.engine().setRunning(true);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "spawn physics block";
        }
    }

    public static class Loosen extends Effect {
        private Expression<Block> blocks;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            blocks = (Expression<Block>) args[0];
            return true;
        }

        @Override
        protected void execute(Event event) {
            for (Block block : blocks.getArray(event)) {
                if (block == null || block.getType().isAir()) continue;
                if (Base.engine().atCapacity()) break;
                BlockData data = block.getBlockData();
                Location centre = block.getLocation().add(0.5, 0.5, 0.5);
                PhysicsBody made = Base.engine().spawn(SpawnOptions.of(centre, data));
                if (made == null) break;
                block.setType(Material.AIR, false);
                Bodies.remember(made);
            }
            Base.engine().setRunning(true);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "make blocks physical";
        }
    }

    public static class Weld extends Effect {
        private Expression<Block> blocks;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            blocks = (Expression<Block>) args[0];
            return true;
        }

        @Override
        protected void execute(Event event) {
            Block[] picked = blocks.getArray(event);
            if (picked.length == 0) return;
            List<PhysicsManager.WeldCell> cells = new ArrayList<>();
            for (Block block : picked) {
                if (block == null || block.getType().isAir()) continue;
                cells.add(new PhysicsManager.WeldCell(block.getX(), block.getY(), block.getZ(), block.getBlockData()));
            }
            if (cells.isEmpty()) return;
            Bodies.remember(Base.engine().weld(picked[0].getWorld(), cells));
            Base.engine().setRunning(true);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "weld blocks";
        }
    }

    public abstract static class VectorEffect extends BodyEffect {
        protected Expression<Vector> amount;

        @Override
        protected int bodyArg() {
            return 1;
        }

        @Override
        @SuppressWarnings("unchecked")
        protected boolean read(Expression<?>[] args, int matchedPattern, ParseResult parse) {
            amount = (Expression<Vector>) args[matchedPattern == 1 ? 1 : 0];
            if (matchedPattern == 1) bodies = (Expression<PhysicsBody>) args[0];
            return true;
        }

        @Override
        protected void apply(PhysicsBody body, Event event) {
            Vector vector = amount.getSingle(event);
            if (vector != null) apply(body, vector);
        }

        protected abstract void apply(PhysicsBody body, Vector vector);
    }

    public static class Impulse extends VectorEffect {
        @Override
        protected void apply(PhysicsBody body, Vector vector) {
            body.applyImpulse(vector);
        }
    }

    public static class Force extends VectorEffect {
        @Override
        protected void apply(PhysicsBody body, Vector vector) {
            body.applyForce(vector);
        }
    }

    public static class Torque extends VectorEffect {
        @Override
        protected void apply(PhysicsBody body, Vector vector) {
            body.applyTorque(vector);
        }
    }

    public static class Wake extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            body.wake();
        }
    }

    public static class Freeze extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            boolean wantFrozen = pattern == 0;
            if (Base.engine().isFrozen(body.id()) != wantFrozen) Base.bridge().freeze(body);
        }
    }

    public static class ThawAll extends Effect {
        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            return true;
        }

        @Override
        protected void execute(Event event) {
            Base.engine().thawAll();
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "thaw all physics bodies";
        }
    }

    public static class ClearAll extends Effect {
        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            return true;
        }

        @Override
        protected void execute(Event event) {
            Base.engine().clear();
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "clear all physics bodies";
        }
    }

    public static class Explode extends Effect {
        private Expression<Location> origin;
        private Expression<Number> power;
        private Expression<Number> radius;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            origin = (Expression<Location>) args[0];
            power = (Expression<Number>) args[1];
            radius = (Expression<Number>) args[2];
            return true;
        }

        @Override
        protected void execute(Event event) {
            Location at = origin.getSingle(event);
            if (at == null || at.getWorld() == null) return;
            Number set = power == null ? null : power.getSingle(event);
            Number reach = radius == null ? null : radius.getSingle(event);
            double strength = set == null ? 12 : Math.max(0.1, set.doubleValue());
            double range = reach == null ? 16 : Math.max(0.5, reach.doubleValue());
            for (PhysicsBody body : Base.engine().bodies()) {
                Location where = body.location();
                if (!at.getWorld().equals(where.getWorld())) continue;
                Vector away = where.toVector().subtract(at.toVector());
                double distance = away.length();
                if (distance > range) continue;
                double falloff = 1 - distance / range;
                away = distance < 0.01 ? new Vector(0, 1, 0) : away.multiply(1 / distance);
                body.applyImpulse(away.multiply(strength * falloff).add(new Vector(0, strength * 0.35 * falloff, 0)));
            }
            Base.engine().setRunning(true);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "explode physics bodies";
        }
    }

    public static class Shatter extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            Base.bridge().shatter(body);
        }
    }

    public static class Glue extends Effect {
        private Expression<PhysicsBody> first;
        private Expression<PhysicsBody> second;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            first = (Expression<PhysicsBody>) args[0];
            second = (Expression<PhysicsBody>) args[1];
            return true;
        }

        @Override
        protected void execute(Event event) {
            PhysicsBody a = first.getSingle(event);
            PhysicsBody b = second.getSingle(event);
            if (a == null || b == null) return;
            Bodies.remember(Base.engine().glue(a.id(), b.id()));
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "glue physics bodies";
        }
    }

    public static class Connect extends Effect {
        private static final String[] KINDS = {"rope", "hinge", "piston", "thruster"};

        private Expression<PhysicsBody> first;
        private Expression<PhysicsBody> second;
        private Expression<Vector> axis;
        private String kind;
        private boolean motor;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            first = (Expression<PhysicsBody>) args[0];
            second = (Expression<PhysicsBody>) args[1];
            axis = (Expression<Vector>) args[2];
            kind = KINDS[parse.mark & 3];
            motor = (parse.mark & 4) != 0;
            return true;
        }

        @Override
        protected void execute(Event event) {
            PhysicsBody a = first.getSingle(event);
            PhysicsBody b = second.getSingle(event);
            if (a == null || b == null) return;
            Vector around = axis == null ? null : axis.getSingle(event);
            Base.engine().connect(kind, a.id(), b.id(), 0, 0, 0, 0, 0, 0,
                    around == null ? new Vector(0, 1, 0) : around, motor);
            Base.engine().setRunning(true);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "connect physics bodies with a " + kind;
        }
    }

    public static class SetTuning extends BodyEffect {
        private Expression<Number> value;

        @Override
        @SuppressWarnings("unchecked")
        protected boolean read(Expression<?>[] args, int matchedPattern, ParseResult parse) {
            value = (Expression<Number>) args[1];
            return true;
        }

        @Override
        protected void apply(PhysicsBody body, Event event) {
            Number set = value.getSingle(event);
            if (set != null) Base.bridge().setTuning(body, mark, set.doubleValue());
        }
    }

    public static class Land extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            Base.bridge().land(body);
        }
    }

    public static class Paint extends BodyEffect {
        private Expression<Number> part;
        private Expression<BlockData> block;

        @Override
        @SuppressWarnings("unchecked")
        protected boolean read(Expression<?>[] args, int matchedPattern, ParseResult parse) {
            part = (Expression<Number>) args[1];
            block = (Expression<BlockData>) args[2];
            return true;
        }

        @Override
        protected void apply(PhysicsBody body, Event event) {
            BlockData data = block.getSingle(event);
            if (data == null) return;
            Number index = part == null ? null : part.getSingle(event);
            Base.bridge().paint(body, index == null ? 0 : index.intValue(), data);
        }
    }

    public static class Duplicate extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            Bodies.remember(pattern == 0 ? Base.bridge().duplicate(body) : Base.bridge().copy(body));
        }
    }

    public abstract static class PartEffect extends Effect {
        protected Expression<Number> part;
        protected Expression<PhysicsBody> body;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            part = (Expression<Number>) args[0];
            body = (Expression<PhysicsBody>) args[1];
            return true;
        }

        @Override
        protected void execute(Event event) {
            PhysicsBody target = body.getSingle(event);
            Number index = part.getSingle(event);
            if (target == null || index == null) return;
            apply(target, index.intValue());
            Base.engine().setRunning(true);
        }

        protected abstract void apply(PhysicsBody body, int index);

        @Override
        public String toString(Event event, boolean debug) {
            return getClass().getSimpleName().toLowerCase() + " a part";
        }
    }

    public static class Unweld extends PartEffect {
        @Override
        protected void apply(PhysicsBody body, int index) {
            Base.bridge().unweld(body, index);
        }
    }

    public static class DropPart extends PartEffect {
        @Override
        protected void apply(PhysicsBody body, int index) {
            Base.bridge().removeCell(body, index);
        }
    }

    public static class SeatPart extends PartEffect {
        @Override
        protected void apply(PhysicsBody body, int index) {
            Base.bridge().seatCell(body, index);
        }
    }

    public static class Highlight extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            Base.bridge().highlight(body, mark == 0);
        }
    }

    public static class FloatBody extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            Base.bridge().floatBody(body);
        }
    }

    public static class BuildMode extends BodyEffect {
        @Override
        protected void apply(PhysicsBody body, Event event) {
            Base.bridge().build(body);
        }
    }

    public static class Thruster extends BodyEffect {
        private Expression<Vector> direction;

        @Override
        @SuppressWarnings("unchecked")
        protected boolean read(Expression<?>[] args, int matchedPattern, ParseResult parse) {
            direction = (Expression<Vector>) args[1];
            return true;
        }

        @Override
        protected void apply(PhysicsBody body, Event event) {
            Vector push = direction == null ? null : direction.getSingle(event);
            Base.bridge().thruster(body, push == null ? new Vector(0, 1, 0) : push);
        }
    }

    public static class Engine extends Effect {
        private boolean start;

        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            start = parse.mark == 0;
            return true;
        }

        @Override
        protected void execute(Event event) {
            Base.engine().setRunning(start);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return (start ? "start" : "stop") + " the physics engine";
        }
    }

    public static class GiveTool extends Effect {
        private Expression<String> tool;
        private Expression<Player> players;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            tool = (Expression<String>) args[matchedPattern == 0 ? 0 : 1];
            players = (Expression<Player>) args[matchedPattern == 0 ? 1 : 0];
            return true;
        }

        @Override
        protected void execute(Event event) {
            String name = tool.getSingle(event);
            if (name == null) return;
            ItemStack item = Tools.make(name);
            if (item == null) return;
            for (Player player : players.getArray(event)) player.getInventory().addItem(item.clone());
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "give a physics tool";
        }
    }

    public static class SpawnRagdoll extends Effect {
        private Expression<OfflinePlayer> who;
        private Expression<Location> feet;
        private Expression<Vector> velocity;
        private Ragdolls.Look look;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            who = (Expression<OfflinePlayer>) args[0];
            feet = (Expression<Location>) args[1];
            velocity = (Expression<Vector>) args[2];
            look = switch (parse.mark) {
                case 1 -> Ragdolls.Look.HEADS;
                case 2 -> Ragdolls.Look.VOXELS;
                case 3 -> Ragdolls.Look.BLOCKS;
                default -> null;
            };
            return true;
        }

        @Override
        protected void execute(Event event) {
            OfflinePlayer skin = who.getSingle(event);
            Location where = feet.getSingle(event);
            if (where == null || where.getWorld() == null) return;
            Vector push = velocity == null ? null : velocity.getSingle(event);
            Base.ragdolls().spawn(skin, where, push, look == null ? Base.ragdolls().defaultLook() : look, parts -> {
                Bodies.rememberRagdoll(parts);
            });
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "spawn a ragdoll";
        }
    }

    public abstract static class AreaEffect extends Effect {
        protected Expression<Location> origin;
        protected Expression<Number> radius;
        protected int mark;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            origin = (Expression<Location>) args[originArg()];
            radius = (Expression<Number>) args[originArg() + 1];
            mark = parse.mark;
            return read(args);
        }

        protected int originArg() {
            return 0;
        }

        protected boolean read(Expression<?>[] args) {
            return true;
        }

        @Override
        protected void execute(Event event) {
            Location at = origin.getSingle(event);
            if (at == null || at.getWorld() == null) return;
            Number reach = radius == null ? null : radius.getSingle(event);
            apply(at, reach == null ? 16 : Math.max(0.1, reach.doubleValue()), event);
        }

        protected abstract void apply(Location at, double range, Event event);

        @Override
        public String toString(Event event, boolean debug) {
            return getClass().getSimpleName().toLowerCase() + " around a location";
        }
    }

    public static class ClearNear extends AreaEffect {
        @Override
        protected void apply(Location at, double range, Event event) {
            Base.engine().clearNear(at, range);
        }
    }

    public static class FreezeNear extends AreaEffect {
        @Override
        protected void apply(Location at, double range, Event event) {
            Base.engine().freezeNear(at, range);
        }
    }

    public static class LandNear extends AreaEffect {
        @Override
        protected void apply(Location at, double range, Event event) {
            int r = (int) Math.ceil(range);
            Base.engine().landRegion(at.getWorld(),
                    at.getBlockX() - r, at.getBlockY() - r, at.getBlockZ() - r,
                    at.getBlockX() + r, at.getBlockY() + r, at.getBlockZ() + r);
        }
    }

    public static class SetNear extends AreaEffect {
        private Expression<Number> value;

        @Override
        @SuppressWarnings("unchecked")
        protected boolean read(Expression<?>[] args) {
            value = (Expression<Number>) args[2];
            return true;
        }

        @Override
        protected void apply(Location at, double range, Event event) {
            Number set = value.getSingle(event);
            if (set != null) Base.engine().setNear(at, range, mark, set.doubleValue());
        }
    }

    public abstract static class PlayerEffect extends Effect {
        protected Expression<Player> players;
        protected Expression<Number> range;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            players = (Expression<Player>) args[0];
            range = args.length > 1 ? (Expression<Number>) args[1] : null;
            return true;
        }

        @Override
        protected void execute(Event event) {
            Number reach = range == null ? null : range.getSingle(event);
            double distance = reach == null ? 24 : Math.max(0.5, reach.doubleValue());
            for (Player player : players.getArray(event)) {
                if (player != null) apply(player, distance);
            }
        }

        protected abstract void apply(Player player, double range);

        @Override
        public String toString(Event event, boolean debug) {
            return getClass().getSimpleName().toLowerCase() + " players";
        }
    }

    public static class Grab extends PlayerEffect {
        @Override
        protected void apply(Player player, double range) {
            Base.bridge().grab(player);
        }
    }

    public static class Drop extends PlayerEffect {
        @Override
        protected void apply(Player player, double range) {
            Base.bridge().drop(player);
        }
    }

    public static class Sit extends PlayerEffect {
        @Override
        protected void apply(Player player, double range) {
            Base.bridge().sit(player, range);
        }
    }

    public static class Unseat extends PlayerEffect {
        @Override
        protected void apply(Player player, double range) {
            Base.bridge().unseat(player);
        }
    }

    public static class AllToggle extends Effect {
        private boolean glow;
        private boolean on;

        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            glow = (parse.mark & 3) == 0;
            on = (parse.mark & 4) == 0;
            return true;
        }

        @Override
        protected void execute(Event event) {
            if (glow) Base.engine().setGlowAll(on);
            else Base.engine().setFloatAll(on);
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "toggle " + (glow ? "glow" : "float") + " on all physics bodies";
        }
    }

    public static class ReloadConfig extends Effect {
        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            return true;
        }

        @Override
        protected void execute(Event event) {
            Base.plugin().reloadAll();
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "reload the physics config";
        }
    }

    public static final class Tools {
        private Tools() {
        }

        public static ItemStack make(String name) {
            var plugin = Base.plugin();
            return switch (name.trim().toLowerCase().replace(" ", "")) {
                case PhysicsItems.GUN, "physicsgun" -> PhysicsItems.gun(plugin);
                case PhysicsItems.WAND -> PhysicsItems.wand(plugin);
                case PhysicsItems.WELD, "welder" -> PhysicsItems.weld(plugin);
                case PhysicsItems.GLUE -> PhysicsItems.glue(plugin);
                case PhysicsItems.FREEZE_RAY, "freeze" -> PhysicsItems.freezeRay(plugin);
                case PhysicsItems.DUPLICATOR, "duplicator" -> PhysicsItems.duplicator(plugin);
                case PhysicsItems.PAINTER, "paint" -> PhysicsItems.painter(plugin);
                case PhysicsItems.ANTIGRAV, "antigravity" -> PhysicsItems.antigrav(plugin);
                case PhysicsItems.MAGNET -> PhysicsItems.magnet(plugin);
                case PhysicsItems.ROPE -> PhysicsItems.rope(plugin);
                case PhysicsItems.HINGE -> PhysicsItems.hinge(plugin);
                case PhysicsItems.PISTON -> PhysicsItems.piston(plugin);
                case PhysicsItems.THRUSTER -> PhysicsItems.thruster(plugin);
                case PhysicsItems.SEAT -> PhysicsItems.seat(plugin);
                default -> null;
            };
        }
    }
}
