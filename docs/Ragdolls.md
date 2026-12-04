# Ragdolls

A ragdoll is six jointed bodies: torso, head, left arm, right arm, left leg and
right leg. Each is a real rigid body, so each can be grabbed, frozen, painted,
welded to a build or thrown on its own.

```
/skp ragdoll
/skp ragdoll Notch
/skp ragdoll Notch --blocks
```

```
spawn a ragdoll of player at location of player using heads with velocity vector(0, 2, 0)
set {_arm} to "left arm" limb of last spawned ragdoll
apply impulse vector(0, 12, 0) to {_arm}
```

## Looks

* `heads` stretches the player's own skin into custom player heads through
  MineSkin, which is the closest to the real thing. It needs an API key in
  `ragdoll.mineskin-key` or set through the `mineskin key` expression.
* `voxels` builds each limb out of blocks colour matched to the skin. No key
  needed, heavier on part count.
* `blocks` is the plain fallback: two concrete colours, no skin download.

Set which one is used when a script does not say with `ragdoll.default-look`:
`auto`, `heads`, `voxels` or `blocks`. On `auto` a MineSkin key means `heads`
and no key means `blocks`. Asking for `heads` without a key also falls back to
`blocks` rather than failing.

Skins and generated heads are cached under `plugins/SkPhysics/skins/`, and the
download and the MineSkin call both happen off the main thread.

## Physical options

* `ragdoll.density`: kilograms per block of limb. Heavier lands harder and drags
  its joints further.
* `ragdoll.friction`: limb friction. Leave it at -1 to borrow `physics.friction`.
* `ragdoll.restitution`: how much a limb bounces off the world, 0 to 1.
* `ragdoll.shirt`, `ragdoll.pants`: the blocks limbs wear with no skin.
* `ragdoll.limb-collision`: whether the limbs of one ragdoll collide with each
  other. Off is both cheaper and much less twitchy.
* `ragdoll.head-look`, `ragdoll.head-look-response`: while a limb is held, the
  head turns to face wherever the holder is looking, and how sharply.
* `ragdoll.lifetime`: seconds before a ragdoll despawns on its own. 0 keeps it
  until something removes it. This is the option to set on a busy server.

## Joints

Each limb hangs off the torso on a cone joint with three limits, all in radians.
`swing` is the main hinge, `side` is the sideways swing and `twist` is rotation
along the limb.

```
ragdoll:
  joints:
    head:
      swing: 0.7
      side: 0.5
      twist: 0.6
    arm:
      swing: 2.6
      side: 1.6
      twist: 0.6
    leg:
      swing: 1.4
      side: 0.5
      twist: 0.3
```

Smaller numbers give a stiff, posed body. Larger numbers give a loose one that
folds further. Arms are deliberately the loosest of the three.

## Joint repair

A solver under load can lose a joint and leave a limb drifting. With
`ragdoll.repair` on, any limb that ends up further than
`ragdoll.snap-distance` blocks from its joint, or that Bullet has deactivated
outright, is pulled back onto the joint and given the torso's velocity.

Raise the snap distance if repairs look like teleporting. Lower it if limbs
stretch. Turning repair off is only sensible if you are debugging the solver.

## Limb names

`torso`, `body` or `chest`; `head` or `skull`; `left arm` or `larm`;
`right arm` or `rarm`; `left leg` or `lleg`; `right leg` or `rleg`. Underscores
work in place of spaces. `all physics limb names` returns the canonical six.
