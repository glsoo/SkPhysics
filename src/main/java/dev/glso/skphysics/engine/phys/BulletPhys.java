package dev.glso.skphysics.engine.phys;

import com.jme3.bullet.PhysicsSpace;
import com.jme3.bullet.SolverInfo;
import com.jme3.bullet.collision.shapes.BoxCollisionShape;
import com.jme3.bullet.collision.shapes.CollisionShape;
import com.jme3.bullet.collision.shapes.CompoundCollisionShape;
import com.jme3.bullet.joints.ConeJoint;
import com.jme3.bullet.joints.HingeJoint;
import com.jme3.bullet.joints.PhysicsJoint;
import com.jme3.bullet.joints.Point2PointJoint;
import com.jme3.bullet.joints.SliderJoint;
import com.jme3.bullet.objects.PhysicsRigidBody;
import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

public final class BulletPhys implements Phys {

    private static final int DISABLE_SIMULATION = 5;
    private static MethodHandle setActivation;
    private static boolean activationProbed;

    @Override
    public String id() {
        return "bullet";
    }

    @Override
    public String display() {
        return "Bullet (libbulletjme)";
    }

    @Override
    public Space space(float accuracy, int subSteps) {
        return new BulletSpace(accuracy, subSteps);
    }

    @Override
    public Shape box(float hx, float hy, float hz) {
        return new BulletShape(new BoxCollisionShape(hx, hy, hz));
    }

    @Override
    public Compound compound(int expected) {
        return new BulletCompound(new CompoundCollisionShape(Math.max(1, expected)));
    }

    @Override
    public Body body(Shape shape, float mass) {
        return new BulletBody(new PhysicsRigidBody(((BulletShape) shape).shape, mass));
    }

    @Override
    public Joint cone(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                      Matrix3f frameA, Matrix3f frameB, float swing, float side, float twist) {
        ConeJoint joint = new ConeJoint(rigid(a), rigid(b), pivotA, pivotB, frameA, frameB);
        joint.setLimit(swing, side, twist);
        return new BulletJoint(joint, a, b);
    }

    @Override
    public Joint rope(Body a, Body b, Vector3f pivotA, Vector3f pivotB) {
        return new BulletJoint(new Point2PointJoint(rigid(a), rigid(b), pivotA, pivotB), a, b);
    }

    @Override
    public Joint hinge(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                       Vector3f axisA, Vector3f axisB, boolean motor, float speed, float impulse) {
        HingeJoint joint = new HingeJoint(rigid(a), rigid(b), pivotA, pivotB, axisA, axisB);
        if (motor) joint.enableMotor(true, speed, impulse);
        return new BulletJoint(joint, a, b);
    }

    @Override
    public Joint piston(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                        Matrix3f frameA, Matrix3f frameB, boolean motor, float speed, float force) {
        SliderJoint joint = new SliderJoint(rigid(a), rigid(b), pivotA, pivotB, frameA, frameB, true);
        if (motor) {
            joint.setPoweredLinMotor(true);
            joint.setTargetLinMotorVelocity(speed);
            joint.setMaxLinMotorForce(force);
        }
        return new BulletJoint(joint, a, b);
    }

    private static PhysicsRigidBody rigid(Body body) {
        return ((BulletBody) body).rigid;
    }

    static final class BulletSpace implements Space {
        private final PhysicsSpace space;

        BulletSpace(float accuracy, int subSteps) {
            space = new PhysicsSpace(PhysicsSpace.BroadphaseType.DBVT);
            accuracy(accuracy, subSteps);
            SolverInfo solver = space.getSolverInfo();
            solver.setSplitImpulseEnabled(true);
        }

        @Override
        public void setGravity(Vector3f gravity) {
            space.setGravity(gravity);
        }

        @Override
        public Vector3f gravity(Vector3f store) {
            return space.getGravity(store);
        }

        @Override
        public void accuracy(float step, int subSteps) {
            space.setAccuracy(step);
            space.setMaxSubSteps(subSteps);
        }

        @Override
        public void solverIterations(int iterations) {
            space.getSolverInfo().setNumIterations(iterations);
        }

        @Override
        public void splitImpulse(boolean on) {
            space.getSolverInfo().setSplitImpulseEnabled(on);
        }

        @Override
        public void sleeping(boolean enabled, float deadline) {
            com.jme3.bullet.objects.PhysicsBody.setDeactivationEnabled(enabled);
            if (enabled) com.jme3.bullet.objects.PhysicsBody.setDeactivationDeadline(deadline);
        }

        @Override
        public void add(Body body) {
            space.addCollisionObject(rigid(body));
        }

        @Override
        public void remove(Body body) {
            space.removeCollisionObject(rigid(body));
        }

        @Override
        public void add(Joint joint) {
            space.addJoint(((BulletJoint) joint).joint);
        }

        @Override
        public void remove(Joint joint) {
            space.removeJoint(((BulletJoint) joint).joint);
        }

        @Override
        public void step(float delta, int maxSubSteps) {
            space.update(delta, maxSubSteps);
        }

        @Override
        public void close() {
        }
    }

    static class BulletShape implements Shape {
        final CollisionShape shape;

        BulletShape(CollisionShape shape) {
            this.shape = shape;
        }
    }

    static final class BulletCompound extends BulletShape implements Compound {
        BulletCompound(CompoundCollisionShape shape) {
            super(shape);
        }

        @Override
        public void addChild(Shape child, Vector3f offset) {
            ((CompoundCollisionShape) shape).addChildShape(((BulletShape) child).shape, offset);
        }

        @Override
        public void removeChild(Shape child) {
            ((CompoundCollisionShape) shape).removeChildShape(((BulletShape) child).shape);
        }
    }

    static final class BulletBody implements Body {
        final PhysicsRigidBody rigid;

        BulletBody(PhysicsRigidBody rigid) {
            this.rigid = rigid;
        }

        @Override
        public Vector3f location(Vector3f store) {
            return rigid.getPhysicsLocation(store);
        }

        @Override
        public void setLocation(Vector3f at) {
            rigid.setPhysicsLocation(at);
        }

        @Override
        public Quaternion rotation(Quaternion store) {
            return rigid.getPhysicsRotation(store);
        }

        @Override
        public void setRotation(Quaternion to) {
            rigid.setPhysicsRotation(to);
        }

        @Override
        public Vector3f linear(Vector3f store) {
            return rigid.getLinearVelocity(store);
        }

        @Override
        public void setLinear(Vector3f to) {
            rigid.setLinearVelocity(to);
        }

        @Override
        public Vector3f angular(Vector3f store) {
            return rigid.getAngularVelocity(store);
        }

        @Override
        public void setAngular(Vector3f to) {
            rigid.setAngularVelocity(to);
        }

        @Override
        public float mass() {
            return rigid.getMass();
        }

        @Override
        public void mass(float mass) {
            rigid.setMass(mass);
        }

        @Override
        public float friction() {
            return rigid.getFriction();
        }

        @Override
        public void friction(float friction) {
            rigid.setFriction(friction);
        }

        @Override
        public float restitution() {
            return rigid.getRestitution();
        }

        @Override
        public void restitution(float restitution) {
            rigid.setRestitution(restitution);
        }

        @Override
        public void damping(float linear, float angular) {
            rigid.setDamping(linear, angular);
        }

        @Override
        public void sleepThresholds(float linear, float angular) {
            rigid.setSleepingThresholds(linear, angular);
        }

        @Override
        public void ccd(float motionThreshold, float sweptRadius) {
            rigid.setCcdMotionThreshold(motionThreshold);
            rigid.setCcdSweptSphereRadius(sweptRadius);
        }

        @Override
        public void kinematic(boolean on) {
            rigid.setKinematic(on);
        }

        @Override
        public void activate() {
            rigid.activate();
        }

        @Override
        public boolean active() {
            return rigid.isActive();
        }

        @Override
        public boolean asleep() {
            return rigid.getActivationState() == DISABLE_SIMULATION;
        }

        // DISABLE_SIMULATION survives activate(), only the native setter clears it
        @Override
        public void revive() {
            if (!asleep()) return;
            if (!activationProbed) {
                activationProbed = true;
                try {
                    setActivation = MethodHandles.lookup().findStatic(
                            Class.forName("com.jme3.bullet.objects.PhysicsBody"),
                            "setActivationState",
                            MethodType.methodType(void.class, long.class, int.class));
                } catch (ReflectiveOperationException ignored) {
                    setActivation = null;
                }
            }
            if (setActivation != null) {
                try {
                    setActivation.invokeExact(rigid.nativeId(), 1);
                    return;
                } catch (Throwable ignored) {
                }
            }
            rigid.activate(true);
        }

        @Override
        public void impulse(Vector3f impulse, Vector3f offset) {
            rigid.applyImpulse(impulse, offset);
        }

        @Override
        public void centralImpulse(Vector3f impulse) {
            rigid.applyCentralImpulse(impulse);
        }

        @Override
        public void centralForce(Vector3f force) {
            rigid.applyCentralForce(force);
        }

        @Override
        public void torque(Vector3f torque) {
            rigid.applyTorque(torque);
        }

        @Override
        public void torqueImpulse(Vector3f torque) {
            rigid.applyTorqueImpulse(torque);
        }

        @Override
        public Shape shape() {
            CollisionShape cs = rigid.getCollisionShape();
            return cs instanceof CompoundCollisionShape compound
                    ? new BulletCompound(compound) : new BulletShape(cs);
        }

        @Override
        public void shape(Shape shape) {
            rigid.setCollisionShape(((BulletShape) shape).shape);
        }
    }

    static final class BulletJoint implements Joint {
        final PhysicsJoint joint;
        private final Body a;
        private final Body b;

        BulletJoint(PhysicsJoint joint, Body a, Body b) {
            this.joint = joint;
            this.a = a;
            this.b = b;
        }

        @Override
        public boolean cone() {
            return joint instanceof ConeJoint;
        }

        @Override
        public Body a() {
            return a;
        }

        @Override
        public Body b() {
            return b;
        }

        @Override
        public Vector3f pivotA(Vector3f store) {
            return joint instanceof com.jme3.bullet.joints.Constraint c
                    ? c.getPivotA(store) : new Vector3f();
        }

        @Override
        public Vector3f pivotB(Vector3f store) {
            return joint instanceof com.jme3.bullet.joints.Constraint c
                    ? c.getPivotB(store) : new Vector3f();
        }

        @Override
        public void linkedCollision(boolean on) {
            if (joint instanceof com.jme3.bullet.joints.Constraint c) {
                c.setCollisionBetweenLinkedBodies(on);
            }
        }
    }
}
