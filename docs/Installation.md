# Installation

## Requirements

* Paper 1.21.11 or a fork of it. Spigot alone is not enough: the plugin uses
  Paper's display-entity, input and teleport-flag APIs.
* Java 21.
* A Linux x86-64 server, because of the Bullet native below.
* Skript 2.12.2 if you want the syntax. It is a soft dependency.

## Build

```
mvn package
```

The shaded jar lands at `target/SkPhysics-1.0.0.jar`. libbulletjme is shaded
into it, so no library install is needed. `target/original-SkPhysics-1.0.0.jar`
is the unshaded build and is not the one to deploy.

## Install

1. Drop `SkPhysics-1.0.0.jar` into `plugins/`.
2. Start the server once. It will fail to enable and tell you the exact path it
   wants the native at, then disable itself. That is expected.
3. Download `Linux64ReleaseSp_libbulletjme.so` from the
   [libbulletjme releases](https://github.com/stephengold/Libbulletjme/releases)
   and put it at `plugins/SkPhysics/Linux64ReleaseSp_libbulletjme.so`.
4. Restart.

On success the log says `Physics engine online; API registered.` and, with
Skript present, `Skript syntax registered.`

The native is copied to a uniquely named file under
`plugins/SkPhysics/.natives/` before loading, so a reload never loads the same
shared object twice. Stale copies there are cleaned on every start.

## First checks

```
/skp summon stone 20
/skp stats
/skp clear
```

If `summon` does nothing, check that the engine is running with `/skp info`.
The engine starts paused and any spawn turns it on.

## Updating

Config files are merged, not overwritten. On start, any option missing from
`config.yml` is written back with its default and the rest of your file is kept,
so a new version never silently drops your tuning. `/skp reload` re-reads
`config.yml` and `lang.yml` and keeps live bodies.
