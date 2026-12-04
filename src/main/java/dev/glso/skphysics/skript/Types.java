package dev.glso.skphysics.skript;

import ch.njol.skript.classes.Changer;
import ch.njol.skript.classes.ClassInfo;
import ch.njol.skript.classes.Parser;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.registrations.Classes;
import dev.glso.skphysics.engine.api.PhysicsBody;

import java.util.UUID;

public final class Types {
    private Types() {
    }

    public static void register() {
        Classes.registerClass(new ClassInfo<>(PhysicsBody.class, "physicsbody")
                .user("physics ?bod(y|ies)")
                .name("Physics Body")
                .description("A block, weld or ragdoll limb the physics engine is simulating.")
                .examples("set {_b} to nearest physics body to player",
                        "apply impulse vector(0, 8, 0) to {_b}")
                .since("1.0")
                .parser(new Parser<PhysicsBody>() {
                    @Override
                    public PhysicsBody parse(String input, ParseContext context) {
                        try {
                            return Base.engine().body(UUID.fromString(input.trim())).orElse(null);
                        } catch (IllegalArgumentException invalidId) {
                            return null;
                        }
                    }

                    @Override
                    public boolean canParse(ParseContext context) {
                        return context == ParseContext.COMMAND || context == ParseContext.PARSE;
                    }

                    @Override
                    public String toString(PhysicsBody body, int flags) {
                        return "physics " + body.block().getMaterial().name().toLowerCase() + " " + body.id();
                    }

                    @Override
                    public String toVariableNameString(PhysicsBody body) {
                        return "physicsbody:" + body.id();
                    }
                })
                .changer(new Changer<PhysicsBody>() {
                    @Override
                    public Class<?>[] acceptChange(ChangeMode mode) {
                        return mode == ChangeMode.DELETE || mode == ChangeMode.RESET
                                ? new Class<?>[0] : null;
                    }

                    @Override
                    public void change(PhysicsBody[] bodies, Object[] delta, ChangeMode mode) {
                        for (PhysicsBody body : bodies) {
                            if (body != null && !body.isRemoved()) body.remove();
                        }
                    }
                }));
    }
}
