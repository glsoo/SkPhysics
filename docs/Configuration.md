# Configuration

`plugins/SkPhysics/config.yml`. Every option below is re-read by `/skp reload`
or by the `reload the physics config` effect, and live bodies survive both.
Missing options are written back with their defaults on start.

`/skp api config key=<path> value=<v> save=true` sets one option from a command
block or another plugin. `/skp api config list=physics.rotor` prints a section.

## physics

### physics.engine

Which simulation runs underneath: `bullet`, `jbullet` or `jolt`. Defaults to
`bullet`. All three run every feature the plugin has, and they differ on install
friction and speed. An unknown name or an engine that will not start falls back
to bullet with a warning. [Physics engines](Engines.md) has the detail, including
the two settings jolt ignores.


The core space.

* `gravity`, `gravity-x`, `gravity-z`: blocks per second squared. The x and z
  terms tilt gravity or act as a constant wind.
* `terrain-radius`: how many blocks of world around each body are turned into
  collision. Larger is safer at speed and much more expensive.
* `sub-steps`: solver steps per tick. More is steadier and costs more.
* `max-bodies`: cap on live bodies, 0 for no cap.
* `restitution`, `friction`: defaults for new bodies.
* `water-density`: kilograms per block. Lighter than this floats, heavier sinks,
  0 turns buoyancy off entirely.
* `air-pockets`: sealed gaps inside a build count as trapped air, so hollow
  hulls ride level instead of rolling.
* `lift-force`: upward force per lift block, see [Functional Blocks](Functional-Blocks.md).
* `water-bob`, `water-particles.*`: surface bobbing and spray.
* `break-force`, `break-max-parts`: impact force that tears parts off a weld and
  how many may leave in one hit.
* `wake-on-block-change`: a world edit near a body wakes it and rebuilds the
  terrain around it.
* `carry-max-speed`, `carry-air-assist`: how riders are carried in carry mode.
* `verbose-native-logs`: let libbulletjme log every body it creates.

### physics.solver, physics.sleep

* `solver.iterations`: Bullet solver iterations, default 10.
* `sleep.linear`, `sleep.angular`, `sleep.time`: thresholds and the delay before
  a resting body is deactivated. `sleep.time: 0` never sleeps anything, which is
  the most expensive setting in the file.
* `sleep.ccd`: continuous collision detection, so fast blocks do not tunnel.

### physics.threading

* `async-physics`: run the Bullet step off the main thread. The render pass then
  trails the step by one tick.
* `parallel-passes`: split the per-body render maths across worker threads.
* `threads`: worker count, 0 means processors minus one.
* `batch-size`: bodies per worker task.
* `big-body-threshold`, `big-body-chunk`: a body with more parts than the
  threshold is split across workers in chunks of this size instead of being
  handed to a single worker.

### physics.render

* `display-lookahead`: ticks the displays are drawn ahead along their velocity,
  which hides the gap between the physics rate and the client's frame rate.
* `smooth-parts`: up to this many parts a body is re-rendered every tick.
  Beyond it, the body renders every nth tick.
* `max-stride`: the largest n above.
* `budget-parts`: a server-wide part budget. Past it, every stride is scaled up.
  0 disables the budget.
* `solid-distance`: past this distance a body is shown as real blocks instead of
  displays, 0 disables it.

### physics.grab, physics.hold

Grab is the physics gun, hold is the press-F pickup.

* `grab.distance`, `grab.min-distance`, `grab.max-speed`, `grab.range`,
  `grab.radius`, `grab.pick-radius`.
* `hold.distance`, `hold.range`.

### physics.seat

* `anticheat-compat`: keeps the seat entity in sync in a way that movement
  checks tolerate.
* `lookahead`, `lookahead-per-speed`, `lookahead-max`: how far ahead of the
  block the seat is placed, which decides how smooth a fast ride feels.
* `max-offset`, `drop`: how far the seat may sit from the block and how far
  below its centre.

### physics.driving

Lodestone helms, see [Functional Blocks](Functional-Blocks.md).

* `accel`, `boost`, `max-speed`: throttle and top speed.
* `turn-accel`, `turn-max`, `turn-release`, `steer-speed`: steering response.
* `forward-friction`, `lateral-grip`: how much a build slides.
* `self-right`, `rot-damp`, `roll-factor`: how hard it fights a roll.
* `thrust-force`, `observer-thrust`: thruster and observer-block push.
* `aero-lift`, `aero-min-speed`: slab lift and the speed it starts at.
* `ascend-op-only`, `level-heading`.

### physics.rotor

Piston masts with slab blades above them, see [Functional Blocks](Functional-Blocks.md).

* `enabled`, `radius`, `height`, `max-blades`: which slabs count as one rotor.
* `lift-per-blade`: lift each blade carries, as a share of the build's weight.
* `spin-rate`, `spin-idle`, `spin-speed-ref`: how fast the blades are drawn
  turning, and how much of that is idle versus speed driven.
* `look-control`, `look-tilt`, `pitch-lift`, `lean-torque`: pilot control.
* `follow-head`, `follow-gain`, `follow-max-yaw`: yaw follows the pilot's head.
* `tilt`, `tilt-speed`, `max-rise`: unpiloted drift and the climb limit.

### physics.balloon, physics.hover, physics.air

* `balloon.burners`: blocks that count as a burner, `FIRE` and `SOUL_FIRE` by
  default. A build needs one burner, four wool, and at least as much wool as
  anything else to fly.
* `balloon.lift`, `blocks-per-burner`, `max-blocks`: how much one burner carries.
* `balloon.max-height`, `max-rise`, `damp`: the ceiling and the climb limit.
* `balloon.wind-x`, `wind-z`: constant drift.
* `hover.height`, `strength`, `damping`, `scan`, `max-accel`, `over-liquids`:
  beacon hovering.
* `hover.particles.*`: the ring under a hovering beacon.
* `air.linear-damping`, `air.angular-damping`: drag on everything.

### physics.modules, physics.self-right

* `modules.ballast-force`, `anchor-damping`, `core-boost`, `brake-damping`,
  `gyro-strength`, `gyro-damping`: anvil, chain, redstone block, hopper and
  target behaviour.
* `self-right.enabled`, `strength`, `damping`, `all-bodies`: whether builds
  right themselves, and whether that applies to every body or only to ones with
  a gyro, beacon, rotor or balloon.

### physics.keep-loaded, physics.dormant-on-unload

* `keep-loaded.enabled`, `radius`, `max-chunks`: hold chunk tickets around live
  bodies so a moving build does not drop out of a loaded area.
* `dormant-on-unload`: when a chunk unloads, bodies in it are frozen to a
  snapshot and restored when it comes back, instead of being deleted.

### physics.interact, physics.ownership, physics.pressure-plates

* `interact.enabled`, `door-collision`, `lever-glow`, `power-stops`: levers,
  buttons and doors built into a body.
* `ownership.enforce`: only a build's owner may drive it.
* `pressure-plates.enabled`, `refresh-ticks`, `touch-tolerance`: bodies can hold
  down world pressure plates.

### physics surfaces

* `surface-effects`: a body takes the feel of whatever it is sitting on.
* `slippery`, `bouncy`, `sticky`, `lift`: material lists.
* `slippery-friction`, `sticky-friction`, `bouncy-restitution`: what those lists
  mean.

## ragdoll

See [Ragdolls](Ragdolls.md) for all of these.

## format

* `format.prefix`: MiniMessage prefix on every message.
* `format.colors.*`: the palette the prefix and messages draw from.

Message text itself lives in `lang.yml`, keyed by name, with `&` colour codes
and `{placeholder}` slots.
