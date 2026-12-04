# SkPhysics

Rigid-body block physics for Paper 1.21.11, powered by libbulletjme, with a
Skript addon layer, a `/skp` command and a Java API.

Blocks become real rigid bodies: they fall, tumble, weld into builds, float,
burn, fly and break apart. Builds can be driven, ridden and edited in place.
Player skins can be thrown around as six-limb jointed ragdolls.

## Pages

* [Installation](Installation.md) gets the jar and its Bullet native onto a server.
* [Configuration](Configuration.md) walks the whole `config.yml`.
* [Physics engines](Engines.md) covers bullet, jbullet and jolt, and how to swap them.
* [Ragdolls](Ragdolls.md) covers the three looks, the joints and every ragdoll option.
* [Skript Syntax](Skript-Syntax.md) lists every effect, expression, condition, event and type.
* [Commands](Commands.md) covers `/skp` and the scriptable `/skp api` form.
* [Java API](Java-API.md) is for other plugins talking to the engine.
* [Performance](Performance.md) explains what costs time and which knobs move it.
* [Functional Blocks](Functional-Blocks.md) is the list of blocks the engine gives behaviour to.

## At a glance

* Server: Paper 1.21.11, `api-version: 1.21`
* Java: 21
* Skript: 2.12.2, optional
* Physics: libbulletjme 21.2.1, shaded into the jar
* Native: `Linux64ReleaseSp_libbulletjme.so`, supplied separately
* Permission: `skphysics.use`, op by default

Without Skript installed the plugin still loads: the command and the Java API
work, only the syntax stays unregistered.
