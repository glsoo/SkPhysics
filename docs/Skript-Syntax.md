# Skript syntax

Needs Skript 2.12.2. If Skript is missing the plugin still loads and only the
syntax is skipped, so `/skp` and the Java API keep working.

Every entry below has what it does, three examples and the details worth
knowing. Anything in square brackets in a pattern is optional.

## The physics body type

`physics body`, plural `physics bodies`. One body is one rigid thing: a single
loose block, a whole welded build, or one limb of a ragdoll.

A body prints and parses as its UUID, so you can keep one in a variable, in a
list, or in a persistent variable across a restart and look it up later.
`delete {_body}` and `reset {_body}` both remove it.

```
set {_b} to last spawned physics body
set {bodies::%uuid of {_b}%} to {_b}
delete {_b}
```

If a body has been removed the variable still holds it, and every effect on it
does nothing.

## Effects

### `spawn [a] physics block [of] %blockdata% at %locations% [with velocity %-vector%] [with mass %-number%]`

Drops a loose block into the world as a real rigid body that falls and tumbles.

```
spawn a physics block of stone at location of player
spawn a physics block of sand at player's location with velocity vector(0, 8, 0)
spawn physics block of anvil at {_spot} with velocity vector(2, 4, 0) with mass 40
```

With no mass given the weight comes from the material, so an anvil is heavy and
wool is light. Velocity is optional too. Pass a list of locations and you get a
body at each one.

### `(make|turn) %blocks% (physical|into physics blocks)`

Takes blocks that are already in the world and turns each one loose where it
stands.

```
make blocks in radius 3 around player physical
turn blocks in radius 2 around {_bomb} into physics blocks
make all blocks in radius 5 around location of event-block physical
```

Removes the blocks and spawns one body per block, keeping each block's
rotation. Stops when it runs out of parts.

### `weld %blocks% [together] [into [a] physics body]`

Fuses many world blocks into one rigid body that moves as a single object.

```
weld blocks in radius 2 around player together
weld {_cells::*} into a physics body
weld blocks in radius 4 around {_ship} together
```

One body, one velocity, one mass, shaped exactly like the blocks you fed it.
Functional blocks inside start working straight away, so a weld with a
lodestone in it can be driven. Over `physics.limits.max-parts-per-body` it
refuses, and the blocks stay standing.

### `apply impulse %vector% to %physicsbodies%` and `push %physicsbodies% with [impulse] %vector%`

Gives a body an instant kick, like being hit.

```
apply impulse vector(0, 10, 0) to {_body}
push all physics bodies with impulse vector(0, 4, 0)
apply impulse (vector from player's location to {_body}'s physics location) to {_body}
```

Speed changes immediately, and heavier bodies move less for the same impulse.
Force is the one for a steady push.

### `apply force %vector% to %physicsbodies%`

Pushes a body steadily rather than hitting it once.

```
apply force vector(0, 20, 0) to {_body}
apply force vector(5, 0, 0) to physics bodies near {_fan} within 6 blocks
apply force vector(0, 30, 0) to {_balloon}
```

One line on its own barely moves anything, because the push only lasts the
tick. It belongs in a loop or a periodic event.

### `apply torque %vector% to %physicsbodies%`

Spins a body around an axis instead of moving it.

```
apply torque vector(0, 8, 0) to {_body}
apply torque vector(0, 20, 0) to {_wheel}
apply torque vector(3, 0, 3) to all physics bodies
```

The vector is the axis, its length the strength. `vector(0, 1, 0)` spins a body
flat, the sideways axes tumble it.

### `wake [up] %physicsbodies%`

Wakes a body the solver has put to sleep so it starts reacting again.

```
wake up {_body}
wake all physics bodies
wake up physics bodies near location of player within 10 blocks
```

A body that has sat still for a moment gets deactivated, which is why a stack
sometimes ignores a block landing beside it. Forces wake bodies on their own,
so this is for when you change the world around a sleeping one.

### `freeze %physicsbodies%` and `thaw %physicsbodies%`

Locks a body in place without deleting it, or lets it go again.

```
freeze {_body}
freeze all physics bodies
thaw physics bodies near location of player within 8 blocks
```

Position and angle hold exactly, and gravity and hits do nothing. A frozen body
is close to free to simulate.

### `thaw [all] physics bodies`

Unfreezes everything in one line.

```
thaw all physics bodies
thaw physics bodies
on load:
    thaw all physics bodies
```

Clears the frozen state everywhere, including bodies a crashed script left
stuck.

### `clear [all] physics bodies`

Deletes every body on the server.

```
clear all physics bodies
clear physics bodies
every 10 minutes:
    clear all physics bodies
```

Nothing cleans itself up unless you set a lifetime, so this is the reset. Build
blocks are not written back to the world, so land them first if you want them.

### `explode physics [bodies] (at|around) %location% [with power %-number%] [within %-number% [blocks]]`

Throws every nearby body away from a point, with the push fading over distance.

```
explode physics bodies at location of player
explode physics bodies around {_tnt} with power 25
explode physics at location of event-entity with power 15 within 8 blocks
```

Power defaults to 12, radius to 16 blocks. The push carries some lift, so
things fly rather than slide. Only bodies that already exist move, so `make
blocks in radius 4 around {_tnt} physical` has to come first if you want a
crater.

### `shatter %physicsbodies%`

Breaks a welded body apart into its separate blocks.

```
shatter {_body}
shatter physics body player is looking at
shatter all physics bodies
```

Every block becomes its own body at the speed it was already going. A single
block body is left alone. A 500 block build turns into 500 bodies.

### `glue %physicsbody% to %physicsbody%`

Merges two bodies into one rigid body permanently.

```
glue {_a} to {_b}
glue last spawned physics body to {_ship}
glue physics body player is looking at to {_platform}
```

Unlike a joint there is no give at all. The merged body keeps the first one's
identity, so `last spawned physics body` picks it up.

### `(connect|join) %physicsbody% to %physicsbody% with [a] (rope|hinge|piston|thruster) [joint] [(around|on) [axis] %-vector%] [with motor]`

Links two bodies with a joint that still lets them move relative to each other.

```
connect {_anchor} to {_sign} with a rope joint
join {_door} to {_frame} with a hinge around axis vector(0, 1, 0)
connect {_base} to {_arm} with a piston joint with motor
```

A rope holds a distance and swings, a hinge turns on one axis, a piston slides
along one, a thruster pushes along it. `with motor` makes a hinge or piston
drive itself instead of waiting to be pushed.

### `set physics (mass|bounce|friction|thrust|lift|speed cap) of %physicsbodies% to %number%`

Changes one tuning value on a body without touching the config.

```
set physics mass of {_body} to 40
set physics bounce of {_body} to 0.9
set physics speed cap of {_ship} to 30
```

Six values, all per body: `mass` is weight, `bounce` is restitution from 0 to
1, `friction` grips, `thrust` scales thrusters and rotors, `lift` scales
balloons and lift blocks, and `speed cap` is a speed limit. The same six read
and write as expressions.

### `land %physicsbodies% [into the world]`

Writes a body back into the world as real blocks and removes the body.

```
land {_body}
land {_body} into the world
land all physics bodies
```

Blocks snap to the nearest grid cell and the nearest right angle, so a tilted
build straightens on the way down. Nothing about a body survives a restart,
which makes this the only way a build becomes permanent.

### `paint %physicsbodies% [part %-number%] (with|as) %blockdata%`

Changes what a body looks like without changing how it moves.

```
paint {_body} with redstone_block
paint {_body} part 3 with glass
paint all physics bodies as barrier
```

Leaving the part out paints part 0. Shape, mass and collision are untouched, so
this is only how the body looks. Functional blocks are the exception: paint a
redstone block on and the build really does gain an engine core.

### `duplicate %physicsbodies%` and `copy %physicsbodies%`

Makes another body just like this one.

```
duplicate {_body}
copy physics body player is looking at
duplicate all physics bodies
```

`duplicate` hands back a still copy. `copy` brings rotation, spin and tuning
with it. Both land in `last spawned physics body`.

### `unweld part %number% of %physicsbody%`

Knocks one block off a welded body so it becomes its own body.

```
unweld part 0 of {_body}
unweld part 5 of {_ship}
unweld (physics part player is looking at) of (physics body player is looking at)
```

The build carries on welded and moving, and the freed block leaves with the
speed it had at that spot. Feed it `physics part %player% is looking at` to let
players pull a build apart by hand.

### `(delete|remove) part %number% of %physicsbody%`

Deletes one block of a body outright.

```
remove part 0 of {_body}
delete part 2 of {_ship}
remove (physics part player is looking at) of (physics body player is looking at)
```

Nothing is left behind. Take the last part and the body goes with it.

### `make part %number% of %physicsbody% a seat`

Marks one block of a body as a place players can sit.

```
make part 0 of {_body} a seat
make part 3 of {_ship} a seat
make (physics part player is looking at) of {_cart} a seat
```

Daylight detectors are seats already. This makes any block one, so a chair can
look like a chair. Right click to sit, sneak to get off.

### `highlight %physicsbodies% [off]`

Puts a glowing outline on a body so it can be seen through walls.

```
highlight {_body}
highlight {_body} off
highlight physics bodies near location of player within 20 blocks
```

Visual only, everyone sees it, and `off` takes it away.

### `toggle (float|antigravity) (on|for) %physicsbodies%`

Switches gravity off for one body so it hangs in the air.

```
toggle float on {_body}
toggle antigravity for {_platform}
toggle float for physics bodies near player within 5 blocks
```

Gravity stops, nothing else does: a floating body still collides and can still
be shoved. It bleeds off speed slowly, so it settles instead of drifting.
Calling it again turns it off.

### `toggle build mode (on|for) %physicsbodies%`

Lets players edit a body block by block while it is live.

```
toggle build mode on {_body}
toggle build mode for {_ship}
toggle build mode on last spawned physics body
```

Left click takes a block off, right click adds one, and the face you are aiming
at lights up. Anyone in reach can edit it, so switch it off when you are
finished.

### `toggle thruster on %physicsbodies% [(along|towards) %-vector%]`

Gives a body a constant push in a direction.

```
toggle thruster on {_body}
toggle thruster on {_rocket} along vector(0, 1, 0)
toggle thruster on {_ship} towards (direction of player)
```

No vector means straight up. The direction is world space and does not turn
with the body, so a rocket that tips over keeps pushing the way it started.
`physics.driving.thrust-force` sets the strength, and a second call switches it
off.

### `(start|stop) [the] physics engine`

Runs or pauses the whole simulation.

```
start the physics engine
stop the physics engine
on unload:
    stop the physics engine
```

Stopped means held in place, not cleared. Spawning starts the engine by itself,
so stop is the half you actually need.

### `give [the] physics %string% tool to %players%` and `give %players% [the] physics %string% tool`

Hands a player one of the built in physics tools.

```
give the physics "gun" tool to player
give player the physics "weld" tool
give the physics "freezeray" tool to all players
```

Fourteen of them: `gun`, `wand`, `weld`, `glue`, `freezeray`, `dupe`,
`painter`, `antigrav`, `magnet`, `rope`, `hinge`, `piston`, `thruster`, `seat`.
The gun grabs and throws, the wand turns world blocks loose, and the joint
tools click two bodies together.

### `spawn [a] ragdoll of %offlineplayer% at %location% [(using|with) (heads|voxels|blocks)] [with velocity %-vector%]`

Throws a six limb jointed ragdoll wearing somebody's skin.

```
spawn a ragdoll of player at location of player
spawn ragdoll of {_victim} at {_spot} using heads with velocity vector(0, 6, 0)
spawn a ragdoll of player at player's location using blocks
```

`heads` pulls the real skin through MineSkin and needs an API key. `voxels`
builds the limbs from colour matched blocks, `blocks` is the plain fallback,
and leaving the look out follows `ragdoll.default-look`. The six limbs land in
`last spawned ragdoll`. Nothing else the plugin spawns costs as much, so give
them a `ragdoll.lifetime`.

### `clear physics bodies (near|around) %location% [within %-number% [blocks]]`

Deletes every body close to a point instead of all of them.

```
clear physics bodies near location of player
clear physics bodies around {_arena} within 30 blocks
clear physics bodies near {_spawn} within 5 blocks
```

16 blocks unless you say otherwise. Bodies outside the radius are untouched,
which `clear all physics bodies` cannot manage.

### `freeze physics bodies (near|around) %location% [within %-number% [blocks]]`

Locks every body near a point in place.

```
freeze physics bodies near location of player
freeze physics bodies around {_arena} within 25 blocks
freeze physics bodies near {_door} within 4 blocks
```

16 blocks by default, and `thaw all physics bodies` or a body by body thaw
releases them.

### `land physics bodies (near|around) %location% [within %-number% [blocks]]`

Writes every body near a point back into the world as real blocks.

```
land physics bodies near location of player
land physics bodies around {_build} within 20 blocks
land physics bodies near {_site} within 10 blocks
```

`land` does one body, this does an area. Same grid and right angle snapping,
same 16 block default.

### `set physics (mass|bounce|friction|thrust|lift|speed cap) of bodies (near|around) %location% [within %-number% [blocks]] to %number%`

Changes a tuning value on every body near a point.

```
set physics mass of bodies near location of player to 2
set physics bounce of bodies around {_arena} within 20 blocks to 0.9
set physics friction of bodies near {_ice} within 8 blocks to 0.05
```

Same six properties as the single body form, applied to everything inside 16
blocks by default.

### `make %players% grab [the] [physics] body [they are] (looking at|targeted)`

Picks up whatever body the player is aiming at, as if they used the physics gun.

```
make player grab the physics body they are looking at
make all players grab the body they are targeted
make {_builders::*} grab the physics body they are looking at
```

The body hangs in front of the player and tracks their aim until something
drops it, glowing while held. What the physics gun does, without the gun in
their inventory.

### `(drop|release) [the] [physics] (body|bodies) [held by] %players%`

Lets go of whatever the player is holding.

```
drop the physics body held by player
release the bodies held by all players
drop the physics body held by {_p}
```

Whatever speed the body had while being swung it keeps, so letting go mid swing
throws it. Run it on quit and on death too, or a body stays stuck to a player
who left.

### `make %players% sit (on|in) [the] [physics] body [they are] (looking at|targeted) [within %-number% [blocks]]`

Seats the player on the body they are aiming at.

```
make player sit on the physics body they are looking at
make player sit in the body they are targeted within 10 blocks
make all players sit on the physics body they are looking at
```

24 blocks by default. The part has to be a seat, so a daylight detector or
something marked with `make part 3 of {_body} a seat`. Riders move with the
body and sneak to get off.

### `(unseat|eject) %players%`

Gets a player off whatever they are sitting on.

```
unseat player
eject all players
unseat {_riders::*}
```

Deleting a body already drops its riders safely. This is for the times you want
to pick the moment.

### `toggle (glow|float|antigravity) (on|for) all physics bodies [off]`

Switches glow or gravity for everything at once.

```
toggle glow on all physics bodies
toggle glow on all physics bodies off
toggle float on all physics bodies
```

Sets a state instead of flipping each body one by one, so `off` really is off
everywhere.

### `reload [the] physics (config|engine)`

Re-reads `config.yml` and `lang.yml` without a restart.

```
reload the physics config
reload the physics engine
command /physreload:
    trigger:
        reload the physics config
```

Live bodies survive it. The limits, the ragdoll joints and `lang.yml` are all
re-read.

## Expressions

### `[all] physics bodies`

Every body the engine is simulating, in every world.

```
send "%size of all physics bodies% bodies live"
loop all physics bodies:
    apply impulse vector(0, 2, 0) to loop-value
delete all physics bodies where [part count of input > 100]
```

Every body in every world. `size of` works, `physics body count` is cheaper.

### `(nearest|closest) physics body (to|at) %location% [within %-number% [blocks]]`

The single closest body to a point.

```
set {_b} to nearest physics body to location of player
set {_b} to closest physics body to {_turret} within 30 blocks
apply impulse vector(0, 10, 0) to nearest physics body to location of player
```

32 blocks by default, and nothing comes back if nothing is in range.

### `physics bodies (near|around) %location% [within %-number% [blocks]]`

Every body within a radius of a point.

```
loop physics bodies near location of player within 10 blocks:
    highlight loop-value
send "%size of physics bodies around {_arena} within 30 blocks% in the arena"
apply force vector(0, 15, 0) to physics bodies near {_fan} within 6 blocks
```

16 blocks by default. Beats looping everything and filtering on distance
yourself.

### `physics body with id %string%`

Looks a body up from its UUID text.

```
set {_b} to physics body with id {saved::ship}
if physics body with id {_text} is set:
    send "still alive"
set {_b} to physics body with id "%{_uuid}%"
```

Nothing comes back if the id is malformed or the body has gone, so it works as
an existence check. This is what carries a body through anything that only
holds text: a command argument, a sign, an item tag.

### `last spawned physics body`

The body your script spawned most recently.

```
spawn a physics block of stone at location of player
set {_b} to last spawned physics body
toggle float on last spawned physics body
```

Spawning, welding, gluing and duplicating all set it. Per server and not per
script, so read it on the next line and not after a wait.

### `last spawned ragdoll`

The limbs of the ragdoll your script spawned most recently, as a list.

```
spawn a ragdoll of player at location of player
set {_limbs::*} to last spawned ragdoll
apply impulse vector(0, 8, 0) to last spawned ragdoll
```

All six limbs at once, so a single impulse throws the whole body. Limbs that
get removed leave the list. A skin download can delay the spawn, so read it in
the same tick or keep it somewhere.

### `physics body %player% is looking at [within %-number% [blocks]]` and `physics body (looked at|targeted) by %player% [within %-number% [blocks]]`

The body under the player's crosshair.

```
set {_b} to physics body player is looking at
set {_b} to physics body targeted by player within 50 blocks
shatter physics body player is looking at within 10 blocks
```

24 blocks by default. A real ray trace against each body's blocks rather than
an approximation, so aiming through a gap between two blocks misses.

### `physics part %player% is looking at [within %-number% [blocks]]`

Which block of a body the player is aiming at, as a number.

```
set {_i} to physics part player is looking at
remove (physics part player is looking at) of (physics body player is looking at)
paint (physics body player is looking at) part (physics part player is looking at) with glass
```

Numbers start at 0 and are the same ones the part effects want. Nothing comes
back when the player is not aiming at a body.

### `limbs of %physicsbody%` and `%physicsbody%'s limbs`

All six limbs of the ragdoll a limb belongs to.

```
set {_limbs::*} to limbs of {_ragdoll}
loop limbs of (physics body player is looking at):
    highlight loop-value
freeze limbs of {_ragdoll}
```

Hand it any limb and you get the whole ragdoll. Anything that is not a ragdoll
gives an empty list, which doubles as a test.

### `%string% limb of %physicsbody%`

One named limb of a ragdoll.

```
set {_head} to "head" limb of {_ragdoll}
apply impulse vector(0, 12, 0) to "left arm" limb of {_ragdoll}
remove part 0 of ("right leg" limb of {_ragdoll})
```

`torso`, `head`, `left arm`, `right arm`, `left leg`, `right leg`. `body`,
`chest`, `skull`, `larm`, `rarm`, `lleg` and `rleg` all work too, and an
underscore stands in for a space.

### `[all] [physics] limb names`

The six canonical limb names as text.

```
loop all physics limb names:
    send loop-value
send "%all limb names%"
set {_random} to random element out of all physics limb names
```

Exactly the names the named limb expression takes. Keeps the list out of your
menus and tab completions.

### `physics body (count|capacity)`

How many bodies are live and how many are allowed.

```
send "%physics body count% of %physics body capacity%"
if physics body count > 200:
    clear all physics bodies
while physics body count < 50:
    spawn a physics block of stone at {_spot}
```

Capacity is `physics.max-bodies`, and 0 means uncapped. A count check in front
of a spawn loop is the cheapest guard there is against a script taking the
server down.

### `physics stats`

The same readout as `/skp stats`, as a list of lines.

```
send physics stats to player
loop physics stats:
    send loop-value to console
set {_lines::*} to physics stats
```

Body and block counts, step rate and time, thread split, solver settings, mode
flags. Already coloured.

### `physics (tps|step time)`

How fast the solver is running and how long one step takes.

```
if physics tps < 15:
    clear all physics bodies
send "step %physics step time%ms"
if physics step time > 40:
    stop the physics engine
```

The tps is the physics step rate and has nothing to do with the server's. The
step time is a rolling average in milliseconds.

### `physics gravity`

The engine's gravity vector, which you can set and reset.

```
set physics gravity to vector(0, -3, 0)
reset physics gravity
send "%physics gravity%"
```

Server wide, not per body. Sideways components act like a constant wind, so
`vector(2, -9.81, 0)` drifts everything east as it falls. Reset goes back to
the config value.

### `physics time scale`

How fast the simulation runs compared to real time.

```
set physics time scale to 0.25
set physics time scale to 1
send "running at %physics time scale%x"
```

0.1 to 3, clamped. Under 1 is slow motion, over 1 is fast forward, and the
server tick rate never changes.

### `mineskin key`

The MineSkin API key used for ragdoll heads.

```
set mineskin key to "your-key"
if mineskin key is not set:
    send "heads are off, ragdolls will use blocks"
delete mineskin key
```

It writes to the config, so it survives a restart. Without one, `heads` quietly
becomes `blocks`.

### `physics (engine|player push|player walk|solid mode|hybrid mode|carry mode|weight map) [state]`

The engine's toggles, as booleans you can read and set.

```
set physics player walk state to true
if physics engine state is false:
    start the physics engine
set physics weight map state to true
```

`player push` lets players shove bodies and `player walk` lets them stand on
them. `solid` and `hybrid` swap displays for real blocks at a distance, `carry`
moves riders with the body, and `weight map` tints everything by mass.

### `[physics] velocity of %physicsbodies%` and `%physicsbodies%'s [physics] velocity`

How fast a body is moving and in which direction, settable.

```
set {_v} to physics velocity of {_body}
set physics velocity of {_body} to vector(0, 20, 0)
if length of (velocity of {_body}) > 30:
    freeze {_body}
```

Setting it replaces the motion outright, where an impulse adds to it.
`vector(0, 0, 0)` is a dead stop. `physics.limits.max-speed` clamps whatever
you ask for.

### `angular velocity of %physicsbodies%` and `%physicsbodies%'s angular velocity`

How fast a body is spinning, settable.

```
set {_spin} to angular velocity of {_body}
set angular velocity of {_body} to vector(0, 10, 0)
set angular velocity of all physics bodies to vector(0, 0, 0)
```

Axis and rate in one vector. Zero stops a tumble without freezing the body,
and `physics.limits.max-spin` is the ceiling.

### `mass of %physicsbodies%` and `%physicsbodies%'s mass`

What a body weighs, settable.

```
send "%mass of {_body}% kg"
set mass of {_body} to 40
if mass of {_body} > 100:
    send "too heavy to lift"
```

It comes from the blocks: a weld outweighs a single block, an anvil outweighs
wool. Setting it clamps at a minimum so nothing ends up weightless.

### `physics (mass|bounce|friction|thrust|lift|speed cap) of %physicsbodies%`

Any one of a body's tuning values, readable and settable with real numbers.

```
set physics bounce of {_body} to 0.9
send "thrust is %physics thrust of {_ship}%"
set physics speed cap of {_cart} to 12
```

`bounce` is restitution from 0 to 1, `friction` grips, `thrust` scales
thrusters and rotors, `lift` scales balloons and lift blocks, and `speed cap`
is a per body limit where 0 means none. `mass` is the same number `mass of`
gives, and `restitution` is accepted for `bounce`.

### `physics glow of %physicsbodies%`

Whether a body has a glowing outline, readable and settable.

```
set physics glow of {_body} to true
if physics glow of {_body} is true:
    send "already marked"
set physics glow of (physics bodies near player within 10 blocks) to false
```

Same outline as the `highlight` effect, except this one reads back and takes
an exact state rather than flipping.

### `id of %physicsbodies%` and `%physicsbodies%'s id`

The body's UUID as text.

```
set {saved::ship} to id of {_body}
send "id is %id of {_body}%"
set {_b} to physics body with id {saved::ship}
```

Pairs with `physics body with id`. A persistent variable will hold it, though
the body itself is gone after a restart.

### `[physics] location of %physicsbodies%` and `%physicsbodies%'s [physics] location`

Where a body is right now.

```
send "%physics location of {_body}%"
set {_dist} to distance between player and (physics location of {_body})
teleport player to (physics location of {_body})
```

The live centre, updated every tick. Not where you spawned it.

### `block [data] of %physicsbodies%` and `%physicsbodies%'s block [data]`

What the body's first block looks like, settable.

```
send "%block data of {_body}%"
set block data of {_body} to redstone_block
if block of {_body} is stone:
    send "just a rock"
```

Writing to it repaints part 0, exactly as `paint {_body} with ...` does, and
the physics does not notice.

### `block [data] of part %number% of %physicsbody%`

What one specific block of a body looks like.

```
send "%block data of part 0 of {_body}%"
if block data of part (physics part player is looking at) of {_body} is glass:
    send "that is the window"
set {_mat} to block of part 3 of {_ship}
```

Numbers start at 0, and a number the body does not have gives nothing. Pair it
with the looked at part and a script can tell which block got hit.

### `part count of %physicsbodies%` and `%physicsbodies%'s part count`

How many blocks a body is made of.

```
send "%part count of {_body}% blocks"
if part count of {_body} > 500:
    send "that is a big ship"
if part count of {_body} is 1:
    send "single block"
```

One for a loose block, the block count for a weld. Shatter and duplicate both
multiply by it.

### `balloon fill of %physicsbodies%` and `%physicsbodies%'s balloon fill`

How inflated a hot air balloon build is, from 0 to 1.

```
send "%balloon fill of {_balloon} * 100%%"
if balloon fill of {_body} < 0.5:
    send "add another burner"
if balloon fill of {_body} is 1:
    send "fully inflated"
```

Zero for anything that is not a balloon. It weighs burners against the size of
the build, so a big envelope with one fire sits part full and climbs badly.

### `display of %physicsbodies%` and `%physicsbodies%'s display`

The block display entity that draws the body's first part.

```
set {_d} to display of {_body}
set glowing of (display of {_body}) to true
send "%uuid of (display of {_body})%"
```

A real entity, so every block display thing Skript can do works: glow colour,
brightness, view range. Position and transformation belong to the engine and
get overwritten next tick.

### `owner of %physicsbodies%` and `%physicsbodies%'s owner`

Which player is allowed to drive a build, settable and deletable.

```
set owner of {_ship} to player
delete owner of {_ship}
if owner of {_ship} is not player:
    send "not your ship"
```

With `physics.ownership.enforce` on only the owner takes the helm, and an
unowned build is anyone's. It holds an offline player, so logging out does not
clear it.

## Conditions

Every condition has a negated form, written as `is not` or `isn't`.

### `[the] physics engine is (running|on)`

Whether the simulation is stepping.

```
if the physics engine is running:
    send "physics on"
if the physics engine is stopped:
    start the physics engine
every 30 seconds:
    if the physics engine is off:
        send "engine is down" to console
```

A solver step long enough to threaten the server stops the engine on its own,
which is the case this catches.

### `%physicsbodies% (is|are) frozen`

Whether a body is locked in place.

```
if {_body} is frozen:
    thaw {_body}
if {_body} is not frozen:
    freeze {_body}
loop all physics bodies:
    if loop-value is frozen:
        highlight loop-value
```

`freeze` sets rather than toggles, so read this first if you want a toggle of
your own. Frozen bodies ignore forces.

### `%physicsbodies% (is|are) floating`

Whether gravity is off for this body.

```
if {_body} is floating:
    send "it is hovering"
if {_platform} is not floating:
    toggle float on {_platform}
if (physics body player is looking at) is floating:
    send "that one floats"
```

`toggle float` flips, so check here when a command has to end up floating
either way.

### `%physicsbodies% (is|are) [a] ragdoll[s]`

Whether a body is a limb of a ragdoll.

```
if {_body} is a ragdoll:
    send "that is somebody's arm"
if (physics body player is looking at) is a ragdoll:
    set {_limbs::*} to limbs of (physics body player is looking at)
on physics body remove:
    if event-physicsbody is a ragdoll:
        broadcast "a ragdoll came apart"
```

True for all six limbs.

### `%physicsbodies% (is|are) [a] balloon[s]`

Whether a build counts as a working hot air balloon.

```
if {_body} is a balloon:
    send "fill is %balloon fill of {_body}%"
if {_build} is not a balloon:
    send "needs a burner and four wool"
loop physics bodies near player within 20 blocks:
    if loop-value is a balloon:
        highlight loop-value
```

One burner minimum, four wool minimum, and more wool than anything else.

### `%physicsbodies% (is|are) in build mode`

Whether a body can currently be edited block by block.

```
if {_body} is in build mode:
    send "editing enabled"
if {_ship} is not in build mode:
    toggle build mode on {_ship}
if (physics body player is looking at) is in build mode:
    send "careful, this one is editable"
```

Anyone in reach can break and place blocks on a body in build mode.

### `%physicsbodies% exist[s]`

Whether a body is still there.

```
if {_body} exists:
    apply impulse vector(0, 5, 0) to {_body}
if {saved::ship} does not exist:
    delete {saved::ship}
every 5 seconds:
    if {_tracked} doesn't exist:
        send "your ship is gone"
```

Landing, shattering, clearing, a lifetime or a fall out of the world all remove
a body, and the variable keeps pointing at the dead one. Effects on it do
nothing, so this is for knowing, not for safety.

### `%players% (is|are) (grabbing|holding) [a] [physics] body`

Whether the player has something picked up.

```
if player is grabbing a physics body:
    drop the physics body held by player
if player is not holding a physics body:
    make player grab the physics body they are looking at
on quit:
    if player is grabbing a physics body:
        drop the physics body held by player
```

Covers the physics gun and the press F hold both.

### `%players% (is|are) (seated|sitting) (on|in) [a] [physics] body`

Whether the player is riding a body.

```
if player is sitting on a physics body:
    send "enjoy the ride"
if player is not seated on a physics body:
    make player sit on the physics body they are looking at
on damage:
    if victim is sitting on a physics body:
        cancel event
```

A seated player travels with the build.

### `%players% (is|are) driving [a] [physics] body`

Whether the player is at the helm of a build.

```
if player is driving a physics body:
    send action bar "WASD to steer" to player
if player is not driving a physics body:
    send "sit down and right click the lodestone"
while player is driving a physics body:
    send action bar "%physics tps% tps" to player
    wait 1 tick
```

Sitting down, then taking a lodestone helm. One step past seated.

## Events

### `on physics body spawn`

Runs whenever a body is created, from any source.

```
on physics body spawn:
    broadcast "a %block data of event-physicsbody% appeared"

on physics body spawn:
    if part count of event-physicsbody > 500:
        cancel event

on physics body spawn:
    set owner of event-physicsbody to player
```

`event-physicsbody` is the new body. Cancellable, and it fires for commands,
tools, other plugins and scripts alike, which makes it the one place to put
your own limits.

### `on physics body remove`

Runs whenever a body is destroyed, from any source.

```
on physics body remove:
    broadcast "%id of event-physicsbody% is gone"

on physics body remove:
    if event-physicsbody is a ragdoll:
        play sound "entity.item.break" at physics location of event-physicsbody

on physics body remove:
    delete {tracked::%id of event-physicsbody%}
```

Landing, shattering, clearing, lifetimes, bodies the guards throw out, chunk
cleanup. Position and blocks are still readable while it runs.
