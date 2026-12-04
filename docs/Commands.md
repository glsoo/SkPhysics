# Commands

`/skp`, alias `/skphysics`, permission `skphysics.use`, op by default. Run it
with no arguments for the in-game list.

## Spawning and clearing

* `summon [block] [n]` spawns loose blocks at your feet. `spawn` also works.
* `scatter`, `gather`, `rain <block>`, `tower <block>`, `ring <block>`, `spin`
  are demos and stress tests.
* `ragdoll [player] [--blocks|--full]` throws a ragdoll, see [Ragdolls](Ragdolls.md).
* `clear [block]` removes loose bodies, welded builds are left alone.
* `remove` deletes the body you are aiming at.
* `list` and `info` report what is live.

## Moving things

* `push`, `pull`, `launch` act on what you are aiming at or what is nearby.
* `explode [power]` blows everything near you outward.
* `freeze`, `thaw`, `wake`.
* `float` toggles anti-gravity on everything.
* `glow` outlines bodies so you can find them.
* `timescale <x>` runs the simulation from 0.1x to 3x.
* `gravity <y | x y z | reset | zero>`.
* `start`, `stop` run and pause the engine.

## Building

* `pos1`, `pos2` set a selection at your position, `sel` shows it.
* `fill` turns the selection into loose blocks, `weld` turns it into one body.
* `solidify`, alias `land`, writes bodies back into the world as real blocks.
* `build` toggles build mode: left-click breaks a block off the body you are
  aiming at, right-click places one on it.
* `clone` makes an exact copy of the body you are aiming at, rotation, spin and
  tuning included.
* `set <speed|thrust|mass|bounce|friction|lift|glow> <value>` edits the body you
  are aiming at.
* `owner [player]` sets or clears who may drive a build.
* `tool <gun|wand|weld|glue|freezeray|dupe|painter|antigrav|magnet|rope|hinge|piston|thruster|seat>`
  gives you one of the tools.

## Diagnostics

* `stats` prints the full engine readout: body and block counts, step rate and
  time, server TPS and MSPT, thread split, solver and sleep settings, render
  budget and mode flags.
* `threads` toggles a live action bar showing how the per-body maths split
  across cores.
* `verbose [on|off]` turns libbulletjme's own logging on.
* `weightmap` shows every block as glass tinted by weight.
* `players <push|walk> <on|off>` lets players shove bodies or walk on them.
* `reload` re-reads `config.yml` and `lang.yml` and keeps live bodies.

## The api form

`/skp api <action> key=value ...` is the form for command blocks and other
plugins. It replies in a flat `ok` or `error` shape instead of prose, and it
works from the console.

```
/skp api summon block=stone count=40 at=100,70,-20 spread=2
/skp api weld from=~-5,~,~-5 to=~5,~3,~5
/skp api explode at=~,~,~ radius=10 power=20
/skp api clear block=stone
/skp api remove id=<uuid>
/skp api freeze at=~,~,~ radius=8
/skp api gravity y=-20
/skp api set id=<uuid> key=mass value=8
/skp api config key=physics.driving.max-speed value=40 save=true
/skp api config list=physics.rotor
/skp api count
/skp api start
/skp api stop
```

`~` is relative to the sender. Locations are `x,y,z`.
