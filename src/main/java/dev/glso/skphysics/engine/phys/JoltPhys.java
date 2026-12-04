package dev.glso.skphysics.engine.phys;

import com.github.stephengold.joltjni.BodyCreationSettings;
import com.github.stephengold.joltjni.BodyInterface;
import com.github.stephengold.joltjni.BoxShape;
import com.github.stephengold.joltjni.BroadPhaseLayerInterfaceTable;
import com.github.stephengold.joltjni.Constraint;
import com.github.stephengold.joltjni.HingeConstraintSettings;
import com.github.stephengold.joltjni.JobSystemThreadPool;
import com.github.stephengold.joltjni.Jolt;
import com.github.stephengold.joltjni.MassProperties;
import com.github.stephengold.joltjni.MutableCompoundShape;
import com.github.stephengold.joltjni.NativeLibraryLoader;
import com.github.stephengold.joltjni.ObjectLayerPairFilterTable;
import com.github.stephengold.joltjni.ObjectVsBroadPhaseLayerFilterTable;
import com.github.stephengold.joltjni.PhysicsSettings;
import com.github.stephengold.joltjni.PhysicsSystem;
import com.github.stephengold.joltjni.PointConstraintSettings;
import com.github.stephengold.joltjni.Quat;
import com.github.stephengold.joltjni.RVec3;
import com.github.stephengold.joltjni.SliderConstraintSettings;
import com.github.stephengold.joltjni.SwingTwistConstraintSettings;
import com.github.stephengold.joltjni.TempAllocatorMalloc;
import com.github.stephengold.joltjni.TwoBodyConstraintSettings;
import com.github.stephengold.joltjni.Vec3;
import com.github.stephengold.joltjni.enumerate.EActivation;
import com.github.stephengold.joltjni.enumerate.EConstraintSpace;
import com.github.stephengold.joltjni.enumerate.EMotionQuality;
import com.github.stephengold.joltjni.enumerate.EMotionType;
import com.github.stephengold.joltjni.enumerate.EOverrideMassProperties;
import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public final class JoltPhys implements Phys {

    private static final String NATIVE = "linux/x86-64/com/github/stephengold/libjoltjni.so";
    private static final int LAYER_STATIC = 0;
    private static final int LAYER_MOVING = 1;
    private static final int LAYERS = 2;
    private static final int ALL_DOFS = 63;

    private static boolean started;

    private JoltSpace current;

    public JoltPhys() {
        start();
    }

    private static synchronized void start() {
        if (started) return;
        try (InputStream in = JoltPhys.class.getClassLoader().getResourceAsStream(NATIVE)) {
            if (in == null) throw new IllegalStateException("jolt native " + NATIVE + " is not on the classpath");
            Path file = Files.createTempFile("libjoltjni", ".so");
            Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
            file.toFile().deleteOnExit();
            NativeLibraryLoader.loadLibrary(file.toAbsolutePath().toString());
        } catch (IOException e) {
            throw new IllegalStateException("could not unpack the jolt native", e);
        }
        Jolt.registerDefaultAllocator();
        Jolt.installDefaultAssertCallback();
        Jolt.installDefaultTraceCallback();
        Jolt.newFactory();
        Jolt.registerTypes();
        started = true;
    }

    @Override
    public String id() {
        return "jolt";
    }

    @Override
    public String display() {
        return "Jolt Physics (jolt-jni)";
    }

    @Override
    public Space space(float accuracy, int subSteps) {
        current = new JoltSpace(accuracy, subSteps);
        return current;
    }

    @Override
    public Shape box(float hx, float hy, float hz) {
        return new JoltShape(new BoxShape(hx, hy, hz));
    }

    @Override
    public Compound compound(int expected) {
        return new JoltCompound();
    }

    // jolt makes bodies through the space, so the engine's one space has to exist first
    @Override
    public Body body(Shape shape, float mass) {
        if (current == null) throw new IllegalStateException("the jolt space must exist before any body");
        return new JoltBody(current.bodies, ((JoltShape) shape).shape, mass);
    }

    @Override
    public Joint cone(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                      Matrix3f frameA, Matrix3f frameB, float swing, float side, float twist) {
        SwingTwistConstraintSettings settings = new SwingTwistConstraintSettings();
        settings.setSpace(EConstraintSpace.LocalToBodyCom);
        settings.setPosition1(pivotA.x, pivotA.y, pivotA.z);
        settings.setPosition2(pivotB.x, pivotB.y, pivotB.z);
        settings.setTwistAxis1(0f, 1f, 0f);
        settings.setTwistAxis2(0f, 1f, 0f);
        settings.setPlaneAxis1(1f, 0f, 0f);
        settings.setPlaneAxis2(1f, 0f, 0f);
        settings.setNormalHalfConeAngle(swing);
        settings.setPlaneHalfConeAngle(side);
        settings.setTwistMinAngle(-twist);
        settings.setTwistMaxAngle(twist);
        JoltJoint joint = new JoltJoint(settings, a, b, true);
        joint.pivots(pivotA, pivotB);
        return joint;
    }

    @Override
    public Joint rope(Body a, Body b, Vector3f pivotA, Vector3f pivotB) {
        PointConstraintSettings settings = new PointConstraintSettings();
        settings.setSpace(EConstraintSpace.LocalToBodyCom);
        settings.setPoint1(pivotA.x, pivotA.y, pivotA.z);
        settings.setPoint2(pivotB.x, pivotB.y, pivotB.z);
        JoltJoint joint = new JoltJoint(settings, a, b, false);
        joint.pivots(pivotA, pivotB);
        return joint;
    }

    @Override
    public Joint hinge(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                       Vector3f axisA, Vector3f axisB, boolean motor, float speed, float impulse) {
        HingeConstraintSettings settings = new HingeConstraintSettings();
        settings.setSpace(EConstraintSpace.LocalToBodyCom);
        settings.setPoint1(pivotA.x, pivotA.y, pivotA.z);
        settings.setPoint2(pivotB.x, pivotB.y, pivotB.z);
        settings.setHingeAxis1(vec(axisA));
        settings.setHingeAxis2(vec(axisB));
        settings.setNormalAxis1(perp(axisA));
        settings.setNormalAxis2(perp(axisB));
        if (motor) settings.getMotorSettings().setTorqueLimit(impulse);
        JoltJoint joint = new JoltJoint(settings, a, b, false);
        joint.pivots(pivotA, pivotB);
        if (motor) joint.motor(speed);
        return joint;
    }

    @Override
    public Joint piston(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                        Matrix3f frameA, Matrix3f frameB, boolean motor, float speed, float force) {
        SliderConstraintSettings settings = new SliderConstraintSettings();
        settings.setSpace(EConstraintSpace.LocalToBodyCom);
        settings.setPoint1(pivotA.x, pivotA.y, pivotA.z);
        settings.setPoint2(pivotB.x, pivotB.y, pivotB.z);
        Vector3f axis = axisOf(frameA);
        settings.setSliderAxis1(vec(axis));
        settings.setSliderAxis2(vec(axis));
        settings.setNormalAxis1(perp(axis));
        settings.setNormalAxis2(perp(axis));
        if (motor) settings.getMotorSettings().setForceLimit(force);
        JoltJoint joint = new JoltJoint(settings, a, b, false);
        joint.pivots(pivotA, pivotB);
        if (motor) joint.motor(speed);
        return joint;
    }

    private static Vector3f axisOf(Matrix3f frame) {
        if (frame == null) return new Vector3f(0f, 1f, 0f);
        Vector3f axis = new Vector3f(frame.get(0, 0), frame.get(1, 0), frame.get(2, 0));
        return axis.lengthSquared() < 1e-6f ? new Vector3f(0f, 1f, 0f) : axis.normalize();
    }

    private static Vec3 perp(Vector3f axis) {
        Vector3f other = Math.abs(axis.y) > 0.9f ? new Vector3f(1f, 0f, 0f) : new Vector3f(0f, 1f, 0f);
        Vector3f out = axis.cross(other);
        if (out.lengthSquared() < 1e-6f) out = new Vector3f(1f, 0f, 0f);
        out = out.normalize();
        return new Vec3(out.x, out.y, out.z);
    }

    private static Vec3 vec(Vector3f v) {
        return new Vec3(v.x, v.y, v.z);
    }

    private static Vector3f out(Vec3 v, Vector3f store) {
        Vector3f to = store == null ? new Vector3f() : store;
        return to.set(v.getX(), v.getY(), v.getZ());
    }

    static final class JoltSpace implements Space {
        private final PhysicsSystem system = new PhysicsSystem();
        private final TempAllocatorMalloc allocator = new TempAllocatorMalloc();
        private final JobSystemThreadPool jobs;
        final BodyInterface bodies;
        private float step;

        JoltSpace(float accuracy, int subSteps) {
            BroadPhaseLayerInterfaceTable layers = new BroadPhaseLayerInterfaceTable(LAYERS, LAYERS);
            layers.mapObjectToBroadPhaseLayer(LAYER_STATIC, LAYER_STATIC);
            layers.mapObjectToBroadPhaseLayer(LAYER_MOVING, LAYER_MOVING);
            ObjectLayerPairFilterTable pairs = new ObjectLayerPairFilterTable(LAYERS);
            pairs.enableCollision(LAYER_MOVING, LAYER_MOVING);
            pairs.enableCollision(LAYER_MOVING, LAYER_STATIC);
            ObjectVsBroadPhaseLayerFilterTable broad =
                    new ObjectVsBroadPhaseLayerFilterTable(layers, LAYERS, pairs, LAYERS);
            system.init(120_000, 0, 120_000, 20_000, layers, broad, pairs); // terrain churn needs the headroom
            jobs = new JobSystemThreadPool(2048, 8, Math.max(1,
                    Runtime.getRuntime().availableProcessors() - 1));
            bodies = system.getBodyInterface();
            accuracy(accuracy, subSteps);
        }

        @Override
        public void setGravity(Vector3f gravity) {
            system.setGravity(gravity.x, gravity.y, gravity.z);
        }

        @Override
        public Vector3f gravity(Vector3f store) {
            return out(system.getGravity(), store);
        }

        @Override
        public void accuracy(float step, int subSteps) {
            this.step = step;
        }

        @Override
        public void solverIterations(int iterations) {
            PhysicsSettings settings = system.getPhysicsSettings();
            settings.setNumVelocitySteps(Math.max(1, iterations));
            settings.setNumPositionSteps(Math.max(1, iterations / 4));
            system.setPhysicsSettings(settings);
        }

        @Override
        public void splitImpulse(boolean on) {
        }

        @Override
        public void sleeping(boolean enabled, float deadline) {
            PhysicsSettings settings = system.getPhysicsSettings();
            settings.setAllowSleeping(enabled);
            if (enabled && deadline > 0f) settings.setTimeBeforeSleep(deadline);
            system.setPhysicsSettings(settings);
        }

        @Override
        public void add(Body body) {
            JoltBody jolt = (JoltBody) body;
            jolt.attach(bodies);
        }

        @Override
        public void remove(Body body) {
            ((JoltBody) body).detach(bodies);
        }

        @Override
        public void add(Joint joint) {
            JoltJoint jolt = (JoltJoint) joint;
            jolt.build();
            if (jolt.constraint != null) system.addConstraint(jolt.constraint);
        }

        @Override
        public void remove(Joint joint) {
            JoltJoint jolt = (JoltJoint) joint;
            if (jolt.constraint != null) system.removeConstraint(jolt.constraint);
        }

        @Override
        public void step(float delta, int maxSubSteps) {
            int collisionSteps = Math.max(1, Math.min(maxSubSteps, (int) Math.ceil(delta / step)));
            system.update(delta, collisionSteps, allocator, jobs);
        }

        @Override
        public void close() {
            system.optimizeBroadPhase();
        }
    }

    static class JoltShape implements Shape {
        com.github.stephengold.joltjni.readonly.ConstShape shape;

        JoltShape(com.github.stephengold.joltjni.readonly.ConstShape shape) {
            this.shape = shape;
        }
    }

    static final class JoltCompound extends JoltShape implements Compound {
        private final MutableCompoundShape compound;
        private final List<Shape> children = new ArrayList<>();

        JoltCompound() {
            super(new MutableCompoundShape());
            compound = (MutableCompoundShape) shape;
        }

        @Override
        public void addChild(Shape child, Vector3f offset) {
            compound.addShape(new Vec3(offset.x, offset.y, offset.z), new Quat(),
                    ((JoltShape) child).shape);
            children.add(child);
        }

        @Override
        public void removeChild(Shape child) {
            int at = children.indexOf(child);
            if (at < 0) return;
            compound.removeShape(at);
            children.remove(at);
        }
    }

    static final class JoltBody implements Body {
        private final com.github.stephengold.joltjni.Body body;
        private final int id;
        private float mass;
        private BodyInterface live;

        JoltBody(BodyInterface maker, com.github.stephengold.joltjni.readonly.ConstShape shape, float mass) {
            this.mass = mass;
            BodyCreationSettings settings = new BodyCreationSettings();
            settings.setShape(shape);
            settings.setMotionType(mass > 0f ? EMotionType.Dynamic : EMotionType.Static);
            settings.setObjectLayer(mass > 0f ? LAYER_MOVING : LAYER_STATIC);
            if (mass > 0f) {
                settings.setOverrideMassProperties(EOverrideMassProperties.CalculateInertia);
                MassProperties props = settings.getMassPropertiesOverride();
                props.setMass(mass);
            }
            body = maker.createBody(settings);
            id = body.getId();
        }

        void attach(BodyInterface bodies) {
            live = bodies;
            bodies.addBody(id, mass > 0f ? EActivation.Activate : EActivation.DontActivate);
        }

        void detach(BodyInterface bodies) {
            bodies.removeBody(id);
            live = null;
        }

        @Override
        public Vector3f location(Vector3f store) {
            RVec3 at = body.getPosition();
            Vector3f to = store == null ? new Vector3f() : store;
            return to.set(at.x(), at.y(), at.z());
        }

        @Override
        public void setLocation(Vector3f at) {
            if (live != null) {
                live.setPositionAndRotation(id, new RVec3(at.x, at.y, at.z), body.getRotation(),
                        EActivation.Activate);
            } else {
                body.setPositionAndRotationInternal(new RVec3(at.x, at.y, at.z), body.getRotation());
            }
        }

        @Override
        public Quaternion rotation(Quaternion store) {
            Quat q = body.getRotation();
            Quaternion to = store == null ? new Quaternion() : store;
            return to.set(q.getX(), q.getY(), q.getZ(), q.getW());
        }

        @Override
        public void setRotation(Quaternion to) {
            Quat q = new Quat(to.getX(), to.getY(), to.getZ(), to.getW());
            if (live != null) {
                live.setPositionAndRotation(id, body.getPosition(), q, EActivation.Activate);
            } else {
                body.setPositionAndRotationInternal(body.getPosition(), q);
            }
        }

        @Override
        public Vector3f linear(Vector3f store) {
            return out(body.getLinearVelocity(), store);
        }

        @Override
        public void setLinear(Vector3f to) {
            body.setLinearVelocity(vec(to));
        }

        @Override
        public Vector3f angular(Vector3f store) {
            return out(body.getAngularVelocity(), store);
        }

        @Override
        public void setAngular(Vector3f to) {
            body.setAngularVelocity(vec(to));
        }

        @Override
        public float mass() {
            return mass;
        }

        @Override
        public void mass(float mass) {
            this.mass = mass;
            if (mass <= 0f || body.isStatic()) return;
            MassProperties props = body.getShape().getMassProperties();
            props.scaleToMass(mass);
            body.getMotionProperties().setMassProperties(ALL_DOFS, props);
        }

        @Override
        public float friction() {
            return body.getFriction();
        }

        @Override
        public void friction(float friction) {
            body.setFriction(friction);
        }

        @Override
        public float restitution() {
            return body.getRestitution();
        }

        @Override
        public void restitution(float restitution) {
            body.setRestitution(restitution);
        }

        @Override
        public void damping(float linear, float angular) {
            if (body.isStatic()) return;
            body.getMotionProperties().setLinearDamping(linear);
            body.getMotionProperties().setAngularDamping(angular);
        }

        @Override
        public void sleepThresholds(float linear, float angular) {
        }

        @Override
        public void ccd(float motionThreshold, float sweptRadius) {
            if (live != null && !body.isStatic()) live.setMotionQuality(id, EMotionQuality.LinearCast);
        }

        @Override
        public void kinematic(boolean on) {
            body.setMotionType(on ? EMotionType.Kinematic
                    : mass > 0f ? EMotionType.Dynamic : EMotionType.Static);
        }

        @Override
        public void activate() {
            if (live != null && !body.isStatic()) live.activateBody(id);
        }

        @Override
        public boolean active() {
            return body.isActive();
        }

        @Override
        public boolean asleep() {
            return !body.isStatic() && !body.isActive();
        }

        @Override
        public void revive() {
            activate();
        }

        @Override
        public void impulse(Vector3f impulse, Vector3f offset) {
            Vector3f at = location(null).addLocal(offset);
            body.addImpulse(vec(impulse), new RVec3(at.x, at.y, at.z));
        }

        @Override
        public void centralImpulse(Vector3f impulse) {
            body.addImpulse(vec(impulse));
        }

        @Override
        public void centralForce(Vector3f force) {
            body.addForce(vec(force));
        }

        @Override
        public void torque(Vector3f torque) {
            body.addTorque(vec(torque));
        }

        @Override
        public void torqueImpulse(Vector3f torque) {
            if (live != null) live.addAngularImpulse(id, vec(torque));
        }

        @Override
        public Shape shape() {
            com.github.stephengold.joltjni.readonly.ConstShape live = body.getShape();
            return live instanceof MutableCompoundShape ? new JoltCompound() : new JoltShape(live);
        }

        @Override
        public void shape(Shape shape) {
            if (live != null) {
                live.setShape(id, ((JoltShape) shape).shape, true, EActivation.Activate);
            }
        }
    }

    static final class JoltJoint implements Joint {
        private final TwoBodyConstraintSettings settings;
        private final Body a;
        private final Body b;
        private final boolean cone;
        private final Vector3f pivotA = new Vector3f();
        private final Vector3f pivotB = new Vector3f();
        private float motorSpeed = Float.NaN;
        Constraint constraint;

        JoltJoint(TwoBodyConstraintSettings settings, Body a, Body b, boolean cone) {
            this.settings = settings;
            this.a = a;
            this.b = b;
            this.cone = cone;
        }

        void pivots(Vector3f a, Vector3f b) {
            pivotA.set(a);
            pivotB.set(b);
        }

        void motor(float speed) {
            motorSpeed = speed;
        }

        void build() {
            if (constraint != null) return;
            constraint = settings.create(((JoltBody) a).body, ((JoltBody) b).body);
            if (Float.isNaN(motorSpeed)) return;
            if (constraint instanceof com.github.stephengold.joltjni.HingeConstraint h) {
                h.setMotorState(com.github.stephengold.joltjni.enumerate.EMotorState.Velocity);
                h.setTargetAngularVelocity(motorSpeed);
            } else if (constraint instanceof com.github.stephengold.joltjni.SliderConstraint sl) {
                sl.setMotorState(com.github.stephengold.joltjni.enumerate.EMotorState.Velocity);
                sl.setTargetVelocity(motorSpeed);
            }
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
            Vector3f to = store == null ? new Vector3f() : store;
            return to.set(pivotA);
        }

        @Override
        public Vector3f pivotB(Vector3f store) {
            Vector3f to = store == null ? new Vector3f() : store;
            return to.set(pivotB);
        }

        @Override
        public void linkedCollision(boolean on) {
        }
    }
}
