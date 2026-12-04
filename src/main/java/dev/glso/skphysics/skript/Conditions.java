package dev.glso.skphysics.skript;

import ch.njol.skript.Skript;
import ch.njol.skript.lang.Condition;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.util.Kleenean;
import dev.glso.skphysics.engine.api.PhysicsBody;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;

public final class Conditions {
    private Conditions() {
    }

    public static void register() {
        Skript.registerCondition(EngineRunning.class,
                "[the] physics engine is (running|on)",
                "[the] physics engine is (not running|off|stopped)");
        Skript.registerCondition(BodyState.class,
                "%physicsbodies% (is|are) frozen",
                "%physicsbodies% (is|are)(n't| not) frozen",
                "%physicsbodies% (is|are) floating",
                "%physicsbodies% (is|are)(n't| not) floating",
                "%physicsbodies% (is|are) [a] ragdoll[s]",
                "%physicsbodies% (is|are)(n't| not) [a] ragdoll[s]",
                "%physicsbodies% exist[s]",
                "%physicsbodies% (doesn't|does not|don't|do not) exist",
                "%physicsbodies% (is|are) [a] balloon[s]",
                "%physicsbodies% (is|are)(n't| not) [a] balloon[s]",
                "%physicsbodies% (is|are) in build mode",
                "%physicsbodies% (is|are)(n't| not) in build mode");
        Skript.registerCondition(PlayerState.class,
                "%players% (is|are) (grabbing|holding) [a] [physics] body",
                "%players% (is|are)(n't| not) (grabbing|holding) [a] [physics] body",
                "%players% (is|are) (seated|sitting) (on|in) [a] [physics] body",
                "%players% (is|are)(n't| not) (seated|sitting) (on|in) [a] [physics] body",
                "%players% (is|are) driving [a] [physics] body",
                "%players% (is|are)(n't| not) driving [a] [physics] body");
    }

    public static class EngineRunning extends Condition {
        @Override
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            setNegated(matchedPattern == 1);
            return true;
        }

        @Override
        public boolean check(Event event) {
            return Base.engine().isRunning() != isNegated();
        }

        @Override
        public String toString(Event event, boolean debug) {
            return "the physics engine is running";
        }
    }

    public static class BodyState extends Condition {
        private Expression<PhysicsBody> bodies;
        private int kind;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            bodies = (Expression<PhysicsBody>) args[0];
            kind = matchedPattern / 2;
            setNegated(matchedPattern % 2 == 1);
            return true;
        }

        @Override
        public boolean check(Event event) {
            return bodies.check(event, this::holds, isNegated());
        }

        private boolean holds(PhysicsBody body) {
            if (body == null) return false;
            return switch (kind) {
                case 0 -> Base.engine().isFrozen(body.id());
                case 1 -> Base.engine().isFloating(body.id());
                case 2 -> Base.bridge().isRagdoll(body);
                case 3 -> !body.isRemoved() && Base.engine().exists(body.id());
                case 4 -> Base.bridge().isBalloon(body);
                default -> Base.bridge().isBuildMode(body);
            };
        }

        @Override
        public String toString(Event event, boolean debug) {
            return bodies.toString(event, debug) + " is in a physics state";
        }
    }

    public static class PlayerState extends Condition {
        private Expression<Player> players;
        private int kind;

        @Override
        @SuppressWarnings("unchecked")
        public boolean init(Expression<?>[] args, int matchedPattern, Kleenean isDelayed, ParseResult parse) {
            players = (Expression<Player>) args[0];
            kind = matchedPattern / 2;
            setNegated(matchedPattern % 2 == 1);
            return true;
        }

        @Override
        public boolean check(Event event) {
            return players.check(event, this::holds, isNegated());
        }

        private boolean holds(Player player) {
            if (player == null) return false;
            return switch (kind) {
                case 0 -> Base.bridge().isGrabbing(player);
                case 1 -> Base.bridge().isSeated(player);
                default -> Base.bridge().isDriving(player);
            };
        }

        @Override
        public String toString(Event event, boolean debug) {
            return players.toString(event, debug) + " is in a physics player state";
        }
    }
}
