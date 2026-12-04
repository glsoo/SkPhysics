package dev.glso.skphysics.engine;

import dev.glso.skphysics.engine.api.PhysicsBody;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

import java.util.List;
import java.util.UUID;

public final class Physics {
    private final PhysicsManager engine;

    public Physics(PhysicsManager engine) {
        this.engine = engine;
    }

    public PhysicsManager engine() {
        return engine;
    }

    private static PhysicsManager.PhysicsBodyImpl impl(PhysicsBody body) {
        return body instanceof PhysicsManager.PhysicsBodyImpl b ? b : null;
    }

    public boolean freeze(PhysicsBody body) {
        var b = impl(body);
        return b != null && engine.freezeToggle(b);
    }

    public boolean floatBody(PhysicsBody body) {
        var b = impl(body);
        return b != null && engine.toggleFloat(b);
    }

    public boolean shatter(PhysicsBody body) {
        var b = impl(body);
        return b != null && engine.shatter(b);
    }

    public boolean paint(PhysicsBody body, int index, BlockData block) {
        var b = impl(body);
        return b != null && engine.paint(b, index, block);
    }

    public boolean unweld(PhysicsBody body, int index) {
        var b = impl(body);
        return b != null && engine.unweldPart(b, index);
    }

    public boolean removeCell(PhysicsBody body, int index) {
        var b = impl(body);
        return b != null && engine.removeCell(b, index);
    }

    public PhysicsBody duplicate(PhysicsBody body) {
        var b = impl(body);
        return b == null ? null : engine.duplicate(b);
    }

    public PhysicsBody copy(PhysicsBody body) {
        var b = impl(body);
        return b == null ? null : engine.cloneBody(b);
    }

    public int land(PhysicsBody body) {
        var b = impl(body);
        return b == null ? 0 : engine.landToGrid(b);
    }

    public boolean thruster(PhysicsBody body, Vector worldDir) {
        var b = impl(body);
        return b != null && engine.toggleThruster(b, worldDir);
    }

    public boolean build(PhysicsBody body) {
        return body != null && engine.toggleBuild(body.id());
    }

    public void highlight(PhysicsBody body, boolean on) {
        if (body != null) engine.highlight(body.id(), on);
    }

    public boolean setTuning(PhysicsBody body, int kind, double value) {
        var b = impl(body);
        return b != null && engine.setTuning(b, kind, value);
    }

    public Double tuning(PhysicsBody body, int kind) {
        return engine.tuning(impl(body), kind);
    }

    public void setGlow(PhysicsBody body, boolean on) {
        var b = impl(body);
        if (b != null) engine.setBodyGlow(b, on);
    }

    public boolean isGlowing(PhysicsBody body) {
        return engine.isGlowing(impl(body));
    }

    public UUID owner(PhysicsBody body) {
        return engine.ownerOf(impl(body));
    }

    public void setOwner(PhysicsBody body, UUID owner) {
        var b = impl(body);
        if (b != null) engine.setOwner(b, owner);
    }

    public boolean mayDrive(Player pl, PhysicsBody body) {
        var b = impl(body);
        return b != null && engine.mayDrive(pl, b);
    }

    public boolean seatCell(PhysicsBody body, int index) {
        var b = impl(body);
        return b != null && engine.toggleManualSeat(b, index);
    }

    public PhysicsBody looked(Player pl, double range) {
        var hit = engine.pickPart(pl, range);
        return hit == null ? null : hit.body();
    }

    public int lookedPart(Player pl, double range) {
        var hit = engine.pickPart(pl, range);
        return hit == null ? -1 : hit.index();
    }

    public boolean isRagdoll(PhysicsBody body) {
        var b = impl(body);
        return b != null && b.ragdoll != null;
    }

    public List<PhysicsBody> limbs(PhysicsBody body) {
        var b = impl(body);
        return b == null || b.ragdoll == null ? List.of() : List.of(b.ragdoll);
    }

    public PhysicsBody limb(PhysicsBody body, String name) {
        var b = impl(body);
        if (b == null || b.ragdoll == null) return null;
        int i = Ragdolls.limbIndex(name);
        return i < 0 || i >= b.ragdoll.length ? null : b.ragdoll[i];
    }

    public int parts(PhysicsBody body) {
        var b = impl(body);
        return b == null ? 0 : b.parts.size();
    }

    public BlockData partBlock(PhysicsBody body, int index) {
        var b = impl(body);
        return b == null || index < 0 || index >= b.parts.size() ? null : b.parts.get(index).block.clone();
    }

    public boolean isBalloon(PhysicsBody body) {
        var b = impl(body);
        return b != null && b.isBalloon;
    }

    public double balloonFill(PhysicsBody body) {
        var b = impl(body);
        return b == null ? 0 : b.balloonFill;
    }

    public boolean grab(Player pl) {
        return engine.grabLooked(pl);
    }

    public void drop(Player pl) {
        engine.release(pl);
    }

    public boolean isGrabbing(Player pl) {
        return engine.isGrabbing(pl);
    }

    public boolean isSeated(Player pl) {
        return engine.isSeated(pl);
    }

    public void unseat(Player pl) {
        engine.unseat(pl);
    }

    public boolean isDriving(Player pl) {
        return engine.isDriving(pl);
    }

    public boolean isBuildMode(PhysicsBody body) {
        return body != null && engine.isBuildMode(body.id());
    }

    public boolean sit(Player pl, double range) {
        return engine.seatOnLooked(pl, range);
    }
}
