# Physics engines

The simulation underneath is swappable. One line in `config.yml` picks it:

```yaml
physics:
  engine: bullet
```

Change it and restart, or `/skp reload` and respawn whatever is live. An
unknown name warns in console and falls back to bullet, and an engine that
cannot start does the same instead of taking the plugin down with it.

Every engine runs the whole plugin. Welds, ragdoll joints with real swing and
twist limits, hinge and piston motors, ropes, thrusters, balloons, rotors,
build mode, driving and the terrain colliders all work on all three. Pick on
install friction and speed, not features.

## bullet

Real Bullet through libbulletjme, over JNI. The default, and the one the plugin
was built and tuned against.

You have to supply the native yourself, as
`plugins/SkPhysics/Linux64ReleaseSp_libbulletjme.so` from the
[libbulletjme releases](https://github.com/stephengold/Libbulletjme/releases).
That means linux x86-64 only, and the plugin refuses to enable without it and
prints the path it wants.

## jbullet

Bullet 2.72 ported to pure java. No native file, so it runs anywhere java runs,
including windows, macOS and ARM, and there is nothing to download.

It is older and slower than the other two, so it suits a small server or a test
box rather than a busy one.

One thing worth knowing, because it is measurable rather than theoretical: with
a single solver substep and friction above about 0.5 on both bodies, jbullet
lets a falling block pass straight through a static one. It reproduces in plain
jbullet with nothing of this plugin involved. Two substeps fixes it at every
friction, so the backend pins its own internal step to 1/120 and raises the
substep count to match, whatever `physics.sub-steps` says. The cost is that
jbullet ignores a coarser accuracy setting you ask for.

## jolt

[Jolt Physics](https://github.com/jrouwe/JoltPhysics) through jolt-jni, the same
engine Horizon Zero Dawn shipped. The fastest of the three, especially with many
bodies awake at once.

Its native is already inside the jar, so unlike bullet there is nothing to
download and nothing to put in the plugin folder. The bundled native is linux
x86-64 only.

Two differences from Bullet are worth knowing:

* `ragdoll.limb-collision: false` does not take effect. Bullet can switch
  collision off between two bodies that share a joint, and Jolt filters that by
  collision group instead, which the backend does not set up, so ragdoll limbs
  collide with each other whatever the config says.
* `physics.solver.split-impulse` does nothing. Jolt resolves penetration its own
  way and has no equivalent switch, so the setting is ignored rather than
  emulated.

Sleep thresholds are global in Jolt rather than per body, so
`physics.sleep.linear` and `physics.sleep.angular` are read but not applied per
body. `physics.sleep.time` still works.

## Which one

bullet wants a native file you fetch yourself, runs on linux x86-64, is fast,
and does every feature.

jbullet wants nothing, runs anywhere java runs, is the slowest, and does every
feature.

jolt wants nothing because its native is in the jar, runs on linux x86-64, is
the fastest, and does everything except switching off collision between ragdoll
limbs.

Start on bullet if the native is already in place, jolt if you want speed and
one less file to fetch, and jbullet if you are not on linux x86-64.

## Testing a backend

`BackendParityTest` runs the same ten checks against jbullet and jolt: gravity,
resting on a static body, impulses, velocity and rotation round trips, mass and
material read back, mutating a compound shape while it is live, rope, cone,
hinge and piston joints, and sleeping then reviving a body.

```
mvn test -Dtest=BackendParityTest
```

bullet is left out of that run because it needs its native file, which is not in
the repo.
