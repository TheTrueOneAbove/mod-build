# TheTrueOneAbove (Forge 1.20.1)

The **TheTrueOneAbove** account holds the power: white glowing model, new name, invulnerable, max Strength/Resistance/Regeneration/Saturation, permanent Night Vision. In every new world it holds **none of it until it says "Let there be light" in chat** (once per world; the world remembers). Others can be granted it with `/below` (needs awakening first).

- **"Let there be light"** (chat, any capitalization): a 10 second cinematic, the Gate of Babylon's own opening without the gates or swords: the light gathers, a sigil wakes under your feet, you launch up a pillar of golden light while the camera cranes round you, then drift back down, in Creative mode. All non-player entities freeze. Slow Falling afterwards.
- **Right Shift: tear reality.** You punch a hole in reality where you're looking (14 blocks). A black event horizon with an accretion disc and cracks across the sky opens for 5 seconds, pulls in mobs and kills everything near it. Screen shake, impact frame and a shattered-glass overlay.
- **Mod menu: Esc > Options > the TheTrueOneAbove button** (top right). Lists every installed mod with details, plus a Config tab (camera, halo, flashing, shake, particles). Settings are saved in `trueoneabove-client.toml`.

All keys are rebindable under Controls > TheTrueOneAbove.

## Getting the jar
Every push builds it in GitHub Actions. Download it from the **Releases** page, then put it in the `mods` folder of Forge 1.20.1 (47.2+, Java 17).

## Fabric 26.2
The same mod for **Minecraft 26.2 on Fabric** lives in `fabric/`. Its jar is released as `fabric-26.2-<n>` (the Forge one stays `jar-<n>`). It needs **Fabric Loader 0.20+, Fabric API and Java 25**.

What's different from the Forge version:
- **Gate film grade:** 26.2's post-processing can't be driven every frame any more, so the grade is drawn over the world instead (gold wash, night, vignette, flash, ink frames). The colour inversion, bloom and aberration of the old shader are gone.
- **Gate swords** are drawn unlit and unfogged, so they stay visible at Distant Horizons' short render distances (this replaces the old fog override).
- **Menu blur** is vanilla's own menu blur (the Frosted glass toggle still turns it on and off).
- **Mod menu** lists Fabric mods (name, id, version, description, file).
- **Loading screens:** 26.2's level-loading screen no longer pauses the game, so only the progress screen is swapped; arriving in JayRSky in armor still skips it.

On a phone (Android launcher): you need a launcher that runs **Java 25** and a renderer that handles 26.2's new rendering. **Iris + Sodium** replace Oculus + Embeddium, and Distant Horizons and wonderland.jar need their **Fabric 26.2** builds. None of the phone stack has been tested on 26.2.

Tested so far: a game-test server loads every dimension, recipe, enchantment and item; a client test (software GL, in CI too) makes a world, wears Flatlas armor, opens the mod menu, looks at the JayRSky sky, casts every Alt ability and then a whole Gate of Babylon, saving screenshots (CI artifact `fabric-client-test-screenshots`). That's a bot holding keys, not play: Domain, the black holes, Will, Teto and wonderland.jar haven't been tried on 26.2 at all.

## Flarial / Atlas gear
- **Swords**: the Flarial Sword is netherite recoloured red, the Atlas Sword netherite recoloured blue, with +2% over netherite (8.16 damage, 1.632 attack speed, 2072 durability). With any Flarial/Atlas armor (or a Ward) on: hold use and release, or press Right Shift, to cut the universe.
- **Tools**: Flarial (red) and Atlas (blue) pickaxe, axe, shovel and hoe. Netherite +2%. Crafted like vanilla tools from Flarial / Atlas and sticks.
- **Armor**: Atlas armor carries the blue A, Flarial armor the red F (on the item icons, the chest and the helmet).
- **Flatlas armor**: half Atlas, half Flarial, split down the middle (Flarial on your right, Atlas on your left). Craft each piece from its Atlas and Flarial pieces (shapeless). Unbreakable, a little stronger than either (defense 4/9/7/4, toughness 4.5), and it counts as Atlas, so it opens the Gate of Babylon.
- **Enchantments** (enchanting table, anvil, or the creative tab):
  - *Atlas Ward* / *Flarial Ward* on any armor: that piece counts as an Atlas / Flarial piece for its slot, with the same power. Four pieces give the full Power of JayRSky.
  - *Atlas Edge* / *Flarial Edge* on any sword: Right Shift cuts the universe, like the real swords.
  - *Atlas Sunder* / *Flarial Sunder* on any sword (the real ones too): the cut is 10x stronger (10x damage, 3x reach, 2x height).
  - Every Flarial / Atlas item TheTrueOneAbove carries gets its enchantments automatically (armor: Ward; swords and tools: Edge + Sunder).
- **The cut** is now drawn only in the world, Cleave-style: one hairline stroke, then a burst of short razor slashes across the cut plane. No screen overlay, flash, shake or FOV kick.

## Animations and phones
- Every effect uses one motion style: iOS-like springs on the way in, a short "inhale" before things collapse. Title cards (domain, arrivals) reveal word by word.
- The title screen's yellow splash text animates in word by word, iOS-style, then pulses like vanilla.
- Phones (e.g. Galaxy S25 / Snapdragon 8 Elite via Pojav, Zalith, Mojo): detected automatically. Effects default to Medium, menu blur off, particles at 75%, big effects cull sooner, and effects quality drops a step whenever FPS stays under 45 (thermal throttling) and comes back when it recovers.

## Wonderland link
- **More Wonderland mobs:** while you wear any Flarial / Atlas armor (or a Ward), every natural Wonderland (wonderland.jar) mob spawn within 64 blocks brings 9 more: ten times the spawns. Capped at 90 Wonderland mobs in the area.
- **Slashes are giant** (twice the old reach and height) but leave no black hole behind.
- **Spaghettification:** the tide grabs you (a shudder), then you're drawn out into a thinning, twisting strand. Light peels off in spirals that wind tighter near the hole, with shards flaking off your body.
- **Mini Atlas / Flarial Shards** turn up in dungeon, temple, treasure, stronghold, mansion, bastion, end city and other chests, and more often in Wonderland's chests. Use one for 1 minute of **Protection of JayRSky**: 80% less damage, no fall / fire / lava / drowning / freezing damage. No powers.

## Domain (God's Rule)
- Sealed: once the barrier finishes expanding, nobody else gets in. Walking, flying, riding, teleporting and ender pearls are all bounced, and anything thrown in from outside vanishes at the wall.
- New look: a wall of light rides the expanding edge, pillars of light rise around the wall, a vast turning sigil covers the floor, a crown of light turns above the dome, and at the end the dome inhales and collapses.
- No title text, and no golden sky, fog or clouds inside: from inside you see the world as it is, with the floor sigil and the pillars marking the wall. The caster just gets cinematic letterbox bars while it opens.

## Optimizations (and wonderland.jar)
- **Wonderland mobs far from players** (40+ blocks, configurable) only tick every 4th tick, like an entity activation range. Bosses, ridden, leashed, burning and just-hurt mobs always tick. `wonderlandOptimizations` / `wonderlandActiveRange` in `trueoneabove-common.toml`.
- **Wonderland mobs past 96 blocks (48 on phones) aren't drawn.** `wonderlandRenderDistance` in `trueoneabove-client.toml` (0 = off).
- Giant cuts carve at most 700 blocks a tick (280 on phones), spread over more ticks instead of lag spikes; carving uses primitive sets; Wonderland mob checks are cached.
- **Adaptive load** (`adaptiveLoad`, on by default): when the server's average tick gets close to 50 ms, the Wonderland spawn multiplier pauses, craters and cuts shrink their per-tick block budget to a third, and far-away Wonderland mobs are put to sleep from 40% closer. It lets go once the server has caught up.
- **Black holes are cheap to draw:** one pre-rendered sprite sheet, a few quads a hole (it used to be hundreds of ring segments).
- **Rifts send victims through a few a tick** and a hole holds at most 40 non-player mobs (24 on phones), so a big black hole no longer freezes the server generating chunks for everything it swallows.
- **Gate craters reach clients as small section updates** (`craterSync = sections`) instead of re-sent chunks: no more `Missing Palette entry` errors from Sound Physics / Entity Culling threads, and far less to send.
- `/trueoneabove perf` shows what each part of the mod costs per tick / frame; if the mod stays over budget a line goes to `latest.log`.
- The reality break pulls from **64 blocks** away. Slashes are drawn super thick.

## Distant Horizons
The mod no longer touches Distant Horizons at all: it never limits its threads, CPU share or terrain generation, and gives back any override it had set. The old `[distantHorizons]` options in `trueoneabove-client.toml` are ignored.

Also (with or without DH): changing dimension in singleplayer no longer pauses the game for a split second, which in 1.20.1 saves all ~50 dimensions on every rift (`noSaveOnDimensionChange`), and the mod menu no longer pauses (same full save).

## Quasars and mountain-size slashes
- **Black holes are ray-traced.** The reality break and the lesser rifts are drawn from a sprite sheet baked by tracing light round a real (Schwarzschild) black hole: a black shadow, a thin photon ring, and an accretion disc whose far side is bent over the top and under the bottom of the hole, the side swinging towards you brighter and whiter. It is rendered for six viewing angles and twelve disc turns and blended between them, so it changes as you walk round it. Thin blue-white jets still leave the poles.
- **Mountain-size slashes:** cuts are ~128 blocks tall with full armor (192 for TheTrueOneAbove, up to 320 with Sunder). Three huge crescent blades sweep the cut's full height one after another, and the burst of cleave slashes scales up with it.

## Teto and YuyoUru
- **YuyoUru**, a dimension dedicated to Teto: rolling hills of Teto stone under pink Teto grass, a pink sunset sky that never ends, cherry trees, Teto's twin drills (red and crimson spirals up to ~30 blocks tall) rising out of the ground, and baguettes lying around. The biome is Teto Territory.
- **Getting there:** craft a **Twin Drill** (4 Teto ingots around a baguette) and use it; use it again to drill back home. Teto ore is rare deep in the overworld and common in YuyoUru; it drops Teto ingots. A baguette is 3 bread in a row.
- **Teto armor** (all four pieces) and **Teto tools** (sword, pickaxe, axe, shovel, hoe): netherite-strong. Cursed:
  - Every armor piece you put on takes hearts away **permanently**, a quarter of everything above 1 heart per piece. With all four you're left with **1 heart**. Taking it off or dying doesn't bring them back. Operators can lift it with `/trueoneabove tetocure [players]`.
  - The **Teto Sword and Teto Axe** cost you a heart (through any armor) every time you hit something.
  - While you wear any Teto armor, **every kind of wonderland.jar creature** keeps appearing around you, one kind after another until all have come: every 10 s with one piece, every 2.5 s with all four (no more than 60 nearby).

## /below
`/below <player>` (TheTrueOneAbove or an operator): that player holds **TheTrueOneAbove's power** (every ability, invulnerable, the white light) for as long as they wear any Flarial or Atlas armor; take it off and they're themselves again. Saved with the world. `/below revoke <player>`, `/below list`. `/Below` works too.

## More Wonderland
- 4 mini shards (2x2) craft a full Atlas or Flarial shard.
- Chopping a tree in any Wonderland dimension can make a Teto twin drill rise nearby.
- YuyoUru has life: animals, monsters and every wonderland.jar creature spawn there, and every natural spawn brings 3 more (4x), up to 40 around.
- Wonderland creatures killed by a player can drop mini shards (6%); their bosses drop full Flarial / Atlas shards.
- Flarial, Atlas and Teto ore generate in Wonderland's biomes.

## Performance
- Universe cuts carve at most 700 blocks a tick (was 2500), at most 2 cuts at once, with tiny bounded memory (each cut used to keep a set of every block it visited, 300k+ entries).
- Black holes no longer spawn falling-block entities: the server removes the blocks and sends one small packet; each client animates them flying in (60 on phones, up to 180 on PC). Orphaned debris and item drops are gone.
- The pull only pushes motion packets to players; everything else the server moves itself.
- Fewer Wonderland creatures crowd around at once (45 from the 10x spawns, 30 from Teto armor).
- The freeze only touches dimensions with players in them, and only gives gravity back to what it took it from.
- The quasars are cheaper to draw (far less overdraw), and the JayRSky sky no longer rebuilds when the frame rate dips.

## Infinity
Gojo's Limitless, always on for TheTrueOneAbove and for anyone holding the Power of JayRSky: an invisible field round you. Anything moving towards you (mobs, arrows, falling blocks, TNT) slows the closer it gets and stops about 1.7 blocks from your body, so it never touches you; melee and projectile blows from bodies near you are cancelled too. Things moving away or sideways, your own pets, dropped items and XP are not affected. Turn it off and on with `/trueoneabove infinity`. It costs one entity scan a tick.

## Alt abilities (ported from God Wand)
Alt casts the Gate of Babylon by default. To bind it to another ability: **Esc > Options > TheTrueOneAbove > Config > Alt ability**. Click for the next one, Shift-click for the one before (or set `altAbility` in `trueoneabove-client.toml`). Like the Gate, they all need at least one piece of Atlas armor on.

These are the God Wand mod's skills, rebuilt for Forge 1.20.1 from its MIT-licensed code (see THIRD_PARTY_NOTICES.md). Its sounds and art are used too, with the owners' permission (see THIRD_PARTY_NOTICES.md). Phones get smaller radii and fewer pieces.

- **Spatial Path**: hold Alt to toggle. The terrain parts round you as you walk; attacks and arrows can't touch you.
- **Stone Cannon**: hold Alt to charge a boulder (it grows in stages), let go to fire it.
- **Singularity**: hold Alt, let go: a violet star tears up the ground round it and holds it in orbit. Tap Alt to slam it shut.
- **Earth Drill**: hold Alt through four stages, let go: the ground where you look climbs into the sky, twists into a red-hot drill and drives a pit straight down (at stage four: radius 23, 54 deep).
- **Supernova**: hold Alt 7 s, let go: a black star rises over your target, peels the ground up into its disk, drags everything in (small mobs die at its core) and detonates: 80-460 damage within 96 blocks and a crater of radius 72, 31 deep (radius 40, 17 deep on phones). 30 s cooldown.
- **I am Atomic**: hold Alt 19 s (rooted and untouchable while circuits and walls of light gather round you), let go: a column of light 98 blocks in radius (56 on phones) burns out everything inside it, pressure rings roll out past it and the ground sinks 16 blocks (12 on phones). 60 s cooldown.
- **Fuga**: hold Alt 10 s (rooted and untouchable) while a flame arrow forms, let go to loose it (up to 160 blocks): a fireball swells where it strikes, spires of rock heave up, a column of fire bursts out (radius 48, 32 on phones), a ring of fire rolls outward and a deep crater is left. 60 s cooldown.
- **Silent Gate**: tap Alt: magic circles write themselves across the sky while a vast gate comes down ahead of you and opens (24 s, rooted, untouchable). Tap Alt again, or wait: every circle lances beams into each hostile mob within 160 blocks (80 damage a beam, a heavy beam for the biggest). 60 s cooldown.
- **Purple**: hold Alt and **Blue** forms 8 blocks ahead, following your aim. It drags mobs into its core (20 damage every quarter second) and tears up the ground round it, and it's ready after 8 s (or after 50 damage or 3 kills). Let go and it stays where it is (8 s; 4 s if it wasn't ready). Then hold Alt again for **Red** (full after 2.5 s) and let go to fire it.
  - Red into Blue makes **Hollow Purple**. If Blue was ready and Red full, it's the whole thing: Blue and Red rise and circle 16 blocks up and merge, and 15 s after Red hits, a sphere of the world (radius 40, 24 on phones) is erased, with 9999 damage within 60 blocks (36 on phones). You're rooted and untouchable through it. 60 s cooldown.
  - Otherwise you get a smaller purple (radius 6-13, up to 2000 damage). 20 s cooldown.
  - Red that misses explodes where it hits (up to 500 damage).
  - The purple's pits can open under your own feet: you take no fall damage for 5 s after any of them goes off near you.
  - Keep holding Red past 5 s and Blue folds back into your hand; let go and a **purple shot** bores 90 blocks straight through everything. 30 s cooldown.
- **Block Dominion**: hold Alt and the ground within 7 blocks tears loose, block by block (up to 48; 32 on phones), and circles you. Let go and they fire, two at a time, at whatever you look at (locking on to a mob near your crosshair). Each bursts for 45 damage within 2.5 blocks and leaves a small pit. 4 s cooldown.

Sound and feel: the big abilities (Supernova, I am Atomic, Fuga, Earth Drill, Silent Gate, Purple, Block Dominion) play God Wand's own sound sequences and its smoke, lightning and impact-frame art (used with the owners' permission, see THIRD_PARTY_NOTICES.md), layered with this mod's own effects, synthesised from scratch by `tools/gen_sfx.py` (booms, cracks, thunder, risers, chimes, zaps, fire; nothing sampled, regenerate with `python3 tools/gen_sfx.py`), and big hits shake the screen and flash it, less the further away you are (the shake follows the Shake slider in the Config tab).

Not ported: God Wand's camera cinematics for Atomic, Fuga and Purple, and most of Block Dominion (wings, the sky pillar, cages, the meteor dive, the earthen surge). Silent Gate's layout is simplified and it only fires on hostile mobs. Supernova's crater is radius 72, 31 deep, instead of God Wand's 120 and 52.

Premium pass (Forge 1.20.1): I am Atomic is purple now and draws a katana (hilt, guard, bowed blade with a white edge, energy running up it, raised to the sky on the word) and cuts the air eight times before the column rises; it has its own riser, sheath-draw, slash flurry and sub-bass blast (`python3 tools/gen_premium_sfx.py`). Every other ability gets a rising swell under its first moment and a thump-and-sparkle on release, bright flares throw a thin lens streak, and big glows get a soft bloom halo (skipped on phones). Written without a way to play it here; CI only proves it compiles and boots. Every blow in every ability (anything that shakes the screen, plus each launch or cast) now also draws a shock ring, lens flare and streaks and plays a layered hit sound (arcane or heavy, small or large, huge for the biggest) that reaches you late by distance, like thunder; big rumbles get a sub-bass drone.

## The Gate of Babylon
**Once only:** without Flatlas armor the Gate opens a single time per player (kept through death). Wearing any piece of Flatlas armor, it opens as often as you like. Operators can give the one use back with `/trueoneabove gatereset [player]`.

**Hold Alt for half a second while wearing any Atlas armor**, with the Gate chosen as the Alt ability (the default; a tap does nothing, the mod menu is in Options). For 30 seconds:
- You rise into the sky on a pillar of light. The first golden gate ripples open behind your head, then hundreds more bloom across the sky in waves.
- Weapons (longswords, spears, sabres, great axes, halberds, golden swords, wavy daggers, tridents) slide out of the gates and pour onto your opponent in an endless barrage: every hit a flash, a ring of light, sparks and dust, and the ground slowly bristles with blades that glow and then dissolve into motes of light. Near the end every gate fires at once, then a colossal gate opens over your opponent and one sword the size of a tower comes down.
- **The opponent:** whatever just hurt you; otherwise whatever you were looking at; otherwise the nearest monster or player within 48 blocks. The barrage goes through armor and shields and builds up to ~40-80 damage a second; the colossal sword does 400 (100 to everything around it).
- You hover, can't be hurt, and drift down gently when it ends. 10 s before it can open again.
- **Your view is directed like a film:** letterbox, eleven shots (the rise, the reveal, over the shoulder, tracking the barrage, down at ground zero, the god's eye, circling you, everything at once, the finale, back to your eyes), the HUD hidden, and a film grade (bloom, golden anamorphic lens streaks, colour grade, vignette, grain, impact flashes). Everyone else nearby sees the whole Gate from where they stand. TheTrueOneAbove raises one arm to the sky to command it.
- `[gateOfBabylon]` in `trueoneabove-client.toml`: `cinematicCamera`, `filmGrade` (turn off if it stutters).

The world effects now draw through their own buffers. Before, every effect shared one buffer and its black cores were drawn as invisible glow, which is why the black holes had no black centre.

## Measuring
`/trueoneabove perf` prints how many milliseconds each part of the mod costs per server tick (and, in singleplayer, per client frame and tick), as an average and a 10-second peak. When the mod's total stays over budget (4 ms per server tick, 6 ms per frame, 3 ms per client tick), one line goes to `latest.log`, at most once a minute.

On Android the built-in server gets smaller budgets (it shares the phone's CPU with the game): cuts carve 280 blocks a tick, black holes tear up fewer blocks, and fewer Wonderland creatures crowd around.

## Gate of Babylon, upgraded

- Gates now open **all the way round** you (only the low sector between you and the opponent stays clear), with thousands more swords: 700 / 460 / 240 gates and up to 2600 / 1400 / 600 swords in flight on High / Medium / Low. Every gate holds a loaded blade between shots.
- **Rings of swords** (up to ~2800 on High, ~1300 on Medium) turn around you in tilted planes.
- At the end the swords **swirl into one giant sword**, a real 3D model (70-block blade, runes, gem pommel). It is forged, drops, **stands in its crater**, then burns away from the pommel down.
- The server carves a **crater** (`Crater.java`, budgeted per tick, smaller on phones; turn off with `gateCrater=false`). Blocks with block entities, fluids, unbreakable blocks and the monolith are skipped; CI checks it (`TOA_SMOKE_CRATER_OK`).
- Whiter-gold look, night-for-day grade and black-and-white impact frames in the film shader.
- Ideas (dark sky, ink impact frames) are inspired by the God Wand mod's Sword Rain; no code or assets were copied (its assets are all-rights-reserved).

Client visuals can't be tested by CI (dedicated server only), so expect to tune them after a look in game.

Also from the God Wand Sword Rain idea list (re-made, nothing copied): a ceiling of dark cloud over the fight, a curved wall of swords hanging behind the caster that joins the swirl into the giant sword, and falling speed lines as the sword drops.

The sky wall is now the hex lattice from God Wand's Sword Rain (760 / 460 / 220 swords), and two **flanking giant swords** fall 46 blocks to each side of the main one, 1.25 and 2.5 seconds after it, each with its own smaller crater and 100 damage within 12 blocks. See THIRD_PARTY_NOTICES.md.

## Gate of Babylon, the full God Wand treatment

- **The giant swords are an AI-made model.** A straight steel blade with gold engraving, a carved, winged gold guard set with a ruby, a crimson grip and a crowned gold pommel. It was generated (geometry only, text prompt) with Tripo through Higgsfield, then converted by `tools/tripo_out.py` from `tools/assets/giant_sword.glb`: the blade is cut into thin rings so the forming and burning effects stay thin lines, and it comes in two detail levels of the same mesh (about 3220 / 930 quads): the fine one close up, the light one far away, and on phones for the two flanking swords and for the main one past ~125 blocks. Two other versions are still in the repo: the hand-built one (`tools/giant2.py` + `giant2_out.py`) and one after a reference picture (`tools/giant3.py` + `giant3_out.py`); run the matching `*_out.py` to switch back.

- **Unleash it yourself.** Once every gate is open and every blade is loaded, the Gate waits for you:
  **right-click (or Alt)** to unleash the swords at whatever you're looking at. It fires on its own after
  nobody has to hurry: it waits **as long as you like** (`gateWaitForever`, on by default). Turn that off in `trueoneabove-common.toml` and it fires on its own after `gateWaitTicks` instead (0 = straight away). While it waits,
  the camera pulls far back to show the whole sky of gates, then settles over your shoulder so you can aim.
- **The opponent is held in place** from the cast until the last sword lands: it can't walk, jump, fly or swim
  away, and it takes **no damage until the giant sword strikes** (1500 to it, 150 to everything else nearby).
- **The rain of swords shreds everyone else.** Up to 16 other living things within 32 blocks of the opponent get
  a share of the small swords (more of the rain goes to them the more there are) and take **60 damage per hit**
  (through armour and shields), every 8 ticks at first, every 5 as the rain thickens and every 2 when every gate
  fires at once. The opponent
  is never hurt by the small swords: only the giant ones touch it. You, your pets, armor stands and players in
  Creative are never hit.
- **Five seconds of swirl.** After the barrage the wall of swords, the halo and streams from the gates fly to
  where the last sword will hang and turn there for five seconds: a funnel of swords about a hundred blocks tall,
  narrow at the bottom and wide at the top, tightening and speeding up round a column of light. Then the sword forms
  from the tip up and the funnel pours into it: each sword spirals in to its spot just as the blade forms there. The
  strike is now at 650 ticks (was 560); the server and client agree on it (network protocol 18).
- **Gates to the horizon.** As the gates open, a second field of them opens in a wave running outward across the
  whole sky, out to 3200 blocks: 1500 / 900 / 450 on High / Medium / Low, all open before the swords can fly. Past
  the render distance they're drawn nearer and smaller in proportion (they look the same), so the view's far limit
  never cuts them off. They don't fire (no sword could cross that far in time), but a flash runs out across them
  to the horizon when every gate fires at once.
- **New gate rings.** Every gate is redrawn: a double golden rim with engraved ticks and a crown of spikes, a band
  of runes turning inside it, liquid gold rippling outward from a white-hot core, glints running round the rim
  (`tools/gate_frames.py` draws the 16 frames into `textures/fx/gate.png`). Near gates also get a ring of runes
  turning round them, a thin ring of light breathing at the rim, and a ripple across the gate each time it fires.
- **Camera that follows.** When the opponent changes, the aim and the camera glide over in half a second instead of
  jumping; the shots of the swirl glide onto the strike's real spot (fixed at 460 ticks now, before the camera goes
  under the swirl); every shot after the rise climbs over hills, trees and walls that hide what it's looking at
  (eased per tick, the same at any frame rate, and reset on each cut); the glide home at the end is 26 ticks.
- **Giant rings in the sky.** Just after the bang, giant rings of golden-white light draw themselves round in the
  sky behind and above you (about 46 blocks back and 44 up, leaning back a little), inner first, each with a comet
  of light at its head: a sun in the middle, a bright inner ring, a turning ring of runes, a double ring edged with
  ticks and joined to the middle by spokes, and a wide ring 56 blocks across set with stars. They flare when every
  gate fires at once and go out with the Gate.
- **Swords that arrive properly.** Light gathers into each gate's spot (a ring closing in on a brightening point)
  before it opens; it opens with a shockwave across its face and its ring of runes whirling, then slowing. Every
  blade slides out of its gate tip first, white-hot, cooling to gold, through a bright ripple (slowly the first time,
  quickly after each shot). The wall of swords and the halo come in the same way: each sword out of its own small
  ripple with a spark, white-hot at first; the rings of swords glow white-hot while they form.
- **A bigger halo.** The giant ring of swords around you has nearly twice as many: about 3900 swords (2300 on
  Medium, 1300 on Low), with two more rows in the crown, a third wide ring and a new far ring outside it.
- **Swords.** Every sword is drawn with God Wand's Sword Rain art (used with the owners' permission): its large golden
  swords up close, slim ones far off, and its light-swords as the glow; flat sprites turned to face you, so a wall of
  thousands costs very little. Every sword, including the ones in the rings and the wall, slants at the target.
  The giant sword is the same sword made enormous: each pixel a block of gold, forming pixel by pixel from the tip up.
- **Terrain** (gateCrater=true): a huge crater where the last sword lands (radius 38, or 24 on phones), a deep
  rift torn across the strike (160 blocks long, about 40 deep, glowing at the bottom; gateRift=false turns it
  off), scorched ground well past the rim, blocks flung out of the blast, smaller craters under the flanking
  swords, and small pits where the rain of swords lands. All of it is carved a few hundred blocks a tick within a
  few milliseconds, never touches water or lava columns, chests or anything unbreakable, and tells Distant
  Horizons to back off while it works.
- **Camera**: the shot list is ported from God Wand and re-timed. The shots, in order:
  - a close-up as you rise;
  - thrown back by the bang as the gates burst open;
  - the wall of swords opening;
  - a shot from the ground that tumbles as the river of swords lands;
  - a huge wide shot from the side;
  - circling the opponent, punching in on every hit;
  - under the swirl, looking up as the swords gather;
  - the whole swirl, wide (all hundred blocks of it in frame);
  - riding round with the swirl as the swords overtake the camera;
  - under the giant sword as it forms from the tip up;
  - the sword coming down;
  - ink impact frames;
  - skimming away from the crater;
  - looking up as the flanking swords fall.

  The Gate now runs about 37 seconds (the strike lands at 32.5 s) so the five-second swirl and the flanking swords are in the film.

Arriving in JayRSky wearing any piece of Atlas, Flarial or Flatlas armor skips the dimension-change loading screen entirely.
