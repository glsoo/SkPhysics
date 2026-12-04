package dev.glso.skphysics.skript;

import dev.glso.skphysics.engine.api.PhysicsBody;

import java.util.ArrayList;
import java.util.List;

public final class Bodies {
    private static PhysicsBody last;
    private static final List<PhysicsBody> lastRagdoll = new ArrayList<>();

    private Bodies() {
    }

    public static void remember(PhysicsBody body) {
        if (body != null) last = body;
    }

    public static void rememberRagdoll(List<PhysicsBody> parts) {
        lastRagdoll.clear();
        lastRagdoll.addAll(parts);
        if (!parts.isEmpty()) last = parts.get(0);
    }

    public static PhysicsBody last() {
        return last == null || last.isRemoved() ? null : last;
    }

    public static List<PhysicsBody> lastRagdoll() {
        lastRagdoll.removeIf(part -> part == null || part.isRemoved());
        return List.copyOf(lastRagdoll);
    }
}
