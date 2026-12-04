package dev.glso.skphysics.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.classes.Changer.ChangeMode;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ExpressionType;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.util.SimpleExpression;
import ch.njol.util.Kleenean;
import dev.glso.skphysics.engine.Ragdolls;
import dev.glso.skphysics.engine.api.PhysicsBody;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.util.Vector;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public final class Expressions {
    private Expressions() {
    }

    public static void register() {
        Skript.registerExpression(AllBodies.class, PhysicsBody.class, ExpressionType.SIMPLE,
                "[all] physics bodies");
        Skript.registerExpression(Nearest.class, PhysicsBody.class, ExpressionType.COMBINED,
                "(nearest|closest) physics body (to|at) %location% [within %-number% [blocks]]");
        Skript.registerExpression(ById.class, PhysicsBody.class, ExpressionType.COMBINED,
                "physics body with id %string%");
        Skript.registerExpression(Last.class, PhysicsBody.class, ExpressionType.SIMPLE,
                "last spawned physics body");
        Skript.registerExpression(LastRagdoll.class, PhysicsBody.class, ExpressionType.SIMPLE,
                "last spawned ragdoll");
        Skript.registerExpression(Looked.class, PhysicsBody.class, ExpressionType.COMBINED,
                "physics body %player% is looking at [within %-number% [blocks]]",
                "physics body (looked at|targeted) by %player% [within %-number% [blocks]]");
        Skript.registerExpression(Limbs.class, PhysicsBody.class, ExpressionType.PROPERTY,
                "limbs of %physicsbody%", "%physicsbody%'[s] limbs");
        Skript.registerExpression(Limb.class, PhysicsBody.class, ExpressionType.COMBINED,
                "%string% limb of %physicsbody%");
        Skript.registerExpression(Counts.class, Number.class, ExpressionType.SIMPLE,
                "physics body (0¦count|1¦capacity)");
        Skript.registerExpression(Gravity.class, Vector.class, ExpressionType.SIMPLE,
                "physics gravity");
        Skript.registerExpression(TimeScale.class, Number.class, ExpressionType.SIMPLE,
                "physics time scale");
        Skript.registerExpression(Stats.class, String.class, ExpressionType.SIMPLE,
                "physics stats");
        Skript.registerExpression(MineskinKey.class, String.class, ExpressionType.SIMPLE,
                "mineskin key");
        Skript.registerExpression(Toggle.class, Boolean.class, ExpressionType.SIMPLE,
                "physics (0¦engine|1¦player push|2¦player walk|3¦solid mode|4¦hybrid mode"
                        + "|5¦carry mode|6¦weight map) [state]");
        Skript.registerExpression(Velocity.class, Vector.class, ExpressionType.PROPERTY,
                "[physics] velocity of %physicsbodies%", "%physicsbodies%'[s] [physics] velocity");
        Skript.registerExpression(Spin.class, Vector.class, ExpressionType.PROPERTY,
                "angular velocity of %physicsbodies%", "%physicsbodies%'[s] angular velocity");
        Skript.registerExpression(Mass.class, Number.class, ExpressionType.PROPERTY,
                "mass of %physicsbodies%", "%physicsbodies%'[s] mass");
        Skript.registerExpression(Id.class, String.class, ExpressionType.PROPERTY,
                "id of %physicsbodies%", "%physicsbodies%'[s] id");
        Skript.registerExpression(Where.class, Location.class, ExpressionType.PROPERTY,
                "[physics] location of %physicsbodies%", "%physicsbodies%'[s] [physics] location");
        Skript.registerExpression(Looks.class, BlockData.class, ExpressionType.PROPERTY,
                "block [data] of %physicsbodies%", "%physicsbodies%'[s] block [data]");
        Skript.registerExpression(Display.class, BlockDisplay.class, ExpressionType.PROPERTY,
                "display of %physicsbodies%", "%physicsbodies%'[s] display");
        Skript.registerExpression(Owner.class, OfflinePlayer.class, ExpressionType.PROPERTY,
                "owner of %physicsbodies%", "%physicsbodies%'[s] owner");
        Skript.registerExpression(PartCount.class, Number.class, ExpressionType.PROPERTY,
                "part count of %physicsbodies%", "%physicsbodies%'[s] part count");
        Skript.registerExpression(BalloonFill.class, Number.class, ExpressionType.PROPERTY,
                "balloon fill of %physicsbodies%", "%physicsbodies%'[s] balloon fill");
        Skript.registerExpression(PartBlock.class, BlockData.class, ExpressionType.COMBINED,
                "block [data] of part %number% of %physicsbody%");
        Skript.registerExpression(LookedPart.class, Number.class, ExpressionType.COMBINED,
                "physics part %player% is looking at [within %-number% [blocks]]");
        Skript.registerExpression(Within.class, PhysicsBody.class, ExpressionType.COMBINED,
                "physics bodies (near|around) %location% [within %-number% [blocks]]");
        Skript.registerExpression(Perf.class, Number.class, ExpressionType.SIMPLE,
                "physics (0¦tps|1¦step time)");
        Skript.registerExpression(LimbNames.class, String.class, ExpressionType.SIMPLE,
                "[all] [physics] limb names");
        Skript.registerExpression(Tuning.class, Number.class, ExpressionType.PROPERTY,
                "physics (0¦mass|1¦bounce|1¦restitution|2¦friction|3¦thrust|4¦lift|5¦speed cap) of %physicsbodies%",
                "%physicsbodies%'[s] physics (0¦mass|1¦bounce|1¦restitution|2¦friction|3¦thrust|4¦lift|5¦speed cap)");
        Skript.registerExpression(Glow.class, Boolean.class, ExpressionType.PROPERTY,
                "physics glow of %physicsbodies%", "%physicsbodies%'[s] physics glow");
    }

    public abstract static class Plain<T> extends SimpleExpression<T> {
        protected int mark;

        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            mark = parse.mark;
            return true;
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return getClass().getSimpleName().toLowerCase();
        }
    }

    public abstract static class OfBodies<T> extends SimpleExpression<T> {
        protected Expression<PhysicsBody> bodies;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            bodies = (Expression<PhysicsBody>) args[0];
            return true;
        }

        @Override
        public boolean isSingle() {
            return bodies.isSingle();
        }

        @Override
        @SuppressWarnings("unchecked")
        protected T[] get(Event event) {
            PhysicsBody[] picked = bodies.getArray(event);
            Object[] out = new Object[picked.length];
            int size = 0;
            for (PhysicsBody body : picked) {
                T value = body == null ? null : read(body);
                if (value != null) out[size++] = value;
            }
            T[] array = (T[]) java.lang.reflect.Array.newInstance(getReturnType(), size);
            System.arraycopy(out, 0, array, 0, size);
            return array;
        }

        protected abstract T read(PhysicsBody body);

        @Override
        public String toString(Event event, boolean debug) {
            return getClass().getSimpleName().toLowerCase() + " of " + bodies.toString(event, debug);
        }
    }

    public static class AllBodies extends Plain<PhysicsBody> {
        @Override
        public boolean isSingle() {
            return false;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            Collection<PhysicsBody> all = Base.engine().bodies();
            return all.toArray(new PhysicsBody[0]);
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }
    }

    public static class Nearest extends SimpleExpression<PhysicsBody> {
        private Expression<Location> origin;
        private Expression<Number> range;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            origin = (Expression<Location>) args[0];
            range = (Expression<Number>) args[1];
            return true;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            Location at = origin.getSingle(event);
            if (at == null) return new PhysicsBody[0];
            Number reach = range == null ? null : range.getSingle(event);
            return Base.engine().nearest(at, reach == null ? 32 : reach.doubleValue())
                    .map(body -> new PhysicsBody[]{body}).orElse(new PhysicsBody[0]);
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "nearest physics body";
        }
    }

    public static class ById extends SimpleExpression<PhysicsBody> {
        private Expression<String> id;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            id = (Expression<String>) args[0];
            return true;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            String text = id.getSingle(event);
            if (text == null) return new PhysicsBody[0];
            try {
                return Base.engine().body(UUID.fromString(text.trim()))
                        .map(body -> new PhysicsBody[]{body}).orElse(new PhysicsBody[0]);
            } catch (IllegalArgumentException bad) {
                return new PhysicsBody[0];
            }
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "physics body with id";
        }
    }

    public static class Last extends Plain<PhysicsBody> {
        @Override
        protected PhysicsBody[] get(Event event) {
            PhysicsBody body = Bodies.last();
            return body == null ? new PhysicsBody[0] : new PhysicsBody[]{body};
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }
    }

    public static class LastRagdoll extends Plain<PhysicsBody> {
        @Override
        public boolean isSingle() {
            return false;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            return Bodies.lastRagdoll().toArray(new PhysicsBody[0]);
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }
    }

    public static class Looked extends SimpleExpression<PhysicsBody> {
        private Expression<Player> player;
        private Expression<Number> range;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            player = (Expression<Player>) args[0];
            range = (Expression<Number>) args[1];
            return true;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            Player who = player.getSingle(event);
            if (who == null) return new PhysicsBody[0];
            Number reach = range == null ? null : range.getSingle(event);
            PhysicsBody body = Base.bridge().looked(who, reach == null ? 24 : reach.doubleValue());
            return body == null ? new PhysicsBody[0] : new PhysicsBody[]{body};
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "physics body a player is looking at";
        }
    }

    public static class Limbs extends SimpleExpression<PhysicsBody> {
        private Expression<PhysicsBody> body;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            body = (Expression<PhysicsBody>) args[0];
            return true;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            PhysicsBody target = body.getSingle(event);
            if (target == null) return new PhysicsBody[0];
            List<PhysicsBody> parts = Base.bridge().limbs(target);
            return parts.toArray(new PhysicsBody[0]);
        }

        @Override
        public boolean isSingle() {
            return false;
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "limbs of a ragdoll";
        }
    }

    public static class Limb extends SimpleExpression<PhysicsBody> {
        private Expression<String> name;
        private Expression<PhysicsBody> body;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            name = (Expression<String>) args[0];
            body = (Expression<PhysicsBody>) args[1];
            return true;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            PhysicsBody target = body.getSingle(event);
            String which = name.getSingle(event);
            if (target == null || which == null) return new PhysicsBody[0];
            PhysicsBody part = Base.bridge().limb(target, which);
            return part == null ? new PhysicsBody[0] : new PhysicsBody[]{part};
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "a named limb of a ragdoll";
        }
    }

    public static class Counts extends Plain<Number> {
        @Override
        protected Number[] get(Event event) {
            return new Number[]{mark == 0 ? Base.engine().count() : Base.engine().capacity()};
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }
    }

    public static class Gravity extends Plain<Vector> {
        @Override
        protected Vector[] get(Event event) {
            return new Vector[]{Base.engine().getGravity()};
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Vector.class}
                    : mode == ChangeMode.RESET ? new Class<?>[0] : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (mode == ChangeMode.RESET) {
                Base.engine().resetGravity();
                return;
            }
            if (delta == null || delta.length == 0) return;
            Vector pull = (Vector) delta[0];
            Base.engine().setGravity((float) pull.getX(), (float) pull.getY(), (float) pull.getZ());
        }

        @Override
        public Class<? extends Vector> getReturnType() {
            return Vector.class;
        }
    }

    public static class TimeScale extends Plain<Number> {
        @Override
        protected Number[] get(Event event) {
            return new Number[]{Base.engine().getTimeScale()};
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Number.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            Base.engine().setTimeScale(((Number) delta[0]).floatValue());
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }
    }

    public static class Stats extends Plain<String> {
        @Override
        public boolean isSingle() {
            return false;
        }

        @Override
        protected String[] get(Event event) {
            return Base.engine().statsLines().toArray(new String[0]);
        }

        @Override
        public Class<? extends String> getReturnType() {
            return String.class;
        }
    }

    public static class MineskinKey extends Plain<String> {
        @Override
        protected String[] get(Event event) {
            String key = Base.ragdolls().mineskinKey();
            return key == null || key.isBlank() ? new String[0] : new String[]{key};
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET || mode == ChangeMode.DELETE || mode == ChangeMode.RESET
                    ? new Class<?>[]{String.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            Base.ragdolls().setMineskinKey(delta == null || delta.length == 0 ? "" : String.valueOf(delta[0]));
        }

        @Override
        public Class<? extends String> getReturnType() {
            return String.class;
        }
    }

    public static class Toggle extends Plain<Boolean> {
        @Override
        protected Boolean[] get(Event event) {
            var engine = Base.engine();
            boolean on = switch (mark) {
                case 1 -> engine.isPlayerPush();
                case 2 -> engine.isPlayerWalk();
                case 3 -> engine.isSolidMode();
                case 4 -> engine.isHybridMode();
                case 5 -> engine.isCarryMode();
                case 6 -> engine.isWeightMap();
                default -> engine.isRunning();
            };
            return new Boolean[]{on};
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Boolean.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            boolean on = (Boolean) delta[0];
            var engine = Base.engine();
            switch (mark) {
                case 1 -> engine.setPlayerPush(on);
                case 2 -> engine.setPlayerWalk(on);
                case 3 -> engine.setSolidMode(on);
                case 4 -> engine.setHybridMode(on);
                case 5 -> engine.setCarryMode(on);
                case 6 -> engine.setWeightMap(on);
                default -> engine.setRunning(on);
            }
        }

        @Override
        public Class<? extends Boolean> getReturnType() {
            return Boolean.class;
        }
    }

    public static class Velocity extends OfBodies<Vector> {
        @Override
        protected Vector read(PhysicsBody body) {
            return body.velocity();
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Vector.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            for (PhysicsBody body : bodies.getArray(event)) body.setVelocity((Vector) delta[0]);
            Base.engine().setRunning(true);
        }

        @Override
        public Class<? extends Vector> getReturnType() {
            return Vector.class;
        }
    }

    public static class Spin extends OfBodies<Vector> {
        @Override
        protected Vector read(PhysicsBody body) {
            return body.angularVelocity();
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Vector.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            for (PhysicsBody body : bodies.getArray(event)) body.setAngularVelocity((Vector) delta[0]);
            Base.engine().setRunning(true);
        }

        @Override
        public Class<? extends Vector> getReturnType() {
            return Vector.class;
        }
    }

    public static class Mass extends OfBodies<Number> {
        @Override
        protected Number read(PhysicsBody body) {
            return body.mass();
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Number.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            double value = ((Number) delta[0]).doubleValue();
            for (PhysicsBody body : bodies.getArray(event)) {
                Base.bridge().setTuning(body, dev.glso.skphysics.engine.PhysicsManager.MASS, value);
            }
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }
    }

    public static class Tuning extends SimpleExpression<Number> {
        private Expression<PhysicsBody> bodies;
        private int kind;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            bodies = (Expression<PhysicsBody>) args[0];
            kind = parse.mark;
            return true;
        }

        @Override
        protected Number[] get(Event event) {
            PhysicsBody[] picked = bodies.getArray(event);
            List<Number> out = new java.util.ArrayList<>(picked.length);
            for (PhysicsBody body : picked) {
                Double value = Base.bridge().tuning(body, kind);
                if (value != null) out.add(value);
            }
            return out.toArray(new Number[0]);
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Number.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            double value = ((Number) delta[0]).doubleValue();
            for (PhysicsBody body : bodies.getArray(event)) Base.bridge().setTuning(body, kind, value);
            Base.engine().setRunning(true);
        }

        @Override
        public boolean isSingle() {
            return bodies.isSingle();
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "a physics property of " + bodies.toString(event, debug);
        }
    }

    public static class Glow extends OfBodies<Boolean> {
        @Override
        protected Boolean read(PhysicsBody body) {
            return Base.bridge().isGlowing(body);
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{Boolean.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            boolean on = (Boolean) delta[0];
            for (PhysicsBody body : bodies.getArray(event)) Base.bridge().setGlow(body, on);
        }

        @Override
        public Class<? extends Boolean> getReturnType() {
            return Boolean.class;
        }
    }

    public static class Id extends OfBodies<String> {
        @Override
        protected String read(PhysicsBody body) {
            return body.id().toString();
        }

        @Override
        public Class<? extends String> getReturnType() {
            return String.class;
        }
    }

    public static class Where extends OfBodies<Location> {
        @Override
        protected Location read(PhysicsBody body) {
            return body.location();
        }

        @Override
        public Class<? extends Location> getReturnType() {
            return Location.class;
        }
    }

    public static class Looks extends OfBodies<BlockData> {
        @Override
        protected BlockData read(PhysicsBody body) {
            return body.block();
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET ? new Class<?>[]{BlockData.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            if (delta == null || delta.length == 0) return;
            for (PhysicsBody body : bodies.getArray(event)) {
                Base.bridge().paint(body, 0, (BlockData) delta[0]);
            }
        }

        @Override
        public Class<? extends BlockData> getReturnType() {
            return BlockData.class;
        }
    }

    public static class Display extends OfBodies<BlockDisplay> {
        @Override
        protected BlockDisplay read(PhysicsBody body) {
            return body.display();
        }

        @Override
        public Class<? extends BlockDisplay> getReturnType() {
            return BlockDisplay.class;
        }
    }

    public static class PartCount extends OfBodies<Number> {
        @Override
        protected Number read(PhysicsBody body) {
            return Base.bridge().parts(body);
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }
    }

    public static class BalloonFill extends OfBodies<Number> {
        @Override
        protected Number read(PhysicsBody body) {
            return Base.bridge().balloonFill(body);
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }
    }

    public static class PartBlock extends SimpleExpression<BlockData> {
        private Expression<Number> index;
        private Expression<PhysicsBody> body;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            index = (Expression<Number>) args[0];
            body = (Expression<PhysicsBody>) args[1];
            return true;
        }

        @Override
        protected BlockData[] get(Event event) {
            PhysicsBody target = body.getSingle(event);
            Number at = index.getSingle(event);
            if (target == null || at == null) return new BlockData[0];
            BlockData data = Base.bridge().partBlock(target, at.intValue());
            return data == null ? new BlockData[0] : new BlockData[]{data};
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public Class<? extends BlockData> getReturnType() {
            return BlockData.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "block of a physics part";
        }
    }

    public static class LookedPart extends SimpleExpression<Number> {
        private Expression<Player> player;
        private Expression<Number> range;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            player = (Expression<Player>) args[0];
            range = (Expression<Number>) args[1];
            return true;
        }

        @Override
        protected Number[] get(Event event) {
            Player who = player.getSingle(event);
            if (who == null) return new Number[0];
            Number reach = range == null ? null : range.getSingle(event);
            int part = Base.bridge().lookedPart(who, reach == null ? 24 : reach.doubleValue());
            return part < 0 ? new Number[0] : new Number[]{part};
        }

        @Override
        public boolean isSingle() {
            return true;
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "physics part a player is looking at";
        }
    }

    public static class Within extends SimpleExpression<PhysicsBody> {
        private Expression<Location> origin;
        private Expression<Number> range;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            origin = (Expression<Location>) args[0];
            range = (Expression<Number>) args[1];
            return true;
        }

        @Override
        protected PhysicsBody[] get(Event event) {
            Location at = origin.getSingle(event);
            if (at == null || at.getWorld() == null) return new PhysicsBody[0];
            Number reach = range == null ? null : range.getSingle(event);
            double r = reach == null ? 16 : Math.max(0.1, reach.doubleValue());
            double r2 = r * r;
            List<PhysicsBody> found = new java.util.ArrayList<>();
            for (PhysicsBody body : Base.engine().bodies()) {
                Location where = body.location();
                if (at.getWorld().equals(where.getWorld()) && where.distanceSquared(at) <= r2) found.add(body);
            }
            return found.toArray(new PhysicsBody[0]);
        }

        @Override
        public boolean isSingle() {
            return false;
        }

        @Override
        public Class<? extends PhysicsBody> getReturnType() {
            return PhysicsBody.class;
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "physics bodies near a location";
        }
    }

    public static class Perf extends Plain<Number> {
        @Override
        protected Number[] get(Event event) {
            return new Number[]{mark == 0 ? Base.engine().physicsTps() : Base.engine().stepMillis()};
        }

        @Override
        public Class<? extends Number> getReturnType() {
            return Number.class;
        }
    }

    public static class LimbNames extends Plain<String> {
        @Override
        public boolean isSingle() {
            return false;
        }

        @Override
        protected String[] get(Event event) {
            return Ragdolls.LIMBS.clone();
        }

        @Override
        public Class<? extends String> getReturnType() {
            return String.class;
        }
    }

    public static class Owner extends OfBodies<OfflinePlayer> {
        @Override
        protected OfflinePlayer read(PhysicsBody body) {
            UUID owner = Base.bridge().owner(body);
            return owner == null ? null : org.bukkit.Bukkit.getOfflinePlayer(owner);
        }

        @Override
        public Class<?>[] acceptChange(ChangeMode mode) {
            return mode == ChangeMode.SET || mode == ChangeMode.DELETE
                    ? new Class<?>[]{OfflinePlayer.class} : null;
        }

        @Override
        public void change(Event event, Object[] delta, ChangeMode mode) {
            UUID owner = delta == null || delta.length == 0 ? null : ((OfflinePlayer) delta[0]).getUniqueId();
            for (PhysicsBody body : bodies.getArray(event)) Base.bridge().setOwner(body, owner);
        }

        @Override
        public Class<? extends OfflinePlayer> getReturnType() {
            return OfflinePlayer.class;
        }
    }
}
