# Commands and permissions

Every command, permission and config key in CuriousJumpPads. New to the plugin? Start with
[quick-start.md](quick-start.md).

## Commands

| Command | Permission | Does |
|---|---|---|
| [`/launch <targets> set <x> <y> <z>`](#launch) | `jumppads.launch` | Replace velocity |
| [`/launch <targets> add <x> <y> <z>`](#launch) | `jumppads.launch` | Add to velocity |
| [`/launch <targets> forward <power> [lift]`](#launch) | `jumppads.launch` | Launch along the look direction |
| [`/launch <targets> to <x> <y> <z> [ticks]`](#launch) | `jumppads.launch` | Land on a block |
| [`/launch <targets> toward <entity> [ticks]`](#launch) | `jumppads.launch` | Land on an entity |
| [`/launch <targets> random <x> <y> <z> <radius> [height <h> \| ticks <n>]`](#launch) | `jumppads.launch` | Scatter targets over an area |
| [`/jumppad set <launch>`](#jumppad) | `jumppads.admin` | Make the looked-at block a pad |
| [`/jumppad remove`](#jumppad) | `jumppads.admin` | Forget the looked-at pad |
| [`/jumppad info`](#jumppad) | `jumppads.admin` | Show what the looked-at pad does |
| [`/jumppad list [world]`](#jumppad) | `jumppads.admin` | Every pad, or those in one world |
| [`/jumppad cooldown <ticks>` \| `default`](#jumppad) | `jumppads.admin` | Set the looked-at pad's cooldown |
| [`/jumppad enable` \| `disable`](#jumppad) | `jumppads.admin` | Switch the looked-at pad |
| [`/jumppad enable all` \| `disable all`](#jumppad) | `jumppads.admin` | Switch every pad |
| [`/jumppad reload`](#jumppad) | `jumppads.admin` | Reread `config.yml` and `pads.yml` |

Both commands work from players, the console and command blocks, with vanilla selectors and
`~` coordinates. Velocities are in blocks per tick (20 ticks = 1 second).

### /launch

`<targets>` is a player selector: a name, `@p`, `@a[distance=..2]`.

| Form | Effect |
|---|---|
| `set <x> <y> <z>` | Replace velocity. `set 0 2 0` is a strong jump |
| `add <x> <y> <z>` | Add to the current velocity |
| `forward <power> [lift]` | Along where each target looks, times `power`, plus `lift` upward |
| `to <x> <y> <z> [ticks]` | Arc that lands in that block. `ticks` fixes the flight time; without it, the flattest arc that fits under `max-velocity` and clears the target by 1 block |
| `toward <entity> [ticks]` | As `to`, aimed at an entity's feet, e.g. an armor stand used as a marker |
| `random <x> <y> <z> <radius>` | As `to`, aimed at a random block within `radius` (1 to 128) blocks of x, z. Each target gets its own spot, so `@a` scatters a group over the area |
| `random ... height <h>` | Each arc peaks `h` blocks above where that player launched, within 1 block |
| `random ... ticks <n>` | Every target flies exactly `n` ticks, so a group lands together |

- `to` rounds y down to the block floor: `to 20 100 0` lands on top of the block at y=99, and a
  command block's `~ ~1 ~` means "the block above me". Whole-number x and z are block centres.
- `random` spreads its picks evenly over the circle and aims at block centres. In each picked
  column it takes the block a player can stand on (solid, two clear blocks above, no liquid; never
  magma, cactus or a campfire, nor fire, berry bushes, wither roses, powder snow, cobwebs or portals)
  nearest y, searching `radius` or 16 blocks above and below, whichever is more, so an area
  indoors lands on its floor, not the roof. It skips unloaded chunks and spots no arc reaches.
  After 16 failed picks for a player it tells the sender *No landing spot within ... blocks is
  reachable...*. With `height`, a spot more than `h - 1` blocks above the launch is unreachable.
- `random` only picks a spot whose arc keeps the player clear of blocks the whole way, so it
  never flies through a wall, into the side of a cliff or up into a low ceiling.
- A `random` radius past one launch's reach (about 27 blocks from the ground at 3.9, see
  [Limits](limits.md)) leaves many picks unreachable, so players of a group can be left behind.
  Add `boost`, or keep the radius plus the distance to the area within reach.
- A random spot can be another jump pad, which then launches the player again.
- Without `height` or `ticks`, `random` takes the flattest arc, as `to` does.
- `to`, `toward` and `random` skip gliding and flying players.
- If no arc reaches the target, the sender is told: *Too far for one launch at max-velocity...*
  With `ticks`, an arc that would need more than `max-velocity` is refused the same way (*No arc
  reaches that point in exactly ... ticks*) instead of flying a capped, shorter arc.
- Every launch is capped at `max-velocity` per axis.
- Any form, here or in `/jumppad set`, can end in `boost`: `to 90 100 0 boost`,
  `forward 2 0.5 boost`. A boosted flight gets its horizontal speed put back to the launch speed
  every `lateral-boost.interval-ticks` until it lands, so it carries much further: from the
  ground at 3.9, `to` reaches about 27 blocks without `boost` and well over 100 with it. `to`
  aims for the boosts and re-aims from where the player is at each one, so it still lands on
  target when a boost reaches them a tick late. With `lateral-boost.enabled: false`, `boost`
  is accepted and ignored.

### /jumppad

All forms except `list`, `... all` and `reload` act on the block you look at, within 5 blocks, so only
players can use them.

| Form | Effect |
|---|---|
| `set set\|add <x> <y> <z>` | Pad that sets or adds a velocity |
| `set forward <power> [lift]` | Pad that launches along the player's look direction |
| `set to <x> <y> <z> [ticks]` | Pad that lands players on a block; `~` is relative to you, stored as absolute coordinates |
| `set random <x> <y> <z> <radius> [height <h> \| ticks <n>]` | Pad that lands each player on a new random block in the area; `~` is relative to you, stored as absolute coordinates |
| `remove` | Forget the pad; the block stays |
| `info` | What the pad does, and whether it is disabled |
| `list [world]` | Every pad, or only those in `world`, and whether pads are switched off |
| `cooldown <ticks>` | Ticks before this pad launches the same player again; `0` for none |
| `cooldown default` | Use `pad-cooldown-ticks` again |
| `enable`, `disable` | Switch this pad on or off |
| `enable all`, `disable all` | Switch every pad on or off; each pad keeps its own state |
| `reload` | Reread `config.yml` and `pads.yml`, picking up hand edits to either |

A pad is a pressure plate (players stand *in* it) or a full block such as slime (players stand
*on* it). It fires when a player's feet move into the plate's block or onto the pad block, so
standing still or shuffling on a pad does not relaunch anyone. `set` on an existing pad keeps
its cooldown. A pad is removed when its block, or the block holding up a pad plate, is broken or
blown up. Pads are saved in `plugins/CuriousJumpPads/pads.yml`.

## Permissions

| Permission | Default | Allows |
|---|---|---|
| `jumppads.*` | op | All of the below |
| `jumppads.launch` | op | `/launch` |
| `jumppads.admin` | op | `/jumppad` |
| `jumppads.use` | everyone | Being launched by pads |

Command blocks run with full permissions. Pads check `jumppads.use` on each launch, so LuckPerms
contexts can turn pads off by world or region:

```
lp group default permission set jumppads.use false world=lobby
```

## Config

`plugins/CuriousJumpPads/config.yml`, read at startup and on `/jumppad reload`.

| Key | Default | Meaning |
|---|---|---|
| `max-velocity` | `3.9` | Largest velocity per axis, blocks per tick. Caps every launch |
| `allow-fast-launches` | `true` | Let a launched player pass the server's "moved too quickly" check until they land, as long as each move fits the launch speed. Also ends on teleport, world change, death, or after 20 seconds |
| `cancel-fall-damage.enabled` | `true` | Cancel a launched player's first fall damage... |
| `cancel-fall-damage.timeout-seconds` | `10` | ...if it comes within this many seconds of the launch |
| `pad-cooldown-ticks` | `10` | Ticks before a pad can launch the same player again, unless the pad has its own `cooldown` |
| `lateral-boost.enabled` | `true` | Whether launches ending in `boost` are boosted. `false` ignores `boost` everywhere, pads included |
| `lateral-boost.interval-ticks` | `10` | Ticks of the player's flight between boosts, counted in their own moves so server lag does not shift them. Smaller holds speed more evenly and reaches further. 2 to 10 lands `to` most accurately; 1 is slightly less accurate |

The config is not rewritten on upgrade. A 0.0.0 config's `cancel-fall-damage: true` and
`fall-guard-seconds` are ignored, and the defaults above apply until you replace them with the
`cancel-fall-damage:` section. A config without the `lateral-boost:` section uses the defaults
above.

See [Limits](limits.md) before raising `max-velocity`.
