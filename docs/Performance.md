# Performance

Start with `/skp stats`. It reports body and block counts, the physics step rate
and time, server TPS and MSPT, how the per-body maths split across cores, and
every setting named below. `/skp threads` adds a live action bar of the split.

## What actually costs time

In rough order on a busy server.

1. Part count, not body count. A thousand single blocks and one thousand-part
   weld are not the same shape of cost, but both scale with parts.
2. Terrain collision. Each body turns the world around itself into static
   colliders, `(2 * terrain-radius + 1)` cubed cells per part scanned, cached
   per body and rescanned when it moves or the world changes.
3. The render pass. Every part is a display entity that gets a teleport and
   sometimes a transformation every tick.
4. Bodies that never sleep. A body resting on the ground costs almost nothing
   once Bullet deactivates it, and full price if it cannot.

## Knobs that move the needle

Sleep, the cheapest win.

```
physics:
  sleep:
    linear: 0.6
    angular: 1.0
    time: 0.5
```

`time: 0` disables sleeping entirely and is the single most expensive setting in
the file. Raising the thresholds lets more bodies settle sooner.

Terrain.

```
physics:
  terrain-radius: 3
```

Dropping it to 2 is a large saving and the usual first move. Below 2, fast
bodies start to clip through walls, which `sleep.ccd` only partly covers.

Render budget, for servers with many parts in the air at once.

```
physics:
  render:
    smooth-parts: 64
    max-stride: 4
    budget-parts: 0
    display-lookahead: 1.0
```

Up to `smooth-parts`, a body re-renders every tick. Past it, it re-renders every
nth tick with n capped by `max-stride`, and the displays interpolate across the
gap, which is what `display-lookahead` smooths. `budget-parts` is a server-wide
cap that raises every stride once the total is exceeded, so load degrades
gradually instead of dropping frames. Rotors always render every tick.

Threads.

```
physics:
  threading:
    parallel-passes: true
    threads: 0
    batch-size: 64
    big-body-threshold: 200
    big-body-chunk: 48
    async-physics: false
```

`parallel-passes` splits the per-body render maths across workers and is safe to
leave on. A body with more parts than `big-body-threshold` is split across
workers itself rather than being handed to one. `async-physics` moves the Bullet
step off the main thread, which helps most when the step is the bottleneck
rather than the render pass, at the cost of the render pass trailing by a tick.

Solver.

```
physics:
  sub-steps: 4
  solver:
    iterations: 10
```

Both trade steadiness for time. Lowering sub-steps to 2 is noticeable on tall
stacks and jointed things like ragdolls, so lower iterations first.

Caps.

```
physics:
  max-bodies: 0
  break-max-parts: 4
```

A `max-bodies` cap is the bluntest and most reliable protection against a script
in a loop.

## Ragdolls

Each ragdoll is six bodies and five joints, and on the `heads` look also thirty
item displays. They are the most expensive thing the plugin spawns.

* Set `ragdoll.lifetime` so they clean themselves up.
* Leave `ragdoll.limb-collision` off.
* Prefer `heads` over `voxels` on a busy server: a voxelised limb is many parts,
  a head is one display.

## Chunk loading

```
physics:
  keep-loaded:
    enabled: false
    radius: 1
    max-chunks: 400
  dormant-on-unload: true
```

`keep-loaded` holds chunk tickets around live bodies so a moving build does not
fall out of a loaded area, at the cost of keeping those chunks loaded.
`dormant-on-unload` is the cheaper half: when a chunk unloads, bodies in it are
snapshotted and frozen, then restored when it comes back, so nothing is lost
without paying to keep the world loaded.

## Where the per-tick work went

Material driven behaviour, which blocks are burners, wings, masts, modules or
lift, is worked out once per body and cached, then invalidated when its parts or
one of its blocks change. The passes for lift, modules, rotors, aerodynamics,
balloons and burner glow skip a body outright when it has none of what they act
on, so a yard full of plain stone costs almost nothing beyond the solver and the
render pass. Water lookups are cached per tick alongside the terrain lookups,
and ray picks reject a whole body by its cached bound radius before testing any
of its parts.
