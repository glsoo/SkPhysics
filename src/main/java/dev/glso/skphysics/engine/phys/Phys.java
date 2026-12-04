package dev.glso.skphysics.engine.phys;

import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;

public interface Phys {

    String id();

    String display();

    Space space(float accuracy, int subSteps);

    Shape box(float hx, float hy, float hz);

    Compound compound(int expected);

    Body body(Shape shape, float mass);

    Joint cone(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
               Matrix3f frameA, Matrix3f frameB, float swing, float side, float twist);

    Joint rope(Body a, Body b, Vector3f pivotA, Vector3f pivotB);

    Joint hinge(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                Vector3f axisA, Vector3f axisB, boolean motor, float speed, float impulse);

    Joint piston(Body a, Body b, Vector3f pivotA, Vector3f pivotB,
                 Matrix3f frameA, Matrix3f frameB, boolean motor, float speed, float force);

    interface Space {
        void setGravity(Vector3f gravity);

        Vector3f gravity(Vector3f store);

        void accuracy(float step, int subSteps);

        void solverIterations(int iterations);

        void splitImpulse(boolean on);

        void sleeping(boolean enabled, float deadline);

        void add(Body body);

        void remove(Body body);

        void add(Joint joint);

        void remove(Joint joint);

        void step(float delta, int maxSubSteps);

        void close();
    }

    interface Shape {
    }

    interface Compound extends Shape {
        void addChild(Shape child, Vector3f offset);

        void removeChild(Shape child);
    }

    interface Body {
        Vector3f location(Vector3f store);

        void setLocation(Vector3f at);

        Quaternion rotation(Quaternion store);

        void setRotation(Quaternion to);

        Vector3f linear(Vector3f store);

        void setLinear(Vector3f to);

        Vector3f angular(Vector3f store);

        void setAngular(Vector3f to);

        float mass();

        void mass(float mass);

        float friction();

        void friction(float friction);

        float restitution();

        void restitution(float restitution);

        void damping(float linear, float angular);

        void sleepThresholds(float linear, float angular);

        void ccd(float motionThreshold, float sweptRadius);

        void kinematic(boolean on);

        void activate();

        boolean active();

        boolean asleep();

        void revive();

        void impulse(Vector3f impulse, Vector3f offset);

        void centralImpulse(Vector3f impulse);

        void centralForce(Vector3f force);

        void torque(Vector3f torque);

        void torqueImpulse(Vector3f torque);

        Shape shape();

        void shape(Shape shape);
    }

    interface Joint {
        boolean cone();

        Body a();

        Body b();

        Vector3f pivotA(Vector3f store);

        Vector3f pivotB(Vector3f store);

        void linkedCollision(boolean on);
    }
}
