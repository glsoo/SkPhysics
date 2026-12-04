package dev.glso.skphysics.engine;

import dev.glso.skphysics.format.Format;
import dev.glso.skphysics.engine.phys.Engines;
import dev.glso.skphysics.engine.phys.Phys;
import com.jme3.math.Matrix3f;
import com.jme3.math.Quaternion;
import com.jme3.math.Vector3f;
import dev.glso.skphysics.engine.api.PhysicsBody;
import dev.glso.skphysics.engine.api.PhysicsConfig;
import dev.glso.skphysics.engine.api.SkPhysicsApi;
import dev.glso.skphysics.engine.api.SpawnOptions;
import dev.glso.skphysics.engine.api.event.PhysicsBodyRemoveEvent;
import dev.glso.skphysics.engine.api.event.PhysicsBodySpawnEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.Shulker;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.bukkit.util.VoxelShape;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class PhysicsManager implements SkPhysicsApi {
    private final EnginePlugin plugin;
    private final Phys phys;
    private final Phys.Space space;
    private PhysicsConfig config;
    private Materials materials;

    private boolean running = false;
    private boolean playerPush;
    private boolean playerWalk;

    private boolean weightMap = false;

    private static final float HALF = 0.5f;

    private static final float MIN_HALF = 0.02f;

    private float displayLookahead = 1.0f;

    private static final float TIME_STEP = 1f / 20f;

    private static final int KEEP_MARGIN = 1;

    private static final float LOOKAHEAD_SPEED = 4.0f;

    private static final float CCD_MOTION_THRESHOLD = 0.15f;
    private static final float CCD_SWEPT_RADIUS = 0.40f;

    private static final float PLAYER_HALF_W = 0.35f;
    private static final float PLAYER_HALF_H = 0.95f;

    private float grabDefaultDistance = 4.0f;

    private float grabMinDistance = 1.5f;
    private float grabMaxSpeed = 40.0f;
    private double grabRange = 24.0;
    private double pickRadius = 1.2;

    private double grabRadius = 1.6;

    private static final float HOLD_RESPONSE = 12.0f;

    private static final int BUOY_SAMPLES = 5;

    private static final float WATER_LINEAR_DRAG = 0.22f;
    private static final float WATER_ANGULAR_DRAG = 0.18f;

    private static final float WATER_BOB_FREQ = 3.14f;
    private static final float WATER_ROCK = 0.6f;
    private static final float WATER_ROCK_FREQ = 2.2f;

    private static final float WATER_PARTICLE_MIN_SPEED = 5.0f;
    private static final float WATER_PARTICLE_SPEED_RANGE = 10.0f;

    static final class RenderPart {
        final BlockDisplay display;
        BlockData block;

        final org.joml.Vector3f offset;

        final double volume;

        Shulker collider;

        Interaction interaction;

        BlockData savedBlock;

        boolean burnerGlowing;

        double rwx, rwy, rwz;

        double rvx, rvy, rvz;

        boolean enabled = true;

        boolean manualSeat;

        boolean isRotor;
        org.joml.Vector3f rotorHub;
        double rotorSpin;

        List<Phys.Shape> childShapes;
        List<Vector3f> childOffsets;
        boolean colliderAttached = true;

        RenderPart(BlockDisplay display, BlockData block, org.joml.Vector3f offset, double volume) {
            this.display = display;
            this.block = block;
            this.offset = offset;
            this.volume = volume;
        }
    }

    final class PhysicsBodyImpl implements PhysicsBody {
        final UUID id;
        final Phys.Body rigid;
        final World world;
        final List<RenderPart> parts;

        List<org.joml.Vector3f> airPockets = java.util.Collections.emptyList();

        boolean isBalloon = false;

        float balloonFill = 0f;

        int balloonBurnerCount = 0;

        Map<Cell, BlockData> fakeCells = new HashMap<>();
        boolean displaysHidden = false;
        boolean removed;

        float thrustMul = 1f;

        float speedCap = -1f;

        float liftMul = 1f;

        Vector3f lastLin;

        org.joml.Quaternionf lastRenderRot;

        Feats feats;
        boolean featsStale = true;
        long bornTick = Long.MIN_VALUE;
        long[] terrainKeys;
        int scanX, scanY, scanZ;
        org.joml.Quaternionf lastScanRot;
        long lastScanTick = Long.MIN_VALUE;

        boolean hasRotor;
        double rotorSpinStep;

        float powerBoost = 1f, gyroBoost = 1f;

        boolean levelSeeking;

        boolean surfaceApplied;
        float baseFriction, baseRestitution;

        UUID owner;

        int rDur;
        int rStride;
        Vector3f rP, rLin, rAng;
        double rcx, rcy, rcz;
        float rLook;
        boolean rRotChanged;
        org.joml.Vector3f rTranslation;
        org.joml.Quaternionf rRot;

        org.joml.Vector3f scale;
        List<Skull> skulls = new ArrayList<>();
        PhysicsBodyImpl[] ragdoll;

        Map<UUID, Map<Cell, BlockData>> lodFakes = new HashMap<>();

        Set<UUID> lodHidden = new HashSet<>();

        PhysicsBodyImpl(UUID id, Phys.Body rigid, World world, List<RenderPart> parts) {
            this.id = id;
            this.rigid = rigid;
            this.world = world;
            this.parts = parts;
        }

        @Override public UUID id() { return id; }
        @Override public World world() { return world; }
        @Override public BlockData block() { return parts.get(0).block.clone(); }
        @Override public BlockDisplay display() { return parts.get(0).display; }

        @Override public Location location() {
            Vector3f p = rigid.location(null);
            return new Location(world, p.x, p.y, p.z);
        }

        @Override public Vector velocity() {
            return toBukkit(rigid.linear(null));
        }

        @Override public void setVelocity(Vector velocity) {
            if (removed) return;
            rigid.setLinear(toBullet(velocity));
            rigid.activate();
        }

        @Override public Vector angularVelocity() {
            return toBukkit(rigid.angular(null));
        }

        @Override public void setAngularVelocity(Vector angularVelocity) {
            awaitStep();
            if (removed) return;
            rigid.setAngular(toBullet(angularVelocity));
            rigid.activate();
        }

        @Override public double mass() { return rigid.mass(); }

        @Override public void applyImpulse(Vector impulse) {
            awaitStep();
            if (removed) return;
            rigid.centralImpulse(toBullet(impulse));
            rigid.activate();
        }

        @Override public void applyImpulse(Vector impulse, Vector relativePosition) {
            awaitStep();
            if (removed) return;
            rigid.impulse(toBullet(impulse), toBullet(relativePosition));
            rigid.activate();
        }

        @Override public void applyForce(Vector force) {
            awaitStep();
            if (removed) return;
            rigid.centralForce(toBullet(force));
            rigid.activate();
        }

        @Override public void applyTorque(Vector torque) {
            awaitStep();
            if (removed) return;
            rigid.torque(toBullet(torque));
            rigid.activate();
        }

        @Override public void wake() {
            awaitStep();
            if (!removed) rigid.activate();
        }

        @Override public boolean isRemoved() { return removed; }

        @Override public void remove() { destroy(id, true); }
    }

    private final Map<UUID, PhysicsBodyImpl> bodies = new HashMap<>();
    private final Map<Long, Phys.Body> terrain = new HashMap<>();

    private static final int TERRAIN_RESCAN_TICKS = 40;

    private final LongSet solidSeen = new LongSet(4096);
    private final LongSet solidYes = new LongSet(4096);

    private final LongSet waterSeen = new LongSet(4096);
    private final LongSet waterYes = new LongSet(4096);

    private final LongSet keepScratch = new LongSet(8192);
    private final LongSet mineScratch = new LongSet(2048);

    private final Map<UUID, Phys.Body> playerColliders = new HashMap<>();

    private final Map<UUID, UUID> grabbed = new HashMap<>();

    private final Map<UUID, Float> grabDistance = new HashMap<>();

    private final Set<UUID> frozen = new HashSet<>();
    private final Map<UUID, Float> frozenMass = new HashMap<>();

    private final Set<UUID> floating = new HashSet<>();

    private final Map<UUID, Seat> seats = new HashMap<>();

    private final Map<UUID, UUID> drivers = new HashMap<>();

    private final Map<UUID, Vector3f> driveForward = new HashMap<>();
    private final Map<UUID, Float> driveTurn = new HashMap<>();

    private float driveAccel = 22.0f;
    private float driveBoost = 2.2f;
    private float maxDriveSpeed = 24.0f;
    private float turnAccel = 1.4f;
    private float turnMax = 0.9f;
    private float turnRelease = 0.80f;
    private float steerSpeed = 8.0f;
    private float forwardFriction = 0.985f;
    private float lateralGrip = 0.68f;
    private float selfRight = 4.0f;
    private float rotDamp = 0.65f;
    private float rollFactor = 0.06f;
    private float observerThrust = 25.0f;
    private float aeroLift = 3.2f;
    private float aeroMinSpeed = 4.0f;
    private boolean ascendOpOnly = true;

    private boolean levelHeading = true;
    private static final float AERO_SETTLE_SPEED = 2.0f;

    private final java.util.Set<Material> balloonBurners = new java.util.HashSet<>();
    private int maxBalloonBlocks = 250;
    private float balloonLift = 1.2f;
    private int balloonBlocksPerBurner = 50;
    private double balloonMaxHeight = 256.0;
    private static final float BALLOON_DAMP = 0.92f;
    private static final float BALLOON_MAX_RISE = 5.0f;
    private static final double BALLOON_CEILING_BAND = 10.0;

    private double hoverHeight = 3.0;
    private double hoverStrength = 9.0;
    private double hoverDamping = 4.0;
    private double hoverScan = 12.0;
    private double hoverMaxAccel = 30.0;
    private boolean hoverOverLiquids = true;

    private float airLinearDamping = 0.05f;
    private float airAngularDamping = 0.10f;

    private double balloonWindX, balloonWindZ;
    private float balloonDamp = 0.92f;
    private float balloonMaxRise = 5.0f;

    private double ballastForce = 26.0;
    private double anchorDamping = 0.80;
    private double coreBoost = 0.35;
    private double brakeDamping = 0.88;
    private double gyroStrength = 0.60;
    private double gyroDamping = 0.18;

    private double holdDistance = 3.0;
    private double holdRange = 12.0;

    private boolean selfRightEnabled = true;
    private float selfRightStrength = 4.0f;
    private float selfRightDamping = 0.65f;
    private boolean selfRightAll = false;

    private boolean wakeOnBlockChange = true;

    private boolean keepLoaded = false;
    private int keepLoadedRadius = 1;
    private int keepLoadedMax = 400;
    private final Map<World, Set<Long>> ticketed = new HashMap<>();

    private boolean dormantOnUnload = true;

    private int maxPartsPerBody = 4096;
    private int maxTotalParts = 20000;
    private int maxTerrainColliders = 40000;
    private float maxSpeed = 60f;
    private float maxSpin = 25f;
    private boolean dropBroken = true;
    private double voidMargin = 64.0;
    private long watchdogMs = 250;
    private int watchdogTicks = 40;
    private int watchdogStrikes = 0;

    private boolean prefetch = true;
    private double prefetchSeconds = 1.0;
    private int prefetchChunks = 8;
    private boolean sweep = true;
    private double sweepStep = 1.0;
    private final Set<Long> prefetching = new HashSet<>();
    private int totalParts = 0;

    private boolean anyBalloon = false;
    private boolean plateEnabled = true;
    private int plateRefresh = 4;
    private double plateTouch = 0.15;
    private final Map<Long, Location> heldPlates = new HashMap<>();

    private boolean surfaceEffects = true;
    private static final double SURFACE_PROBE = 0.6;
    private boolean rotorEnabled = true;
    private int rotorRadius = 3;
    private int rotorHeight = 3;
    private double rotorLiftPerBlade = 0.55;
    private int rotorMaxBlades = 64;
    private double rotorSpinRate = 8.0;
    private boolean rotorLookControl = true;
    private double rotorLookTilt = 0.45;
    private double rotorPitchLift = 0.6;
    private double rotorLeanTorque = 2.0;
    private double rotorSpinIdle = 0.3;
    private double rotorSpinSpeedRef = 20.0;
    private boolean rotorFollowHead = true;
    private double rotorFollowGain = 4.0;
    private float rotorFollowMaxYaw = 2.5f;
    private static final double ROTOR_MAX_STEP = 0.6;
    private double rotorTilt = 0.35;
    private double rotorTiltSpeed = 12.0;
    private double rotorMaxRise = 6.0;

    private boolean hoverParticles = true;
    private org.bukkit.Particle hoverParticleType = org.bukkit.Particle.END_ROD;
    private int hoverParticleCount = 8;
    private double hoverParticleRadius = 0.55;
    private int hoverParticleInterval = 2;
    private double hoverParticleDrop = 0.6;
    private double hoverParticleSpeed = 0.0;
    private static final double BURNER_GLOW_RANGE = 4.0;
    private static final double BALLOON_LOOK_RANGE = 8.0;

    private long ticks = 0;

    private boolean asyncPhysics = false;
    private java.util.concurrent.ExecutorService physicsExec;
    private volatile java.util.concurrent.Future<?> stepFuture;

    private java.util.concurrent.ExecutorService workerPool;
    private boolean parallelPasses = true;
    private int workerThreads = 0;
    private int workerBatch = 64;
    private int bigBodyThreshold = 200;
    private int bigBodyChunk = 48;

    private final Map<String, Integer> lastTickWork = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile long lastParallelNanos;
    private final Set<UUID> threadHud = new HashSet<>();

    private boolean verbose = false;
    private final List<java.util.logging.Logger> nativeLoggers = new ArrayList<>();

    private float breakForce = 0f;

    private int breakMaxParts = 4;

    private double lodSolidDistance = 0.0;

    private int renderSmoothParts = 64;

    private int renderMaxStride = 4;

    private int solverIterations = 10;

    private float sleepLinear = 0.6f;
    private float sleepAngular = 1.0f;
    private float sleepTime = 0.5f;

    private boolean ccdEnabled = true;

    private int renderBudgetParts = 0;
    private int renderLoadFactor = 1;

    private volatile double lastStepMs;
    private volatile double avgStepMs;
    private long stepsDone, skipsDone;
    private long rateSteps, rateSkips, rateWindowStart = System.nanoTime();
    private double physicsTps, overrunPct;

    private List<PhysicsBodyImpl> lastRendered = new ArrayList<>();

    private float waterBob = 2.5f;

    private boolean waterParticles = true;
    private org.bukkit.Particle waterParticleType = org.bukkit.Particle.SPLASH;
    private int waterParticleAmount = 2;
    private int waterParticleInterval = 6;
    private double waterParticleSpeed = 0.0;

    private float seatLookahead = 2.0f;
    private float seatLookaheadPerSpeed = 0.0f;
    private float seatLookaheadMax = 6.0f;

    private float seatMaxOffset = 4.0f;

    private float seatDrop = 0.5f;

    private final Set<UUID> buildMode = new HashSet<>();

    private final Map<UUID, RenderPart> buildHighlight = new HashMap<>();

    private static final double BUILD_REACH = 8.0;
    private static final org.bukkit.Color BUILD_HIGHLIGHT = org.bukkit.Color.fromRGB(130, 255, 150);

    private final Map<UUID, RenderPart> seatHighlight = new HashMap<>();
    private static final double SEAT_HIGHLIGHT_RANGE = 6.0;
    private static final org.bukkit.Color SEAT_HIGHLIGHT = org.bukkit.Color.fromRGB(255, 140, 30);
    private static final org.bukkit.Color DRIVE_HIGHLIGHT = org.bukkit.Color.fromRGB(60, 200, 255);

    private boolean solidMode = false;
    private boolean hybridMode = false;
    private static final double REAL_BLOCK_RANGE = 64.0;

    private boolean carryMode = false;

    private boolean carryVelocity = false;

    private double carryAirAssist = 0.85;

    private final Map<UUID, Vector> carryAssist = new HashMap<>();
    private float carryMaxSpeed = 16.0f;

    private final List<Phys.Joint> joints = new ArrayList<>();
    private final Map<UUID, Vector3f> thrusters = new HashMap<>();
    private float timeScale = 1.0f;
    private float thrustForce = 22.0f;
    private static final float HINGE_MOTOR_SPEED = 4.0f;
    private static final float PISTON_MOTOR_SPEED = 2.0f;
    private static final float PISTON_MOTOR_FORCE = 400.0f;
    private static final float HINGE_MOTOR_IMPULSE = 45.0f;

    private record Cell(int x, int y, int z) {}

    private static final int[] NO_PARTS = new int[0];

    static final class Feats {
        boolean lift, module, balloon;
        int slabCount, burnerCount;
        float radius;
        int[] slabs = NO_PARTS, burners = NO_PARTS, masts = NO_PARTS, mastBlades = NO_PARTS;
    }

    static final class LongSet {
        private long[] keys;
        private boolean[] used;
        private int size, mask;

        LongSet(int cap) {
            int n = Integer.highestOneBit(Math.max(16, cap * 2 - 1)) << 1;
            keys = new long[n];
            used = new boolean[n];
            mask = n - 1;
        }

        private static int mix(long k) {
            k ^= k >>> 33;
            k *= 0xff51afd7ed558ccdL;
            k ^= k >>> 33;
            k *= 0xc4ceb9fe1a85ec53L;
            k ^= k >>> 33;
            return (int) k;
        }

        boolean add(long key) {
            int i = mix(key) & mask;
            while (used[i]) {
                if (keys[i] == key) return false;
                i = (i + 1) & mask;
            }
            used[i] = true;
            keys[i] = key;
            if (++size * 10 > keys.length * 6) grow();
            return true;
        }

        boolean contains(long key) {
            int i = mix(key) & mask;
            while (used[i]) {
                if (keys[i] == key) return true;
                i = (i + 1) & mask;
            }
            return false;
        }

        private void grow() {
            long[] ok = keys;
            boolean[] ou = used;
            keys = new long[ok.length << 1];
            used = new boolean[ok.length << 1];
            mask = keys.length - 1;
            size = 0;
            for (int j = 0; j < ok.length; j++) if (ou[j]) add(ok[j]);
        }

        void clear() {
            java.util.Arrays.fill(used, false);
            size = 0;
        }

        int size() { return size; }

        long[] toArray() {
            long[] out = new long[size];
            int n = 0;
            for (int j = 0; j < keys.length; j++) if (used[j]) out[n++] = keys[j];
            return out;
        }
    }

    private static final class Seat {
        final UUID playerId;

        UUID bodyId;
        int partIndex;
        final org.bukkit.entity.ArmorStand stand;
        final boolean prevAllowFlight;
        Seat(UUID playerId, UUID bodyId, int partIndex, org.bukkit.entity.ArmorStand stand,
             boolean prevAllowFlight) {
            this.playerId = playerId;
            this.bodyId = bodyId;
            this.partIndex = partIndex;
            this.stand = stand;
            this.prevAllowFlight = prevAllowFlight;
        }
    }

    private boolean seatAntiCheat = true;

    private boolean ownershipEnforced = true;

    private boolean interactEnabled = true;

    private boolean doorCollision = true;

    private boolean leverGlow = true;

    private boolean powerStops = true;

    private final org.bukkit.NamespacedKey colliderKey;

    private final org.bukkit.NamespacedKey bootKey;

    private final String bootId = java.util.UUID.randomUUID().toString();

    public PhysicsManager(EnginePlugin plugin, PhysicsConfig config, Materials materials) {
        this.plugin = plugin;
        this.colliderKey = new org.bukkit.NamespacedKey(plugin, "collider");
        this.bootKey = new org.bukkit.NamespacedKey(plugin, "boot");
        this.config = config.normalize();
        this.materials = materials;
        this.playerPush = this.config.isPlayerPush();
        this.playerWalk = this.config.isPlayerWalk();

        this.phys = Engines.pick(plugin.getConfig().getString("physics.engine"), plugin.getLogger());
        int subSteps = this.config.getSubSteps();
        this.space = this.phys.space(TIME_STEP / subSteps, subSteps);
        this.space.setGravity(new Vector3f(
                this.config.getGravityX(), this.config.getGravityY(), this.config.getGravityZ()));
        this.space.splitImpulse(true);

        loadTuning();
        applySolverTuning();
    }

    private double positiveOr(org.bukkit.configuration.file.FileConfiguration c,
                              String key, double def) {
        double v = c.getDouble(key, def);
        return v > 0 ? v : def;
    }

    private void loadTuning() {
        org.bukkit.configuration.file.FileConfiguration c = plugin.getConfig();
        driveAccel = (float) c.getDouble("physics.driving.accel", 22.0);
        driveBoost = (float) c.getDouble("physics.driving.boost", 2.2);
        maxDriveSpeed = (float) c.getDouble("physics.driving.max-speed", 24.0);
        turnAccel = (float) c.getDouble("physics.driving.turn-accel", 1.4);
        turnMax = (float) c.getDouble("physics.driving.turn-max", 0.9);
        turnRelease = (float) c.getDouble("physics.driving.turn-release", 0.8);
        steerSpeed = (float) c.getDouble("physics.driving.steer-speed", 8.0);
        forwardFriction = (float) c.getDouble("physics.driving.forward-friction", 0.985);
        lateralGrip = (float) c.getDouble("physics.driving.lateral-grip", 0.68);
        selfRight = (float) c.getDouble("physics.driving.self-right", 4.0);
        rotDamp = (float) c.getDouble("physics.driving.rot-damp", 0.65);
        rollFactor = (float) c.getDouble("physics.driving.roll-factor", 0.06);
        thrustForce = (float) c.getDouble("physics.driving.thrust-force", 22.0);
        observerThrust = (float) c.getDouble("physics.driving.observer-thrust", 25.0);
        aeroLift = (float) c.getDouble("physics.driving.aero-lift", 3.2);
        aeroMinSpeed = (float) c.getDouble("physics.driving.aero-min-speed", 4.0);
        ascendOpOnly = c.getBoolean("physics.driving.ascend-op-only", true);
        levelHeading = c.getBoolean("physics.driving.level-heading", true);
        solverIterations = Math.max(1, c.getInt("physics.solver.iterations", 10));
        sleepLinear = (float) Math.max(0.0, c.getDouble("physics.sleep.linear", 0.6));
        sleepAngular = (float) Math.max(0.0, c.getDouble("physics.sleep.angular", 1.0));
        sleepTime = (float) Math.max(0.0, c.getDouble("physics.sleep.time", 0.5));
        ccdEnabled = c.getBoolean("physics.sleep.ccd", true);
        asyncPhysics = c.getBoolean("physics.threading.async-physics", false);
        parallelPasses = c.getBoolean("physics.threading.parallel-passes", true);
        workerThreads = Math.max(0, c.getInt("physics.threading.threads", 0));
        workerBatch = Math.max(1, c.getInt("physics.threading.batch-size", 64));
        bigBodyThreshold = Math.max(0, c.getInt("physics.threading.big-body-threshold", 200));
        bigBodyChunk = Math.max(1, c.getInt("physics.threading.big-body-chunk", 48));
        rebuildWorkerPool();
        verbose = c.getBoolean("physics.verbose-native-logs", false);
        applyNativeLogLevel();

        maxBalloonBlocks = c.getInt("physics.balloon.max-blocks", 250);
        balloonLift = (float) c.getDouble("physics.balloon.lift", 1.2);
        balloonBlocksPerBurner = Math.max(1, c.getInt("physics.balloon.blocks-per-burner", 50));
        balloonMaxHeight = c.getDouble("physics.balloon.max-height", 256.0);

        hoverHeight = Math.max(0.0, c.getDouble("physics.hover.height", 3.0));
        hoverStrength = Math.max(0.0, c.getDouble("physics.hover.strength", 9.0));
        hoverDamping = Math.max(0.0, c.getDouble("physics.hover.damping", 4.0));
        hoverScan = Math.max(1.0, c.getDouble("physics.hover.scan", 12.0));
        hoverMaxAccel = Math.max(1.0, c.getDouble("physics.hover.max-accel", 30.0));
        hoverOverLiquids = c.getBoolean("physics.hover.over-liquids", true);
        ballastForce = c.getDouble("physics.modules.ballast-force", 26.0);
        anchorDamping = Math.max(0.0, Math.min(1.0, c.getDouble("physics.modules.anchor-damping", 0.80)));
        coreBoost = Math.max(0.0, c.getDouble("physics.modules.core-boost", 0.35));
        brakeDamping = Math.max(0.0, Math.min(1.0, c.getDouble("physics.modules.brake-damping", 0.88)));
        gyroStrength = Math.max(0.0, c.getDouble("physics.modules.gyro-strength", 0.60));
        gyroDamping = Math.max(0.0, Math.min(0.9, c.getDouble("physics.modules.gyro-damping", 0.18)));
        airLinearDamping = (float) Math.max(0.0, c.getDouble("physics.air.linear-damping", 0.05));
        airAngularDamping = (float) Math.max(0.0, c.getDouble("physics.air.angular-damping", 0.10));
        balloonWindX = c.getDouble("physics.balloon.wind-x", 0.0);
        balloonWindZ = c.getDouble("physics.balloon.wind-z", 0.0);
        balloonDamp = (float) Math.max(0.0, Math.min(1.0, c.getDouble("physics.balloon.damp", 0.92)));
        balloonMaxRise = (float) Math.max(0.1, c.getDouble("physics.balloon.max-rise", 5.0));
        holdDistance = Math.max(1.0, c.getDouble("physics.hold.distance", 3.0));
        holdRange = Math.max(1.0, c.getDouble("physics.hold.range", 12.0));
        selfRightEnabled = c.getBoolean("physics.self-right.enabled", true);
        selfRightStrength = (float) c.getDouble("physics.self-right.strength", 4.0);
        selfRightDamping = (float) c.getDouble("physics.self-right.damping", 0.65);
        selfRightAll = c.getBoolean("physics.self-right.all-bodies", false);
        wakeOnBlockChange = c.getBoolean("physics.wake-on-block-change", true);
        keepLoaded = c.getBoolean("physics.keep-loaded.enabled", false);
        keepLoadedRadius = Math.max(0, c.getInt("physics.keep-loaded.radius", 1));
        keepLoadedMax = Math.max(1, c.getInt("physics.keep-loaded.max-chunks", 400));
        dormantOnUnload = c.getBoolean("physics.dormant-on-unload", true);
        plateEnabled = c.getBoolean("physics.pressure-plates.enabled", true);
        plateRefresh = Math.max(1, c.getInt("physics.pressure-plates.refresh-ticks", 4));
        plateTouch = Math.max(0.0, c.getDouble("physics.pressure-plates.touch-tolerance", 0.15));
        surfaceEffects = c.getBoolean("physics.surface-effects", true);
        rotorEnabled = c.getBoolean("physics.rotor.enabled", true);
        rotorRadius = Math.max(0, c.getInt("physics.rotor.radius", 3));
        rotorHeight = Math.max(1, c.getInt("physics.rotor.height", 3));
        rotorLiftPerBlade = c.getDouble("physics.rotor.lift-per-blade", 0.55);
        rotorMaxBlades = Math.max(1, c.getInt("physics.rotor.max-blades", 64));
        rotorSpinRate = c.getDouble("physics.rotor.spin-rate", 8.0);
        rotorLookControl = c.getBoolean("physics.rotor.look-control", true);
        rotorLookTilt = c.getDouble("physics.rotor.look-tilt", 0.45);
        rotorPitchLift = c.getDouble("physics.rotor.pitch-lift", 0.6);
        rotorLeanTorque = Math.max(0.0, c.getDouble("physics.rotor.lean-torque", 2.0));
        rotorSpinIdle = Math.max(0.0, Math.min(1.0, c.getDouble("physics.rotor.spin-idle", 0.3)));
        rotorSpinSpeedRef = Math.max(0.1, c.getDouble("physics.rotor.spin-speed-ref", 20.0));
        rotorFollowHead = c.getBoolean("physics.rotor.follow-head", true);
        rotorFollowGain = Math.max(0.0, c.getDouble("physics.rotor.follow-gain", 4.0));
        rotorFollowMaxYaw = (float) Math.max(0.1, c.getDouble("physics.rotor.follow-max-yaw", 2.5));
        rotorTilt = c.getDouble("physics.rotor.tilt", 0.35);
        rotorTiltSpeed = Math.max(0.1, c.getDouble("physics.rotor.tilt-speed", 12.0));
        rotorMaxRise = c.getDouble("physics.rotor.max-rise", 6.0);
        hoverParticles = c.getBoolean("physics.hover.particles.enabled", true);
        hoverParticleType = parseParticle(c.getString("physics.hover.particles.type", "END_ROD"));
        hoverParticleCount = Math.max(0, c.getInt("physics.hover.particles.count", 8));
        hoverParticleRadius = Math.max(0.0, c.getDouble("physics.hover.particles.radius", 0.55));
        hoverParticleInterval = Math.max(1, c.getInt("physics.hover.particles.every-ticks", 2));
        hoverParticleDrop = c.getDouble("physics.hover.particles.drop", 0.6);
        hoverParticleSpeed = Math.max(0.0, c.getDouble("physics.hover.particles.speed", 0.0));
        balloonBurners.clear();
        java.util.List<String> burners = c.contains("physics.balloon.burners")
                ? c.getStringList("physics.balloon.burners")
                : java.util.List.of("FIRE", "SOUL_FIRE");
        for (String s : burners) {
            Material m = Material.matchMaterial(s);
            if (m != null) balloonBurners.add(m);
        }

        breakForce = (float) Math.max(0.0, c.getDouble("physics.break-force", 8.0));
        breakMaxParts = Math.max(1, c.getInt("physics.break-max-parts", 4));
        lodSolidDistance = Math.max(0.0, c.getDouble("physics.render.solid-distance", 0.0));
        renderSmoothParts = Math.max(1, c.getInt("physics.render.smooth-parts", 64));
        renderMaxStride = Math.max(1, c.getInt("physics.render.max-stride", 4));
        renderBudgetParts = Math.max(0, c.getInt("physics.render.budget-parts", 0));

        seatAntiCheat = c.getBoolean("physics.seat.anticheat-compat", true);
        seatLookahead = (float) positiveOr(c, "physics.seat.lookahead", 2.0);
        seatLookaheadPerSpeed = (float) Math.max(0.0, c.getDouble("physics.seat.lookahead-per-speed", 0.0));
        seatLookaheadMax = (float) positiveOr(c, "physics.seat.lookahead-max", 6.0);
        seatMaxOffset = (float) positiveOr(c, "physics.seat.max-offset", 4.0);
        seatDrop = (float) c.getDouble("physics.seat.drop", 0.5);
        displayLookahead = (float) positiveOr(c, "physics.render.display-lookahead", 1.0);
        carryMaxSpeed = (float) Math.max(0.0, c.getDouble("physics.carry-max-speed", 16.0));
        carryAirAssist = Math.max(0.0, Math.min(1.0, c.getDouble("physics.carry-air-assist", 0.85)));
        grabDefaultDistance = (float) Math.max(0.5, c.getDouble("physics.grab.distance", 4.0));
        grabMinDistance = (float) Math.max(0.1, c.getDouble("physics.grab.min-distance", 1.5));
        grabMaxSpeed = (float) Math.max(0.1, c.getDouble("physics.grab.max-speed", 40.0));
        grabRange = Math.max(1.0, c.getDouble("physics.grab.range", 24.0));
        grabRadius = Math.max(0.1, c.getDouble("physics.grab.radius", 1.6));
        pickRadius = Math.max(0.1, c.getDouble("physics.grab.pick-radius", 1.2));
        ownershipEnforced = c.getBoolean("physics.ownership.enforce", true);
        interactEnabled = c.getBoolean("physics.interact.enabled", true);
        doorCollision = c.getBoolean("physics.interact.door-collision", true);
        leverGlow = c.getBoolean("physics.interact.lever-glow", true);
        powerStops = c.getBoolean("physics.interact.power-stops", true);
        waterBob = (float) Math.max(0.0, c.getDouble("physics.water-bob", 2.5));
        waterParticles = c.getBoolean("physics.water-particles.enabled", true);
        waterParticleType = parseParticle(c.getString("physics.water-particles.type", "SPLASH"));
        waterParticleAmount = Math.max(0, c.getInt("physics.water-particles.amount", 2));
        waterParticleInterval = Math.max(1, c.getInt("physics.water-particles.every-ticks", 6));
        waterParticleSpeed = Math.max(0.0, c.getDouble("physics.water-particles.speed", 0.0));

        ragdollDensity = (float) Math.max(0.01, c.getDouble("ragdoll.density", 2.8));
        ragdollRestitution = clamp((float) c.getDouble("ragdoll.restitution", 0.05), 0f, 1f);
        ragdollFriction = (float) c.getDouble("ragdoll.friction", -1.0);
        ragdollShirt = parseBlock(c.getString("ragdoll.shirt", "CYAN_CONCRETE"), Material.CYAN_CONCRETE);
        ragdollPants = parseBlock(c.getString("ragdoll.pants", "BLUE_CONCRETE"), Material.BLUE_CONCRETE);
        headLook = c.getBoolean("ragdoll.head-look", true);
        headLookResponse = (float) Math.max(0.1, c.getDouble("ragdoll.head-look-response", 10.0));
        limbCollision = c.getBoolean("ragdoll.limb-collision", false);
        ragdollRepair = c.getBoolean("ragdoll.repair", true);
        ragdollSnap = (float) Math.max(0.05, c.getDouble("ragdoll.snap-distance", 0.6));
        ragdollLifetime = Math.round(Math.max(0.0, c.getDouble("ragdoll.lifetime", 0.0)) / TIME_STEP);
        maxPartsPerBody = Math.max(1, c.getInt("physics.limits.max-parts-per-body", 4096));
        maxTotalParts = Math.max(1, c.getInt("physics.limits.max-total-parts", 20000));
        maxTerrainColliders = Math.max(64, c.getInt("physics.limits.max-terrain-colliders", 40000));
        maxSpeed = (float) Math.max(0.5, c.getDouble("physics.limits.max-speed", 60.0));
        maxSpin = (float) Math.max(0.1, c.getDouble("physics.limits.max-spin", 25.0));
        dropBroken = c.getBoolean("physics.limits.drop-broken-bodies", true);
        voidMargin = Math.max(0.0, c.getDouble("physics.limits.void-margin", 64.0));
        watchdogMs = Math.max(0, c.getLong("physics.limits.watchdog-ms", 250));
        watchdogTicks = Math.max(1, c.getInt("physics.limits.watchdog-ticks", 40));
        prefetch = c.getBoolean("physics.prefetch.enabled", true);
        prefetchSeconds = Math.max(0.0, c.getDouble("physics.prefetch.seconds", 1.0));
        prefetchChunks = Math.max(0, c.getInt("physics.prefetch.chunks-per-tick", 8));
        sweep = c.getBoolean("physics.prefetch.sweep", true);
        sweepStep = Math.max(0.25, c.getDouble("physics.prefetch.sweep-step", 1.0));

        readJoint(c, "head", jointHead);
        readJoint(c, "arm", jointArm);
        readJoint(c, "leg", jointLeg);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static BlockData parseBlock(String name, Material fallback) {
        Material m = name == null ? null : Material.matchMaterial(name.trim());
        return (m == null || !m.isBlock() ? fallback : m).createBlockData();
    }

    private void readJoint(org.bukkit.configuration.file.FileConfiguration c, String limb, float[] into) {
        String base = "ragdoll.joints." + limb + ".";
        into[0] = (float) Math.max(0.0, c.getDouble(base + "swing", into[0]));
        into[1] = (float) Math.max(0.0, c.getDouble(base + "side", into[1]));
        into[2] = (float) Math.max(0.0, c.getDouble(base + "twist", into[2]));
    }

    private static org.bukkit.Particle parseParticle(String name) {
        if (name == null) return org.bukkit.Particle.SPLASH;
        try {
            return org.bukkit.Particle.valueOf(name.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return org.bukkit.Particle.SPLASH;
        }
    }

    public void reload(PhysicsConfig newConfig, Materials newMaterials) {
        awaitStep();
        this.config = newConfig.normalize();
        this.materials = newMaterials;
        loadTuning();
        space.setGravity(new Vector3f(
                config.getGravityX(), config.getGravityY(), config.getGravityZ()));
        int subSteps = config.getSubSteps();
        space.accuracy(TIME_STEP / subSteps, subSteps);
        applySolverTuning();
        restale();
        setPlayerPush(config.isPlayerPush());
        setPlayerWalk(config.isPlayerWalk());

        if (lodSolidDistance <= 0) {
            for (PhysicsBodyImpl b : bodies.values()) revertLodAll(b);
        }
        for (PhysicsBodyImpl b : bodies.values()) b.rigid.activate();
    }

    public org.bukkit.NamespacedKey colliderKey() { return colliderKey; }

    private BlockDisplay spawnDisplay(World world, Location at, BlockData block) {
        return world.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(block);
            d.setPersistent(false);
            d.getPersistentDataContainer().set(
                    bootKey, org.bukkit.persistence.PersistentDataType.STRING, bootId);
        });
    }

    public boolean isOurLeftover(org.bukkit.entity.Entity e) {
        String tag = e.getPersistentDataContainer()
                .get(bootKey, org.bukkit.persistence.PersistentDataType.STRING);
        return tag != null && !tag.equals(bootId);
    }

    private void syncChunkTickets() {
        if (!keepLoaded) { dropAllTickets(); return; }
        Map<World, Set<Long>> want = new HashMap<>();
        int total = 0;
        outer:
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed) continue;
            Vector3f p = b.rigid.location(null);
            int cx = ((int) Math.floor(p.x)) >> 4, cz = ((int) Math.floor(p.z)) >> 4;
            Set<Long> set = want.computeIfAbsent(b.world, w -> new HashSet<>());
            for (int dx = -keepLoadedRadius; dx <= keepLoadedRadius; dx++) {
                for (int dz = -keepLoadedRadius; dz <= keepLoadedRadius; dz++) {
                    if (set.add((((long) (cx + dx)) << 32) | ((cz + dz) & 0xFFFFFFFFL))
                            && ++total >= keepLoadedMax) break outer;
                }
            }
        }

        for (Map.Entry<World, Set<Long>> e : want.entrySet()) {
            World w = e.getKey();
            Set<Long> have = ticketed.computeIfAbsent(w, k -> new HashSet<>());
            for (long key : e.getValue()) {
                if (have.add(key)) w.addPluginChunkTicket((int) (key >> 32), (int) key, plugin);
            }
        }
        for (Map.Entry<World, Set<Long>> e : ticketed.entrySet()) {
            World w = e.getKey();
            Set<Long> keep = want.getOrDefault(w, Set.of());
            Iterator<Long> it = e.getValue().iterator();
            while (it.hasNext()) {
                long key = it.next();
                if (!keep.contains(key)) {
                    w.removePluginChunkTicket((int) (key >> 32), (int) key, plugin);
                    it.remove();
                }
            }
        }
    }

    private void dropAllTickets() {
        for (Map.Entry<World, Set<Long>> e : ticketed.entrySet()) {
            World w = e.getKey();
            for (long key : e.getValue()) w.removePluginChunkTicket((int) (key >> 32), (int) key, plugin);
        }
        ticketed.clear();
    }

    private record DPart(BlockData block, float ox, float oy, float oz, double vol,
                         boolean seat, boolean on) {}

    private static final class Dormant {
        final World world; final Vector3f pos; final Quaternion rot;
        final Vector3f lin, ang; final boolean frozen; final UUID owner;
        final float thrustMul, speedCap, liftMul; final List<DPart> parts;
        Dormant(World world, Vector3f pos, Quaternion rot, Vector3f lin, Vector3f ang,
                boolean frozen, UUID owner, float thrustMul, float speedCap, float liftMul,
                List<DPart> parts) {
            this.world = world; this.pos = pos; this.rot = rot; this.lin = lin; this.ang = ang;
            this.frozen = frozen; this.owner = owner; this.thrustMul = thrustMul;
            this.speedCap = speedCap; this.liftMul = liftMul; this.parts = parts;
        }
    }

    private final Map<World, Map<Long, List<Dormant>>> dormant = new HashMap<>();

    private static long chunkKey(int cx, int cz) {
        return (((long) cx) << 32) | (cz & 0xFFFFFFFFL);
    }

    public void dormantizeChunk(World world, int cx, int cz) {
        if (!dormantOnUnload || bodies.isEmpty()) return;
        awaitStep();
        List<UUID> park = null;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed || !b.world.equals(world)) continue;
            Vector3f p = b.rigid.location(null);
            if ((((int) Math.floor(p.x)) >> 4) != cx || (((int) Math.floor(p.z)) >> 4) != cz) continue;
            (park == null ? (park = new ArrayList<>()) : park).add(b.id);
        }
        if (park == null) return;
        for (UUID id : park) {
            PhysicsBodyImpl b = bodies.get(id);
            if (b == null) continue;

            if (b.scale == null) dormant.computeIfAbsent(world, w -> new HashMap<>())
                    .computeIfAbsent(chunkKey(cx, cz), k -> new ArrayList<>())
                    .add(snapshot(b));
            destroy(id, false);
        }
    }

    public void restoreChunk(World world, int cx, int cz) {
        Map<Long, List<Dormant>> byChunk = dormant.get(world);
        if (byChunk == null) return;
        List<Dormant> list = byChunk.remove(chunkKey(cx, cz));
        if (list == null || list.isEmpty()) return;
        awaitStep();
        for (Dormant d : list) restore(d);
        if (byChunk.isEmpty()) dormant.remove(world);
    }

    private Dormant snapshot(PhysicsBodyImpl b) {
        List<DPart> ps = new ArrayList<>(b.parts.size());
        for (RenderPart part : b.parts) {
            ps.add(new DPart(part.block, part.offset.x, part.offset.y, part.offset.z,
                    part.volume, part.manualSeat, part.enabled));
        }
        return new Dormant(b.world, b.rigid.location(null), b.rigid.rotation(null),
                b.rigid.linear(null), b.rigid.angular(null),
                frozen.contains(b.id), b.owner, b.thrustMul, b.speedCap, b.liftMul, ps);
    }

    private void restore(Dormant d) {
        org.joml.Quaternionf rot =
                new org.joml.Quaternionf(d.rot.getX(), d.rot.getY(), d.rot.getZ(), d.rot.getW());
        Phys.Compound compound = phys.compound(0);
        List<RenderPart> parts = new ArrayList<>(d.parts.size());
        double mass = 0, fricSum = 0, restMax = 0;
        for (DPart dp : d.parts) {
            org.joml.Vector3f off = new org.joml.Vector3f(dp.ox(), dp.oy(), dp.oz());
            org.joml.Vector3f wo = rot.transform(new org.joml.Vector3f(off));
            Location cellLoc = new Location(d.world, d.pos.x + wo.x, d.pos.y + wo.y, d.pos.z + wo.z);
            List<LocalBox> boxes = localBoxesOrFull(dp.block(), cellLoc);
            double vol = 0;
            for (LocalBox bx : boxes) {
                compound.addChild(phys.box(bx.hx(), bx.hy(), bx.hz()),
                        new Vector3f(off.x + bx.cx(), off.y + bx.cy(), off.z + bx.cz()));
                vol += bx.volume();
            }
            Material m = dp.block().getMaterial();
            mass += Math.max(0.05, materials.baseMass(m) * vol);
            fricSum += resolveFriction(m);
            restMax = Math.max(restMax, resolveRestitution(m));
            BlockDisplay disp = spawnDisplay(d.world, cellLoc, dp.block());
            RenderPart np = new RenderPart(disp, dp.block(), new org.joml.Vector3f(off), vol);
            np.manualSeat = dp.seat();
            np.enabled = dp.on();
            parts.add(np);
        }
        Phys.Body rigid = makeDynamic(compound, (float) mass,
                (float) (fricSum / Math.max(1, d.parts.size())), (float) restMax);
        rigid.setLocation(d.pos);
        rigid.setRotation(d.rot);
        rigid.setLinear(d.lin);
        rigid.setAngular(d.ang);
        space.add(rigid);

        UUID id = parts.get(0).display.getUniqueId();
        PhysicsBodyImpl body = new PhysicsBodyImpl(id, rigid, d.world, parts);
        body.airPockets = computeAirPockets(parts);
        body.isBalloon = computeBalloon(parts);
        body.owner = d.owner;
        body.thrustMul = d.thrustMul;
        body.speedCap = d.speedCap;
        body.liftMul = d.liftMul;
        bodies.put(id, body);
        if (d.frozen) freeze(body);
        applyRender(body);
        Bukkit.getPluginManager().callEvent(new PhysicsBodySpawnEvent(body));
    }

    @Override
    public PhysicsBody spawn(SpawnOptions options) {
        awaitStep();
        if (!hasRoomFor(1)) return null;
        Location loc = options.getLocation();
        World world = loc.getWorld();
        BlockData block = options.getBlock();

        BlockDisplay display = spawnDisplay(world, loc, block);

        Material mat = block.getMaterial();

        ShapeVol sv = buildShape(block, loc);
        float mass = options.getMass() != null
                ? options.getMass().floatValue()
                : (float) Math.max(0.05, materials.baseMass(mat) * sv.volume());
        float restitution = options.getRestitution() != null
                ? options.getRestitution().floatValue() : resolveRestitution(mat);
        float friction = options.getFriction() != null
                ? options.getFriction().floatValue() : resolveFriction(mat);

        Phys.Body rigid = makeDynamic(sv.shape(), mass, friction, restitution);
        rigid.setLocation(new Vector3f(
                (float) loc.getX(), (float) loc.getY(), (float) loc.getZ()));

        Vector v = options.getVelocity();
        if (v != null) {
            rigid.setLinear(toBullet(v));
        } else {
            rigid.setLinear(new Vector3f(
                    rand(-0.25f, 0.25f), 0f, rand(-0.25f, 0.25f)));
        }

        Vector av = options.getAngularVelocity();
        if (av != null) {
            rigid.setAngular(toBullet(av));
        } else {
            rigid.setAngular(new Vector3f(
                    rand(-1f, 1f), rand(-1f, 1f), rand(-1f, 1f)));
        }

        space.add(rigid);

        List<RenderPart> parts = new ArrayList<>(1);
        parts.add(new RenderPart(display, block, new org.joml.Vector3f(0f, 0f, 0f), sv.volume()));
        PhysicsBodyImpl body = new PhysicsBodyImpl(display.getUniqueId(), rigid, world, parts);
        bodies.put(body.id, body);

        Bukkit.getPluginManager().callEvent(new PhysicsBodySpawnEvent(body));
        return body;
    }

    @Override
    public Collection<PhysicsBody> bodies() {
        return Collections.unmodifiableCollection(new ArrayList<>(bodies.values()));
    }

    @Override
    public Optional<PhysicsBody> body(UUID id) {
        return Optional.ofNullable(bodies.get(id));
    }

    @Override
    public Optional<PhysicsBody> nearest(Location origin, double range) {
        PhysicsBodyImpl best = null;
        double bestDist = range;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(origin.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            double dx = origin.getX() - p.x, dy = origin.getY() - p.y, dz = origin.getZ() - p.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < bestDist) { bestDist = dist; best = b; }
        }
        return Optional.ofNullable(best);
    }

    @Override public int count() { return bodies.size(); }
    @Override public int capacity() { return config.getMaxBodies(); }
    @Override public boolean isRunning() { return running; }
    @Override public void setRunning(boolean running) { this.running = running; }
    @Override public PhysicsConfig config() { return config.copy(); }

    @Override public boolean isPlayerPush() { return playerPush; }

    @Override
    public void setPlayerPush(boolean on) {
        this.playerPush = on;
        if (!on) clearPlayerColliders();
    }

    @Override public boolean isPlayerWalk() { return playerWalk; }

    @Override
    public void setPlayerWalk(boolean on) {
        this.playerWalk = on;
        if (!on) {
            for (PhysicsBodyImpl b : bodies.values()) removeColliders(b);
        }

    }

    public Vector getGravity() {
        return toBukkit(space.gravity(null));
    }

    public void setGravity(float x, float y, float z) {
        awaitStep();
        space.setGravity(new Vector3f(x, y, z));
        for (PhysicsBodyImpl b : bodies.values()) b.rigid.activate();
    }

    public void resetGravity() {
        awaitStep();
        setGravity(config.getGravityX(), config.getGravityY(), config.getGravityZ());
    }

    @Override
    public void clear() {
        awaitStep();
        for (UUID id : new ArrayList<>(bodies.keySet())) destroy(id, true);
    }

    public void worldBlockChanged(Location loc) {
        if (!wakeOnBlockChange || loc == null || loc.getWorld() == null || bodies.isEmpty()) return;
        awaitStep();

        long key = blockKey(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        Phys.Body stat = terrain.remove(key);
        if (stat != null) space.remove(stat);

        double reach = config.getTerrainRadius() + KEEP_MARGIN + 2;
        double r2 = reach * reach;
        double cx = loc.getBlockX() + 0.5, cy = loc.getBlockY() + 0.5, cz = loc.getBlockZ() + 0.5;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed || !b.world.equals(loc.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            double dx = p.x - cx, dy = p.y - cy, dz = p.z - cz;
            if (dx * dx + dy * dy + dz * dz > r2) continue;
            b.terrainKeys = null;
            b.lastScanTick = Long.MIN_VALUE;
            if (!frozen.contains(b.id)) b.rigid.activate();
        }
    }

    public int clearNear(Location origin, double radius) {
        awaitStep();
        double r2 = radius * radius;
        List<UUID> doomed = new ArrayList<>();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed || !b.world.equals(origin.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            double dx = p.x - origin.getX(), dy = p.y - origin.getY(), dz = p.z - origin.getZ();
            if (dx * dx + dy * dy + dz * dz <= r2) doomed.add(b.id);
        }
        for (UUID id : doomed) destroy(id, true);
        return doomed.size();
    }

    public int setNear(Location origin, double radius, int kind, double value) {
        awaitStep();
        double r2 = radius * radius;
        int n = 0;
        for (PhysicsBodyImpl b : new ArrayList<>(bodies.values())) {
            if (b.removed || !b.world.equals(origin.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            double dx = p.x - origin.getX(), dy = p.y - origin.getY(), dz = p.z - origin.getZ();
            if (dx * dx + dy * dy + dz * dz > r2) continue;
            if (setTuning(b, kind, value)) n++;
        }
        return n;
    }

    public int setNear(Location origin, double radius, String var, String value) {
        awaitStep();
        double r2 = radius * radius;
        int n = 0;
        for (PhysicsBodyImpl b : new ArrayList<>(bodies.values())) {
            if (b.removed || !b.world.equals(origin.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            double dx = p.x - origin.getX(), dy = p.y - origin.getY(), dz = p.z - origin.getZ();
            if (dx * dx + dy * dy + dz * dz > r2) continue;
            setBodyVar(b, var, value);
            n++;
        }
        return n;
    }

    public int clear(Material type) {
        awaitStep();
        List<UUID> doomed = new ArrayList<>();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed || b.parts.size() != 1) continue;
            if (b.parts.get(0).block.getMaterial() == type) doomed.add(b.id);
        }
        for (UUID id : doomed) destroy(id, true);
        return doomed.size();
    }

    public record WeldCell(int x, int y, int z, BlockData block) {}

    public PhysicsBody weld(World world, List<WeldCell> cells) {
        awaitStep();
        if (cells.isEmpty()) throw new IllegalArgumentException("no cells to weld");
        if (!hasRoomFor(cells.size())) return null;

        double sx = 0, sy = 0, sz = 0;
        for (WeldCell c : cells) { sx += c.x() + HALF; sy += c.y() + HALF; sz += c.z() + HALF; }
        int n = cells.size();
        float cx = (float) (sx / n), cy = (float) (sy / n), cz = (float) (sz / n);

        Phys.Compound compound = phys.compound(0);
        List<RenderPart> parts = new ArrayList<>(n);
        double mass = 0, fricSum = 0, restMax = 0;
        for (WeldCell c : cells) {
            float ox = (c.x() + HALF) - cx, oy = (c.y() + HALF) - cy, oz = (c.z() + HALF) - cz;
            BlockData bd = c.block();
            Material m = bd.getMaterial();

            List<LocalBox> boxes = localBoxesOrFull(bd, new Location(world, c.x(), c.y(), c.z()));
            double vol = 0;

            List<Phys.Shape> kids = isOpenable(m) ? new ArrayList<>() : null;
            List<Vector3f> kidOffsets = kids == null ? null : new ArrayList<>();
            for (LocalBox b : boxes) {
                Phys.Shape cs = phys.box(b.hx(), b.hy(), b.hz());
                Vector3f coff = new Vector3f(ox + b.cx(), oy + b.cy(), oz + b.cz());
                compound.addChild(cs, coff);
                if (kids != null) { kids.add(cs); kidOffsets.add(coff); }
                vol += b.volume();
            }
            mass += Math.max(0.05, materials.baseMass(m) * vol);
            fricSum += resolveFriction(m);
            restMax = Math.max(restMax, resolveRestitution(m));

            Location at = new Location(world, c.x() + HALF, c.y() + HALF, c.z() + HALF);
            BlockDisplay disp = spawnDisplay(world, at, bd);
            RenderPart rp = new RenderPart(disp, bd, new org.joml.Vector3f(ox, oy, oz), vol);
            rp.childShapes = kids;
            rp.childOffsets = kidOffsets;
            parts.add(rp);
        }

        Phys.Body rigid = makeDynamic(compound, (float) mass,
                (float) (fricSum / n), (float) restMax);
        rigid.setLocation(new Vector3f(cx, cy, cz));
        space.add(rigid);

        UUID id = parts.get(0).display.getUniqueId();
        PhysicsBodyImpl body = new PhysicsBodyImpl(id, rigid, world, parts);
        body.airPockets = computeAirPockets(parts);
        body.isBalloon = computeBalloon(parts);
        bodies.put(id, body);
        applyRender(body);

        Bukkit.getPluginManager().callEvent(new PhysicsBodySpawnEvent(body));
        return body;
    }

    public boolean unweldPart(PhysicsBodyImpl body, int index) {
        awaitStep();
        if (body.removed || index < 0 || index >= body.parts.size() || body.parts.size() <= 1) {
            return false;
        }

        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        Vector3f lin = body.rigid.linear(null);
        Vector3f ang = body.rigid.angular(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        World world = body.world;

        RenderPart detached = body.parts.get(index);
        List<RenderPart> oldParts = new ArrayList<>(body.parts);
        List<RenderPart> remaining = new ArrayList<>(body.parts);
        remaining.remove(index);

        bodies.remove(body.id);
        body.removed = true;
        frozen.remove(body.id);
        frozenMass.remove(body.id);
        space.remove(body.rigid);

        PhysicsBodyImpl rebuilt = rebuildGroup(world, remaining, p, q, rot, lin, ang);
        PhysicsBodyImpl solo = spawnDetached(world, detached, p, q, rot, lin, ang);

        transferControls(oldParts, body.id, rebuilt, List.of(rebuilt, solo));
        return true;
    }

    private PhysicsBodyImpl rebuildGroup(World world, List<RenderPart> remaining, Vector3f p, Quaternion q,
                                         org.joml.Quaternionf rot, Vector3f lin, Vector3f ang) {
        org.joml.Vector3f avg = new org.joml.Vector3f();
        for (RenderPart part : remaining) avg.add(part.offset.x, part.offset.y, part.offset.z);
        avg.mul(1f / remaining.size());
        org.joml.Vector3f worldAvg = rot.transform(new org.joml.Vector3f(avg));
        Vector3f loc = new Vector3f(p.x + worldAvg.x, p.y + worldAvg.y, p.z + worldAvg.z);

        Phys.Compound compound = phys.compound(0);
        List<RenderPart> parts = new ArrayList<>(remaining.size());
        double mass = 0, fricSum = 0, restMax = 0;
        for (RenderPart part : remaining) {
            org.joml.Vector3f no = new org.joml.Vector3f(
                    part.offset.x - avg.x, part.offset.y - avg.y, part.offset.z - avg.z);
            Material m = part.block.getMaterial();
            List<LocalBox> boxes = localBoxesOrFull(part.block,
                    new Location(world, loc.x + no.x, loc.y + no.y, loc.z + no.z));
            double vol = 0;
            List<Phys.Shape> kids = isOpenable(m) ? new ArrayList<>() : null;
            List<Vector3f> kidOffsets = kids == null ? null : new ArrayList<>();
            for (LocalBox b : boxes) {
                Phys.Shape cs = phys.box(b.hx(), b.hy(), b.hz());
                Vector3f coff = new Vector3f(no.x + b.cx(), no.y + b.cy(), no.z + b.cz());
                compound.addChild(cs, coff);
                if (kids != null) { kids.add(cs); kidOffsets.add(coff); }
                vol += b.volume();
            }
            mass += Math.max(0.05, materials.baseMass(m) * vol);
            fricSum += resolveFriction(m);
            restMax = Math.max(restMax, resolveRestitution(m));

            RenderPart np = new RenderPart(part.display, part.block, no, vol);
            np.childShapes = kids;
            np.childOffsets = kidOffsets;
            np.enabled = part.enabled;
            np.manualSeat = part.manualSeat;
            np.collider = part.collider;
            np.interaction = part.interaction;
            parts.add(np);
        }

        Phys.Body rigid = makeDynamic(compound, (float) mass,
                (float) (fricSum / remaining.size()), (float) restMax);
        rigid.setLocation(loc);
        rigid.setRotation(q);
        rigid.setLinear(lin);
        rigid.setAngular(ang);
        space.add(rigid);

        UUID id = parts.get(0).display.getUniqueId();
        PhysicsBodyImpl rebuilt = new PhysicsBodyImpl(id, rigid, world, parts);
        rebuilt.airPockets = computeAirPockets(parts);
        rebuilt.isBalloon = computeBalloon(parts);
        bodies.put(id, rebuilt);
        applyRender(rebuilt);
        return rebuilt;
    }

    private PhysicsBodyImpl spawnDetached(World world, RenderPart detached, Vector3f p, Quaternion q,
                                          org.joml.Quaternionf rot, Vector3f lin, Vector3f ang) {
        org.joml.Vector3f wo = rot.transform(new org.joml.Vector3f(
                detached.offset.x, detached.offset.y, detached.offset.z));
        Vector3f loc = new Vector3f(p.x + wo.x, p.y + wo.y, p.z + wo.z);
        Material m = detached.block.getMaterial();
        ShapeVol sv = buildShape(detached.block, new Location(world, loc.x, loc.y, loc.z));

        float mass = (float) Math.max(0.05, materials.baseMass(m) * sv.volume());
        Phys.Body rigid = makeDynamic(sv.shape(), mass, resolveFriction(m), resolveRestitution(m));
        rigid.setLocation(loc);
        rigid.setRotation(q);

        Vector3f r = new Vector3f(wo.x, wo.y, wo.z);
        rigid.setLinear(lin.add(ang.cross(r)));
        rigid.setAngular(ang);
        space.add(rigid);

        List<RenderPart> parts = new ArrayList<>(1);
        RenderPart np = new RenderPart(detached.display, detached.block, new org.joml.Vector3f(0f, 0f, 0f), sv.volume());
        np.manualSeat = detached.manualSeat;
        np.collider = detached.collider;
        np.interaction = detached.interaction;
        parts.add(np);
        UUID id = detached.display.getUniqueId();
        PhysicsBodyImpl solo = new PhysicsBodyImpl(id, rigid, world, parts);
        bodies.put(id, solo);
        applyRender(solo);
        return solo;
    }

    public boolean exists(UUID id) {
        PhysicsBodyImpl b = bodies.get(id);
        return b != null && !b.removed;
    }

    public void highlight(UUID id, boolean on) {
        PhysicsBodyImpl b = bodies.get(id);
        if (b != null && !b.removed) setGlow(b, on);
    }

    private record SourcePart(BlockDisplay display, BlockData block, double volume,
                              Shulker collider, Interaction interaction, Vector3f worldCenter) {}

    public PhysicsBody glue(UUID primaryId, UUID otherId) {
        PhysicsBodyImpl a = bodies.get(primaryId);
        PhysicsBodyImpl b = bodies.get(otherId);
        if (a == null || b == null || a.removed || b.removed || a == b) return null;
        if (!a.world.equals(b.world)) return null;

        List<SourcePart> src = new ArrayList<>(a.parts.size() + b.parts.size());
        Vector3f momentum = new Vector3f();
        float massSum = 0f;
        for (PhysicsBodyImpl body : List.of(a, b)) {
            Vector3f p = body.rigid.location(null);
            Quaternion q = body.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            float m = body.rigid.mass();
            momentum.addLocal(body.rigid.linear(null).mult(m));
            massSum += m;
            for (RenderPart part : body.parts) {
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                src.add(new SourcePart(part.display, part.block, part.volume, part.collider,
                        part.interaction, new Vector3f(p.x + wo.x, p.y + wo.y, p.z + wo.z)));
            }
        }
        Vector3f linVel = massSum > 0 ? momentum.mult(1f / massSum) : new Vector3f();

        consume(a);
        consume(b);
        return assemble(a.world, src, linVel);
    }

    private void consume(PhysicsBodyImpl body) {
        bodies.remove(body.id);
        body.removed = true;
        grabbed.values().removeIf(id -> id.equals(body.id));
        frozen.remove(body.id);
        frozenMass.remove(body.id);
        floating.remove(body.id);
        thrusters.remove(body.id);
        removeJointsFor(body.rigid);
        space.remove(body.rigid);
    }

    private PhysicsBody assemble(World world, List<SourcePart> src, Vector3f linVel) {
        awaitStep();
        double sx = 0, sy = 0, sz = 0, msum = 0;
        for (SourcePart s : src) {
            double mass = Math.max(0.05, materials.baseMass(s.block().getMaterial()) * s.volume());
            msum += mass;
            sx += s.worldCenter().x * mass;
            sy += s.worldCenter().y * mass;
            sz += s.worldCenter().z * mass;
        }
        float cx = (float) (sx / msum), cy = (float) (sy / msum), cz = (float) (sz / msum);

        Phys.Compound compound = phys.compound(0);
        List<RenderPart> parts = new ArrayList<>(src.size());
        double totalMass = 0, fricSum = 0, restMax = 0;
        for (SourcePart s : src) {
            float ox = s.worldCenter().x - cx, oy = s.worldCenter().y - cy, oz = s.worldCenter().z - cz;
            Material m = s.block().getMaterial();
            List<LocalBox> boxes = localBoxesOrFull(s.block(),
                    new Location(world, cx + ox, cy + oy, cz + oz));
            for (LocalBox bx : boxes) {
                compound.addChild(phys.box(bx.hx(), bx.hy(), bx.hz()),
                        new Vector3f(ox + bx.cx(), oy + bx.cy(), oz + bx.cz()));
            }
            totalMass += Math.max(0.05, materials.baseMass(m) * s.volume());
            fricSum += resolveFriction(m);
            restMax = Math.max(restMax, resolveRestitution(m));

            RenderPart np = new RenderPart(s.display(), s.block(),
                    new org.joml.Vector3f(ox, oy, oz), s.volume());
            np.collider = s.collider();
            np.interaction = s.interaction();
            parts.add(np);
        }

        Phys.Body rigid = makeDynamic(compound, (float) totalMass,
                (float) (fricSum / src.size()), (float) restMax);
        rigid.setLocation(new Vector3f(cx, cy, cz));
        rigid.setLinear(linVel);
        space.add(rigid);

        UUID id = parts.get(0).display.getUniqueId();
        PhysicsBodyImpl body = new PhysicsBodyImpl(id, rigid, world, parts);
        body.airPockets = computeAirPockets(parts);
        body.isBalloon = computeBalloon(parts);
        bodies.put(id, body);
        applyRender(body);

        Bukkit.getPluginManager().callEvent(new PhysicsBodySpawnEvent(body));
        return body;
    }

    public boolean grabLooked(Player pl) {
        awaitStep();
        PhysicsBodyImpl b = lookedBody(pl, grabRange, grabRadius);
        if (b == null) return false;
        thaw(b);
        grabbed.put(pl.getUniqueId(), b.id);

        Location eye = pl.getEyeLocation();
        Vector3f p = b.rigid.location(null);
        double dx = p.x - eye.getX(), dy = p.y - eye.getY(), dz = p.z - eye.getZ();
        float dist = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        grabDistance.put(pl.getUniqueId(),
                Math.max(grabMinDistance, Math.min((float) grabRange, dist)));
        setGlow(b, true);
        b.rigid.activate();
        return true;
    }

    public boolean isGrabbing(Player pl) { return grabbed.containsKey(pl.getUniqueId()); }

    public float adjustGrab(Player pl, float delta) {
        UUID pid = pl.getUniqueId();
        if (!grabbed.containsKey(pid)) return -1f;
        float cur = grabDistance.getOrDefault(pid, grabDefaultDistance);
        float next = Math.max(grabMinDistance, Math.min((float) grabRange, cur + delta));
        grabDistance.put(pid, next);
        return next;
    }

    private final Set<UUID> holdMode = new HashSet<>();

    public boolean isHoldMode(UUID id) { return holdMode.contains(id); }

    public boolean toggleHoldMode(UUID id) {
        if (holdMode.remove(id)) return false;
        holdMode.add(id);
        return true;
    }

    public boolean isHolding(Player pl) { return grabbed.containsKey(pl.getUniqueId()); }

    public boolean toggleHold(Player pl) {
        awaitStep();
        if (grabbed.containsKey(pl.getUniqueId())) {
            release(pl);
            return false;
        }
        PhysicsBodyImpl b = lookedBody(pl, holdRange, grabRadius);
        if (b == null) return false;
        thaw(b);
        grabbed.put(pl.getUniqueId(), b.id);
        grabDistance.put(pl.getUniqueId(), (float) holdDistance);
        b.rigid.activate();
        return true;
    }

    public void release(Player pl) {
        awaitStep();
        carryAssist.remove(pl.getUniqueId());
        UUID id = grabbed.remove(pl.getUniqueId());
        grabDistance.remove(pl.getUniqueId());
        if (id == null) return;
        PhysicsBodyImpl b = bodies.get(id);
        if (b == null || b.removed) return;
        setGlow(b, false);
        b.rigid.activate();
    }

    public boolean launch(Player pl, double strength) {
        UUID held = grabbed.remove(pl.getUniqueId());
        grabDistance.remove(pl.getUniqueId());
        PhysicsBodyImpl b = held != null
                ? bodies.get(held) : lookedBody(pl, grabRange, grabRadius);
        if (b == null || b.removed) return false;
        setGlow(b, false);
        thaw(b);
        Vector shove = pl.getEyeLocation().getDirection().normalize().multiply(strength);
        b.rigid.centralImpulse(toBullet(shove));
        b.rigid.activate();
        return true;
    }

    private PhysicsBodyImpl lookedBody(Player pl, double range, double radius) {
        PartHit hit = pickPart(pl, range, radius);
        return hit == null ? null : hit.body();
    }

    private void setGlow(PhysicsBodyImpl b, boolean on) {
        for (RenderPart part : b.parts) {
            if (!part.display.isDead()) part.display.setGlowing(on);
        }
    }

    public int freezeNear(Location origin, double range) {
        awaitStep();
        List<PhysicsBodyImpl> near = new ArrayList<>();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(origin.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            double dx = origin.getX() - p.x, dy = origin.getY() - p.y, dz = origin.getZ() - p.z;
            if (dx * dx + dy * dy + dz * dz <= range * range) near.add(b);
        }
        if (near.isEmpty()) return 0;

        boolean doFreeze = near.stream().anyMatch(b -> !frozen.contains(b.id));
        int n = 0;
        for (PhysicsBodyImpl b : near) {
            if (doFreeze ? freeze(b) : thaw(b)) n++;
        }
        return doFreeze ? n : -n;
    }

    public int thawAll() {
        awaitStep();
        int n = 0;
        for (UUID id : new ArrayList<>(frozen)) {
            PhysicsBodyImpl b = bodies.get(id);
            if (b != null && thaw(b)) n++;
            else { frozen.remove(id); frozenMass.remove(id); }
        }
        return n;
    }

    private boolean freeze(PhysicsBodyImpl b) {
        awaitStep();
        if (!frozen.add(b.id)) return false;
        frozenMass.put(b.id, b.rigid.mass());
        b.rigid.setLinear(new Vector3f(0f, 0f, 0f));
        b.rigid.setAngular(new Vector3f(0f, 0f, 0f));
        b.rigid.kinematic(true);
        return true;
    }

    private boolean thaw(PhysicsBodyImpl b) {
        awaitStep();
        if (!frozen.remove(b.id)) return false;
        b.rigid.kinematic(false);
        Float m = frozenMass.remove(b.id);
        if (m != null) b.rigid.mass(m);
        b.rigid.activate();
        return true;
    }

    public record PartHit(PhysicsBodyImpl body, int index) {}

    public PartHit pickPart(Player pl, double maxRange) {
        return pickPart(pl, maxRange, pickRadius);
    }

    public PartHit pickPart(Player pl, double maxRange, double radius) {
        Location eye = pl.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        PhysicsBodyImpl bestBody = null;
        int bestIdx = -1;
        double bestT = maxRange;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(eye.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            for (int i = 0; i < b.parts.size(); i++) {
                RenderPart part = b.parts.get(i);
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                double ex = (p.x + wo.x) - eye.getX();
                double ey = (p.y + wo.y) - eye.getY();
                double ez = (p.z + wo.z) - eye.getZ();
                double t = ex * d.getX() + ey * d.getY() + ez * d.getZ();
                if (t < 0 || t > maxRange) continue;
                double perp2 = (ex * ex + ey * ey + ez * ez) - t * t;
                if (perp2 <= radius * radius && t < bestT) {
                    bestT = t;
                    bestBody = b;
                    bestIdx = i;
                }
            }
        }
        return bestBody == null ? null : new PartHit(bestBody, bestIdx);
    }

    public PartHit pickPartAimed(Player pl, double range) {
        PartHit hit = pickPartRay(pl, range);
        return hit != null ? hit : pickPart(pl, range, pickRadius);
    }

    public PartHit pickPartRay(Player pl, double maxRange) {
        Location eye = pl.getEyeLocation();
        Vector dir = eye.getDirection();
        org.joml.Vector3f origin = new org.joml.Vector3f(
                (float) eye.getX(), (float) eye.getY(), (float) eye.getZ());
        org.joml.Vector3f ray = new org.joml.Vector3f(
                (float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).normalize();

        PhysicsBodyImpl bestBody = null;
        int bestIdx = -1;
        double bestT = maxRange;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(eye.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf inv =
                    new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).conjugate();

            org.joml.Vector3f lo = inv.transform(
                    new org.joml.Vector3f(origin.x - p.x, origin.y - p.y, origin.z - p.z));
            org.joml.Vector3f ld = inv.transform(new org.joml.Vector3f(ray));
            if (!nearRay(lo, ld, feats(b).radius, bestT)) continue;
            for (int i = 0; i < b.parts.size(); i++) {
                double t = rayBoxT(lo, ld, b.parts.get(i).offset, HALF);
                if (t >= 0 && t < bestT) {
                    bestT = t;
                    bestBody = b;
                    bestIdx = i;
                }
            }
        }
        return bestBody == null ? null : new PartHit(bestBody, bestIdx);
    }

    public record BuildTarget(PhysicsBodyImpl body, int index, org.joml.Vector3f normal) {}

    public BuildTarget pickBuildTarget(Player pl, double maxRange) {
        Location eye = pl.getEyeLocation();
        Vector dir = eye.getDirection();
        org.joml.Vector3f origin = new org.joml.Vector3f(
                (float) eye.getX(), (float) eye.getY(), (float) eye.getZ());
        org.joml.Vector3f ray = new org.joml.Vector3f(
                (float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).normalize();
        PhysicsBodyImpl bestBody = null;
        int bestIdx = -1;
        double bestT = maxRange;
        org.joml.Vector3f bestNormal = null;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(eye.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf inv =
                    new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).conjugate();
            org.joml.Vector3f lo = inv.transform(
                    new org.joml.Vector3f(origin.x - p.x, origin.y - p.y, origin.z - p.z));
            org.joml.Vector3f ld = inv.transform(new org.joml.Vector3f(ray));
            if (!nearRay(lo, ld, feats(b).radius, bestT)) continue;
            for (int i = 0; i < b.parts.size(); i++) {
                double[] r = rayBox(lo, ld, b.parts.get(i).offset, HALF);
                if (r[0] >= 0 && r[0] < bestT) {
                    bestT = r[0];
                    bestBody = b;
                    bestIdx = i;
                    bestNormal = new org.joml.Vector3f((float) r[1], (float) r[2], (float) r[3]);
                }
            }
        }
        return bestBody == null ? null : new BuildTarget(bestBody, bestIdx, bestNormal);
    }

    static boolean nearRay(org.joml.Vector3f o, org.joml.Vector3f d, float radius, double maxT) {
        double along = -(o.x * d.x + o.y * d.y + o.z * d.z);
        if (along < -radius || along > maxT + radius) return false;
        double cx = o.x + d.x * along, cy = o.y + d.y * along, cz = o.z + d.z * along;
        return cx * cx + cy * cy + cz * cz <= radius * radius;
    }

    static double rayBoxT(org.joml.Vector3f o, org.joml.Vector3f d, org.joml.Vector3f c, float h) {
        double tmin = Double.NEGATIVE_INFINITY, tmax = Double.POSITIVE_INFINITY;
        for (int axis = 0; axis < 3; axis++) {
            double oa = axis == 0 ? o.x : axis == 1 ? o.y : o.z;
            double da = axis == 0 ? d.x : axis == 1 ? d.y : d.z;
            double ca = axis == 0 ? c.x : axis == 1 ? c.y : c.z;
            double lo = ca - h, hi = ca + h;
            if (Math.abs(da) < 1e-8) {
                if (oa < lo || oa > hi) return -1;
            } else {
                double tlo = (lo - oa) / da, thi = (hi - oa) / da;
                tmin = Math.max(tmin, Math.min(tlo, thi));
                tmax = Math.min(tmax, Math.max(tlo, thi));
                if (tmin > tmax) return -1;
            }
        }
        return tmax < 0 ? -1 : Math.max(tmin, 0);
    }

    private static final double[] NO_HIT = {-1, 0, 0, 0};

    static double[] rayBox(org.joml.Vector3f o, org.joml.Vector3f d, org.joml.Vector3f c, float h) {
        double tmin = Double.NEGATIVE_INFINITY, tmax = Double.POSITIVE_INFINITY;
        int hitAxis = -1;
        double hitSign = 0;
        for (int axis = 0; axis < 3; axis++) {
            double oa = axis == 0 ? o.x : axis == 1 ? o.y : o.z;
            double da = axis == 0 ? d.x : axis == 1 ? d.y : d.z;
            double ca = axis == 0 ? c.x : axis == 1 ? c.y : c.z;
            double lo = ca - h, hi = ca + h;
            if (Math.abs(da) < 1e-8) {
                if (oa < lo || oa > hi) return NO_HIT;
            } else {
                double tlo = (lo - oa) / da, thi = (hi - oa) / da;
                double tNear = Math.min(tlo, thi), tFar = Math.max(tlo, thi);
                double sign = tlo <= thi ? -1 : 1;
                if (tNear > tmin) { tmin = tNear; hitAxis = axis; hitSign = sign; }
                tmax = Math.min(tmax, tFar);
                if (tmin > tmax) return NO_HIT;
            }
        }
        if (tmax < 0) return NO_HIT;
        double t = tmin >= 0 ? tmin : 0;
        return new double[]{t,
                hitAxis == 0 ? hitSign : 0,
                hitAxis == 1 ? hitSign : 0,
                hitAxis == 2 ? hitSign : 0};
    }

    private record LocalBox(float cx, float cy, float cz, float hx, float hy, float hz) {
        double volume() { return 8.0 * hx * hy * hz; }
    }

    private record ShapeVol(Phys.Shape shape, double volume) {}

    private static final LocalBox FULL_BOX = new LocalBox(0f, 0f, 0f, HALF, HALF, HALF);

    private List<LocalBox> localBoxesOrFull(BlockData data, Location loc) {
        List<LocalBox> boxes = localBoxes(data, loc);
        return boxes.isEmpty() ? List.of(FULL_BOX) : boxes;
    }

    private List<LocalBox> localBoxes(BlockData data, Location loc) {
        VoxelShape vs = data.getCollisionShape(loc);
        List<LocalBox> out = new ArrayList<>();
        for (BoundingBox b : vs.getBoundingBoxes()) {
            double ox = Math.floor((b.getMinX() + b.getMaxX()) / 2.0);
            double oy = Math.floor((b.getMinY() + b.getMaxY()) / 2.0);
            double oz = Math.floor((b.getMinZ() + b.getMaxZ()) / 2.0);
            double minx = b.getMinX() - ox, miny = b.getMinY() - oy, minz = b.getMinZ() - oz;
            double maxx = b.getMaxX() - ox, maxy = b.getMaxY() - oy, maxz = b.getMaxZ() - oz;
            float hx = (float) Math.max(MIN_HALF, (maxx - minx) / 2.0);
            float hy = (float) Math.max(MIN_HALF, (maxy - miny) / 2.0);
            float hz = (float) Math.max(MIN_HALF, (maxz - minz) / 2.0);
            float cx = (float) ((minx + maxx) / 2.0 - 0.5);
            float cy = (float) ((miny + maxy) / 2.0 - 0.5);
            float cz = (float) ((minz + maxz) / 2.0 - 0.5);
            out.add(new LocalBox(cx, cy, cz, hx, hy, hz));
        }
        return out;
    }

    private ShapeVol buildShape(BlockData data, Location loc) {
        List<LocalBox> boxes = localBoxes(data, loc);
        if (boxes.isEmpty()) {
            return new ShapeVol(phys.box(HALF, HALF, HALF), 1.0);
        }
        double vol = 0;
        for (LocalBox b : boxes) vol += b.volume();
        if (boxes.size() == 1) {
            LocalBox b = boxes.get(0);
            if (Math.abs(b.cx()) < 1e-4 && Math.abs(b.cy()) < 1e-4 && Math.abs(b.cz()) < 1e-4) {
                return new ShapeVol(phys.box(b.hx(), b.hy(), b.hz()), vol);
            }
        }
        Phys.Compound compound = phys.compound(boxes.size());
        for (LocalBox b : boxes) {
            compound.addChild(phys.box(b.hx(), b.hy(), b.hz()),
                    new Vector3f(b.cx(), b.cy(), b.cz()));
        }
        return new ShapeVol(compound, vol);
    }

    private Phys.Body makeDynamic(Phys.Shape shape, float mass, float friction, float restitution) {
        Phys.Body rigid = phys.body(shape, mass);
        rigid.friction(friction);
        rigid.restitution(restitution);
        if (ccdEnabled) rigid.ccd(CCD_MOTION_THRESHOLD, CCD_SWEPT_RADIUS);
        rigid.damping(airLinearDamping, airAngularDamping);

        rigid.sleepThresholds(sleepLinear, sleepAngular);
        return rigid;
    }

    private float resolveFriction(Material m) {
        Float o = materials.frictionOverride(m);
        return o != null ? o : config.getFriction();
    }

    private float resolveRestitution(Material m) {
        Float o = materials.restitutionOverride(m);
        return o != null ? o : config.getRestitution();
    }

    private void destroy(UUID id, boolean fireEvent) {
        awaitStep();
        PhysicsBodyImpl b = bodies.get(id);
        if (b == null || b.removed) return;
        b.removed = true;
        bodies.remove(id);
        grabbed.values().removeIf(bid -> bid.equals(id));
        frozen.remove(id);
        frozenMass.remove(id);
        floating.remove(id);
        thrusters.remove(id);
        removeJointsFor(b.rigid);
        revertFakes(b);
        revertLodAll(b);

        if (fireEvent) {
            Bukkit.getPluginManager().callEvent(new PhysicsBodyRemoveEvent(b));
        }
        space.remove(b.rigid);
        for (RenderPart part : b.parts) {
            if (part.collider != null && !part.collider.isDead()) part.collider.remove();
            if (part.interaction != null && !part.interaction.isDead()) part.interaction.remove();
            if (!part.display.isDead()) part.display.remove();
        }
        for (Skull k : b.skulls) if (!k.display().isDead()) k.display().remove();
    }

    public void tick() {
        try {
            tickBody();
        } catch (Throwable t) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE,
                    "Physics tick failed, engine stopped to protect the server", t);
            running = false;
        }
    }

    private void tickBody() {
        if (!stepReady()) {
            recordSkip();

            for (PhysicsBodyImpl b : lastRendered) {
                if (b.removed || b.parts.get(0).display.isDead()) continue;
                extrapolateRender(b);
                pushRender(b);
            }
            return;
        }

        updateBuildHighlights();
        updateSeatHighlights();
        if (solidMode || hybridMode) syncRealBlocks();

        if (!running) return;
        if (bodies.isEmpty()) {
            awaitStep();
            clearPlayerColliders();
            return;
        }

        ticks++;

        int maxSub = (int) Math.ceil(config.getSubSteps() * Math.max(1f, timeScale)) + 1;
        float dt = TIME_STEP * timeScale;

        if (asyncPhysics) {
            awaitStep();
            postStepPasses();
            preStepPasses();
            submitStep(dt, maxSub);
        } else {
            preStepPasses();
            long t0 = System.nanoTime();
            space.step(dt, maxSub);
            recordStep((System.nanoTime() - t0) / 1e6);
            postStepPasses();
        }
    }

    // every per tick world read goes through here, an unloaded chunk reads as air
    private boolean chunkReady(World world, double x, double z) {
        return world.isChunkLoaded(((int) Math.floor(x)) >> 4, ((int) Math.floor(z)) >> 4);
    }

    private int liveParts() {
        int n = 0;
        for (PhysicsBodyImpl b : bodies.values()) n += b.parts.size();
        return n;
    }

    public String capacityRefusal(int adding) {
        int cap = config.getMaxBodies();
        if (cap > 0 && bodies.size() >= cap) {
            return "body limit reached (" + cap + "), raise physics.max-bodies";
        }
        if (adding > maxPartsPerBody) {
            return "that build is " + adding + " parts, limit is " + maxPartsPerBody
                    + " (physics.limits.max-parts-per-body)";
        }
        if (liveParts() + adding > maxTotalParts) {
            return "part limit reached (" + maxTotalParts
                    + "), raise physics.limits.max-total-parts or clear some bodies";
        }
        return null;
    }

    public boolean hasRoomFor(int adding) {
        return capacityRefusal(adding) == null;
    }

    @Override
    public boolean atCapacity() {
        return !hasRoomFor(1);
    }

    // nothing may outrun terrain-radius * 20, and NaN never reaches the solver
    private void clampMotion() {
        List<UUID> broken = null;
        float maxSpeed2 = maxSpeed * maxSpeed;
        float maxSpin2 = maxSpin * maxSpin;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed) continue;
            Vector3f p = b.rigid.location(null);
            Vector3f lv = b.rigid.linear(null);
            Vector3f av = b.rigid.angular(null);
            Quaternion q = b.rigid.rotation(null);

            if (!finite(p) || !finite(lv) || !finite(av) || !finite(q)
                    || p.y < b.world.getMinHeight() - voidMargin) {
                if (dropBroken) {
                    (broken == null ? broken = new ArrayList<>() : broken).add(b.id);
                } else {
                    b.rigid.setLinear(new Vector3f());
                    b.rigid.setAngular(new Vector3f());
                }
                continue;
            }

            if (frozen.contains(b.id)) continue;

            if (!chunkReady(b.world, p.x, p.z)) {
                b.rigid.setLinear(new Vector3f());
                b.rigid.setAngular(new Vector3f());
                continue;
            }

            float l2 = lv.lengthSquared();
            if (l2 > maxSpeed2) {
                float k = maxSpeed / (float) Math.sqrt(l2);
                b.rigid.setLinear(new Vector3f(lv.x * k, lv.y * k, lv.z * k));
            }
            float a2 = av.lengthSquared();
            if (a2 > maxSpin2) {
                float k = maxSpin / (float) Math.sqrt(a2);
                b.rigid.setAngular(new Vector3f(av.x * k, av.y * k, av.z * k));
            }
        }
        if (broken != null) {
            for (UUID id : broken) destroy(id, true);
            plugin.getLogger().warning("Dropped " + broken.size()
                    + " body(ies) with a broken position or speed.");
        }
    }

    private void prefetchChunks() {
        if (!prefetch || prefetchChunks <= 0 || prefetchSeconds <= 0) return;
        if (prefetching.size() > prefetchChunks * 16) prefetching.clear();
        int budget = prefetchChunks;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (budget <= 0) break;
            if (b.removed || frozen.contains(b.id)) continue;
            Vector3f v = b.rigid.linear(null);
            if (!finite(v)) continue;
            double speed = Math.sqrt(v.x * v.x + v.z * v.z);
            if (speed < LOOKAHEAD_SPEED) continue;
            Vector3f p = b.rigid.location(null);
            if (!finite(p)) continue;

            double reach = speed * prefetchSeconds;
            for (double d = 0; d <= reach && budget > 0; d += 8.0) {
                double x = p.x + v.x / speed * d, z = p.z + v.z / speed * d;
                int cx = ((int) Math.floor(x)) >> 4, cz = ((int) Math.floor(z)) >> 4;
                if (b.world.isChunkLoaded(cx, cz)) continue;
                long key = chunkKey(cx, cz) ^ ((long) b.world.getUID().hashCode() << 42);
                if (!prefetching.add(key)) continue;
                budget--;
                b.world.getChunkAtAsync(cx, cz, true)
                        .whenComplete((chunk, error) -> prefetching.remove(key));
            }
        }
    }

    private void preStepPasses() {
        prefetchChunks();
        syncTerrain();
        syncPlayerColliders();
        applyGrabs();
        applyBuoyancy();
        applyLift();
        applyFunctionalBlocks();
        applyAerodynamics();
        applySurfaceEffects();
        applyRotors();
        applyBalloons();
        applySelfRight();
        applyFloat();
        applyThrusters();
        applyDriving();
    }

    private void postStepPasses() {
        clampMotion();
        repairRagdolls();

        checkBreaks();
        updateRenderLoad();

        List<PhysicsBodyImpl> toRender = new ArrayList<>();
        List<UUID> dead = null;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.parts.get(0).display.isDead()) {
                if (dead == null) dead = new ArrayList<>();
                dead.add(b.id);
                continue;
            }

            syncWalkColliders(b);

            syncSeatInteractions(b);

            syncBurnerGlow(b);

            syncLod(b);

            if (frozen.contains(b.id) || !b.rigid.active()) continue;

            int stride = renderStride(b);
            if (stride == 1 || ((ticks + (b.id.hashCode() & 0xFFFF)) % stride) == 0) {
                b.rStride = stride;
                toRender.add(b);
            }
        }

        List<PhysicsBodyImpl> normal = toRender;
        List<PhysicsBodyImpl> big = null;
        if (parallelPasses && workerPool != null && bigBodyThreshold > 0) {
            normal = new ArrayList<>(toRender.size());
            for (PhysicsBodyImpl b : toRender) {
                if (b.parts.size() > bigBodyThreshold) {
                    (big == null ? (big = new ArrayList<>()) : big).add(b);
                } else {
                    normal.add(b);
                }
            }
        }
        parallelForBodies(normal, b -> computeRender(b, b.rStride));
        if (big != null) {
            long t0 = System.nanoTime();
            for (PhysicsBodyImpl b : big) parallelForParts(b, b.rStride);
            lastParallelNanos += System.nanoTime() - t0;
        }
        for (PhysicsBodyImpl b : toRender) pushRender(b);
        lastRendered = toRender;

        if (dead != null) {
            for (UUID id : dead) destroy(id, true);
        }

        if (ragdollLifetime > 0) expireRagdolls();
        applyPressurePlates();
        updateSeats();
        if (carryMode) carryRiders();
        showBalloonHud();
        showThreadHud();
        syncChunkTickets();
    }

    public boolean isVerbose() { return verbose; }

    public void setVerbose(boolean on) {
        this.verbose = on;
        applyNativeLogLevel();
    }

    private void applyNativeLogLevel() {
        java.util.logging.Level level = verbose
                ? java.util.logging.Level.ALL : java.util.logging.Level.WARNING;
        nativeLoggers.clear();

        java.util.logging.LogManager lm = java.util.logging.LogManager.getLogManager();
        java.util.logging.Logger parent = java.util.logging.Logger.getLogger("com.jme3");
        parent.setLevel(level);
        nativeLoggers.add(parent);
        for (java.util.Enumeration<String> e = lm.getLoggerNames(); e.hasMoreElements(); ) {
            String name = e.nextElement();
            if (!name.startsWith("com.jme3")) continue;
            java.util.logging.Logger log = lm.getLogger(name);
            if (log == null) continue;
            log.setLevel(level);
            nativeLoggers.add(log);
        }

        if (!verbose && asyncPhysics) {
            java.util.logging.Logger space = java.util.logging.Logger
                    .getLogger("com.jme3.bullet.PhysicsSpace");
            space.setLevel(java.util.logging.Level.SEVERE);
            nativeLoggers.add(space);
        }
    }

    private void applySolverTuning() {
        space.solverIterations(solverIterations);
        space.sleeping(sleepTime > 0f, sleepTime);
        for (PhysicsBodyImpl b : bodies.values()) {
            b.rigid.sleepThresholds(sleepLinear, sleepAngular);
            b.rigid.damping(airLinearDamping, airAngularDamping);
        }
    }

    private void rebuildWorkerPool() {
        if (workerPool != null) {
            workerPool.shutdownNow();
            workerPool = null;
        }
        if (!parallelPasses) return;
        java.util.concurrent.atomic.AtomicInteger idx = new java.util.concurrent.atomic.AtomicInteger(1);
        workerPool = java.util.concurrent.Executors.newFixedThreadPool(workerCount(), r -> {
            Thread t = new Thread(r, "EnginePlugin-Worker-" + idx.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
    }

    private int workerCount() {
        if (workerThreads > 0) return workerThreads;
        return Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
    }

    private void parallelForBodies(List<PhysicsBodyImpl> list,
                                   java.util.function.Consumer<PhysicsBodyImpl> action) {
        lastTickWork.clear();
        int n = list.size();
        long t0 = System.nanoTime();

        if (!parallelPasses || workerPool == null || n <= workerBatch) {
            for (PhysicsBodyImpl b : list) action.accept(b);
            lastTickWork.put("main", n);
            lastParallelNanos = System.nanoTime() - t0;
            return;
        }

        List<java.util.concurrent.Callable<Void>> tasks = new ArrayList<>();
        for (int start = 0; start < n; start += workerBatch) {
            final int from = start, to = Math.min(n, start + workerBatch);
            tasks.add(() -> {
                for (int i = from; i < to; i++) action.accept(list.get(i));
                lastTickWork.merge(Thread.currentThread().getName(), to - from, Integer::sum);
                return null;
            });
        }
        try {
            for (java.util.concurrent.Future<Void> f : workerPool.invokeAll(tasks)) f.get();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            plugin.getLogger().warning("Parallel pass failed: " + ex);
        }
        lastParallelNanos = System.nanoTime() - t0;
    }

    private void showThreadHud() {
        if (threadHud.isEmpty()) return;
        List<Map.Entry<String, Integer>> work = new ArrayList<>(lastTickWork.entrySet());
        work.sort(Map.Entry.comparingByKey());
        int total = 0;
        for (Map.Entry<String, Integer> e : work) total += e.getValue();

        StringBuilder s = new StringBuilder();
        s.append(parallelPasses ? "§6🔥 " : "§c🔥 ")
        .append("§f").append(workerCount()).append("§7 thread").append(workerCount() == 1 ? "" : "s")
        .append("  §e⚐ §f").append(total).append("§7 bodies")
        .append("  §7batch §f").append(workerBatch);

        s.append("  ");
        boolean first = true;
        for (Map.Entry<String, Integer> e : work) {
            String name = e.getKey();

            String label = name.equals("main") ? "main" : name.substring(name.lastIndexOf('-') + 1);
            if (!first) s.append("  ");
            first = false;
            s.append("§a").append(label).append("§7 §f").append(e.getValue());
        }

        s.append("  §3⌚ ").append(String.format("%.2fms", lastParallelNanos / 1_000_000.0));
        if (asyncPhysics) s.append("  §6🔔 §easync step");

        net.kyori.adventure.text.Component bar =
                net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                        .legacySection().deserialize(s.toString());
        for (UUID id : threadHud) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) Format.bar(pl, bar);
        }
    }

    public boolean toggleThreadHud(UUID player) {
        if (threadHud.remove(player)) return false;
        threadHud.add(player);
        return true;
    }

    public int threadCount() { return workerCount(); }
    public int threadBatch() { return workerBatch; }
    public boolean isParallel() { return parallelPasses; }

    private void submitStep(float dt, int maxSub) {
        if (physicsExec == null) {
            physicsExec = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "EnginePlugin-Physics");
                t.setDaemon(true);
                return t;
            });
        }
        stepFuture = physicsExec.submit(() -> {
            long t0 = System.nanoTime();
            space.step(dt, maxSub);
            recordStep((System.nanoTime() - t0) / 1e6);
        });
    }

    public double physicsTps() { return physicsTps; }

    public double stepMillis() { return avgStepMs; }

    public List<String> statsLines() {
        awaitStep();

        int blocks = 0, active = 0, sleeping = 0;
        for (PhysicsBodyImpl b : bodies.values()) {
            blocks += b.parts.size();
            if (b.rigid.active()) active++; else sleeping++;
        }
        Vector3f g = space.gravity(null);
        String cap = config.getMaxBodies() > 0 ? String.valueOf(config.getMaxBodies()) : "\u221e";

        double srvTps = 20.0, mspt = 0;
        try {
            srvTps = Math.min(20.0, Bukkit.getTPS()[0]);
            mspt = Bukkit.getAverageTickTime();
        } catch (Throwable ignored) {  }

        List<String> out = new ArrayList<>();
        out.add("\u00a76SkPhysics \u00a77engine stats");
        out.add(String.format("\u00a77engine: %s \u00a77on \u00a7f%s\u00a77, bodies: \u00a7f%d\u00a77/\u00a7f%s, blocks: \u00a7f%d, frozen: \u00a7f%d",
                running ? "\u00a7arunning" : "\u00a7cstopped", phys.display(),
                bodies.size(), cap, blocks, frozen.size()));
        out.add(String.format("\u00a77awake: \u00a7f%d, sleeping: \u00a7f%d, joints: \u00a7f%d, terrain colliders: \u00a7f%d",
                active, sleeping, joints.size(), terrain.size()));
        out.add(String.format("\u00a77physics: \u00a7f%.1f \u00a77steps/s, step \u00a7f%.1fms \u00a77avg (last \u00a7f%.1fms\u00a77), overrun \u00a7f%.0f%%",
                physicsTps, avgStepMs, lastStepMs, overrunPct));
        out.add(String.format("\u00a77server: \u00a7f%.1f \u00a77TPS, MSPT \u00a7f%.1fms, timescale \u00a7f%.2fx",
                srvTps, mspt, timeScale));
        out.add(String.format("\u00a77threads: \u00a7f%d \u00a77workers, batch \u00a7f%d, parallel %s, async step %s, last pass \u00a7f%.2fms",
                workerCount(), workerBatch, onOff(parallelPasses), onOff(asyncPhysics), lastParallelNanos / 1e6));
        out.add(String.format("\u00a77gravity: \u00a7f%.2f, %.2f, %.2f, sub-steps \u00a7f%d, solver iters \u00a7f%d, terrain radius \u00a7f%d",
                g.x, g.y, g.z, config.getSubSteps(), solverIterations, config.getTerrainRadius()));
        out.add(String.format("\u00a77sleep: \u00a7f%.2f\u00a77/\u00a7f%.2f \u00a77after \u00a7f%.2fs, ccd %s, water density \u00a7f%.1f",
                sleepLinear, sleepAngular, sleepTime, onOff(ccdEnabled), config.getWaterDensity()));
        out.add(String.format("\u00a77break: \u00a7f%.1f \u00a77(max \u00a7f%d \u00a77parts), render: smooth \u00a7f%d\u00a77, stride \u2264\u00a7f%d\u00a77, budget \u00a7f%s\u00a77, solid-dist \u00a7f%s",
                breakForce, breakMaxParts, renderSmoothParts, renderMaxStride,
                renderBudgetParts > 0 ? String.valueOf(renderBudgetParts) : "off",
                lodSolidDistance > 0 ? String.format("%.0f", lodSolidDistance) : "off"));
        out.add(String.format("\u00a77driving: \u00a7f%.1f \u00a77top speed, accel \u00a7f%.1f, balloon lift \u00a7f%.2f \u00a77ceil Y\u00a7f%.0f, hover \u00a7f%.1f",
                maxDriveSpeed, driveAccel, balloonLift, balloonMaxHeight, hoverHeight));
        out.add(String.format("\u00a77modes: push %s \u00a77walk %s \u00a77solid %s \u00a77hybrid %s \u00a77carry %s, seats \u00a7f%d, drivers \u00a7f%d",
                onOff(config.isPlayerPush()), onOff(config.isPlayerWalk()), onOff(solidMode),
                onOff(hybridMode), onOff(carryMode), seats.size(), drivers.size()));
        return out;
    }

    private static String onOff(boolean b) { return b ? "\u00a7aon" : "\u00a7coff"; }

    private void recordStep(double ms) {
        lastStepMs = ms;
        avgStepMs = avgStepMs == 0 ? ms : avgStepMs * 0.9 + ms * 0.1;
        stepsDone++; rateSteps++;
        rollRates();
        // a slow step is fine, a slow step every tick means we are losing the server
        if (watchdogMs <= 0) { watchdogStrikes = 0; return; }
        if (ms < watchdogMs) { watchdogStrikes = 0; return; }
        if (++watchdogStrikes < watchdogTicks) return;
        watchdogStrikes = 0;
        running = false;
        plugin.getLogger().severe("Solver step took over " + watchdogMs + "ms for "
                + watchdogTicks + " ticks with " + bodies.size() + " bodies and "
                + liveParts() + " parts, so the engine stopped itself."
                + " Clear some bodies, then /skp start.");
    }

    private void recordSkip() {
        skipsDone++; rateSkips++;
        rollRates();
    }

    private void rollRates() {
        long now = System.nanoTime();
        long elapsed = now - rateWindowStart;
        if (elapsed < 1_000_000_000L) return;
        double secs = elapsed / 1e9;
        physicsTps = rateSteps / secs;
        long attempts = rateSteps + rateSkips;
        overrunPct = attempts == 0 ? 0 : (rateSkips * 100.0) / attempts;
        rateSteps = 0; rateSkips = 0; rateWindowStart = now;
    }

    private boolean stepReady() {
        java.util.concurrent.Future<?> f = stepFuture;
        if (f == null) return true;
        if (!f.isDone()) return false;
        awaitStep();
        return true;
    }

    // the solver runs off thread, so anything touching a body joins it first
    private void awaitStep() {
        java.util.concurrent.Future<?> f = stepFuture;
        if (f == null) return;
        stepFuture = null;
        try {
            f.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            plugin.getLogger().warning("Async physics step failed: " + e);
        }
    }

    private int renderStride(PhysicsBodyImpl b) {
        if (b.hasRotor) return 1;
        int parts = b.parts.size();
        int s = parts <= renderSmoothParts
                ? 1 : (parts + renderSmoothParts - 1) / renderSmoothParts;

        s *= renderLoadFactor;
        return Math.min(renderMaxStride, Math.max(1, s));
    }

    private void updateRenderLoad() {
        if (renderBudgetParts <= 0) { renderLoadFactor = 1; return; }
        int total = 0;
        for (PhysicsBodyImpl b : bodies.values()) total += b.parts.size();
        renderLoadFactor = Math.max(1, (total + renderBudgetParts - 1) / renderBudgetParts);
    }

    private void applyRender(PhysicsBodyImpl b) {
        applyRender(b, 1);
    }

    private void applyRender(PhysicsBodyImpl b, int stride) {
        computeRender(b, stride);
        pushRender(b);
    }

    private void computeRender(PhysicsBodyImpl b, int stride) {
        computeRenderSetup(b, stride);
        computeRenderRange(b, 0, b.parts.size());
    }

    private void computeRenderSetup(PhysicsBodyImpl b, int stride) {
        b.rP = b.rigid.location(null);
        Quaternion q = b.rigid.rotation(null);
        b.rRot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        b.rLin = b.rigid.linear(null);
        b.rAng = b.rigid.angular(null);

        b.rDur = Math.max(1, stride);
        b.rLook = Math.max(displayLookahead, stride) * TIME_STEP;
        b.rcx = b.rP.x + b.rLin.x * b.rLook; b.rcy = b.rP.y + b.rLin.y * b.rLook; b.rcz = b.rP.z + b.rLin.z * b.rLook;

        b.rRotChanged = b.lastRenderRot == null || b.rRot.dot(b.lastRenderRot) < 0.99999f;
        if (b.rRotChanged) {
            b.rTranslation = b.rRot.transform(b.scale == null
                    ? new org.joml.Vector3f(-HALF, -HALF, -HALF)
                    : new org.joml.Vector3f(b.scale).mul(-HALF));
            b.lastRenderRot = new org.joml.Quaternionf(b.rRot);
        }
    }

    private void computeRenderRange(PhysicsBodyImpl b, int from, int to) {
        Vector3f p = b.rP, lin = b.rLin, ang = b.rAng;
        org.joml.Quaternionf rot = b.rRot;
        float look = b.rLook;
        List<RenderPart> parts = b.parts;
        org.joml.Vector3f local = new org.joml.Vector3f();
        for (int i = from; i < to; i++) {
            RenderPart part = parts.get(i);
            local.set(part.offset.x, part.offset.y, part.offset.z);

            if (part.isRotor && part.rotorHub != null) {
                float ox = local.x - part.rotorHub.x, oz = local.z - part.rotorHub.z;
                float cos = (float) Math.cos(part.rotorSpin), sin = (float) Math.sin(part.rotorSpin);
                local.x = part.rotorHub.x + ox * cos - oz * sin;
                local.z = part.rotorHub.z + ox * sin + oz * cos;
            }
            rot.transform(local);
            float vx = lin.x + ang.y * local.z - ang.z * local.y;
            float vy = lin.y + ang.z * local.x - ang.x * local.z;
            float vz = lin.z + ang.x * local.y - ang.y * local.x;
            part.rwx = p.x + local.x + vx * look;
            part.rwy = p.y + local.y + vy * look;
            part.rwz = p.z + local.z + vz * look;
            part.rvx = vx; part.rvy = vy; part.rvz = vz;
        }
    }

    private void parallelForParts(PhysicsBodyImpl b, int stride) {
        computeRenderSetup(b, stride);
        int n = b.parts.size();
        int chunk = Math.max(bigBodyChunk, (n + workerCount() - 1) / workerCount());
        if (workerPool == null || chunk >= n) {
            computeRenderRange(b, 0, n);
            return;
        }
        List<java.util.concurrent.Callable<Void>> tasks = new ArrayList<>();
        for (int start = 0; start < n; start += chunk) {
            final int from = start, to = Math.min(n, start + chunk);
            tasks.add(() -> {
                computeRenderRange(b, from, to);
                lastTickWork.merge(Thread.currentThread().getName(), to - from, Integer::sum);
                return null;
            });
        }
        try {
            for (java.util.concurrent.Future<Void> f : workerPool.invokeAll(tasks)) f.get();
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            plugin.getLogger().warning("Big-body parallel pass failed: " + ex);
        }
    }

    private void extrapolateRender(PhysicsBodyImpl b) {
        for (RenderPart part : b.parts) {
            if (part.isRotor) part.rotorSpin += b.rotorSpinStep;
            part.rwx += part.rvx * TIME_STEP;
            part.rwy += part.rvy * TIME_STEP;
            part.rwz += part.rvz * TIME_STEP;
        }
        if (b.rLin != null) { b.rcx += b.rLin.x * TIME_STEP; b.rcy += b.rLin.y * TIME_STEP; b.rcz += b.rLin.z * TIME_STEP; }
        b.rRotChanged = false;
        b.rDur = 1;
    }

    private void pushRender(PhysicsBodyImpl b) {
        int dur = b.rDur;
        Location at = new Location(b.world, 0, 0, 0);
        for (RenderPart part : b.parts) {
            part.display.setTeleportDuration(dur);
            at.set(part.rwx, part.rwy, part.rwz);
            part.display.teleport(at);

            if (b.rRotChanged && b.rTranslation != null) {
                Transformation transformation = new Transformation(
                        b.rTranslation, b.rRot,
                        b.scale == null ? new org.joml.Vector3f(1f, 1f, 1f) : new org.joml.Vector3f(b.scale),
                        new org.joml.Quaternionf());
                part.display.setInterpolationDuration(dur);
                part.display.setInterpolationDelay(0);
                part.display.setTransformation(transformation);
            }

            if (weightMap && part.savedBlock == null) colorByWeight(part);

            if (part.collider != null && !part.collider.isDead()) {
                at.set(part.rwx, part.rwy - HALF, part.rwz);
                part.collider.teleport(at);
            }
            if (part.interaction != null && !part.interaction.isDead()) {
                at.set(part.rwx, part.rwy - HALF, part.rwz);
                part.interaction.teleport(at);
            }
        }
        for (Skull k : b.skulls) {
            if (k.display().isDead()) continue;
            RenderPart part = b.parts.get(0);
            k.display().setTeleportDuration(dur);
            at.set(part.rwx, part.rwy, part.rwz);
            k.display().teleport(at);
            if (b.rRotChanged) {
                k.display().setInterpolationDuration(dur);
                k.display().setInterpolationDelay(0);

                org.joml.Vector3f t = new org.joml.Vector3f(k.offset()).add(0f, SKULL_LIFT * k.scale().y, 0f);
                k.display().setTransformation(new Transformation(b.rRot.transform(t), b.rRot,
                        new org.joml.Vector3f(k.scale()), new org.joml.Quaternionf().rotateY((float) Math.PI)));
            }
        }
    }

    private void syncWalkColliders(PhysicsBodyImpl b) {
        if (playerWalk && b.scale == null) {
            boolean created = false;
            Vector3f p = null;
            for (RenderPart part : b.parts) {
                if (isSeatBlock(part.block.getMaterial())) {
                    if (part.collider != null) {
                        if (!part.collider.isDead()) part.collider.remove();
                        part.collider = null;
                    }
                    continue;
                }
                if (part.collider == null || part.collider.isDead()) {
                    if (p == null) p = b.rigid.location(null);
                    part.collider = spawnCollider(b.world, p.x, p.y, p.z);
                    created = true;
                }
            }
            if (created) applyRender(b);
        } else {
            removeColliders(b);
        }
    }

    private static boolean isInteractable(Material m) {
        return m == Material.LEVER || isOpenable(m) || m.name().endsWith("_BUTTON");
    }

    private static boolean isOpenable(Material m) {
        String n = m.name();
        return n.endsWith("_DOOR") || n.endsWith("_TRAPDOOR") || n.endsWith("_FENCE_GATE");
    }

    private static boolean isSwitchable(Material m) {
        return m == Material.OBSERVER || m == Material.BEACON || m == Material.PISTON
                || m == Material.STICKY_PISTON || m == Material.REDSTONE_BLOCK
                || isAnchorBlock(m) || m == Material.HOPPER || m == Material.TARGET
                || m == Material.ANVIL || m == Material.CHIPPED_ANVIL
                || m == Material.DAMAGED_ANVIL;
    }

    private static boolean isSeatBlock(Material m) {
        return m == Material.DAYLIGHT_DETECTOR || m == Material.LODESTONE;
    }

    private static boolean isRideSeat(RenderPart part) {
        return part.manualSeat || part.block.getMaterial() == Material.DAYLIGHT_DETECTOR;
    }

    public boolean toggleManualSeat(PhysicsBodyImpl b, int index) {
        if (b == null || b.removed || index < 0 || index >= b.parts.size()) return false;
        RenderPart part = b.parts.get(index);
        part.manualSeat = !part.manualSeat;
        return part.manualSeat;
    }

    private void removeColliders(PhysicsBodyImpl b) {
        for (RenderPart part : b.parts) {
            if (part.collider != null) {
                if (!part.collider.isDead()) part.collider.remove();
                part.collider = null;
            }
        }
    }

    private Shulker spawnCollider(World world, float x, float y, float z) {
        Location at = new Location(world, x, y, z);
        return world.spawn(at, Shulker.class, s -> {
            s.setAI(false);
            s.setAware(false);
            s.setSilent(true);
            s.setInvisible(true);
            s.setInvulnerable(true);
            s.setGravity(false);
            s.setPersistent(false);
            s.setRemoveWhenFarAway(false);

            s.getPersistentDataContainer().set(
                    colliderKey, org.bukkit.persistence.PersistentDataType.BYTE, (byte) 1);
        });
    }

    private void syncSeatInteractions(PhysicsBodyImpl b) {
        Vector3f p = null;
        org.joml.Quaternionf rot = null;
        for (RenderPart part : b.parts) {
            boolean seatable = isSeatBlock(part.block.getMaterial()) || part.manualSeat
                    || (interactEnabled && isInteractable(part.block.getMaterial()));
            boolean has = part.interaction != null && !part.interaction.isDead();
            if (seatable && !has) {
                if (rot == null) {
                    p = b.rigid.location(null);
                    Quaternion q = b.rigid.rotation(null);
                    rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
                }
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                part.interaction = spawnInteraction(b.world, p.x + wo.x, p.y + wo.y - HALF, p.z + wo.z);
            } else if (!seatable && part.interaction != null) {
                if (!part.interaction.isDead()) part.interaction.remove();
                part.interaction = null;
            }
        }
    }

    private Interaction spawnInteraction(World world, double x, double y, double z) {
        return world.spawn(new Location(world, x, y, z), Interaction.class, e -> {
            e.setInteractionWidth(1.0f);
            e.setInteractionHeight(1.0f);
            e.setResponsive(true);
            e.setPersistent(false);
        });
    }

    private void syncPlayerColliders() {
        if (!playerPush) {
            clearPlayerColliders();
            return;
        }

        Set<World> worldsWithBodies = new HashSet<>();
        for (PhysicsBodyImpl b : bodies.values()) worldsWithBodies.add(b.world);

        Set<UUID> live = new HashSet<>();
        for (Player pl : Bukkit.getOnlinePlayers()) {
            if (!worldsWithBodies.contains(pl.getWorld())) continue;
            UUID pid = pl.getUniqueId();
            live.add(pid);

            Phys.Body kin = playerColliders.get(pid);
            if (kin == null) {
                kin = phys.body(phys.box(PLAYER_HALF_W, PLAYER_HALF_H, PLAYER_HALF_W), 0f);
                kin.kinematic(true);
                kin.friction(config.getFriction());
                space.add(kin);
                playerColliders.put(pid, kin);
            }
            Location l = pl.getLocation();
            kin.setLocation(new Vector3f(
                    (float) l.getX(), (float) l.getY() + PLAYER_HALF_H, (float) l.getZ()));
        }

        Iterator<Map.Entry<UUID, Phys.Body>> it = playerColliders.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Phys.Body> e = it.next();
            if (!live.contains(e.getKey())) {
                space.remove(e.getValue());
                it.remove();
            }
        }
    }

    private void clearPlayerColliders() {
        if (playerColliders.isEmpty()) return;
        for (Phys.Body kin : playerColliders.values()) space.remove(kin);
        playerColliders.clear();
    }

    private void applyGrabs() {
        if (grabbed.isEmpty()) return;
        Iterator<Map.Entry<UUID, UUID>> it = grabbed.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, UUID> e = it.next();
            Player pl = Bukkit.getPlayer(e.getKey());
            PhysicsBodyImpl b = bodies.get(e.getValue());
            if (pl == null || !pl.isOnline() || b == null || b.removed) {
                if (b != null && !b.removed) setGlow(b, false);
                grabDistance.remove(e.getKey());
                it.remove();
                continue;
            }

            Location eye = pl.getEyeLocation();
            Vector dir = eye.getDirection();
            float dist = grabDistance.getOrDefault(e.getKey(), grabDefaultDistance);
            double tx = eye.getX() + dir.getX() * dist;
            double ty = eye.getY() + dir.getY() * dist;
            double tz = eye.getZ() + dir.getZ() * dist;

            Vector3f p = b.rigid.location(null);
            Vector3f v = new Vector3f(
                    (float) (tx - p.x) * HOLD_RESPONSE,
                    (float) (ty - p.y) * HOLD_RESPONSE,
                    (float) (tz - p.z) * HOLD_RESPONSE);
            float len = v.length();
            if (len > grabMaxSpeed) v.multLocal(grabMaxSpeed / len);
            b.rigid.setLinear(v);
            if (b.ragdoll != null) {
                float k = Math.min(0.4f, v.length() * 0.02f);
                for (PhysicsBodyImpl q : b.ragdoll) {
                    if (q == b || q.removed) continue;
                    Vector3f qv = q.rigid.linear(null);
                    q.rigid.setLinear(qv.addLocal(v.subtract(qv).multLocal(k)));
                }
            }
            b.rigid.setAngular(new Vector3f(0f, 0f, 0f));
            b.rigid.activate();
            if (headLook && b.ragdoll != null && !b.ragdoll[1].removed) lookAlong(b.ragdoll[1], eye);
        }
    }

    private static final float LOOK_MAX_SPIN = 20f;

    private void lookAlong(PhysicsBodyImpl head, Location eye) {
        steer(head, new org.joml.Quaternionf()
                .rotateY((float) Math.toRadians(-eye.getYaw()))
                .rotateX((float) Math.toRadians(eye.getPitch())), headLookResponse, LOOK_MAX_SPIN);
    }

    private static void steer(PhysicsBodyImpl b, org.joml.Quaternionf target, float response, float max) {
        response = Math.min(response, 0.9f / TIME_STEP);
        Quaternion q = b.rigid.rotation(null);
        org.joml.Quaternionf err = target.mul(new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).conjugate());
        if (err.w < 0) err.set(-err.x, -err.y, -err.z, -err.w);
        float angle = 2f * (float) Math.acos(Math.min(1f, err.w));
        float sin = (float) Math.sqrt(Math.max(0f, 1f - err.w * err.w));
        Vector3f w = sin < 1e-4f ? new Vector3f() : new Vector3f(err.x / sin, err.y / sin, err.z / sin).multLocal(angle * response);
        float len = w.length();
        if (len > max) w.multLocal(max / len);
        b.rigid.setAngular(w);
        b.rigid.activate();
    }

    private void applyBuoyancy() {
        float density = config.getWaterDensity();
        if (density <= 0f) return;
        Vector3f g = space.gravity(null);

        for (PhysicsBodyImpl b : bodies.values()) {
            if (frozen.contains(b.id) || grabbed.containsValue(b.id)) continue;

            if (!b.rigid.active()) continue;

            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot =
                    new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());

            double subTotal = 0;
            boolean any = false;
            for (RenderPart part : b.parts) {
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                double f = submergedFraction(b.world, p.x + wo.x, p.y + wo.y, p.z + wo.z);
                if (f <= 0) continue;
                any = true;
                subTotal += f;
                float k = (float) (-density * part.volume * f * TIME_STEP);
                b.rigid.impulse(new Vector3f(g.x * k, g.y * k, g.z * k),
                        new Vector3f((float) wo.x, (float) wo.y, (float) wo.z));
            }

            if (config.isAirPockets() && !b.airPockets.isEmpty()) {
                for (org.joml.Vector3f pocket : b.airPockets) {
                    org.joml.Vector3f wo = rot.transform(
                            new org.joml.Vector3f(pocket.x, pocket.y, pocket.z));
                    double f = submergedFraction(b.world, p.x + wo.x, p.y + wo.y, p.z + wo.z);
                    if (f <= 0) continue;
                    any = true;
                    subTotal += f;
                    float k = (float) (-density * f * TIME_STEP);
                    b.rigid.impulse(new Vector3f(g.x * k, g.y * k, g.z * k),
                            new Vector3f((float) wo.x, (float) wo.y, (float) wo.z));
                }
            }

            if (any) {
                double frac = Math.min(1.0, subTotal / b.parts.size());
                float lk = (float) (1.0 - WATER_LINEAR_DRAG * frac);
                float ak = (float) (1.0 - WATER_ANGULAR_DRAG * frac);
                Vector3f lv = b.rigid.linear(null);
                Vector3f av = b.rigid.angular(null);
                b.rigid.setLinear(new Vector3f(lv.x * lk, lv.y * lk, lv.z * lk));
                b.rigid.setAngular(new Vector3f(av.x * ak, av.y * ak, av.z * ak));

                float surface = (float) Math.max(0.0, 4.0 * frac * (1.0 - frac));
                if (surface > 0.01f) {
                    float mass = b.rigid.mass();
                    double t = ticks * TIME_STEP;
                    float phase = (b.id.hashCode() & 1023) / 1023f * 6.2831853f;
                    float bob = (float) Math.sin(t * WATER_BOB_FREQ + phase);
                    b.rigid.centralImpulse(
                            new Vector3f(0f, waterBob * mass * surface * bob * TIME_STEP, 0f));
                    float rx = (float) Math.sin(t * WATER_ROCK_FREQ + phase);
                    float rz = (float) Math.cos(t * WATER_ROCK_FREQ * 0.85f + phase * 1.3f);
                    float tq = WATER_ROCK * mass * surface * TIME_STEP;
                    b.rigid.torqueImpulse(new Vector3f(rx * tq, 0f, rz * tq));

                    if (waterParticles && waterParticleAmount > 0
                            && ticks % waterParticleInterval == 0) {
                        float speed = (float) Math.sqrt(lv.x * lv.x + lv.z * lv.z);
                        if (speed > WATER_PARTICLE_MIN_SPEED) {
                            float sf = Math.min(1f,
                                    (speed - WATER_PARTICLE_MIN_SPEED) / WATER_PARTICLE_SPEED_RANGE);
                            int count = Math.round(waterParticleAmount * sf);
                            if (count > 0) {
                                double spread = 0.3 + 0.15 * Math.sqrt(b.parts.size());
                                b.world.spawnParticle(waterParticleType, p.x, p.y + 0.25, p.z,
                                        count, spread, 0.1, spread, waterParticleSpeed);
                            }
                        }
                    }
                }
                b.rigid.activate();
            }
        }
    }

    private double submergedFraction(World world, double cx, double cy, double cz) {
        int bx = (int) Math.floor(cx), bz = (int) Math.floor(cz);
        int inside = 0;
        for (int i = 0; i < BUOY_SAMPLES; i++) {
            double sy = cy - HALF + (i + 0.5) / BUOY_SAMPLES;
            if (isWater(world, bx, (int) Math.floor(sy), bz)) inside++;
        }
        return (double) inside / BUOY_SAMPLES;
    }

    private boolean isWater(World world, int x, int y, int z) {
        long key = blockKey(x, y, z);
        if (waterSeen.contains(key)) return waterYes.contains(key);
        if (!chunkReady(world, x, z)) return false;
        Material m = world.getBlockAt(x, y, z).getType();
        boolean wet = m == Material.WATER;
        if (!wet && !m.isAir() && m.isBlock()) {
            wet = world.getBlockAt(x, y, z).getBlockData()
                    instanceof org.bukkit.block.data.Waterlogged w && w.isWaterlogged();
        }
        waterSeen.add(key);
        if (wet) waterYes.add(key);
        return wet;
    }

    private void applyLift() {
        float force = config.getLiftForce();
        if (force <= 0f) return;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (frozen.contains(b.id) || grabbed.containsValue(b.id)) continue;

            if (!b.rigid.active() || !feats(b).lift) continue;
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot =
                    new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            for (RenderPart part : b.parts) {
                if (!materials.isLift(part.block.getMaterial())) continue;
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                b.rigid.impulse(new Vector3f(0f, force * TIME_STEP, 0f),
                        new Vector3f((float) wo.x, (float) wo.y, (float) wo.z));
            }
            b.rigid.activate();
        }
    }

    private void applyFunctionalBlocks() {
        Vector3f g = space.gravity(null);
        for (PhysicsBodyImpl b : bodies.values()) {
            if (frozen.contains(b.id)) continue;

            if (!b.rigid.active()) continue;
            if (!feats(b).module) { b.powerBoost = 1f; b.gyroBoost = 1f; continue; }

            int cores = 0, gyros = 0;
            boolean hasBeacon = false, anchored = false, braking = false, anyModule = false;
            for (RenderPart part : b.parts) {
                if (!part.enabled) continue;
                Material m = part.block.getMaterial();
                if (m == Material.REDSTONE_BLOCK) { cores++; anyModule = true; }
                else if (m == Material.TARGET) { gyros++; anyModule = true; }
                else if (isAnchorBlock(m)) { anchored = true; anyModule = true; }
                else if (m == Material.HOPPER) { braking = true; anyModule = true; }
                else if (m == Material.ANVIL || m == Material.CHIPPED_ANVIL
                        || m == Material.DAMAGED_ANVIL) { anyModule = true; }
                else if (m == Material.BEACON || m == Material.OBSERVER) anyModule = true;
            }
            b.powerBoost = (float) (1.0 + cores * coreBoost);

            org.joml.Quaternionf rot = null;
            if (anyModule) {
                Quaternion q = b.rigid.rotation(null);
                rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            }

            for (RenderPart part : b.parts) {
                Material m = part.block.getMaterial();
                boolean observer = m == Material.OBSERVER
                        && part.block instanceof org.bukkit.block.data.Directional;
                boolean ballast = m == Material.ANVIL || m == Material.CHIPPED_ANVIL
                        || m == Material.DAMAGED_ANVIL;
                if (!observer && !ballast && m != Material.BEACON) continue;
                if (!part.enabled) continue;

                if (observer) {
                    org.bukkit.block.BlockFace face = ((org.bukkit.block.data.Directional) part.block).getFacing();
                    org.joml.Vector3f dir = rot.transform(
                            new org.joml.Vector3f(face.getModX(), face.getModY(), face.getModZ()));
                    org.joml.Vector3f wo = rot.transform(
                            new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                    float j = observerThrust * b.powerBoost * TIME_STEP;
                    b.rigid.impulse(new Vector3f(dir.x * j, dir.y * j, dir.z * j),
                            new Vector3f(wo.x, wo.y, wo.z));
                    b.rigid.activate();
                } else if (ballast) {
                    org.joml.Vector3f wo = rot.transform(
                            new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                    float j = (float) (ballastForce * TIME_STEP);
                    b.rigid.impulse(new Vector3f(0f, -j, 0f),
                            new Vector3f(wo.x, wo.y, wo.z));
                    b.rigid.activate();
                } else {
                    hasBeacon = true;
                    if (hoverParticles && hoverParticleCount > 0
                            && ticks % hoverParticleInterval == 0) {
                        emitHoverRing(b, part, rot);
                    }
                }
            }

            if (hasBeacon) { b.levelSeeking = true; applyHover(b, g); }

            if (gyros > 0) {
                b.levelSeeking = true;
                b.gyroBoost = (float) (1.0 + gyros * gyroStrength);
                Vector3f av = b.rigid.angular(null);
                float d = (float) Math.max(0.0, 1.0 - gyroDamping * gyros);
                b.rigid.setAngular(new Vector3f(av.x * d, av.y, av.z * d));
            } else {
                b.gyroBoost = 1f;
            }

            if (anchored || braking) {
                double keep = anchored ? anchorDamping : brakeDamping;
                Vector3f lv = b.rigid.linear(null);
                b.rigid.setLinear(new Vector3f(
                        (float) (lv.x * keep),
                        (float) (anchored ? lv.y * keep : lv.y),
                        (float) (lv.z * keep)));
                if (anchored) {
                    Vector3f av = b.rigid.angular(null);
                    b.rigid.setAngular(new Vector3f(
                            (float) (av.x * keep), (float) (av.y * keep), (float) (av.z * keep)));
                }
            }
        }
    }

    private void applyRotors() {
        if (!rotorEnabled) return;
        Vector3f g = space.gravity(null);
        float gMag = g.length();
        if (gMag < 1e-4f) return;

        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed || frozen.contains(b.id)) continue;

            b.hasRotor = false;

            Feats feats = feats(b);
            if (feats.masts.length == 0) continue;

            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            Vector3f lv = b.rigid.linear(null);
            float mass = b.rigid.mass();

            for (int mi = 0; mi < feats.masts.length; mi++) {
                RenderPart mast = b.parts.get(feats.masts[mi]);
                int blades = feats.mastBlades[mi];
                if (blades == 0) continue;
                b.levelSeeking = true;

                boolean powered = mast.enabled;
                b.hasRotor = true;

                Player pilot = null;
                if (rotorLookControl) {
                    for (Map.Entry<UUID, UUID> e : drivers.entrySet()) {
                        if (e.getValue().equals(b.id)) { pilot = Bukkit.getPlayer(e.getKey()); break; }
                    }
                }
                double collective = 1.0;
                if (pilot != null) {
                    double pitch = Math.max(-1.0, Math.min(1.0, -pilot.getLocation().getPitch() / 90.0));
                    collective = Math.max(0.0, 1.0 + pitch * rotorPitchLift);
                }

                double throttle = powered ? collective : 0.0;
                double flown = Math.sqrt(lv.x * lv.x + lv.y * lv.y + lv.z * lv.z);
                double revs = rotorSpinIdle
                        + (1.0 - rotorSpinIdle) * Math.min(1.0, flown / Math.max(0.1, rotorSpinSpeedRef));
                b.rotorSpinStep = Math.min(ROTOR_MAX_STEP,
                        rotorSpinRate * revs * Math.min(1.5, throttle) * TIME_STEP);
                for (RenderPart blade : b.parts) {
                    if (blade.isRotor) blade.rotorSpin += b.rotorSpinStep;
                }
                if (!powered) continue;

                org.joml.Vector3f dir = rot.transform(new org.joml.Vector3f(0, 1, 0));
                double leanX = 0, leanZ = 0;
                if (pilot != null) {
                    org.bukkit.util.Vector look = pilot.getEyeLocation().getDirection();
                    double lh = Math.sqrt(look.getX() * look.getX() + look.getZ() * look.getZ());
                    if (lh > 1e-3) {
                        leanX = look.getX() / lh * rotorLookTilt;
                        leanZ = look.getZ() / lh * rotorLookTilt;
                    }
                } else {
                    double planar = Math.sqrt(lv.x * lv.x + lv.z * lv.z);
                    if (planar > 0.05) {
                        double lean = rotorTilt * Math.min(1.0, planar / rotorTiltSpeed);
                        leanX = lv.x / planar * lean;
                        leanZ = lv.z / planar * lean;
                    }
                }
                dir.x += (float) leanX;
                dir.z += (float) leanZ;
                if (dir.lengthSquared() < 1e-6f) continue;
                dir.normalize();

                double lift = blades * rotorLiftPerBlade * b.powerBoost * collective
                        * mass * gMag / Math.max(1, b.parts.size());
                float j = (float) (lift * TIME_STEP);
                org.joml.Vector3f wo = rot.transform(new org.joml.Vector3f(
                        mast.offset.x, mast.offset.y, mast.offset.z));
                b.rigid.impulse(new Vector3f(dir.x * j, dir.y * j, dir.z * j),
                        new Vector3f(wo.x, wo.y, wo.z));

                if (rotorLeanTorque > 0 && (leanX != 0 || leanZ != 0)) {
                    float t = (float) (rotorLeanTorque * mass * TIME_STEP);
                    b.rigid.torqueImpulse(new Vector3f(
                            (float) (leanZ * t), 0f, (float) (-leanX * t)));
                }
                b.rigid.activate();
            }

            Vector3f v = b.rigid.linear(null);
            if (v.y > rotorMaxRise) {
                b.rigid.setLinear(new Vector3f(v.x, (float) rotorMaxRise, v.z));
            }
        }
    }

    private void applySelfRight() {
        if (!selfRightEnabled) return;
        for (PhysicsBodyImpl b : bodies.values()) {
            boolean wants = b.levelSeeking || selfRightAll;
            b.levelSeeking = false;
            if (!wants || b.removed || frozen.contains(b.id) || !b.rigid.active()) continue;
            if (drivers.containsValue(b.id)) continue;

            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            org.joml.Vector3f up = rot.transform(new org.joml.Vector3f(0, 1, 0));
            if (up.y > 0.9995f) continue;

            Vector3f av = b.rigid.angular(null);
            float strength = selfRightStrength * b.gyroBoost;
            float rx = av.x * selfRightDamping + strength * (-up.z);
            float rz = av.z * selfRightDamping + strength * (up.x);
            b.rigid.setAngular(new Vector3f(rx, av.y, rz));
            b.rigid.activate();
        }
    }

    private void applySurfaceEffects() {
        if (!surfaceEffects) return;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed || frozen.contains(b.id) || !b.rigid.active()) continue;
            Vector3f p = b.rigid.location(null);
            if (!chunkReady(b.world, p.x, p.z)) continue;
            Material under = b.world.getBlockAt(
                    (int) Math.floor(p.x),
                    (int) Math.floor(p.y - SURFACE_PROBE),
                    (int) Math.floor(p.z)).getType();

            Float fr = materials.frictionOverride(under);
            Float rr = materials.restitutionOverride(under);
            if (fr != null || rr != null) {
                if (!b.surfaceApplied) {
                    b.baseFriction = b.rigid.friction();
                    b.baseRestitution = b.rigid.restitution();
                    b.surfaceApplied = true;
                }
                if (fr != null) b.rigid.friction(fr);
                if (rr != null) b.rigid.restitution(rr);
            } else if (b.surfaceApplied) {
                b.rigid.friction(b.baseFriction);
                b.rigid.restitution(b.baseRestitution);
                b.surfaceApplied = false;
            }
        }
    }

    private static boolean isAnchorBlock(Material m) {
        String n = m.name();
        return n.equals("CHAIN") || n.endsWith("_CHAIN");
    }

    private static boolean isMast(RenderPart part) {
        Material m = part.block.getMaterial();
        if (m != Material.PISTON && m != Material.STICKY_PISTON) return false;
        return part.block instanceof org.bukkit.block.data.Directional d
                && d.getFacing() == org.bukkit.block.BlockFace.UP;
    }

    private void emitHoverRing(PhysicsBodyImpl b, RenderPart part, org.joml.Quaternionf rot) {
        Vector3f p = b.rigid.location(null);
        org.joml.Vector3f wo = rot.transform(
                new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
        double cx = p.x + wo.x, cy = p.y + wo.y, cz = p.z + wo.z;
        double spin = (ticks % 40) / 40.0 * Math.PI * 2.0;
        for (int i = 0; i < hoverParticleCount; i++) {
            double a = spin + (2 * Math.PI * i) / hoverParticleCount;
            org.joml.Vector3f off = rot.transform(new org.joml.Vector3f(
                    (float) (Math.cos(a) * hoverParticleRadius),
                    (float) -hoverParticleDrop,
                    (float) (Math.sin(a) * hoverParticleRadius)));
            b.world.spawnParticle(hoverParticleType, cx + off.x, cy + off.y, cz + off.z,
                    1, 0.0, 0.0, 0.0, hoverParticleSpeed);
        }
    }

    private void applyHover(PhysicsBodyImpl b, Vector3f g) {
        Vector3f p = b.rigid.location(null);
        double groundY = groundBelow(b.world, p.x, p.y, p.z, hoverScan);
        if (Double.isNaN(groundY)) return;

        double height = p.y - groundY;
        Vector3f lv = b.rigid.linear(null);

        double accel = (hoverHeight - height) * hoverStrength - lv.y * hoverDamping;
        accel = Math.max(-hoverMaxAccel, Math.min(hoverMaxAccel, accel));

        float mm = b.rigid.mass();
        float dt = TIME_STEP;

        b.rigid.centralImpulse(new Vector3f(
                -g.x * mm * dt,
                (float) ((-g.y + accel) * mm * dt),
                -g.z * mm * dt));
        b.rigid.activate();
    }

    private double groundBelow(World world, double x, double y, double z, double maxDrop) {
        if (!chunkReady(world, x, z)) return Double.NaN;
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(y);
        int bottom = Math.max(world.getMinHeight(), (int) Math.floor(y - maxDrop));
        for (int by = top; by >= bottom; by--) {
            Material m = world.getBlockAt(bx, by, bz).getType();
            if (m.isSolid() || (hoverOverLiquids && (m == Material.WATER || m == Material.LAVA))) {
                return by + 1.0;
            }
        }
        return Double.NaN;
    }

    private void applyAerodynamics() {
        Vector3f g = space.gravity(null);
        float gMag = g.length();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (frozen.contains(b.id)) continue;

            if (!b.rigid.active()) continue;
            Vector3f lin = b.rigid.linear(null);
            double hspeed = Math.sqrt(lin.x * lin.x + lin.z * lin.z);
            if (hspeed < aeroMinSpeed) continue;

            Feats f = feats(b);
            int wings = f.slabCount;
            if (wings == 0) continue;

            float perWing = (float) (aeroLift * hspeed * TIME_STEP);
            float desired = perWing * wings;
            float maxTotal = gMag * b.rigid.mass() * TIME_STEP;
            if (lin.y > 0f) maxTotal *= Math.max(0f, 1f - lin.y / AERO_SETTLE_SPEED);
            if (desired > maxTotal) perWing *= maxTotal / desired;

            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            for (int i : f.slabs) {
                RenderPart part = b.parts.get(i);
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                b.rigid.impulse(new Vector3f(0f, perWing, 0f), new Vector3f(wo.x, wo.y, wo.z));
            }
            b.rigid.activate();
        }
    }

    // superset by design, it ignores part.enabled so the per part checks still run
    private Feats feats(PhysicsBodyImpl b) {
        if (b.feats != null && !b.featsStale) return b.feats;
        Feats f = new Feats();
        int burners = 0, wool = 0, other = 0;
        float far = 0f;
        java.util.List<Integer> slabs = new ArrayList<>();
        java.util.List<Integer> burnerParts = new ArrayList<>();
        java.util.List<Integer> masts = new ArrayList<>();
        int n = b.parts.size();
        for (int i = 0; i < n; i++) {
            RenderPart part = b.parts.get(i);
            part.isRotor = false;
            part.rotorHub = null;
            Material m = part.block.getMaterial();
            String name = m.name();
            if (materials.isLift(m)) f.lift = true;
            if (name.endsWith("_SLAB")) slabs.add(i);
            if (balloonBurners.contains(m)) { burners++; burnerParts.add(i); }
            else if (isWool(m)) wool++;
            else other++;
            if (m == Material.REDSTONE_BLOCK || m == Material.TARGET || m == Material.HOPPER
                    || m == Material.BEACON || m == Material.OBSERVER || isAnchorBlock(m)
                    || m == Material.ANVIL || m == Material.CHIPPED_ANVIL
                    || m == Material.DAMAGED_ANVIL) f.module = true;
            if (isMast(part)) masts.add(i);
            far = Math.max(far, part.offset.lengthSquared());
        }
        f.slabCount = slabs.size();
        f.burnerCount = burners;
        f.balloon = !balloonBurners.isEmpty() && burners >= 1 && wool >= 4 && wool >= other;
        f.radius = (float) Math.sqrt(far) + 0.87f;
        f.slabs = toArray(slabs);
        f.burners = toArray(burnerParts);
        f.masts = toArray(masts);
        f.mastBlades = new int[f.masts.length];
        for (int mi = 0; mi < f.masts.length; mi++) {
            RenderPart mast = b.parts.get(f.masts[mi]);
            int mx = Math.round(mast.offset.x), my = Math.round(mast.offset.y), mz = Math.round(mast.offset.z);
            int blades = 0;
            for (RenderPart blade : b.parts) {
                if (!blade.block.getMaterial().name().endsWith("_SLAB")) continue;
                int dy = Math.round(blade.offset.y) - my;
                if (dy < 1 || dy > rotorHeight) continue;
                if (Math.abs(Math.round(blade.offset.x) - mx) > rotorRadius) continue;
                if (Math.abs(Math.round(blade.offset.z) - mz) > rotorRadius) continue;
                blade.isRotor = true;
                blade.rotorHub = new org.joml.Vector3f(mast.offset.x, blade.offset.y, mast.offset.z);
                blades++;
                if (blades >= rotorMaxBlades) break;
            }
            f.mastBlades[mi] = blades;
        }
        b.feats = f;
        b.featsStale = false;
        return f;
    }

    private static int[] toArray(java.util.List<Integer> from) {
        if (from.isEmpty()) return NO_PARTS;
        int[] out = new int[from.size()];
        for (int i = 0; i < out.length; i++) out[i] = from.get(i);
        return out;
    }

    private void restale() {
        for (PhysicsBodyImpl b : bodies.values()) b.featsStale = true;
    }

    private boolean computeBalloon(List<RenderPart> parts) {
        if (balloonBurners.isEmpty()) return false;
        int burner = 0, wool = 0, other = 0;
        for (RenderPart part : parts) {
            Material m = part.block.getMaterial();
            if (balloonBurners.contains(m)) burner++;
            else if (isWool(m)) wool++;
            else other++;
        }
        return burner >= 1 && wool >= 4 && wool >= other;
    }

    private static boolean isWool(Material m) {
        return m.name().endsWith("_WOOL");
    }

    private void applyBalloons() {
        Vector3f g = space.gravity(null);
        float gMag = g.length();
        if (gMag < 1e-4f) return;

        anyBalloon = false;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed) continue;

            if (!b.rigid.active() && !b.isBalloon) continue;

            Feats f = feats(b);
            int burners = f.burnerCount;
            b.isBalloon = f.balloon;
            b.balloonBurnerCount = burners;
            if (!b.isBalloon) { b.balloonFill = 0f; continue; }
            anyBalloon = true;
            b.levelSeeking = true;

            int blocks = b.parts.size();

            float fill = (float) Math.min(1.0, (burners * (double) balloonBlocksPerBurner) / blocks);
            b.balloonFill = fill;

            if (frozen.contains(b.id)) continue;

            if (!b.rigid.active()) continue;

            double sizeFactor = Math.min(blocks, maxBalloonBlocks) / (double) blocks;
            float mass = b.rigid.mass();
            double lift = fill * sizeFactor * mass * gMag * balloonLift * b.liftMul;

            Vector3f pos = b.rigid.location(null);
            double room = balloonMaxHeight - pos.y;
            if (room <= 0) lift = 0;
            else if (room < BALLOON_CEILING_BAND) lift *= room / BALLOON_CEILING_BAND;

            float j = (float) (lift * TIME_STEP / gMag);
            b.rigid.centralImpulse(new Vector3f(-g.x * j, -g.y * j, -g.z * j));

            Vector3f lv = b.rigid.linear(null);
            float vy = lv.y;
            if (vy > balloonMaxRise) vy = balloonMaxRise;
            vy *= balloonDamp;
            b.rigid.setLinear(new Vector3f(lv.x, vy, lv.z));

            if (balloonWindX != 0 || balloonWindZ != 0) {
                float w = (float) (fill * mass * TIME_STEP);
                b.rigid.centralImpulse(new Vector3f(
                        (float) (balloonWindX * w), 0f, (float) (balloonWindZ * w)));
            }
            b.rigid.activate();
        }
    }

    private void showBalloonHud() {
        if (!anyBalloon) return;
        var players = plugin.getServer().getOnlinePlayers();
        if (players.isEmpty()) return;
        for (org.bukkit.entity.Player pl : players) {
            Location eye = pl.getEyeLocation();
            org.bukkit.util.Vector dir = eye.getDirection();
            PhysicsBodyImpl best = null;
            double bestT = Double.MAX_VALUE;
            for (PhysicsBodyImpl b : bodies.values()) {
                if (!b.isBalloon || b.world != eye.getWorld()) continue;
                Vector3f p = b.rigid.location(null);
                Quaternion q = b.rigid.rotation(null);
                org.joml.Quaternionf rot =
                        new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
                for (int bi : feats(b).burners) {
                    RenderPart part = b.parts.get(bi);
                    org.joml.Vector3f wo = rot.transform(
                            new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                    double ox = p.x + wo.x - eye.getX();
                    double oy = p.y + wo.y - eye.getY();
                    double oz = p.z + wo.z - eye.getZ();
                    double t = ox * dir.getX() + oy * dir.getY() + oz * dir.getZ();
                    if (t < 0 || t > BALLOON_LOOK_RANGE || t >= bestT) continue;
                    double px = ox - t * dir.getX(), py = oy - t * dir.getY(), pz = oz - t * dir.getZ();
                    if (px * px + py * py + pz * pz <= 0.75 * 0.75) { bestT = t; best = b; }
                }
            }
            if (best != null) Format.bar(pl, balloonBar(best));
        }
    }

    private net.kyori.adventure.text.Component balloonBar(PhysicsBodyImpl b) {
        int segments = 20;
        int filled = Math.round(b.balloonFill * segments);
        int pct = Math.round(b.balloonFill * 100f);
        String fillColor = b.balloonFill >= 0.999f ? "§a" : b.balloonFill >= 0.5f ? "§e" : "§c";
        StringBuilder s = new StringBuilder("§6Balloon §7[").append(fillColor);
        for (int i = 0; i < segments; i++) {
            if (i == filled) s.append("§8");
            s.append('\u25a0');
        }
        s.append("§7] §f").append(pct).append("% §7(")
                .append(b.balloonBurnerCount).append(b.balloonBurnerCount == 1 ? " burner)" : " burners)");
        return net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer
                .legacySection().deserialize(s.toString());
    }

    private void syncBurnerGlow(PhysicsBodyImpl b) {
        int[] burners = feats(b).burners;
        if (burners.length == 0) return;

        double r2 = BURNER_GLOW_RANGE * BURNER_GLOW_RANGE;
        Vector3f p = b.rigid.location(null);
        Quaternion q = b.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        java.util.List<org.bukkit.entity.Player> players = b.world.getPlayers();

        for (int bi : burners) {
            RenderPart part = b.parts.get(bi);
            if (part.display.isDead()) continue;
            org.joml.Vector3f wo =
                    rot.transform(new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
            double wx = p.x + wo.x, wy = p.y + wo.y, wz = p.z + wo.z;

            boolean near = false;
            for (org.bukkit.entity.Player pl : players) {
                Location l = pl.getLocation();
                double dx = l.getX() - wx, dy = l.getY() - wy, dz = l.getZ() - wz;
                if (dx * dx + dy * dy + dz * dz <= r2) { near = true; break; }
            }
            if (near == part.burnerGlowing) continue;
            part.display.setGlowing(near);
            part.display.setGlowColorOverride(near ? org.bukkit.Color.fromRGB(0xFF, 0x30, 0x10) : null);
            part.burnerGlowing = near;
        }
    }

    private void applyFloat() {
        if (floating.isEmpty()) return;
        Vector3f g = space.gravity(null);
        Iterator<UUID> it = floating.iterator();
        while (it.hasNext()) {
            PhysicsBodyImpl b = bodies.get(it.next());
            if (b == null || b.removed) { it.remove(); continue; }
            if (frozen.contains(b.id)) continue;

            if (!b.rigid.active()) continue;
            float m = b.rigid.mass();
            b.rigid.centralImpulse(new Vector3f(
                    -g.x * m * TIME_STEP, -g.y * m * TIME_STEP, -g.z * m * TIME_STEP));
            Vector3f lv = b.rigid.linear(null);
            b.rigid.setLinear(new Vector3f(lv.x * 0.98f, lv.y * 0.98f, lv.z * 0.98f));
            b.rigid.activate();
        }
    }

    public boolean toggleFloat(PhysicsBodyImpl body) {
        if (body == null || body.removed) return false;
        if (floating.remove(body.id)) return false;
        floating.add(body.id);
        body.rigid.activate();
        return true;
    }

    public void setFloatAll(boolean on) {
        if (on) {
            for (PhysicsBodyImpl b : bodies.values()) { floating.add(b.id); b.rigid.activate(); }
        } else {
            floating.clear();
        }
    }

    public boolean anyFloating() { return !floating.isEmpty(); }

    public boolean isFloating(UUID id) { return floating.contains(id); }

    public boolean isFrozen(UUID id) { return frozen.contains(id); }

    public void setGlowAll(boolean on) {
        for (PhysicsBodyImpl b : bodies.values()) setGlow(b, on);
    }

    public boolean paint(PhysicsBodyImpl body, int index, BlockData block) {
        if (body == null || body.removed || index < 0 || index >= body.parts.size()) return false;
        RenderPart part = body.parts.get(index);
        part.block = block;
        body.featsStale = true;
        if (!part.display.isDead()) part.display.setBlock(block);
        return true;
    }

    public boolean isSolidMode() { return solidMode; }

    public void setSolidMode(boolean on) {
        solidMode = on;
        if (!on && !hybridMode) revertAllReal();
    }

    public boolean isHybridMode() { return hybridMode; }

    public void setHybridMode(boolean on) {
        hybridMode = on;
        if (!on && !solidMode) revertAllReal();
    }

    private void syncRealBlocks() {
        for (PhysicsBodyImpl b : bodies.values()) syncRealBlocks(b);
    }

    private void syncRealBlocks(PhysicsBodyImpl b) {
        if (b.scale != null) return;
        boolean wantReal = solidMode || (hybridMode && !b.rigid.active());

        Map<Cell, BlockData> desired = new HashMap<>();
        if (wantReal) {
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            for (RenderPart part : b.parts) {
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                int x = (int) Math.floor(p.x + wo.x);
                int y = (int) Math.floor(p.y + wo.y);
                int z = (int) Math.floor(p.z + wo.z);

                if (b.world.getBlockAt(x, y, z).getType().isAir()) {
                    desired.put(new Cell(x, y, z), part.block);
                }
            }
        }

        if (!desired.equals(b.fakeCells)) {
            List<Player> players = nearbyRealPlayers(b);
            for (Cell c : b.fakeCells.keySet()) {
                if (!desired.containsKey(c)) {
                    BlockData real = b.world.getBlockAt(c.x(), c.y(), c.z()).getBlockData();
                    Location loc = new Location(b.world, c.x(), c.y(), c.z());
                    for (Player pl : players) pl.sendBlockChange(loc, real);
                }
            }
            for (Map.Entry<Cell, BlockData> e : desired.entrySet()) {
                BlockData old = b.fakeCells.get(e.getKey());
                if (old == null || !old.equals(e.getValue())) {
                    Cell c = e.getKey();
                    Location loc = new Location(b.world, c.x(), c.y(), c.z());
                    for (Player pl : players) pl.sendBlockChange(loc, e.getValue());
                }
            }
            b.fakeCells = desired;
        }

        setDisplaysHidden(b, wantReal && !b.fakeCells.isEmpty());
    }

    private List<Player> nearbyRealPlayers(PhysicsBodyImpl b) {
        Vector3f p = b.rigid.location(null);
        List<Player> out = new ArrayList<>();
        for (Player pl : b.world.getPlayers()) {
            Location l = pl.getLocation();
            double dx = l.getX() - p.x, dy = l.getY() - p.y, dz = l.getZ() - p.z;
            if (dx * dx + dy * dy + dz * dz <= REAL_BLOCK_RANGE * REAL_BLOCK_RANGE) out.add(pl);
        }
        return out;
    }

    private void setDisplaysHidden(PhysicsBodyImpl b, boolean hidden) {
        if (b.displaysHidden == hidden) return;
        b.displaysHidden = hidden;
        BlockData air = Material.AIR.createBlockData();
        for (RenderPart part : b.parts) {
            if (part.display.isDead()) continue;
            part.display.setBlock(hidden ? air : part.block);
        }
    }

    private void revertFakes(PhysicsBodyImpl b) {
        if (b.fakeCells.isEmpty()) return;
        List<Player> players = nearbyRealPlayers(b);
        for (Cell c : b.fakeCells.keySet()) {
            BlockData real = b.world.getBlockAt(c.x(), c.y(), c.z()).getBlockData();
            Location loc = new Location(b.world, c.x(), c.y(), c.z());
            for (Player pl : players) pl.sendBlockChange(loc, real);
        }
        b.fakeCells.clear();
    }

    private void revertAllReal() {
        for (PhysicsBodyImpl b : bodies.values()) {
            revertFakes(b);
            setDisplaysHidden(b, false);
        }
    }

    private void syncLod(PhysicsBodyImpl b) {
        if (b.scale != null) return;
        if (lodSolidDistance <= 0 || solidMode || hybridMode) {
            if (!b.lodFakes.isEmpty() || !b.lodHidden.isEmpty()) revertLodAll(b);
            return;
        }
        double d2 = lodSolidDistance * lodSolidDistance;
        Vector3f p = b.rigid.location(null);
        Quaternion q = b.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());

        List<Player> here = b.world.getPlayers();

        if (!b.lodFakes.isEmpty() || !b.lodHidden.isEmpty()) {
            Set<UUID> present = new HashSet<>();
            for (Player pl : here) present.add(pl.getUniqueId());
            b.lodFakes.keySet().removeIf(id -> !present.contains(id));
            b.lodHidden.removeIf(id -> !present.contains(id));
        }

        for (Player pl : here) {
            UUID pid = pl.getUniqueId();
            Location l = pl.getLocation();
            double dx = l.getX() - p.x, dy = l.getY() - p.y, dz = l.getZ() - p.z;
            boolean far = dx * dx + dy * dy + dz * dz > d2;

            if (far) {
                Map<Cell, BlockData> desired = new HashMap<>();
                for (RenderPart part : b.parts) {
                    org.joml.Vector3f wo = rot.transform(
                            new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                    int x = (int) Math.floor(p.x + wo.x);
                    int y = (int) Math.floor(p.y + wo.y);
                    int z = (int) Math.floor(p.z + wo.z);
                    if (b.world.getBlockAt(x, y, z).getType().isAir()) {
                        desired.put(new Cell(x, y, z), part.block);
                    }
                }
                Map<Cell, BlockData> current = b.lodFakes.getOrDefault(pid, java.util.Map.of());
                if (!desired.equals(current)) {
                    for (Cell c : current.keySet()) {
                        if (!desired.containsKey(c)) {
                            BlockData real = b.world.getBlockAt(c.x(), c.y(), c.z()).getBlockData();
                            pl.sendBlockChange(new Location(b.world, c.x(), c.y(), c.z()), real);
                        }
                    }
                    for (Map.Entry<Cell, BlockData> e : desired.entrySet()) {
                        BlockData old = current.get(e.getKey());
                        if (old == null || !old.equals(e.getValue())) {
                            Cell c = e.getKey();
                            pl.sendBlockChange(new Location(b.world, c.x(), c.y(), c.z()), e.getValue());
                        }
                    }
                    if (desired.isEmpty()) b.lodFakes.remove(pid);
                    else b.lodFakes.put(pid, desired);
                }
                if (b.lodHidden.add(pid)) {
                    for (RenderPart part : b.parts) {
                        if (!part.display.isDead()) pl.hideEntity(plugin, part.display);
                    }
                }
            } else {
                Map<Cell, BlockData> current = b.lodFakes.remove(pid);
                if (current != null) {
                    for (Cell c : current.keySet()) {
                        BlockData real = b.world.getBlockAt(c.x(), c.y(), c.z()).getBlockData();
                        pl.sendBlockChange(new Location(b.world, c.x(), c.y(), c.z()), real);
                    }
                }
                if (b.lodHidden.remove(pid)) {
                    for (RenderPart part : b.parts) {
                        if (!part.display.isDead()) pl.showEntity(plugin, part.display);
                    }
                }
            }
        }
    }

    private void applyPressurePlates() {
        if (!plateEnabled || ticks % plateRefresh != 0) return;

        Map<Long, Integer> pressed = new HashMap<>();
        Map<Long, Location> where = new HashMap<>();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed) continue;
            for (RenderPart part : b.parts) {
                int bx = (int) Math.floor(part.rwx);
                int bz = (int) Math.floor(part.rwz);

                double bottom = part.rwy - HALF;

                int by = (int) Math.floor(bottom + plateTouch);
                Block blk = b.world.getBlockAt(bx, by, bz);
                if (!blk.getType().name().endsWith("_PRESSURE_PLATE")) continue;
                if (Math.abs(bottom - by) > plateTouch) continue;

                long key = blockKey(bx, by, bz);
                pressed.merge(key, 1, Integer::sum);
                where.putIfAbsent(key, blk.getLocation());
            }
        }

        for (Map.Entry<Long, Integer> e : pressed.entrySet()) {
            Block blk = where.get(e.getKey()).getBlock();
            BlockData bd = blk.getBlockData();
            boolean changed = false;
            if (bd instanceof org.bukkit.block.data.AnaloguePowerable ap) {
                int want = Math.max(1, Math.min(15, e.getValue()));
                if (ap.getPower() != want) { ap.setPower(want); changed = true; }
            } else if (bd instanceof org.bukkit.block.data.Powerable pw) {
                if (!pw.isPowered()) { pw.setPowered(true); changed = true; }
            }
            if (changed) blk.setBlockData(bd, true);
            heldPlates.put(e.getKey(), where.get(e.getKey()));
        }

        Iterator<Map.Entry<Long, Location>> it = heldPlates.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Location> e = it.next();
            if (pressed.containsKey(e.getKey())) continue;
            Block blk = e.getValue().getBlock();
            BlockData bd = blk.getBlockData();
            boolean changed = false;
            if (bd instanceof org.bukkit.block.data.AnaloguePowerable ap) {
                if (ap.getPower() != 0) { ap.setPower(0); changed = true; }
            } else if (bd instanceof org.bukkit.block.data.Powerable pw) {
                if (pw.isPowered()) { pw.setPowered(false); changed = true; }
            }
            if (changed) blk.setBlockData(bd, true);
            it.remove();
        }
    }

    private void revertLodAll(PhysicsBodyImpl b) {
        if (!b.lodFakes.isEmpty()) {
            for (Map.Entry<UUID, Map<Cell, BlockData>> e : b.lodFakes.entrySet()) {
                Player pl = Bukkit.getPlayer(e.getKey());
                if (pl == null) continue;
                for (Cell c : e.getValue().keySet()) {
                    BlockData real = b.world.getBlockAt(c.x(), c.y(), c.z()).getBlockData();
                    pl.sendBlockChange(new Location(b.world, c.x(), c.y(), c.z()), real);
                }
            }
            b.lodFakes.clear();
        }
        if (!b.lodHidden.isEmpty()) {
            for (UUID id : b.lodHidden) {
                Player pl = Bukkit.getPlayer(id);
                if (pl == null) continue;
                for (RenderPart part : b.parts) {
                    if (!part.display.isDead()) pl.showEntity(plugin, part.display);
                }
            }
            b.lodHidden.clear();
        }
    }

    private void checkBreaks() {
        if (breakForce <= 0f) return;
        List<PhysicsBodyImpl> hitB = null;
        List<Vector3f> hitDir = null;
        List<Integer> hitN = null;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.removed) continue;
            Vector3f v = b.rigid.linear(null);
            Vector3f prev = b.lastLin;
            b.lastLin = v;
            if (prev == null || b.parts.size() <= 1 || b.scale != null || frozen.contains(b.id)
                    || !b.rigid.active()) continue;

            float drop = prev.length() - v.length();
            if (drop > breakForce) {
                int n = Math.min(breakMaxParts, Math.min(b.parts.size() - 1,
                        1 + (int) ((drop - breakForce) / breakForce)));
                if (hitB == null) { hitB = new ArrayList<>(); hitDir = new ArrayList<>(); hitN = new ArrayList<>(); }
                hitB.add(b);
                hitDir.add(new Vector3f(prev));
                hitN.add(n);
            }
        }
        if (hitB != null) {
            for (int i = 0; i < hitB.size(); i++) breakLeading(hitB.get(i), hitDir.get(i), hitN.get(i));
        }
    }

    private void transferControls(List<RenderPart> oldParts, UUID oldId,
                                  PhysicsBodyImpl main, List<PhysicsBodyImpl> newBodies) {
        Map<UUID, UUID> newBodyOf = new HashMap<>();
        Map<UUID, Integer> newIndexOf = new HashMap<>();
        for (PhysicsBodyImpl nb : newBodies) {
            if (nb == null) continue;
            for (int i = 0; i < nb.parts.size(); i++) {
                UUID disp = nb.parts.get(i).display.getUniqueId();
                newBodyOf.put(disp, nb.id);
                newIndexOf.put(disp, i);
            }
        }
        UUID mainId = main != null ? main.id : null;

        for (Seat seat : seats.values()) {
            if (!oldId.equals(seat.bodyId)) continue;
            UUID disp = seat.partIndex >= 0 && seat.partIndex < oldParts.size()
                    ? oldParts.get(seat.partIndex).display.getUniqueId() : null;
            UUID target = disp != null ? newBodyOf.get(disp) : null;
            if (target != null) {
                seat.bodyId = target;
                seat.partIndex = newIndexOf.get(disp);
            } else if (mainId != null) {
                seat.bodyId = mainId;
                seat.partIndex = 0;
            }
        }

        for (Map.Entry<UUID, UUID> e : drivers.entrySet()) {
            if (!oldId.equals(e.getValue())) continue;
            Seat s = seats.get(e.getKey());
            if (s != null) e.setValue(s.bodyId);
            else if (mainId != null) e.setValue(mainId);
        }

        if (mainId != null) {
            for (Map.Entry<UUID, UUID> e : grabbed.entrySet()) {
                if (oldId.equals(e.getValue())) e.setValue(mainId);
            }
        } else {
            grabbed.values().removeIf(oldId::equals);
        }
    }

    private void breakLeading(PhysicsBodyImpl b, Vector3f dirV, int n) {
        if (b.removed || n <= 0 || b.parts.size() <= 1) return;
        org.joml.Vector3f d = new org.joml.Vector3f(dirV.x, dirV.y, dirV.z);
        if (d.lengthSquared() < 1e-6f) d.set(0, -1, 0);
        d.normalize();
        Quaternion q = b.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        int size = b.parts.size();
        Integer[] order = new Integer[size];
        float[] dot = new float[size];
        for (int i = 0; i < size; i++) {
            org.joml.Vector3f wo = rot.transform(new org.joml.Vector3f(
                    b.parts.get(i).offset.x, b.parts.get(i).offset.y, b.parts.get(i).offset.z));
            dot[i] = wo.x * d.x + wo.y * d.y + wo.z * d.z;
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, c) -> Float.compare(dot[c], dot[a]));
        List<Integer> pick = new ArrayList<>();
        for (int i = 0; i < n && i < size; i++) pick.add(order[i]);
        breakOffParts(b, pick);
    }

    private void breakOffParts(PhysicsBodyImpl body, List<Integer> indices) {
        awaitStep();
        if (body.removed || indices.isEmpty()) return;
        if (indices.size() >= body.parts.size()) { shatter(body); return; }

        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        Vector3f lin = body.rigid.linear(null);
        Vector3f ang = body.rigid.angular(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        World world = body.world;

        Set<Integer> idx = new HashSet<>(indices);
        List<RenderPart> oldParts = new ArrayList<>(body.parts);
        List<RenderPart> detached = new ArrayList<>();
        List<RenderPart> remaining = new ArrayList<>();
        for (int i = 0; i < body.parts.size(); i++) {
            (idx.contains(i) ? detached : remaining).add(body.parts.get(i));
        }

        revertLodAll(body);
        bodies.remove(body.id);
        body.removed = true;
        frozen.remove(body.id);
        frozenMass.remove(body.id);
        space.remove(body.rigid);

        PhysicsBodyImpl rebuilt = rebuildGroup(world, remaining, p, q, rot, lin, ang);
        List<PhysicsBodyImpl> made = new ArrayList<>();
        made.add(rebuilt);
        for (RenderPart part : detached) made.add(spawnDetached(world, part, p, q, rot, lin, ang));

        transferControls(oldParts, body.id, rebuilt, made);
    }

    public boolean shatter(PhysicsBodyImpl body) {
        awaitStep();
        if (body == null || body.removed || body.parts.size() <= 1) return false;
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        Vector3f lin = body.rigid.linear(null);
        Vector3f ang = body.rigid.angular(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        World world = body.world;
        List<RenderPart> parts = new ArrayList<>(body.parts);

        revertLodAll(body);
        bodies.remove(body.id);
        body.removed = true;
        frozen.remove(body.id);
        frozenMass.remove(body.id);
        space.remove(body.rigid);

        List<PhysicsBodyImpl> made = new ArrayList<>(parts.size());
        for (RenderPart part : parts) {
            made.add(spawnDetached(world, part, p, q, rot, lin, ang));
        }

        transferControls(parts, body.id, null, made);
        return true;
    }

    public static final int MASS = 0, BOUNCE = 1, FRICTION = 2, THRUST = 3, LIFT = 4, SPEED = 5;

    private static final String[] TUNING_NAMES = {"mass", "bounce", "friction", "thrust", "lift", "max speed"};

    public static int tuningKind(String name) {
        return switch (name == null ? "" : name.toLowerCase(java.util.Locale.ROOT)) {
            case "mass", "weight" -> MASS;
            case "bounce", "bouncy", "restitution" -> BOUNCE;
            case "friction" -> FRICTION;
            case "thrust", "power" -> THRUST;
            case "lift", "buoyancy" -> LIFT;
            case "speed", "maxspeed" -> SPEED;
            default -> -1;
        };
    }

    public boolean setTuning(PhysicsBodyImpl b, int kind, double raw) {
        if (b == null || b.removed) return false;
        float value = (float) raw;
        switch (kind) {
            case MASS -> b.rigid.mass(Math.max(0.05f, value));
            case BOUNCE -> b.rigid.restitution(clamp(value, 0f, 1f));
            case FRICTION -> b.rigid.friction(Math.max(0f, value));
            case THRUST -> b.thrustMul = Math.max(0f, value);
            case LIFT -> b.liftMul = Math.max(0f, value);
            case SPEED -> b.speedCap = Math.max(0f, value);
            default -> {
                return false;
            }
        }
        b.rigid.activate();
        return true;
    }

    public Double tuning(PhysicsBodyImpl b, int kind) {
        if (b == null || b.removed) return null;
        return switch (kind) {
            case MASS -> (double) b.rigid.mass();
            case BOUNCE -> (double) b.rigid.restitution();
            case FRICTION -> (double) b.rigid.friction();
            case THRUST -> (double) b.thrustMul;
            case LIFT -> (double) b.liftMul;
            case SPEED -> (double) b.speedCap;
            default -> null;
        };
    }

    public void setBodyGlow(PhysicsBodyImpl b, boolean on) {
        if (b != null && !b.removed) setGlow(b, on);
    }

    public boolean isGlowing(PhysicsBodyImpl b) {
        return b != null && !b.removed && !b.parts.isEmpty()
                && !b.parts.get(0).display.isDead() && b.parts.get(0).display.isGlowing();
    }

    public String setBodyVar(PhysicsBodyImpl b, String var, String valueStr) {
        if (b == null || b.removed) return "§cThat object is gone.";
        if (var != null && var.equalsIgnoreCase("glow")) {
            boolean on = valueStr.equalsIgnoreCase("on") || valueStr.equalsIgnoreCase("true")
                    || valueStr.equalsIgnoreCase("yes");
            setBodyGlow(b, on);
            return "§aSet §fglow§a to §f" + (on ? "on" : "off") + "§a on that object.";
        }
        int kind = tuningKind(var);
        if (kind < 0) {
            return "§cUnknown variable: §f" + var
                    + " §7(speed|thrust|mass|bounce|friction|lift|glow)";
        }
        float value;
        try {
            value = Float.parseFloat(valueStr);
        } catch (NumberFormatException e) {
            return "§cValue must be a number: §f" + valueStr;
        }
        setTuning(b, kind, value);
        return fmtSet(TUNING_NAMES[kind], tuning(b, kind).floatValue());
    }

    private static String fmtSet(String name, float value) {
        return String.format("§aSet §f%s§a to §f%.3f§a on that object.", name, value);
    }

    public boolean isCarryMode() { return carryMode; }

    public void setCarryMode(boolean on) { carryMode = on; }

    public boolean isCarryVelocity() { return carryVelocity; }

    public void setCarryVelocity(boolean on) {
        carryVelocity = on;
        if (on) carryMode = true;
    }

    private void carryRiders() {
        for (Player pl : Bukkit.getOnlinePlayers()) {
            UUID pid = pl.getUniqueId();
            if (seats.containsKey(pid)) continue;
            Location loc = pl.getLocation();
            PhysicsBodyImpl b = bodyUnderfoot(loc);
            if (b == null) { carryAssist.remove(pid); continue; }

            Vector3f p = b.rigid.location(null);
            Vector3f lin = b.rigid.linear(null);
            Vector3f ang = b.rigid.angular(null);
            Vector3f r = new Vector3f(
                    (float) (loc.getX() - p.x), (float) (loc.getY() - p.y), (float) (loc.getZ() - p.z));
            Vector3f v = lin.add(ang.cross(r));

            float len = v.length();
            if (len < 0.03f) continue;
            if (len > carryMaxSpeed) v.multLocal(carryMaxSpeed / len);

            double dx = v.x * TIME_STEP, dy = Math.max(0f, v.y) * TIME_STEP, dz = v.z * TIME_STEP;
            if (dx * dx + dy * dy + dz * dz < 1e-8) { carryAssist.remove(pid); continue; }

            Vector assist = new Vector(dx, 0.0, dz);
            if (carryVelocity && !pl.isOnGround()) assist.multiply(carryAirAssist);

            Vector prev = carryAssist.get(pid);
            Vector cur = pl.getVelocity();
            double ownX = cur.getX() - (prev == null ? 0 : prev.getX());
            double ownZ = cur.getZ() - (prev == null ? 0 : prev.getZ());
            double outY = dy > 0 ? Math.max(cur.getY(), dy) : cur.getY();

            pl.setVelocity(new Vector(ownX + assist.getX(), outY, ownZ + assist.getZ()));
            carryAssist.put(pid, assist);
        }
    }

    public record Hit(PhysicsBodyImpl body, int index, org.joml.Vector3f point) {}

    public Hit pickHit(Player pl, double maxRange) {
        Location eye = pl.getEyeLocation();
        Vector dir = eye.getDirection();
        org.joml.Vector3f origin = new org.joml.Vector3f(
                (float) eye.getX(), (float) eye.getY(), (float) eye.getZ());
        org.joml.Vector3f ray = new org.joml.Vector3f(
                (float) dir.getX(), (float) dir.getY(), (float) dir.getZ()).normalize();
        PhysicsBodyImpl bestBody = null;
        int bestIdx = -1;
        double bestT = maxRange;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(eye.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf inv =
                    new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).conjugate();
            org.joml.Vector3f lo = inv.transform(
                    new org.joml.Vector3f(origin.x - p.x, origin.y - p.y, origin.z - p.z));
            org.joml.Vector3f ld = inv.transform(new org.joml.Vector3f(ray));
            if (!nearRay(lo, ld, feats(b).radius, bestT)) continue;
            for (int i = 0; i < b.parts.size(); i++) {
                double t = rayBoxT(lo, ld, b.parts.get(i).offset, HALF);
                if (t >= 0 && t < bestT) { bestT = t; bestBody = b; bestIdx = i; }
            }
        }
        if (bestBody == null) return null;
        org.joml.Vector3f point = new org.joml.Vector3f(origin).add(ray.mul((float) bestT));
        return new Hit(bestBody, bestIdx, point);
    }

    public boolean connect(String type, UUID aId, UUID bId,
                           double ax, double ay, double az, double bx, double by, double bz,
                           Vector axisBukkit, boolean motor) {
        PhysicsBodyImpl a = bodies.get(aId);
        PhysicsBodyImpl b = bodies.get(bId);
        if (a == null || b == null || a.removed || b.removed || a == b) return false;
        if (!a.world.equals(b.world)) return false;

        Vector3f pa = localPoint(a, ax, ay, az);
        Vector3f pb = localPoint(b, bx, by, bz);
        Vector3f axis = axisBukkit == null ? new Vector3f(0, 1, 0)
                : new Vector3f((float) axisBukkit.getX(), (float) axisBukkit.getY(), (float) axisBukkit.getZ());

        Phys.Joint j = switch (type) {
            case "rope" -> phys.rope(a.rigid, b.rigid, pa, pb);
            case "hinge" -> phys.hinge(a.rigid, b.rigid, pa, pb, localDir(a, axis), localDir(b, axis),
                    motor, HINGE_MOTOR_SPEED, HINGE_MOTOR_IMPULSE);
            case "slider" -> phys.piston(a.rigid, b.rigid, pa, pb, localFrame(a, axis), localFrame(b, axis),
                    motor, PISTON_MOTOR_SPEED, PISTON_MOTOR_FORCE);
            default -> null;
        };
        if (j == null) return false;
        space.add(j);
        joints.add(j);
        a.rigid.activate();
        b.rigid.activate();
        return true;
    }

    private Vector3f localPoint(PhysicsBodyImpl b, double wx, double wy, double wz) {
        Vector3f p = b.rigid.location(null);
        org.joml.Vector3f rel = new org.joml.Vector3f(
                (float) (wx - p.x), (float) (wy - p.y), (float) (wz - p.z));
        conj(b.rigid.rotation(null)).transform(rel);
        return new Vector3f(rel.x, rel.y, rel.z);
    }

    private Vector3f localDir(PhysicsBodyImpl b, Vector3f worldDir) {
        org.joml.Vector3f d = new org.joml.Vector3f(worldDir.x, worldDir.y, worldDir.z).normalize();
        conj(b.rigid.rotation(null)).transform(d);
        return new Vector3f(d.x, d.y, d.z);
    }

    private static org.joml.Quaternionf conj(Quaternion q) {
        return new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).conjugate();
    }

    private Matrix3f localFrame(PhysicsBodyImpl b, Vector3f worldAxis) {
        Vector3f x = localDir(b, worldAxis);
        Vector3f up = Math.abs(x.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f z = x.cross(up).normalize();
        Vector3f y = z.cross(x).normalize();
        Matrix3f m = new Matrix3f();
        m.fromAxes(x, y, z);
        return m;
    }

    private static final float SKULL_LIFT = 0.25f;

    private float ragdollDensity = 2.8f;
    private float ragdollRestitution = 0.05f;
    private float ragdollFriction = -1f; // -1 falls back to the global friction
    private BlockData ragdollShirt = Material.CYAN_CONCRETE.createBlockData();
    private BlockData ragdollPants = Material.BLUE_CONCRETE.createBlockData();
    private boolean headLook = true;
    private float headLookResponse = 10f;
    private boolean limbCollision = false;
    private boolean ragdollRepair = true;
    private float ragdollSnap = 0.6f;
    private long ragdollLifetime = 0;
    private final float[] jointHead = {0.7f, 0.5f, 0.6f}; // swing, side, twist
    private final float[] jointArm = {2.6f, 1.6f, 0.6f};
    private final float[] jointLeg = {1.4f, 0.5f, 0.3f};

    public List<PhysicsBody> spawnRagdoll(org.bukkit.OfflinePlayer skinOf, Location feet, Vector velocity,
                                          SkinVoxels.Skin skin, List<String> heads) {
        awaitStep();
        if (!hasRoomFor(6)) return List.of();
        World world = feet.getWorld();
        float yaw = (float) Math.toRadians(-feet.getYaw());
        Quaternion q = new Quaternion().fromAngleNormalAxis(yaw, Vector3f.UNIT_Y);
        org.joml.Quaternionf jq = new org.joml.Quaternionf().rotateY(yaw);
        BlockData shirt = ragdollShirt.clone();
        BlockData pants = ragdollPants.clone();
        if (heads != null) { shirt = Material.AIR.createBlockData(); pants = shirt; }
        SkinVoxels.Skin vox = heads == null ? skin : null;

        PhysicsBodyImpl torso = ragdollPart(world, feet, q, jq, 0f, 1.125f, new org.joml.Vector3f(0.5f, 0.75f, 0.25f), shirt, velocity,
                vox == null ? null : SkinVoxels.voxelize(vox, SkinVoxels.Limb.TORSO));
        PhysicsBodyImpl head = ragdollPart(world, feet, q, jq, 0f, 1.75f, new org.joml.Vector3f(0.5f, 0.5f, 0.5f),
                Material.AIR.createBlockData(), velocity, null);
        PhysicsBodyImpl lArm = ragdollPart(world, feet, q, jq, 0.38f, 1.125f, new org.joml.Vector3f(0.25f, 0.75f, 0.25f), shirt, velocity,
                vox == null ? null : SkinVoxels.voxelize(vox, SkinVoxels.Limb.LEFT_ARM));
        PhysicsBodyImpl rArm = ragdollPart(world, feet, q, jq, -0.38f, 1.125f, new org.joml.Vector3f(0.25f, 0.75f, 0.25f), shirt, velocity,
                vox == null ? null : SkinVoxels.voxelize(vox, SkinVoxels.Limb.RIGHT_ARM));
        PhysicsBodyImpl lLeg = ragdollPart(world, feet, q, jq, 0.125f, 0.375f, new org.joml.Vector3f(0.24f, 0.75f, 0.24f), pants, velocity,
                vox == null ? null : SkinVoxels.voxelize(vox, SkinVoxels.Limb.LEFT_LEG));
        PhysicsBodyImpl rLeg = ragdollPart(world, feet, q, jq, -0.125f, 0.375f, new org.joml.Vector3f(0.24f, 0.75f, 0.24f), pants, velocity,
                vox == null ? null : SkinVoxels.voxelize(vox, SkinVoxels.Limb.RIGHT_LEG));

        org.bukkit.inventory.ItemStack skull = new org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD);
        skull.editMeta(org.bukkit.inventory.meta.SkullMeta.class, m -> m.setOwningPlayer(skinOf));
        addSkull(head, feet, skull, new org.joml.Vector3f(), new org.joml.Vector3f(0.5f));
        if (heads != null) {
            float arm = skin != null && skin.slim() ? 3 / 16f : 0.25f;
            limbSkulls(torso, feet, heads, SkinVoxels.Limb.TORSO, 0.5f);
            limbSkulls(lArm, feet, heads, SkinVoxels.Limb.LEFT_ARM, arm);
            limbSkulls(rArm, feet, heads, SkinVoxels.Limb.RIGHT_ARM, arm);
            limbSkulls(lLeg, feet, heads, SkinVoxels.Limb.LEFT_LEG, 0.25f);
            limbSkulls(rLeg, feet, heads, SkinVoxels.Limb.RIGHT_LEG, 0.25f);
        }

        Matrix3f down = new Quaternion().fromAngleNormalAxis((float) (-Math.PI / 2), Vector3f.UNIT_Z).toRotationMatrix();
        Matrix3f up = new Quaternion().fromAngleNormalAxis((float) (Math.PI / 2), Vector3f.UNIT_Z).toRotationMatrix();
        ragdollJoint(feet, jq, torso, head, 0f, 1.5f, up, jointHead);
        ragdollJoint(feet, jq, torso, lArm, 0.38f, 1.5f, down, jointArm);
        ragdollJoint(feet, jq, torso, rArm, -0.38f, 1.5f, down, jointArm);
        ragdollJoint(feet, jq, torso, lLeg, 0.125f, 0.75f, down, jointLeg);
        ragdollJoint(feet, jq, torso, rLeg, -0.125f, 0.75f, down, jointLeg);

        List<PhysicsBody> out = List.of(torso, head, lArm, rArm, lLeg, rLeg);
        for (PhysicsBody b : out) {
            ((PhysicsBodyImpl) b).ragdoll = new PhysicsBodyImpl[]{torso, head, lArm, rArm, lLeg, rLeg};
            applyRender((PhysicsBodyImpl) b);
            Bukkit.getPluginManager().callEvent(new PhysicsBodySpawnEvent(b));
        }
        return out;
    }

    record Skull(org.bukkit.entity.ItemDisplay display, org.joml.Vector3f offset, org.joml.Vector3f scale) {}

    private void addSkull(PhysicsBodyImpl body, Location at, org.bukkit.inventory.ItemStack item,
                          org.joml.Vector3f offset, org.joml.Vector3f size) {
        org.bukkit.entity.ItemDisplay d = at.getWorld().spawn(at, org.bukkit.entity.ItemDisplay.class, e -> {
            e.setItemStack(item);
            e.setPersistent(false);
            e.getPersistentDataContainer().set(bootKey, org.bukkit.persistence.PersistentDataType.STRING, bootId);
        });
        body.skulls.add(new Skull(d, offset, new org.joml.Vector3f(size).mul(2f)));
    }

    private void limbSkulls(PhysicsBodyImpl body, Location at, List<String> heads, SkinVoxels.Limb limb, float width) {
        for (int s = 0; s < SkinHeads.SEGMENTS.length; s++) {
            int r0 = SkinHeads.SEGMENTS[s][0], h = SkinHeads.SEGMENTS[s][1];
            String url = heads.get(limb.ordinal() * SkinHeads.SEGMENTS.length + s);
            org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(Material.PLAYER_HEAD);
            item.editMeta(org.bukkit.inventory.meta.SkullMeta.class, m -> {
                com.destroystokyo.paper.profile.PlayerProfile p = Bukkit.createProfile(UUID.nameUUIDFromBytes(url.getBytes()));
                org.bukkit.profile.PlayerTextures t = p.getTextures();
                try { t.setSkin(java.net.URI.create(url).toURL()); } catch (java.net.MalformedURLException e) { return; }
                p.setTextures(t);
                m.setPlayerProfile(p);
            });
            float cy = (SkinVoxels.H / 2f - r0 - h / 2f) / 16f;
            addSkull(body, at, item, new org.joml.Vector3f(0f, cy, 0f), new org.joml.Vector3f(width, h / 16f, SkinVoxels.D / 16f));
        }
    }

    private PhysicsBodyImpl ragdollPart(World world, Location feet, Quaternion q, org.joml.Quaternionf jq,
                                        float lx, float ly, org.joml.Vector3f size, BlockData block, Vector velocity,
                                        Material[][][] vox) {
        org.joml.Vector3f w = jq.transform(new org.joml.Vector3f(lx, ly, 0f));
        Location at = feet.clone().add(w.x, w.y, w.z);
        float vol = size.x * size.y * size.z;
        Phys.Body rigid = makeDynamic(
                phys.box(size.x * HALF, size.y * HALF, size.z * HALF),
                vol * ragdollDensity,
                ragdollFriction < 0f ? config.getFriction() : ragdollFriction, ragdollRestitution);
        rigid.setLocation(new Vector3f((float) at.getX(), (float) at.getY(), (float) at.getZ()));
        rigid.setRotation(q);
        if (velocity != null) rigid.setLinear(toBullet(velocity));
        space.add(rigid);
        List<RenderPart> parts = new ArrayList<>();
        if (vox == null) {
            parts.add(new RenderPart(spawnDisplay(world, at, block), block, new org.joml.Vector3f(), vol));
        } else {
            float v = size.y / vox[0].length, ox = vox.length * v / 2, oy = vox[0].length * v / 2, oz = vox[0][0].length * v / 2;
            for (int i = 0; i < vox.length; i++)
                for (int j = 0; j < vox[i].length; j++)
                    for (int k = 0; k < vox[i][j].length; k++) {
                        if (vox[i][j][k] == null) continue;
                        BlockData bd = vox[i][j][k].createBlockData();
                        parts.add(new RenderPart(spawnDisplay(world, at, bd), bd,
                                new org.joml.Vector3f((i + 0.5f) * v - ox, (j + 0.5f) * v - oy, (k + 0.5f) * v - oz), v * v * v));
                    }
        }
        PhysicsBodyImpl body = new PhysicsBodyImpl(parts.get(0).display.getUniqueId(), rigid, world, parts);
        body.bornTick = ticks;
        body.scale = vox == null ? size : new org.joml.Vector3f(size.y / vox[0].length);
        bodies.put(body.id, body);
        return body;
    }

    private void expireRagdolls() {
        List<UUID> old = null;
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.bornTick == Long.MIN_VALUE || ticks - b.bornTick < ragdollLifetime) continue;
            (old == null ? old = new ArrayList<>() : old).add(b.id);
        }
        if (old != null) for (UUID id : old) destroy(id, true);
    }

    private void repairRagdolls() {
        if (!ragdollRepair || joints.isEmpty()) return;
        float snap2 = ragdollSnap * ragdollSnap;
        for (Phys.Joint pj : joints) {
            if (!pj.cone()) continue;
            Phys.Joint j = pj;
            Phys.Body a = j.a(), c = j.b();
            if (a == null || c == null) continue;
            Quaternion ra = a.rotation(null);
            Vector3f pa = a.location(null).addLocal(rot(ra, j.pivotA(null)));
            if (!finite(pa) || !finite(ra)) continue;
            revive(a);
            Quaternion rc = c.rotation(null);
            Vector3f pc = c.location(null).addLocal(rot(rc, j.pivotB(null)));
            Vector3f vc = c.linear(null);
            if (finite(pc) && finite(rc) && Vector3f.isValidVector(vc) && Vector3f.isValidVector(c.angular(null))
                    && pa.subtract(pc).lengthSquared() < snap2 && !c.asleep()) continue;
            if (!finite(rc)) rc = ra;
            c.setRotation(rc);
            c.setLocation(pa.subtract(rot(rc, j.pivotB(null))));
            c.setLinear(a.linear(null));
            c.setAngular(new Vector3f());
            revive(c);
        }
    }

    private static void revive(Phys.Body r) {
        r.revive();
    }

    private static Vector3f rot(Quaternion q, Vector3f v) {
        org.joml.Vector3f r = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).transform(new org.joml.Vector3f(v.x, v.y, v.z));
        return new Vector3f(r.x, r.y, r.z);
    }

    private static boolean finite(Vector3f v) { return Vector3f.isValidVector(v) && v.lengthSquared() < 1e12f; }
    private static boolean finite(Quaternion q) {
        return Float.isFinite(q.getX()) && Float.isFinite(q.getY()) && Float.isFinite(q.getZ()) && Float.isFinite(q.getW());
    }

    private void ragdollJoint(Location feet, org.joml.Quaternionf jq, PhysicsBodyImpl parent, PhysicsBodyImpl child,
                              float lx, float ly, Matrix3f frame, float[] limits) {
        org.joml.Vector3f w = jq.transform(new org.joml.Vector3f(lx, ly, 0f));
        double wx = feet.getX() + w.x, wy = feet.getY() + w.y, wz = feet.getZ() + w.z;
        Phys.Joint j = phys.cone(parent.rigid, child.rigid,
                localPoint(parent, wx, wy, wz), localPoint(child, wx, wy, wz), frame, frame,
                limits[0], limits[1], limits[2]);
        j.linkedCollision(limbCollision);
        space.add(j);
        joints.add(j);
    }

    private void removeJointsFor(Phys.Body rigid) {
        Iterator<Phys.Joint> it = joints.iterator();
        while (it.hasNext()) {
            Phys.Joint j = it.next();
            if (j.a() == rigid || j.b() == rigid) {
                space.remove(j);
                it.remove();
            }
        }
    }

    public boolean toggleThruster(PhysicsBodyImpl b, Vector worldDir) {
        awaitStep();
        if (b == null || b.removed) return false;
        if (thrusters.remove(b.id) != null) return false;
        Vector3f dir = new Vector3f((float) worldDir.getX(), (float) worldDir.getY(), (float) worldDir.getZ());
        thrusters.put(b.id, localDir(b, dir).multLocal(thrustForce));
        b.rigid.activate();
        return true;
    }

    private void applyThrusters() {
        if (thrusters.isEmpty()) return;
        Iterator<Map.Entry<UUID, Vector3f>> it = thrusters.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Vector3f> e = it.next();
            PhysicsBodyImpl b = bodies.get(e.getKey());
            if (b == null || b.removed) { it.remove(); continue; }
            Vector3f lf = e.getValue();
            org.joml.Vector3f f = new org.joml.Vector3f(lf.x, lf.y, lf.z);
            Quaternion q = b.rigid.rotation(null);
            new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()).transform(f);
            float ts = TIME_STEP * b.thrustMul;
            b.rigid.centralImpulse(new Vector3f(f.x * ts, f.y * ts, f.z * ts));
            b.rigid.activate();
        }
    }

    public boolean mayDrive(Player pl, PhysicsBodyImpl b) {
        if (!ownershipEnforced || b.owner == null) return true;
        return b.owner.equals(pl.getUniqueId()) || pl.hasPermission("skphysics.admin");
    }

    public void setOwner(PhysicsBodyImpl b, UUID owner) {
        if (b != null && !b.removed) b.owner = owner;
    }

    public UUID ownerOf(PhysicsBodyImpl b) { return b == null ? null : b.owner; }

    private static float wrapAngle(float a) {
        final float TWO_PI = (float) (2 * Math.PI);
        a %= TWO_PI;
        if (a > Math.PI) a -= TWO_PI;
        else if (a < -Math.PI) a += TWO_PI;
        return a;
    }

    private static org.joml.Quaternionf yawOnly(Quaternion q) {
        float y = q.getY(), w = q.getW();
        float n = (float) Math.sqrt(y * y + w * w);
        if (n < 1e-6f) return new org.joml.Quaternionf();
        return new org.joml.Quaternionf(0f, y / n, 0f, w / n);
    }

    private void startDriving(Player pl, PhysicsBodyImpl b) {
        drivers.put(pl.getUniqueId(), b.id);
        Vector look = pl.getEyeLocation().getDirection();
        Vector3f worldFwd = new Vector3f((float) look.getX(), 0f, (float) look.getZ());
        if (worldFwd.lengthSquared() < 1e-4f) worldFwd = new Vector3f(1, 0, 0);
        if (levelHeading) {
            org.joml.Quaternionf inv = yawOnly(b.rigid.rotation(null)).conjugate();
            org.joml.Vector3f lf = inv.transform(new org.joml.Vector3f(worldFwd.x, 0f, worldFwd.z));
            driveForward.put(pl.getUniqueId(), new Vector3f(lf.x, 0f, lf.z));
        } else {
            driveForward.put(pl.getUniqueId(), localDir(b, worldFwd));
        }
    }

    private void applyDriving() {
        if (drivers.isEmpty()) return;
        Iterator<Map.Entry<UUID, UUID>> it = drivers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, UUID> e = it.next();
            UUID pid = e.getKey();
            Player pl = Bukkit.getPlayer(pid);
            PhysicsBodyImpl b = bodies.get(e.getValue());
            if (pl == null || !pl.isOnline() || b == null || b.removed || !seats.containsKey(pid)) {
                driveForward.remove(pid);
                driveTurn.remove(pid);
                it.remove();
                continue;
            }

            org.bukkit.Input in = pl.getCurrentInput();
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf jq = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());

            Vector3f localF = driveForward.get(pid);
            if (localF == null) localF = new Vector3f(1, 0, 0);
            org.joml.Vector3f fw = (levelHeading ? yawOnly(q) : jq)
                    .transform(new org.joml.Vector3f(localF.x, localF.y, localF.z));
            fw.y = 0;
            if (fw.lengthSquared() < 1e-4f) fw.set(1, 0, 0);
            fw.normalize();
            double fx = fw.x, fz = fw.z;

            if (rotorLookControl && b.hasRotor) {
                org.bukkit.util.Vector look = pl.getEyeLocation().getDirection();
                double lh = Math.sqrt(look.getX() * look.getX() + look.getZ() * look.getZ());
                if (lh > 1e-3) {
                    fx = look.getX() / lh;
                    fz = look.getZ() / lh;
                }
            }

            Vector3f lv = b.rigid.linear(null);
            double fwdSpeed = lv.x * fx + lv.z * fz;
            double planarSpeed = Math.sqrt(lv.x * lv.x + lv.z * lv.z);

            double throttle = (in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0);
            if (throttle != 0) {
                double f = driveAccel * b.thrustMul * b.rigid.mass()
                        * (in.isSprint() ? driveBoost : 1.0) * TIME_STEP * throttle;
                b.rigid.centralImpulse(new Vector3f((float) (fx * f), 0f, (float) (fz * f)));
            }

            if (in.isJump() && (!ascendOpOnly || pl.isOp())) {
                float j = driveAccel * b.thrustMul * b.rigid.mass() * TIME_STEP;
                b.rigid.centralImpulse(new Vector3f(0f, j, 0f));
            }

            float steerIn = (in.isLeft() ? 1f : 0f) - (in.isRight() ? 1f : 0f);
            float turn = driveTurn.getOrDefault(pid, 0f);
            if (steerIn != 0f) {
                turn = Math.max(-turnMax, Math.min(turnMax, turn + steerIn * turnAccel * TIME_STEP));
            } else {
                turn *= turnRelease;
                if (Math.abs(turn) < 0.02f) turn = 0f;
            }
            driveTurn.put(pid, turn);
            float authority = (float) Math.min(1.0, 0.35 + planarSpeed / Math.max(0.5f, steerSpeed));
            float yaw = turn * authority;
            if (fwdSpeed < -0.5) yaw = -yaw;

            lv = b.rigid.linear(null);
            double vy = lv.y;
            double along = lv.x * fx + lv.z * fz;
            double latx = lv.x - along * fx, latz = lv.z - along * fz;
            along *= forwardFriction;
            latx *= lateralGrip;
            latz *= lateralGrip;
            double nx = fx * along + latx, nz = fz * along + latz;
            double hs = Math.sqrt(nx * nx + nz * nz);
            double cap = b.speedCap >= 0 ? b.speedCap : maxDriveSpeed;
            if (hs > cap) { nx *= cap / hs; nz *= cap / hs; }
            b.rigid.setLinear(new Vector3f((float) nx, (float) vy, (float) nz));

            if (rotorLookControl && rotorFollowHead && b.hasRotor) {
                org.joml.Vector3f nose = yawOnly(q).transform(
                        new org.joml.Vector3f(localF.x, localF.y, localF.z));
                float facing = (float) Math.atan2(nose.z, nose.x);
                float want = (float) Math.atan2(fz, fx);
                float gap = wrapAngle(want - facing);
                yaw = (float) Math.max(-rotorFollowMaxYaw,
                        Math.min(rotorFollowMaxYaw, gap * rotorFollowGain));
            }

            org.joml.Vector3f up = jq.transform(new org.joml.Vector3f(0, 1, 0));
            Vector3f av = b.rigid.angular(null);
            float rx = av.x * rotDamp + selfRight * (-up.z);
            float rz = av.z * rotDamp + selfRight * (up.x);
            float bank = -rollFactor * yaw * (float) planarSpeed;
            rx += bank * (float) fx;
            rz += bank * (float) fz;
            b.rigid.setAngular(new Vector3f(rx, yaw, rz));
            b.rigid.activate();
        }
    }

    public float getTimeScale() { return timeScale; }

    public void setTimeScale(float scale) { timeScale = Math.max(0.1f, Math.min(3.0f, scale)); }

    private PhysicsBodyImpl bodyUnderfoot(Location loc) {
        double fx = loc.getX(), fy = loc.getY(), fz = loc.getZ();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (!b.world.equals(loc.getWorld())) continue;
            Vector3f p = b.rigid.location(null);
            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            for (RenderPart part : b.parts) {
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                double cx = p.x + wo.x, cy = p.y + wo.y, cz = p.z + wo.z;
                double top = cy + HALF;
                if (fy >= top - 0.10 && fy <= top + 0.60
                        && Math.abs(fx - cx) <= HALF + 0.35
                        && Math.abs(fz - cz) <= HALF + 0.35) {
                    return b;
                }
            }
        }
        return null;
    }

    private void updateSeatHighlights() {
        if (bodies.isEmpty() && seatHighlight.isEmpty()) return;
        Iterator<Map.Entry<UUID, RenderPart>> it = seatHighlight.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, RenderPart> e = it.next();
            if (Bukkit.getPlayer(e.getKey()) == null) { restoreGlow(e.getValue()); it.remove(); }
        }
        for (Player pl : Bukkit.getOnlinePlayers()) {
            UUID pid = pl.getUniqueId();
            RenderPart aimed = null;
            org.bukkit.Color color = SEAT_HIGHLIGHT;
            if (!buildMode.contains(pid) && !seats.containsKey(pid)
                    && PhysicsItems.toolOf(plugin, pl.getInventory().getItemInMainHand()) == null) {
                PartHit hit = pickPartRay(pl, SEAT_HIGHLIGHT_RANGE);
                if (hit != null) {
                    RenderPart part = hit.body().parts.get(hit.index());
                    Material bm = part.block.getMaterial();
                    if (bm == Material.DAYLIGHT_DETECTOR || part.manualSeat) { aimed = part; color = SEAT_HIGHLIGHT; }
                    else if (bm == Material.LODESTONE) { aimed = part; color = DRIVE_HIGHLIGHT; }
                }
            }
            RenderPart prev = seatHighlight.get(pid);
            if (prev == aimed) continue;
            if (prev != null) restoreGlow(prev);
            if (aimed != null && !aimed.display.isDead()) {
                aimed.display.setGlowing(true);
                aimed.display.setGlowColorOverride(color);
                seatHighlight.put(pid, aimed);
            } else {
                seatHighlight.remove(pid);
            }
        }
    }

    public boolean seatOnLooked(Player pl, double range) {
        PartHit hit = pickPartRay(pl, range);
        if (hit == null) hit = pickPart(pl, range, pickRadius);
        if (hit == null) return false;
        RenderPart part = hit.body().parts.get(hit.index());
        Material m = part.block.getMaterial();
        if (m == Material.LODESTONE) {
            if (!seats.containsKey(pl.getUniqueId())) return false;
            if (!mayDrive(pl, hit.body())) return false;
            startDriving(pl, hit.body());
            return true;
        }
        if (!isRideSeat(part)) return false;
        return seat(pl, hit.body(), hit.index());
    }

    public String interactOnInteraction(Player pl, Interaction ent) {
        if (!interactEnabled) return null;
        for (PhysicsBodyImpl b : bodies.values()) {
            for (int i = 0; i < b.parts.size(); i++) {
                RenderPart part = b.parts.get(i);
                if (part.interaction == null || !part.interaction.equals(ent)) continue;
                Material m = part.block.getMaterial();

                if (m == Material.LEVER) {
                    boolean on = flipLever(b, part);
                    boolean run = powerStops != on;
                    return (on ? "§alever powered" : "§7lever released")
                            + " §f" + (run ? "engines running" : "engines cut");
                }
                if (isOpenable(m)) {
                    boolean open = toggleOpenable(b, part);
                    return open
                            ? "§eopened" + (doorCollision ? " §fyou can walk through" : "")
                            : "§eclosed" + (doorCollision ? " §fsolid again" : "");
                }
                if (m.name().endsWith("_BUTTON")) {
                    pulseButton(b, part);
                    return "§apressed §f" + (powerStops ? "cut for a second" : "pulsed on");
                }
                return null;
            }
        }
        return null;
    }

    private boolean flipLever(PhysicsBodyImpl b, RenderPart lever) {
        BlockData bd = lever.block.clone();
        boolean on = false;
        if (bd instanceof org.bukkit.block.data.Powerable pow) {
            on = !pow.isPowered();
            pow.setPowered(on);
            lever.block = bd;
            b.featsStale = true;
            if (!lever.display.isDead()) lever.display.setBlock(bd);
        }
        if (leverGlow && !lever.display.isDead()) {
            lever.display.setGlowing(true);
            lever.display.setGlowColorOverride(on
                    ? org.bukkit.Color.fromRGB(0x00, 0xAA, 0x00)
                    : org.bukkit.Color.fromRGB(0xFF, 0x55, 0x55));
        }
        switchNeighbours(b, lever, on);
        return on;
    }

    private void pulseButton(PhysicsBodyImpl b, RenderPart button) {
        BlockData bd = button.block.clone();
        if (bd instanceof org.bukkit.block.data.Powerable pow) {
            pow.setPowered(true);
            button.block = bd;
            b.featsStale = true;
            if (!button.display.isDead()) button.display.setBlock(bd);
        }
        switchNeighbours(b, button, true);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (button.display.isDead()) return;
            BlockData off = button.block.clone();
            if (off instanceof org.bukkit.block.data.Powerable pw) {
                pw.setPowered(false);
                button.block = off;
                b.featsStale = true;
                button.display.setBlock(off);
            }
        }, 20L);
    }

    private void switchNeighbours(PhysicsBodyImpl b, RenderPart src, boolean powered) {
        boolean run = powerStops != powered;
        int sx = Math.round(src.offset.x), sy = Math.round(src.offset.y), sz = Math.round(src.offset.z);
        for (RenderPart other : b.parts) {
            if (other == src || !isSwitchable(other.block.getMaterial())) continue;
            int dx = Math.abs(Math.round(other.offset.x) - sx);
            int dy = Math.abs(Math.round(other.offset.y) - sy);
            int dz = Math.abs(Math.round(other.offset.z) - sz);
            if (dx + dy + dz != 1) continue;
            other.enabled = run;
            if (!other.display.isDead()) {
                other.display.setGlowing(true);
                other.display.setGlowColorOverride(run
                        ? org.bukkit.Color.fromRGB(0x55, 0xFF, 0x55)
                        : org.bukkit.Color.fromRGB(0xAA, 0x00, 0x00));
            }
        }
        b.rigid.activate();
    }

    private boolean toggleOpenable(PhysicsBodyImpl b, RenderPart part) {
        BlockData bd = part.block.clone();
        boolean open = false;
        if (bd instanceof org.bukkit.block.data.Openable op) {
            open = !op.isOpen();
            op.setOpen(open);
            part.block = bd;
            b.featsStale = true;
            if (!part.display.isDead()) part.display.setBlock(bd);
        }
        if (doorCollision && part.childShapes != null
                && b.rigid.shape() instanceof Phys.Compound compound) {
            awaitStep();
            if (open && part.colliderAttached) {
                for (Phys.Shape cs : part.childShapes) compound.removeChild(cs);
                part.colliderAttached = false;
            } else if (!open && !part.colliderAttached) {
                for (int k = 0; k < part.childShapes.size(); k++) {
                    compound.addChild(part.childShapes.get(k), part.childOffsets.get(k));
                }
                part.colliderAttached = true;
            }
            b.rigid.activate();
        }
        return open;
    }

    private boolean seatTaken(UUID bodyId, int partIndex, UUID except) {
        for (Map.Entry<UUID, Seat> e : seats.entrySet()) {
            if (e.getKey().equals(except)) continue;
            Seat s = e.getValue();
            if (s.partIndex == partIndex && bodyId.equals(s.bodyId)) return true;
        }
        return false;
    }

    public int seatOnInteraction(Player pl, Interaction ent) {
        for (PhysicsBodyImpl b : bodies.values()) {
            for (int i = 0; i < b.parts.size(); i++) {
                RenderPart part = b.parts.get(i);
                if (part.interaction == null || !part.interaction.equals(ent)) continue;
                Material m = part.block.getMaterial();
                UUID pid = pl.getUniqueId();
                if (m == Material.LODESTONE) {
                    if (!seats.containsKey(pid)) return 4;
                    if (!mayDrive(pl, b)) return 5;
                    startDriving(pl, b);
                    return 2;
                }
                if (isRideSeat(part)) {
                    if (seats.containsKey(pid)) return 0;
                    if (seatTaken(b.id, i, pid)) return 3;
                    return seat(pl, b, i) ? 1 : 0;
                }
                return 0;
            }
        }
        return 0;
    }

    private boolean seat(Player pl, PhysicsBodyImpl body, int partIndex) {
        if (body == null || body.removed || partIndex < 0 || partIndex >= body.parts.size()) return false;
        if (seatTaken(body.id, partIndex, pl.getUniqueId())) return false;
        unseat(pl);
        Location at = seatLocation(body, body.parts.get(partIndex));
        org.bukkit.entity.ArmorStand stand = body.world.spawn(at, org.bukkit.entity.ArmorStand.class, s -> {
            s.setInvisible(true);
            s.setMarker(true);
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setPersistent(false);
            s.setSilent(true);
        });
        if (!stand.addPassenger(pl)) {
            stand.remove();
            return false;
        }
        boolean prevFlight = pl.getAllowFlight();
        if (seatAntiCheat) {
            pl.setAllowFlight(true);
            pl.setFallDistance(0f);
        }
        seats.put(pl.getUniqueId(), new Seat(pl.getUniqueId(), body.id, partIndex, stand, prevFlight));
        return true;
    }

    public void unseat(Player pl) {
        Seat seat = seats.remove(pl.getUniqueId());
        drivers.remove(pl.getUniqueId());
        driveForward.remove(pl.getUniqueId());
        driveTurn.remove(pl.getUniqueId());
        if (seat != null) removeSeat(seat);
    }

    public boolean isSeated(Player pl) { return seats.containsKey(pl.getUniqueId()); }

    public boolean isDriving(Player pl) { return drivers.containsKey(pl.getUniqueId()); }

    public boolean toggleBuild(UUID id) {
        if (buildMode.remove(id)) return false;
        buildMode.add(id);
        return true;
    }

    public boolean isBuildMode(UUID id) { return buildMode.contains(id); }

    public void clearBuild(UUID id) { buildMode.remove(id); }

    public boolean removeCell(PhysicsBodyImpl body, int index) {
        if (body == null || body.removed || index < 0 || index >= body.parts.size()) return false;
        if (body.parts.size() == 1) {
            body.remove();
            return true;
        }
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        Vector3f lin = body.rigid.linear(null);
        Vector3f ang = body.rigid.angular(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        World world = body.world;

        RenderPart removed = body.parts.get(index);
        List<RenderPart> remaining = new ArrayList<>(body.parts);
        remaining.remove(index);

        consume(body);
        if (removed.collider != null && !removed.collider.isDead()) removed.collider.remove();
        if (!removed.display.isDead()) removed.display.remove();

        rebuildGroup(world, remaining, p, q, rot, lin, ang);
        return true;
    }

    public BlockData orientPlacement(PhysicsBodyImpl body, org.joml.Vector3f localNormal,
                                     BlockData block, Player pl) {
        if (block == null) return null;
        org.bukkit.block.BlockFace face = faceOf(localNormal);
        Material m = block.getMaterial();

        if (face != org.bukkit.block.BlockFace.UP && face != org.bukkit.block.BlockFace.DOWN) {
            Material wall = switch (m) {
                case TORCH -> Material.WALL_TORCH;
                case SOUL_TORCH -> Material.SOUL_WALL_TORCH;
                case REDSTONE_TORCH -> Material.REDSTONE_WALL_TORCH;
                default -> null;
            };
            if (wall != null) block = wall.createBlockData();
        }

        if (block instanceof org.bukkit.block.data.FaceAttachable fa) {
            switch (face) {
                case UP -> fa.setAttachedFace(org.bukkit.block.data.FaceAttachable.AttachedFace.FLOOR);
                case DOWN -> fa.setAttachedFace(org.bukkit.block.data.FaceAttachable.AttachedFace.CEILING);
                default -> fa.setAttachedFace(org.bukkit.block.data.FaceAttachable.AttachedFace.WALL);
            }
        }
        if (block instanceof org.bukkit.block.data.Directional dir) {
            org.bukkit.block.BlockFace want =
                    (face == org.bukkit.block.BlockFace.UP || face == org.bukkit.block.BlockFace.DOWN)
                            ? lookFace(body, pl) : face;
            if (dir.getFaces().contains(want)) dir.setFacing(want);
            else if (dir.getFaces().contains(face)) dir.setFacing(face);
        }
        return block;
    }

    private static org.bukkit.block.BlockFace faceOf(org.joml.Vector3f n) {
        float ax = Math.abs(n.x), ay = Math.abs(n.y), az = Math.abs(n.z);
        if (ay >= ax && ay >= az) {
            return n.y >= 0 ? org.bukkit.block.BlockFace.UP : org.bukkit.block.BlockFace.DOWN;
        }
        if (ax >= az) {
            return n.x >= 0 ? org.bukkit.block.BlockFace.EAST : org.bukkit.block.BlockFace.WEST;
        }
        return n.z >= 0 ? org.bukkit.block.BlockFace.SOUTH : org.bukkit.block.BlockFace.NORTH;
    }

    private static org.bukkit.block.BlockFace lookFace(PhysicsBodyImpl body, Player pl) {
        if (pl == null) return org.bukkit.block.BlockFace.NORTH;
        Vector look = pl.getEyeLocation().getDirection();
        org.joml.Vector3f v = new org.joml.Vector3f(
                (float) look.getX(), 0f, (float) look.getZ());
        if (v.lengthSquared() < 1e-6f) return org.bukkit.block.BlockFace.NORTH;
        conj(body.rigid.rotation(null)).transform(v);

        return faceOf(v.negate());
    }

    public boolean addCell(PhysicsBodyImpl body, int index, org.joml.Vector3f localNormal, BlockData block) {
        if (body == null || body.removed || index < 0 || index >= body.parts.size()) return false;
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        Vector3f lin = body.rigid.linear(null);
        Vector3f ang = body.rigid.angular(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        World world = body.world;
        RenderPart clicked = body.parts.get(index);
        BlockData bd = block != null ? block : clicked.block;

        org.joml.Vector3f localDir = nearestAxis(new org.joml.Vector3f(localNormal));
        org.joml.Vector3f newOffset = new org.joml.Vector3f(clicked.offset).add(localDir);

        for (RenderPart part : body.parts) {
            if (Math.round(part.offset.x) == Math.round(newOffset.x)
                    && Math.round(part.offset.y) == Math.round(newOffset.y)
                    && Math.round(part.offset.z) == Math.round(newOffset.z)) {
                return false;
            }
        }

        org.joml.Vector3f wo = rot.transform(new org.joml.Vector3f(newOffset));
        Location at = new Location(world, p.x + wo.x, p.y + wo.y, p.z + wo.z);
        BlockDisplay disp = spawnDisplay(world, at, bd);
        double vol = 0;
        for (LocalBox b : localBoxesOrFull(bd, at)) vol += b.volume();

        if (!hasRoomFor(1)) { disp.remove(); return false; }
        List<RenderPart> allParts = new ArrayList<>(body.parts);
        allParts.add(new RenderPart(disp, bd, newOffset, vol));

        consume(body);
        rebuildGroup(world, allParts, p, q, rot, lin, ang);
        return true;
    }

    private void updateBuildHighlights() {
        Iterator<Map.Entry<UUID, RenderPart>> it = buildHighlight.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, RenderPart> e = it.next();
            if (!buildMode.contains(e.getKey()) || Bukkit.getPlayer(e.getKey()) == null) {
                restoreGlow(e.getValue());
                it.remove();
            }
        }
        for (UUID pid : buildMode) {
            Player pl = Bukkit.getPlayer(pid);
            if (pl == null) continue;
            BuildTarget tgt = pickBuildTarget(pl, BUILD_REACH);
            RenderPart aimed = tgt != null ? tgt.body().parts.get(tgt.index()) : null;
            RenderPart prev = buildHighlight.get(pid);
            if (prev != aimed) {
                if (prev != null) restoreGlow(prev);
                if (aimed != null && !aimed.display.isDead()) {
                    aimed.display.setGlowing(true);
                    aimed.display.setGlowColorOverride(BUILD_HIGHLIGHT);
                    buildHighlight.put(pid, aimed);
                } else {
                    buildHighlight.remove(pid);
                }
            }

            if (tgt != null && aimed != null && !aimed.display.isDead()) {
                drawFace(pl, tgt.body(), aimed, tgt.normal());
            }
        }
    }

    private void drawFace(Player pl, PhysicsBodyImpl b, RenderPart part, org.joml.Vector3f n) {
        Vector3f p = b.rigid.location(null);
        Quaternion q = b.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());

        org.joml.Vector3f u, v;
        if (Math.abs(n.x) > 0.5f) { u = new org.joml.Vector3f(0, 1, 0); v = new org.joml.Vector3f(0, 0, 1); }
        else if (Math.abs(n.y) > 0.5f) { u = new org.joml.Vector3f(1, 0, 0); v = new org.joml.Vector3f(0, 0, 1); }
        else { u = new org.joml.Vector3f(1, 0, 0); v = new org.joml.Vector3f(0, 1, 0); }

        org.joml.Vector3f faceCenter = new org.joml.Vector3f(part.offset)
                .add(n.x * 0.5f, n.y * 0.5f, n.z * 0.5f);
        org.bukkit.Particle.DustOptions dust =
                new org.bukkit.Particle.DustOptions(BUILD_HIGHLIGHT, 0.8f);
        double[] steps = {-0.5, -0.25, 0.0, 0.25, 0.5};
        for (double a : steps) {
            for (double c : steps) {
                if (Math.abs(a) < 0.49 && Math.abs(c) < 0.49) continue;
                org.joml.Vector3f local = new org.joml.Vector3f(faceCenter)
                        .add(u.x * (float) a, u.y * (float) a, u.z * (float) a)
                        .add(v.x * (float) c, v.y * (float) c, v.z * (float) c);
                org.joml.Vector3f w = rot.transform(new org.joml.Vector3f(local));
                pl.spawnParticle(org.bukkit.Particle.DUST,
                        p.x + w.x, p.y + w.y, p.z + w.z, 1, 0, 0, 0, 0, dust);
            }
        }
    }

    private void restoreGlow(RenderPart part) {
        if (part.display.isDead()) return;
        if (weightMap) {
            colorByWeight(part);
        } else {
            part.display.setGlowing(false);
            part.display.setGlowColorOverride(null);
        }
    }

    private void removeSeat(Seat seat) {
        if (seatAntiCheat && !seat.prevAllowFlight) {
            Player pl = Bukkit.getPlayer(seat.playerId);
            if (pl != null && pl.getGameMode() != org.bukkit.GameMode.CREATIVE
                    && pl.getGameMode() != org.bukkit.GameMode.SPECTATOR) {
                pl.setAllowFlight(false);
                pl.setFlying(false);
            }
        }
        if (seat.stand != null && !seat.stand.isDead()) {
            seat.stand.eject();
            seat.stand.remove();
        }
    }

    private Location seatLocation(PhysicsBodyImpl body, RenderPart part) {
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        org.joml.Vector3f wo = rot.transform(
                new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));

        Vector3f vAt = body.rigid.linear(null)
                .add(body.rigid.angular(null).cross(new Vector3f(wo.x, wo.y, wo.z)));

        float speed = vAt.length();
        float ticks = Math.min(seatLookaheadMax, seatLookahead + speed * seatLookaheadPerSpeed);
        float look = ticks * TIME_STEP;
        float offset = speed * look;
        if (offset > seatMaxOffset && speed > 1e-4f) look = seatMaxOffset / speed;
        return new Location(body.world,
                p.x + wo.x + vAt.x * look,
                p.y + wo.y + HALF - seatDrop + vAt.y * look,
                p.z + wo.z + vAt.z * look);
    }

    private void updateSeats() {
        if (seats.isEmpty()) return;
        Iterator<Map.Entry<UUID, Seat>> it = seats.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Seat> e = it.next();
            Seat seat = e.getValue();
            Player pl = Bukkit.getPlayer(e.getKey());
            PhysicsBodyImpl b = bodies.get(seat.bodyId);
            if (pl == null || !pl.isOnline() || b == null || b.removed
                    || seat.partIndex >= b.parts.size() || seat.stand.isDead()
                    || !seat.stand.getPassengers().contains(pl)) {
                removeSeat(seat);
                drivers.remove(e.getKey());
                driveForward.remove(e.getKey());
                driveTurn.remove(e.getKey());
                it.remove();
                continue;
            }
            try {
                seat.stand.teleport(seatLocation(b, b.parts.get(seat.partIndex)));
                if (seatAntiCheat) {
                    pl.setFallDistance(0f);
                    if (!pl.getAllowFlight()) pl.setAllowFlight(true);
                }
            } catch (Exception ex) {
                removeSeat(seat);
                drivers.remove(e.getKey());
                driveForward.remove(e.getKey());
                driveTurn.remove(e.getKey());
                it.remove();
            }
        }
    }

    public boolean isWeightMap() { return weightMap; }

    public void setWeightMap(boolean on) {
        this.weightMap = on;
        for (PhysicsBodyImpl b : bodies.values()) {
            for (RenderPart part : b.parts) {
                if (on) colorByWeight(part); else uncolor(part);
            }
        }
    }

    private void colorByWeight(RenderPart part) {
        if (part.display.isDead()) return;
        if (part.savedBlock == null) part.savedBlock = part.display.getBlock();
        double mass = materials.baseMass(part.block.getMaterial());
        part.display.setBlock(weightGlass(mass));
        part.display.setGlowing(true);
        part.display.setGlowColorOverride(weightColor(mass));
    }

    private void uncolor(RenderPart part) {
        if (part.display.isDead()) { part.savedBlock = null; return; }
        if (part.savedBlock != null) {
            part.display.setBlock(part.savedBlock);
            part.savedBlock = null;
        }
        part.display.setGlowing(false);
        part.display.setGlowColorOverride(null);
    }

    private static BlockData weightGlass(double mass) {
        Material m;
        if (mass < 1) m = Material.LIGHT_BLUE_STAINED_GLASS;
        else if (mass < 2) m = Material.LIME_STAINED_GLASS;
        else if (mass < 4) m = Material.YELLOW_STAINED_GLASS;
        else if (mass < 8) m = Material.ORANGE_STAINED_GLASS;
        else if (mass < 14) m = Material.RED_STAINED_GLASS;
        else m = Material.BLACK_STAINED_GLASS;
        return m.createBlockData();
    }

    private static org.bukkit.Color weightColor(double mass) {
        if (mass < 1) return org.bukkit.Color.fromRGB(120, 180, 255);
        if (mass < 2) return org.bukkit.Color.fromRGB(120, 255, 120);
        if (mass < 4) return org.bukkit.Color.fromRGB(255, 240, 120);
        if (mass < 8) return org.bukkit.Color.fromRGB(255, 170, 60);
        if (mass < 14) return org.bukkit.Color.fromRGB(255, 80, 60);
        return org.bukkit.Color.fromRGB(40, 40, 40);
    }

    public boolean freezeToggle(PhysicsBodyImpl body) {
        if (body == null || body.removed) return false;
        if (frozen.contains(body.id)) {
            thaw(body);
            return false;
        }
        freeze(body);
        return true;
    }

    public void blueTint(PhysicsBodyImpl body) {
        if (body == null || body.removed) return;
        org.bukkit.Color blue = org.bukkit.Color.fromRGB(80, 150, 255);
        for (RenderPart part : body.parts) {
            if (part.display.isDead()) continue;
            part.display.setGlowing(true);
            part.display.setGlowColorOverride(blue);
        }
        UUID id = body.id;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            PhysicsBodyImpl b = bodies.get(id);
            if (b == null) return;
            for (RenderPart part : b.parts) {
                if (part.display.isDead()) continue;
                if (weightMap) {
                    colorByWeight(part);
                } else {
                    part.display.setGlowing(false);
                    part.display.setGlowColorOverride(null);
                }
            }
        }, 20L);
    }

    public PhysicsBody duplicate(PhysicsBodyImpl body) {
        awaitStep();
        if (body == null || body.removed || !hasRoomFor(body.parts.size())) return null;
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        List<SourcePart> src = new ArrayList<>(body.parts.size());
        for (RenderPart part : body.parts) {
            org.joml.Vector3f wo = rot.transform(
                    new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
            float wx = p.x + wo.x, wy = p.y + wo.y + 1.5f, wz = p.z + wo.z;
            BlockData bd = part.block;
            BlockDisplay disp = spawnDisplay(body.world, new Location(body.world, wx, wy, wz), bd);
            src.add(new SourcePart(disp, bd, part.volume, null, null, new Vector3f(wx, wy, wz)));
        }
        return assemble(body.world, src, body.rigid.linear(null));
    }

    public PhysicsBody cloneBody(PhysicsBodyImpl body) {
        awaitStep();
        if (body == null || body.removed || !hasRoomFor(body.parts.size())) return null;
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        Vector3f lin = body.rigid.linear(null);
        Vector3f ang = body.rigid.angular(null);
        World world = body.world;
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());

        Vector3f loc = new Vector3f(p.x, p.y + 2.0f, p.z);

        Phys.Compound compound = phys.compound(0);
        List<RenderPart> parts = new ArrayList<>(body.parts.size());
        double mass = 0, fricSum = 0, restMax = 0;
        for (RenderPart part : body.parts) {
            org.joml.Vector3f off = new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z);
            org.joml.Vector3f wo = rot.transform(new org.joml.Vector3f(off));
            Location cellLoc = new Location(world, loc.x + wo.x, loc.y + wo.y, loc.z + wo.z);
            BlockData bd = part.block;

            List<LocalBox> boxes = localBoxesOrFull(bd, cellLoc);
            double vol = 0;
            for (LocalBox bx : boxes) {
                compound.addChild(phys.box(bx.hx(), bx.hy(), bx.hz()),
                        new Vector3f(off.x + bx.cx(), off.y + bx.cy(), off.z + bx.cz()));
                vol += bx.volume();
            }
            Material m = bd.getMaterial();
            mass += Math.max(0.05, materials.baseMass(m) * vol);
            fricSum += resolveFriction(m);
            restMax = Math.max(restMax, resolveRestitution(m));

            BlockDisplay disp = spawnDisplay(world, cellLoc, bd);
            parts.add(new RenderPart(disp, bd, new org.joml.Vector3f(off), vol));
        }

        Phys.Body rigid = makeDynamic(compound, (float) mass,
                (float) (fricSum / body.parts.size()), (float) restMax);
        rigid.setLocation(loc);
        rigid.setRotation(q);
        rigid.setLinear(lin);
        rigid.setAngular(ang);
        space.add(rigid);

        UUID id = parts.get(0).display.getUniqueId();
        PhysicsBodyImpl copy = new PhysicsBodyImpl(id, rigid, world, parts);
        copy.airPockets = computeAirPockets(parts);
        copy.isBalloon = computeBalloon(parts);
        copy.thrustMul = body.thrustMul;
        copy.speedCap = body.speedCap;
        copy.liftMul = body.liftMul;
        bodies.put(id, copy);
        applyRender(copy);
        Bukkit.getPluginManager().callEvent(new PhysicsBodySpawnEvent(copy));
        return copy;
    }

    public int landToGrid(PhysicsBodyImpl body) {
        awaitStep();
        if (body == null || body.removed) return 0;
        Vector3f p = body.rigid.location(null);
        Quaternion q = body.rigid.rotation(null);
        org.joml.Quaternionf rot = snapToAxis(
                new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW()));
        World world = body.world;

        List<int[]> cells = new ArrayList<>(body.parts.size());
        List<BlockData> datas = new ArrayList<>(body.parts.size());
        for (RenderPart part : body.parts) {
            org.joml.Vector3f wo = rot.transform(
                    new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
            cells.add(new int[]{
                    (int) Math.floor(p.x + wo.x),
                    (int) Math.floor(p.y + wo.y),
                    (int) Math.floor(p.z + wo.z)});
            datas.add(part.block);
        }

        destroy(body.id, true);
        int placed = 0;
        for (int i = 0; i < cells.size(); i++) {
            int[] c = cells.get(i);
            world.getBlockAt(c[0], c[1], c[2]).setBlockData(datas.get(i), false);
            placed++;
        }
        return placed;
    }

    public int landRegion(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        awaitStep();
        List<UUID> toLand = new ArrayList<>();
        for (PhysicsBodyImpl b : bodies.values()) {
            if (b.world.equals(world) && bodyInRegion(b, minX, minY, minZ, maxX, maxY, maxZ)) {
                toLand.add(b.id);
            }
        }
        int placed = 0;
        for (UUID id : toLand) {
            PhysicsBodyImpl b = bodies.get(id);
            if (b != null) placed += landToGrid(b);
        }
        return placed;
    }

    private boolean bodyInRegion(PhysicsBodyImpl b, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        Vector3f p = b.rigid.location(null);
        Quaternion q = b.rigid.rotation(null);
        org.joml.Quaternionf rot = new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
        for (RenderPart part : b.parts) {
            org.joml.Vector3f wo = rot.transform(
                    new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
            int cx = (int) Math.floor(p.x + wo.x);
            int cy = (int) Math.floor(p.y + wo.y);
            int cz = (int) Math.floor(p.z + wo.z);
            if (cx >= minX && cx <= maxX && cy >= minY && cy <= maxY && cz >= minZ && cz <= maxZ) {
                return true;
            }
        }
        return false;
    }

    private static org.joml.Quaternionf snapToAxis(org.joml.Quaternionf q) {
        org.joml.Vector3f sx = nearestAxis(q.transform(new org.joml.Vector3f(1f, 0f, 0f)));
        org.joml.Vector3f sy = nearestAxis(q.transform(new org.joml.Vector3f(0f, 1f, 0f)));
        org.joml.Vector3f sz = new org.joml.Vector3f(sx).cross(sy);
        if (sz.lengthSquared() < 0.5f) return new org.joml.Quaternionf();
        org.joml.Matrix3f m = new org.joml.Matrix3f(sx, sy, sz);
        return new org.joml.Quaternionf().setFromNormalized(m);
    }

    private static org.joml.Vector3f nearestAxis(org.joml.Vector3f v) {
        float ax = Math.abs(v.x), ay = Math.abs(v.y), az = Math.abs(v.z);
        if (ax >= ay && ax >= az) return new org.joml.Vector3f(Math.signum(v.x), 0f, 0f);
        if (ay >= az) return new org.joml.Vector3f(0f, Math.signum(v.y), 0f);
        return new org.joml.Vector3f(0f, 0f, Math.signum(v.z));
    }

    private List<org.joml.Vector3f> computeAirPockets(List<RenderPart> parts) {
        if (parts.size() < 6) return java.util.Collections.emptyList();
        Set<Long> occ = new HashSet<>();
        int minx = Integer.MAX_VALUE, miny = Integer.MAX_VALUE, minz = Integer.MAX_VALUE;
        int maxx = Integer.MIN_VALUE, maxy = Integer.MIN_VALUE, maxz = Integer.MIN_VALUE;
        for (RenderPart part : parts) {
            int x = Math.round(part.offset.x), y = Math.round(part.offset.y), z = Math.round(part.offset.z);
            occ.add(cellKey(x, y, z));
            minx = Math.min(minx, x); miny = Math.min(miny, y); minz = Math.min(minz, z);
            maxx = Math.max(maxx, x); maxy = Math.max(maxy, y); maxz = Math.max(maxz, z);
        }
        int lox = minx - 1, loy = miny - 1, loz = minz - 1, hix = maxx + 1, hiy = maxy + 1, hiz = maxz + 1;
        Set<Long> outside = new HashSet<>();
        java.util.Deque<int[]> stack = new java.util.ArrayDeque<>();
        outside.add(cellKey(lox, loy, loz));
        stack.push(new int[]{lox, loy, loz});
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!stack.isEmpty()) {
            int[] c = stack.pop();
            for (int[] d : dirs) {
                int nx = c[0] + d[0], ny = c[1] + d[1], nz = c[2] + d[2];
                if (nx < lox || nx > hix || ny < loy || ny > hiy || nz < loz || nz > hiz) continue;
                long k = cellKey(nx, ny, nz);
                if (occ.contains(k) || !outside.add(k)) continue;
                stack.push(new int[]{nx, ny, nz});
            }
        }
        List<org.joml.Vector3f> pockets = new ArrayList<>();
        for (int x = minx; x <= maxx; x++)
            for (int y = miny; y <= maxy; y++)
                for (int z = minz; z <= maxz; z++) {
                    long k = cellKey(x, y, z);
                    if (!occ.contains(k) && !outside.contains(k)) {
                        pockets.add(new org.joml.Vector3f(x, y, z));
                    }
                }
        return pockets;
    }

    private static long cellKey(int x, int y, int z) {
        return ((long) (x & 0xFFFFF) << 40) | ((long) (y & 0xFFFFF) << 20) | (z & 0xFFFFF);
    }

    private void syncTerrain() {
        Map<Long, Location> wanted = new HashMap<>();
        LongSet keep = keepScratch;
        keep.clear();
        int addR = config.getTerrainRadius();
        int keepR = addR + KEEP_MARGIN;
        solidSeen.clear();
        solidYes.clear();
        waterSeen.clear();
        waterYes.clear();

        for (PhysicsBodyImpl b : bodies.values()) {
            Vector3f p = b.rigid.location(null);

            Quaternion q = b.rigid.rotation(null);
            org.joml.Quaternionf rot =
                    new org.joml.Quaternionf(q.getX(), q.getY(), q.getZ(), q.getW());
            Vector3f vel = b.rigid.linear(null);
            boolean moving = vel.lengthSquared() > LOOKAHEAD_SPEED * LOOKAHEAD_SPEED;

            int cx = (int) Math.floor(p.x), cy = (int) Math.floor(p.y), cz = (int) Math.floor(p.z);
            boolean cellSame = b.terrainKeys != null
                    && b.scanX == cx && b.scanY == cy && b.scanZ == cz;
            boolean shapeSame = b.parts.size() == 1
                    || (b.lastScanRot != null && rot.dot(b.lastScanRot) > 0.9995f);
            boolean stale = ticks - b.lastScanTick
                    >= TERRAIN_RESCAN_TICKS + (b.id.hashCode() & 15);
            if (cellSame && shapeSame && !moving && !stale) {
                for (long k : b.terrainKeys) keep.add(k);
                continue;
            }

            LongSet mine = mineScratch;
            mine.clear();
            for (RenderPart part : b.parts) {
                org.joml.Vector3f wo = rot.transform(
                        new org.joml.Vector3f(part.offset.x, part.offset.y, part.offset.z));
                float px = p.x + wo.x, py = p.y + wo.y, pz = p.z + wo.z;

                collectSolid(b.world, px, py, pz, addR, wanted, mine);
                collectSolid(b.world, px, py, pz, keepR, null, mine);
            }

            if (moving) {
                // collide along the whole path, not just the ends, or fast bodies tunnel
                double travel = Math.sqrt(vel.x * vel.x + vel.y * vel.y + vel.z * vel.z) * TIME_STEP;
                double far = sweep ? travel + addR : travel;
                double step = sweep ? Math.min(sweepStep, Math.max(0.25, addR)) : far;
                for (double d = step; d <= far; d += step) {
                    double k = d / Math.max(1e-6, travel);
                    collectSolid(b.world,
                            (float) (p.x + vel.x * TIME_STEP * k),
                            (float) (p.y + vel.y * TIME_STEP * k),
                            (float) (p.z + vel.z * TIME_STEP * k),
                            addR, wanted, mine);
                }
            }

            b.terrainKeys = mine.toArray();
            for (long k : b.terrainKeys) keep.add(k);
            b.scanX = cx; b.scanY = cy; b.scanZ = cz;
            b.lastScanRot = new org.joml.Quaternionf(rot);
            b.lastScanTick = ticks;
        }
        for (Long k : wanted.keySet()) keep.add(k);

        Iterator<Map.Entry<Long, Phys.Body>> it = terrain.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, Phys.Body> e = it.next();
            if (!keep.contains(e.getKey().longValue())) {
                space.remove(e.getValue());
                it.remove();
            }
        }

        for (Map.Entry<Long, Location> e : wanted.entrySet()) {
            if (terrain.containsKey(e.getKey())) continue;
            if (terrain.size() >= maxTerrainColliders) break;
            Location bl = e.getValue();
            Material tm = bl.getBlock().getType();
            BlockData tbd = bl.getBlock().getBlockData();

            if (localBoxes(tbd, bl).isEmpty()) continue;

            ShapeVol sv = buildShape(tbd, bl);
            Phys.Body stat = phys.body(sv.shape(), 0f);
            stat.setLocation(new Vector3f(
                    bl.getBlockX() + HALF, bl.getBlockY() + HALF, bl.getBlockZ() + HALF));
            Float fr = materials.frictionOverride(tm);
            Float rr = materials.restitutionOverride(tm);
            stat.friction(fr != null ? fr : config.getFriction());

            stat.restitution(rr != null ? rr : 0f);
            space.add(stat);
            terrain.put(e.getKey(), stat);
        }
    }

    private void collectSolid(World world, float x, float y, float z, int radius,
                              Map<Long, Location> wanted, LongSet keys) {
        int cx = (int) Math.floor(x), cy = (int) Math.floor(y), cz = (int) Math.floor(z);
        for (int dx = -radius; dx <= radius; dx++)
            for (int dy = -radius; dy <= radius; dy++)
                for (int dz = -radius; dz <= radius; dz++) {
                    int bx = cx + dx, by = cy + dy, bz = cz + dz;
                    long key = blockKey(bx, by, bz);

                    boolean solid;
                    if (solidSeen.contains(key)) {
                        solid = solidYes.contains(key);
                    } else if (!chunkReady(world, bx, bz)) {
                        solid = false;
                    } else {
                        solid = world.getBlockAt(bx, by, bz).getType().isSolid();
                        solidSeen.add(key);
                        if (solid) solidYes.add(key);
                    }
                    if (!solid) continue;
                    if (wanted != null) wanted.putIfAbsent(key, new Location(world, bx, by, bz));
                    if (keys != null) keys.add(key);
                }
    }

    private static long blockKey(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38
                | ((long) z & 0x3FFFFFF) << 12
                | ((long) y & 0xFFF);
    }

    private static float rand(float lo, float hi) {
        return (float) ThreadLocalRandom.current().nextDouble(lo, hi);
    }

    private static Vector3f toBullet(Vector v) {
        return new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ());
    }

    private static Vector toBukkit(Vector3f v) {
        return new Vector(v.x, v.y, v.z);
    }

    public void shutdown() {
        awaitStep();
        revertAllReal();
        for (Phys.Joint j : new ArrayList<>(joints)) space.remove(j);
        joints.clear();
        thrusters.clear();
        for (UUID id : new ArrayList<>(bodies.keySet())) destroy(id, false);
        for (Phys.Body stat : terrain.values()) space.remove(stat);
        terrain.clear();
        clearPlayerColliders();
        grabbed.clear();
        grabDistance.clear();
        carryAssist.clear();
        frozen.clear();
        frozenMass.clear();
        floating.clear();
        for (Seat seat : seats.values()) removeSeat(seat);
        seats.clear();
        drivers.clear();
        driveForward.clear();
        driveTurn.clear();
        if (physicsExec != null) {
            physicsExec.shutdownNow();
            physicsExec = null;
        }
        if (workerPool != null) {
            workerPool.shutdownNow();
            workerPool = null;
        }
        dropAllTickets();
    }
}
