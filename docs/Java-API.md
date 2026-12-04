# Java API

SkPhysics registers `SkPhysicsApi` as a Bukkit service, so another plugin needs
no compile-time dependency beyond the interface itself. Add SkPhysics as a
`softdepend` or `depend` in your `plugin.yml`.

## Getting the service

```java
SkPhysicsApi physics = SkPhysicsProvider.get();
```

`SkPhysicsProvider.getOrNull()` returns null and `find()` returns an
`Optional<SkPhysicsApi>` if you would rather not throw when the plugin is
absent.

## Spawning

```java
PhysicsBody body = physics.spawn(SpawnOptions.of(location, Material.STONE.createBlockData())
        .velocity(new Vector(0, 1, 0))
        .angularVelocity(new Vector(0, 4, 0))
        .mass(5)
        .friction(0.9)
        .restitution(0.1));
```

`physics.spawn(location, blockData)` is the short form. Options you leave out
fall back to the values in `config.yml`.

## PhysicsBody

```java
UUID id = body.id();
World world = body.world();
Location where = body.location();
BlockData look = body.block();
BlockDisplay display = body.display();
double mass = body.mass();

body.setVelocity(new Vector(0, 2, 0));
body.setAngularVelocity(new Vector(0, 1, 0));
body.applyImpulse(new Vector(0, 8, 0));
body.applyImpulse(new Vector(0, 8, 0), relativePosition);
body.applyForce(new Vector(0, 20, 0));
body.applyTorque(new Vector(0, 5, 0));
body.wake();

if (!body.isRemoved()) body.remove();
```

A body is one rigid body, which may be a single block, a weld of many, or one
limb of a ragdoll. `display()` and `block()` return the first part.

## The engine

```java
Collection<PhysicsBody> all = physics.bodies();
Optional<PhysicsBody> one = physics.body(id);
Optional<PhysicsBody> near = physics.nearest(location, 32);

int live = physics.count();
int cap = physics.capacity();

physics.setRunning(true);
physics.setPlayerPush(true);
physics.setPlayerWalk(true);
physics.clear();

PhysicsConfig cfg = physics.config();
```

`config()` hands back a copy, so changing it does not change the engine. Use
`/skp api config` or edit `config.yml` and reload for that.

## Events

```java
@EventHandler
public void onSpawn(PhysicsBodySpawnEvent event) {
    PhysicsBody body = event.getBody();
    if (body.mass() > 100) event.setCancelled(true);
}

@EventHandler
public void onRemove(PhysicsBodyRemoveEvent event) {
    getLogger().info(event.getBody().id() + " is gone");
}
```

Both live in `dev.glso.skphysics.engine.api.event`.

## Threading

Every API call must be made on the main server thread. With
`physics.threading.async-physics` on, the engine steps Bullet off-thread but
takes the main thread back before any event fires or any API call returns, so
callers never see a half-stepped world.
