package dev.glso.skphysics.engine;

import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import dev.glso.skphysics.engine.phys.JBulletPhys;
import dev.glso.skphysics.engine.phys.JoltPhys;
import dev.glso.skphysics.engine.phys.Phys;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackendParityTest {

    private static final float STEP = 1f / 60f;

    static List<Supplier<Phys>> backends() {
        return List.of(JBulletPhys::new, JoltPhys::new);
    }

    private static Phys.Space space(Phys phys) {
        Phys.Space space = phys.space(STEP, 4);
        space.setGravity(new Vector3f(0, -9.81f, 0));
        space.solverIterations(10);
        space.sleeping(false, 0f);
        return space;
    }

    private static void run(Phys.Space space, int ticks) {
        for (int i = 0; i < ticks; i++) space.step(STEP, 4);
    }

    private static Phys.Body at(Phys phys, Phys.Space space, float mass, float y) {
        Phys.Body body = phys.body(phys.box(0.5f, 0.5f, 0.5f), mass);
        body.setLocation(new Vector3f(0, y, 0));
        space.add(body);
        return body;
    }

    @ParameterizedTest
    @MethodSource("backends")
    void falls(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body body = at(phys, space, 1f, 50f);

        run(space, 60);

        float y = body.location(null).y;
        assertTrue(y < 49f, "body should have fallen, y=" + y);
        assertTrue(body.linear(null).y < -1f, "body should be moving down");
    }

    @ParameterizedTest
    @MethodSource("backends")
    void lands(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body ground = at(phys, space, 0f, 0f);
        Phys.Body faller = at(phys, space, 1f, 6f);
        ground.friction(0.8f);
        faller.friction(0.8f);

        run(space, 300);

        float y = faller.location(null).y;
        assertTrue(y > 0.6f && y < 1.4f, "faller should rest on the ground box, y=" + y);
        assertEquals(0f, ground.location(null).y, 1e-3f, "static body must not move");
    }

    @ParameterizedTest
    @MethodSource("backends")
    void velocity(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body body = at(phys, space, 2f, 10f);

        body.setLinear(new Vector3f(3f, 0f, -4f));
        assertEquals(3f, body.linear(null).x, 1e-3f);
        assertEquals(-4f, body.linear(null).z, 1e-3f);

        body.setLinear(new Vector3f());
        body.centralImpulse(new Vector3f(0f, 20f, 0f));
        assertTrue(body.linear(null).y > 5f, "impulse should push the body up");

        body.setAngular(new Vector3f(0f, 2f, 0f));
        assertEquals(2f, body.angular(null).y, 1e-3f);
    }

    @ParameterizedTest
    @MethodSource("backends")
    void rotation(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body body = at(phys, space, 1f, 10f);

        Quaternion want = new Quaternion().fromAngles(0f, (float) Math.PI / 2f, 0f);
        body.setRotation(want);

        Quaternion got = body.rotation(null);
        float half = (float) Math.sqrt(0.5);
        assertEquals(half, Math.abs(got.getY()), 1e-3f, "a 90 degree yaw should read back");
        assertEquals(half, Math.abs(got.getW()), 1e-3f);
        assertEquals(0f, got.getX(), 1e-3f);
        assertEquals(0f, got.getZ(), 1e-3f);
    }

    @ParameterizedTest
    @MethodSource("backends")
    void materials(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body body = at(phys, space, 1f, 10f);

        body.mass(40f);
        assertEquals(40f, body.mass(), 1e-3f);
        body.friction(0.7f);
        assertEquals(0.7f, body.friction(), 1e-3f);
        body.restitution(0.25f);
        assertEquals(0.25f, body.restitution(), 1e-3f);
        body.damping(0.1f, 0.2f);
        body.sleepThresholds(0.1f, 0.1f);
        body.ccd(0.2f, 0.3f);
    }

    @ParameterizedTest
    @MethodSource("backends")
    void compound(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Compound compound = phys.compound(2);
        Phys.Shape left = phys.box(0.5f, 0.5f, 0.5f);
        Phys.Shape right = phys.box(0.5f, 0.5f, 0.5f);
        compound.addChild(left, new Vector3f(-0.5f, 0f, 0f));
        compound.addChild(right, new Vector3f(0.5f, 0f, 0f));

        Phys.Body body = phys.body(compound, 2f);
        body.setLocation(new Vector3f(0f, 20f, 0f));
        space.add(body);
        run(space, 30);
        assertTrue(body.location(null).y < 20f, "compound body should fall");

        Phys.Shape live = body.shape();
        assertTrue(live instanceof Phys.Compound, "a compound body should report a compound shape");
        ((Phys.Compound) live).removeChild(right);
        ((Phys.Compound) live).addChild(right, new Vector3f(0f, 1f, 0f));
        run(space, 30);
        assertTrue(Float.isFinite(body.location(null).y), "mutating a live compound must not break the body");
    }

    @ParameterizedTest
    @MethodSource("backends")
    void rope(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body anchor = at(phys, space, 0f, 20f);
        Phys.Body hanging = at(phys, space, 1f, 18f);

        Phys.Joint rope = phys.rope(anchor, hanging,
                new Vector3f(0f, -0.5f, 0f), new Vector3f(0f, 1.5f, 0f));
        space.add(rope);
        assertSame(anchor, rope.a());
        assertSame(hanging, rope.b());

        run(space, 240);

        float gap = anchor.location(null).y - hanging.location(null).y;
        assertTrue(gap < 4f, "the rope should stop the body falling away, gap=" + gap);
        assertTrue(hanging.location(null).y > 14f, "hanging body should not fall freely");
    }

    @ParameterizedTest
    @MethodSource("backends")
    void cone(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body torso = at(phys, space, 0f, 20f);
        Phys.Body limb = at(phys, space, 1f, 19f);

        Phys.Joint cone = phys.cone(torso, limb,
                new Vector3f(0f, -0.5f, 0f), new Vector3f(0f, 0.5f, 0f),
                Matrix3f.IDENTITY, Matrix3f.IDENTITY, 0.7f, 0.5f, 0.6f);
        space.add(cone);
        cone.linkedCollision(false);

        assertTrue(cone.cone(), "a cone joint must report itself as one");
        assertEquals(-0.5f, cone.pivotA(null).y, 1e-3f);
        assertEquals(0.5f, cone.pivotB(null).y, 1e-3f);

        run(space, 120);
        assertTrue(limb.location(null).y > 17f, "the limb should hang from the torso");

        space.remove(cone);
        run(space, 120);
        assertTrue(limb.location(null).y < 17f, "with the joint gone the limb should fall");
    }

    @ParameterizedTest
    @MethodSource("backends")
    void hingeAndPiston(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        Phys.Body frame = at(phys, space, 0f, 20f);
        Phys.Body door = at(phys, space, 1f, 19f);
        Phys.Body arm = at(phys, space, 1f, 18f);

        Phys.Joint hinge = phys.hinge(frame, door,
                new Vector3f(0f, -0.5f, 0f), new Vector3f(0f, 0.5f, 0f),
                new Vector3f(0f, 1f, 0f), new Vector3f(0f, 1f, 0f), true, 4f, 45f);
        Phys.Joint piston = phys.piston(frame, arm,
                new Vector3f(0f, -0.5f, 0f), new Vector3f(0f, 0.5f, 0f),
                Matrix3f.IDENTITY, Matrix3f.IDENTITY, true, 2f, 400f);
        space.add(hinge);
        space.add(piston);
        assertNotNull(hinge);
        assertTrue(!hinge.cone() && !piston.cone());

        run(space, 120);
        assertTrue(Float.isFinite(door.location(null).y) && Float.isFinite(arm.location(null).y));
    }

    @ParameterizedTest
    @MethodSource("backends")
    void sleepWake(Supplier<Phys> backend) {
        Phys phys = backend.get();
        Phys.Space space = space(phys);
        space.sleeping(true, 0.2f);
        Phys.Body ground = at(phys, space, 0f, 0f);
        Phys.Body resting = at(phys, space, 1f, 2f);
        ground.friction(1f);
        resting.friction(1f);

        run(space, 600);
        assertTrue(!resting.active() || resting.linear(null).lengthSquared() < 0.1f,
                "a settled body should sleep or be nearly still");

        resting.revive();
        resting.activate();
        assertTrue(resting.active(), "revive should wake the body");

        space.remove(resting);
        space.remove(ground);
        space.close();
    }
}
