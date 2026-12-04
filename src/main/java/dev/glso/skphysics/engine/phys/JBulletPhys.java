package dev.glso.skphysics.engine.phys;

import com.bulletphysics.BulletGlobals;
import com.bulletphysics.collision.broadphase.DbvtBroadphase;
import com.bulletphysics.collision.dispatch.CollisionDispatcher;
import com.bulletphysics.collision.dispatch.CollisionFlags;
import com.bulletphysics.collision.dispatch.DefaultCollisionConfiguration;
import com.bulletphysics.collision.shapes.BoxShape;
import com.bulletphysics.collision.shapes.CompoundShape;
import com.bulletphysics.dynamics.DiscreteDynamicsWorld;
import com.bulletphysics.dynamics.RigidBody;
import com.bulletphysics.dynamics.constraintsolver.ConeTwistConstraint;
import com.bulletphysics.dynamics.constraintsolver.HingeConstraint;
import com.bulletphysics.dynamics.constraintsolver.Point2PointConstraint;
import com.bulletphysics.dynamics.constraintsolver.SequentialImpulseConstraintSolver;
import com.bulletphysics.dynamics.constraintsolver.SliderConstraint;
import com.bulletphysics.dynamics.constraintsolver.TypedConstraint;
import com.bulletphysics.linearmath.Transform;
import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;

import javax.vecmath.Quat4f;

public final class JBulletPhys implements Phys {

    private static final int ISLAND_SLEEPING = 2;
    private static final int DISABLE_DEACTIVATION = 4;
    private static final int DISABLE_SIMULATION = 5;

    @Override
    public String id() {
        return "jbullet";
    }

    @Override
    public String display() {
        return "Bullet (jbullet, pure Java)";
    }

    @Override
    public Space space(float accuracy, int subSteps) {
        return new JSpace(accuracy, subSteps);
    }

    @Override
    public Shape box(float hx, float hy, float hz) {
        return new JShape(new BoxShape(vec(hx, hy, hz)));
    }

    @Override
    public Compound compound(int expected) {
        return new JCompound(new CompoundShape());
    }

    @Override
    public Body body(Shape shape, float mass) {
        return new JBody(((JShape) shape).shape, mass);
    }

    @Override
    public Joint cone(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                      Matrix3f frameA, Matrix3f frameB, float swing, float side, float twist) {
        ConeTwistConstraint c = new ConeTwistConstraint(rigid(a), rigid(b),
                frame(pivotA, frameA), frame(pivotB, frameB));
        c.setLimit(swing, side, twist);
        return new JJoint(c, a, b, true);
    }

    @Override
    public Joint rope(Body a, Body b, Vector3f pivotA, Vector3f pivotB) {
        return new JJoint(new Point2PointConstraint(rigid(a), rigid(b), vec(pivotA), vec(pivotB)),
                a, b, false);
    }

    @Override
    public Joint hinge(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                       Vector3f axisA, Vector3f axisB, boolean motor, float speed, float impulse) {
        HingeConstraint h = new HingeConstraint(rigid(a), rigid(b),
                vec(pivotA), vec(pivotB), vec(axisA), vec(axisB));
        if (motor) h.enableAngularMotor(true, speed, impulse);
        return new JJoint(h, a, b, false);
    }

    @Override
    public Joint piston(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                        Matrix3f frameA, Matrix3f frameB, boolean motor, float speed, float force) {
        SliderConstraint s = new SliderConstraint(rigid(a), rigid(b),
                frame(pivotA, frameA), frame(pivotB, frameB), true);
        if (motor) {
            s.setPoweredLinMotor(true);
            s.setTargetLinMotorVelocity(speed);
            s.setMaxLinMotorForce(force);
        }
        return new JJoint(s, a, b, false);
    }

    private static RigidBody rigid(Body body) {
        return ((JBody) body).rigid;
    }

    private static javax.vecmath.Vector3f vec(float x, float y, float z) {
        return new javax.vecmath.Vector3f(x, y, z);
    }

    private static javax.vecmath.Vector3f vec(Vector3f v) {
        return new javax.vecmath.Vector3f(v.x, v.y, v.z);
    }

    private static Vector3f out(javax.vecmath.Vector3f v, Vector3f store) {
        Vector3f to = store == null ? new Vector3f() : store;
        return to.set(v.x, v.y, v.z);
    }

    private static Transform frame(Vector3f origin, Matrix3f basis) {
        Transform t = new Transform();
        t.setIdentity();
        t.origin.set(origin.x, origin.y, origin.z);
        if (basis != null) {
            t.basis.set(new float[]{
                    basis.get(0, 0), basis.get(0, 1), basis.get(0, 2),
                    basis.get(1, 0), basis.get(1, 1), basis.get(1, 2),
                    basis.get(2, 0), basis.get(2, 1), basis.get(2, 2)});
        }
        return t;
    }

    static final class JSpace implements Space {
        // one substep plus friction over ~0.5 and jbullet drops bodies through floors
        private static final float SAFE_STEP = 1f / 120f;

        private final DiscreteDynamicsWorld world;
        private float step = SAFE_STEP;

        JSpace(float accuracy, int subSteps) {
            DefaultCollisionConfiguration config = new DefaultCollisionConfiguration();
            world = new DiscreteDynamicsWorld(new CollisionDispatcher(config), new DbvtBroadphase(),
                    new SequentialImpulseConstraintSolver(), config);
            accuracy(accuracy, subSteps);
            world.getSolverInfo().splitImpulse = true;
        }

        @Override
        public void setGravity(Vector3f gravity) {
            world.setGravity(vec(gravity));
        }

        @Override
        public Vector3f gravity(Vector3f store) {
            return out(world.getGravity(new javax.vecmath.Vector3f()), store);
        }

        @Override
        public void accuracy(float step, int subSteps) {
            this.step = Math.min(step, SAFE_STEP);
        }

        @Override
        public void solverIterations(int iterations) {
            world.getSolverInfo().numIterations = iterations;
        }

        @Override
        public void splitImpulse(boolean on) {
            world.getSolverInfo().splitImpulse = on;
        }

        @Override
        public void sleeping(boolean enabled, float deadline) {
            BulletGlobals.setDeactivationDisabled(!enabled);
            if (enabled) BulletGlobals.setDeactivationTime(deadline);
        }

        @Override
        public void add(Body body) {
            world.addRigidBody(rigid(body));
        }

        @Override
        public void remove(Body body) {
            world.removeRigidBody(rigid(body));
        }

        @Override
        public void add(Joint joint) {
            world.addConstraint(((JJoint) joint).joint, true);
        }

        @Override
        public void remove(Joint joint) {
            world.removeConstraint(((JJoint) joint).joint);
        }

        @Override
        public void step(float delta, int maxSubSteps) {
            int needed = (int) Math.ceil(delta / step) + 1;
            world.stepSimulation(delta, Math.max(maxSubSteps, needed), step);
        }

        @Override
        public void close() {
        }
    }

    static class JShape implements Shape {
        final com.bulletphysics.collision.shapes.CollisionShape shape;

        JShape(com.bulletphysics.collision.shapes.CollisionShape shape) {
            this.shape = shape;
        }
    }

    static final class JCompound extends JShape implements Compound {
        JCompound(CompoundShape shape) {
            super(shape);
        }

        @Override
        public void addChild(Shape child, Vector3f offset) {
            ((CompoundShape) shape).addChildShape(frame(offset, null), ((JShape) child).shape);
        }

        @Override
        public void removeChild(Shape child) {
            ((CompoundShape) shape).removeChildShape(((JShape) child).shape);
        }
    }

    static final class JBody implements Body {
        final RigidBody rigid;
        private final Transform scratch = new Transform();
        private float mass;

        JBody(com.bulletphysics.collision.shapes.CollisionShape shape, float mass) {
            this.mass = mass;
            javax.vecmath.Vector3f inertia = new javax.vecmath.Vector3f();
            if (mass > 0f) shape.calculateLocalInertia(mass, inertia);
            rigid = new RigidBody(mass, null, shape, inertia);
        }

        private Transform world() {
            return rigid.getWorldTransform(scratch);
        }

        @Override
        public Vector3f location(Vector3f store) {
            return out(world().origin, store);
        }

        @Override
        public void setLocation(Vector3f at) {
            Transform t = world();
            t.origin.set(at.x, at.y, at.z);
            rigid.setWorldTransform(t);
            rigid.setInterpolationWorldTransform(t);
        }

        @Override
        public Quaternion rotation(Quaternion store) {
            Quat4f q = world().getRotation(new Quat4f());
            Quaternion to = store == null ? new Quaternion() : store;
            return to.set(q.x, q.y, q.z, q.w);
        }

        @Override
        public void setRotation(Quaternion to) {
            Transform t = world();
            t.setRotation(new Quat4f(to.getX(), to.getY(), to.getZ(), to.getW()));
            rigid.setWorldTransform(t);
            rigid.setInterpolationWorldTransform(t);
        }

        @Override
        public Vector3f linear(Vector3f store) {
            return out(rigid.getLinearVelocity(new javax.vecmath.Vector3f()), store);
        }

        @Override
        public void setLinear(Vector3f to) {
            rigid.setLinearVelocity(vec(to));
        }

        @Override
        public Vector3f angular(Vector3f store) {
            return out(rigid.getAngularVelocity(new javax.vecmath.Vector3f()), store);
        }

        @Override
        public void setAngular(Vector3f to) {
            rigid.setAngularVelocity(vec(to));
        }

        @Override
        public float mass() {
            return mass;
        }

        @Override
        public void mass(float mass) {
            this.mass = mass;
            javax.vecmath.Vector3f inertia = new javax.vecmath.Vector3f();
            if (mass > 0f) rigid.getCollisionShape().calculateLocalInertia(mass, inertia);
            rigid.setMassProps(mass, inertia);
            rigid.updateInertiaTensor();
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
            int flags = rigid.getCollisionFlags();
            rigid.setCollisionFlags(on ? flags | CollisionFlags.KINEMATIC_OBJECT
                    : flags & ~CollisionFlags.KINEMATIC_OBJECT);
            if (on) rigid.forceActivationState(DISABLE_DEACTIVATION);
        }

        @Override
        public void activate() {
            rigid.activate();
        }

        @Override
        public boolean active() {
            int state = rigid.getActivationState();
            return state != ISLAND_SLEEPING && state != DISABLE_SIMULATION;
        }

        @Override
        public boolean asleep() {
            return rigid.getActivationState() == DISABLE_SIMULATION;
        }

        @Override
        public void revive() {
            if (rigid.getActivationState() == DISABLE_SIMULATION) rigid.setActivationState(1);
            rigid.activate(true);
        }

        @Override
        public void impulse(Vector3f impulse, Vector3f offset) {
            rigid.applyImpulse(vec(impulse), vec(offset));
        }

        @Override
        public void centralImpulse(Vector3f impulse) {
            rigid.applyCentralImpulse(vec(impulse));
        }

        @Override
        public void centralForce(Vector3f force) {
            rigid.applyCentralForce(vec(force));
        }

        @Override
        public void torque(Vector3f torque) {
            rigid.applyTorque(vec(torque));
        }

        @Override
        public void torqueImpulse(Vector3f torque) {
            rigid.applyTorqueImpulse(vec(torque));
        }

        @Override
        public Shape shape() {
            com.bulletphysics.collision.shapes.CollisionShape cs = rigid.getCollisionShape();
            return cs instanceof CompoundShape compound ? new JCompound(compound) : new JShape(cs);
        }

        @Override
        public void shape(Shape shape) {
            rigid.setCollisionShape(((JShape) shape).shape);
            mass(mass);
        }
    }

    static final class JJoint implements Joint {
        final TypedConstraint joint;
        private final Body a;
        private final Body b;
        private final boolean cone;

        JJoint(TypedConstraint joint, Body a, Body b, boolean cone) {
            this.joint = joint;
            this.a = a;
            this.b = b;
            this.cone = cone;
        }

        @Override
        public boolean cone() {
            return cone;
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
            if (joint instanceof ConeTwistConstraint c) return out(c.getAFrame(new Transform()).origin, store);
            if (joint instanceof Point2PointConstraint p) return out(p.getPivotInA(new javax.vecmath.Vector3f()), store);
            return store == null ? new Vector3f() : store.set(0, 0, 0);
        }

        @Override
        public Vector3f pivotB(Vector3f store) {
            if (joint instanceof ConeTwistConstraint c) return out(c.getBFrame(new Transform()).origin, store);
            if (joint instanceof Point2PointConstraint p) return out(p.getPivotInB(new javax.vecmath.Vector3f()), store);
            return store == null ? new Vector3f() : store.set(0, 0, 0);
        }

        @Override
        public void linkedCollision(boolean on) {
        }
    }
}
