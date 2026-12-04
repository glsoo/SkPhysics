# SkPhysics

real rigid body physics for [paper](https://papermc.io) servers, scriptable from
[skript](https://github.com/SkriptLang/Skript)

Blocks fall over, weld into builds you can drive, break apart when you hit them
hard enough, float, fly on rotors and balloons, and players can be thrown around
as jointed ragdolls wearing their own skin. The simulation is a real rigid body
engine, Bullet or Jolt, not a block update trick

Paper 1.21.11 on java 21. Skript is optional, without it you still get `/skp`
and the java API

## install

Put the jar in `plugins/` and start the server once. It will refuse to enable
and print the path it wants the Bullet native at, which is
`plugins/SkPhysics/Linux64ReleaseSp_libbulletjme.so`. Grab that file from the
[libbulletjme releases](https://github.com/stephengold/Libbulletjme/releases),
drop it there and restart

Or skip that file entirely and pick a different engine, because the simulation
is swappable:

```yaml
physics:
  engine: jolt
```

`jolt` is Jolt Physics, the fastest of the three, and its native is already in
the jar so there is nothing to fetch. `jbullet` is pure java, needs no native
at all and runs on windows, macOS and ARM, at the cost of being the slowest.
`bullet` is libbulletjme and the default. All three run every feature, and
[the wiki page](docs/Engines.md) covers the two settings jolt ignores

```
/skp summon stone 20
/skp stats
```

If nothing falls, check `/skp info`. The engine starts paused and anything that
spawns a body turns it on

## docs

Everything is in the [wiki](../../wiki), or in [docs/](docs/Home.md) if you are
reading this offline. The [skript page](docs/Skript-Syntax.md) has every effect,
expression, condition and event with examples

A taste of it:

```
spawn a physics block of anvil at location of player with velocity vector(0, 8, 0)
make blocks in radius 4 around {_tnt} physical
weld blocks in radius 2 around player together
spawn a ragdoll of player at player's location using heads
connect {_door} to {_frame} with a hinge around axis vector(0, 1, 0)
explode physics bodies at location of player with power 25
```

## how it works

Every body is one rigid body in Bullet with a block display entity per block
drawn on top of it. The world around each body is turned into static colliders
every tick, out to `terrain-radius`, cached per body and rebuilt when it moves
or when somebody changes a block nearby

The engine reads what a build is made of and gives some blocks jobs. An observer
is a thruster, a piston facing up with slabs above it is a rotor, fire plus wool
is a balloon, a beacon hovers, a lodestone is the helm, a daylight detector is a
seat, anvils are ballast, chains anchor, hoppers brake. Levers and doors welded
into a build still work while it moves. The full list is in the
[wiki](docs/Functional-Blocks.md)

## going fast

A body cannot outrun the terrain it collides with, so fast things used to fall
through the world. Now the engine collides along the whole path a body will
cover in a tick instead of only where it starts and ends, loads the chunks ahead
of it asynchronously before it gets there, holds a body still rather than
letting it drop through a chunk that has not generated yet, and clamps speed to
`physics.limits.max-speed` which defaults to 60 blocks a second. At
`terrain-radius: 3` that is exactly as fast as the collision can keep up with,
so raise both together or neither

## not crashing your server

`physics.limits` is the part worth reading before you let players near it. There
are caps on parts per body, parts in total and terrain colliders, a speed and
spin clamp, and a watchdog that stops the engine and says so in console if one
solver step runs long for 40 ticks straight. Bodies whose position or speed has
gone to NaN are dropped instead of being handed to the solver, which is what
used to take the whole server down

Nothing here deletes your blocks if it refuses. A weld that is too big is turned
down before the blocks come out of the world

Ragdolls are the most expensive thing in here. Set `ragdoll.lifetime` so they
clean themselves up

## messages

Nothing is hardcoded. Every line goes through `lang.yml` first and falls back to
the built in wording. Lines with no entry yet get collected into `lang-auto.yml`
on shutdown so you can copy the ones you want into `lang.yml` and reword them.
An empty string mutes a line

`config.yml` has `format.prefix` and a `format.colors` palette you can use from
any message with `{c:name}`. MiniMessage and the old section sign codes both
work

## layout

```
engine/          the simulation, tools, ragdolls, the command
engine/api/      the java API, registered as a bukkit service
skript/          types, effects, expressions, conditions, events
format/          the one place every message goes through
```

## java API

```java
SkPhysicsApi physics = SkPhysicsProvider.get();
PhysicsBody body = physics.spawn(SpawnOptions.of(location, Material.STONE.createBlockData())
        .velocity(new Vector(0, 1, 0))
        .mass(5));
```

`spawn` returns null if a limit says no. `PhysicsBodySpawnEvent` and
`PhysicsBodyRemoveEvent` fire for every body from any source, and the spawn one
is cancellable, so that is the place to put your own rules

## build

```
mvn package
```

All three engines are shaded in, so `target/SkPhysics-1.0.0.jar` is the only
file you need. `mvn test` runs the checks, and
`mvn test -Dtest=BackendParityTest` runs the same ten physics checks against
jbullet and jolt
