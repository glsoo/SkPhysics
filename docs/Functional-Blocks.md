# Functional blocks

The engine reads the blocks a build is made of and gives some of them
behaviour. Weld the block into a body and it works, no configuration needed.
Every force below is tunable, see [Configuration](Configuration.md).

## Propulsion

* Observer: a thruster. Pushes along the face it points at, scaled by the
  build's core count. `physics.driving.observer-thrust`.
* Piston or sticky piston facing up: a rotor mast. Any slab within
  `physics.rotor.radius` horizontally and `physics.rotor.height` above it
  becomes a blade, and the blades are drawn spinning. Lift scales with blade
  count, so a wider rotor lifts more. A pilot's pitch is the collective and
  their look direction tilts the disc.
* Slab: a wing. Gives lift once the build is moving faster than
  `physics.driving.aero-min-speed`, capped so a build cannot out-lift its own
  weight.
* Redstone block: an engine core. Multiplies thruster, observer and rotor force
  by `1 + cores * physics.modules.core-boost`.

## Lift and hovering

* Fire or soul fire plus at least four wool, with wool the most common block in
  the build: a hot air balloon. One burner carries
  `physics.balloon.blocks-per-burner` blocks. Fill is shown as an action bar
  gauge when you look at a burner. `physics.balloon.wind-x` and `wind-z` drift it.
* Beacon: a hover pad. Holds the build at `physics.hover.height` above whatever
  is under it, scanning down `physics.hover.scan` blocks, and draws a particle
  ring beneath itself.
* Glowstone, sea lantern, shroomlight: lift blocks, a steady upward force per
  block. The list is `physics.lift`.

## Stability and braking

* Target: a gyro. Damps roll and pitch and makes the build self-right.
* Chain: an anchor. Bleeds off both linear and angular speed.
* Hopper: a brake. Bleeds off horizontal speed only, so a build still falls.
* Anvil, chipped anvil, damaged anvil: ballast. A downward force at that block,
  which is how you trim a build nose-up or nose-down.

Anything with a gyro, beacon, rotor or balloon self-rights. Set
`physics.self-right.all-bodies: true` to apply it to every body.

## Controls

* Daylight detector: a seat. Right-click to sit, sneak to get off. Any part can
  be made a seat by hand with `make part 3 of {_body} a seat`.
* Lodestone: the helm. Sit down first, then right-click the helm to drive. WASD
  steers, sprint boosts, sneak exits. With `physics.ownership.enforce` on, only
  the owner may take it.
* Lever, any button, any door, trapdoor or fence gate: these work while welded
  into a moving build. A lever or button switches the observers, beacons,
  pistons, redstone blocks, chains, hoppers, targets and anvils next to it on
  and off, so one lever can cut the engines. An open door stops colliding if
  `physics.interact.door-collision` is on.

## Surfaces

These matter as the ground a body lands on, not as part of the build.

* Ice, packed ice, blue ice, frosted ice: slippery, friction drops to
  `physics.slippery-friction`.
* Slime block: bouncy, restitution rises to `physics.bouncy-restitution`.
* Honey block, soul sand: sticky, friction rises to `physics.sticky-friction`.

All four lists are configurable. A body also holds down real pressure plates in
the world while `physics.pressure-plates.enabled` is on.
