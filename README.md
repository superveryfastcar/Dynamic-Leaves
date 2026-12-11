# Dynamic Leaves

A year for the trees of Dynamic Trees to live through: each place its own, with the seasons Seasons gives it. In summer a leaf block is the game's own, exactly as without this mod. In the last days of autumn the leaves fall, tree by tree and from the edge of each crown inward: the leaf blocks shrink toward their branches, the outer ones first. In winter the trees stand bare, with small branches in their own bark where the leaves were, and bare means bare: light, rain, snow and players pass through the crown. In the first days of spring the twigs bud, and the leaves grow back from the branches outward.

Dynamic Leaves is a mod for **Minecraft 1.21.1 on NeoForge** (built against NeoForge 21.1.267). It is an addon for [Dynamic Trees](https://modrinth.com/mod/dynamictrees) 1.7.2 and needs the [Calendar](https://github.com/superveryfastcar/Calendar) and Seasons mods. Source: [superveryfastcar/Dynamic-Leaves](https://github.com/superveryfastcar/Dynamic-Leaves).

> **Version 0.10.0** lets leaves follow the climate of their place: with Seasons 0.20.0 and Climate Zones, two oak woods in the same biome, one far north and one near spawn, go bare on different days. Snowy biomes stay bare all year wherever they lie, and a world without Climate Zones goes by its biomes as before.
>
> Version 0.9.0 reworks how leaves shrink and grow (coolcritter22's rules after the 0.7.1 playtest). A leaf block in full leaf is the game's own again, drawn exactly as without this mod: the shapes with leaf planes, cards and clumps are gone. While leaves fall or come back, a leaf block shows it by its size and its color only, never by a thinned or see-through picture: it is a smaller box of the same leaves, never smaller than half a block (only buds are). Leaves grow strictly outward: a leaf block is never smaller than a neighbor further out, so a crown shrinks from the outside in and grows back from the inside out, one layer after the other, and the innermost layer, which is most of a crown, takes half a tree's days. Small leaf blocks next to each other join into one shape, and lean on whatever is next to them.
>
> Version 0.8.4 fixes bugs from the 0.7.1 playtest: birds no longer stand in the air where a crown went bare (Fowl Play lets birds stand on every leaf block, and to the game a bare block is one), a sapling that sprouts where the leaves are bare gets its bare block at once instead of a whole leaf block (as does a leaf whose distance from its branch changes as the tree grows), and saplings rest in winter as the trees do, also the game's own saplings that Dynamic Trees turns into its trees: bone meal does nothing on them then, with a short hint, and they wait for spring to sprout. Before it, 0.8.3 fixed what a second review of 0.8.0 found: in summer the leaf model again skips its work wherever every place around is in full leaf (since 0.8.0 the snowy places, bare all year, kept it from ever doing so), a place whose year Seasons cuts into a single season no longer breaks the leaf calendar, and `/dynamicleaves status` counts the places by where they stand in their years. Before it, 0.8.1 fixed what a code review found: players' games know every leaf's distance from its branch, which the stage of a leaf in autumn and spring depends on, so a leaf is no longer drawn a stage off from the block the server keeps (the mod's first patch into Dynamic Trees); the leaf model and the server's walker no longer work the same thing out several times over, the walker keeps to its limits for every chunk, resource packs with large leaf pictures load faster, and `/dynamicleaves restore` no longer freezes a big world when it starts and misses no chunk: not one the game is unloading, and not land that no region file names yet. Before it, 0.8.0 gave every place its own year: the leaves fall, rest and come back by the seasons Seasons works out for each biome, so a taiga stands bare long before the plains do, and the trees themselves rest in their own place's winter. It also clears out what is no longer used: the limbs in layers of 0.6.0 (off since 0.7.0) are gone, and the thinning of the leaf pictures, which Seasons used to make, is now done here. Dynamic Leaves is the link between Dynamic Trees and Seasons: what the seasons do to the leaves of the trees. Before it, 0.7.1 gave the settings screen readable names, and 0.7.0 gave the mod its name, Dynamic Leaves (it was called Foliage up to 0.6.0), and left the branches to Dynamic Trees again. Before it, 0.6.0 made leaves thin from the outside of their picture and the upright small branches of a bare tree short. Before it, 0.5.0 made the bare tree and the fall look right: a bare crown is small branches in the tree's own bark, built like the branches of Dynamic Trees; a leaf block gets smaller as its leaves fall and ends as a small tuft on a twig; and a leaf block that changes while you look at it lets a few leaves go. Before it, 0.4.0 gave the trees the rest of their year: leaves in the air, trees that rest in winter and bear fruit in season, snow that falls with the leaves, far crowns under Distant Horizons, and `/dynamicleaves restore`.
>
> **Every player needs Dynamic Leaves to join a server that has it**, because the bare blocks are blocks of the mod. Read [Taking the mod out of a world](#taking-the-mod-out-of-a-world) before you remove it.

- [What it does](#what-it-does): for players and pack makers
- [Settings](#settings): each player's own, and the rules of the world
- [Other mods and resource packs](#other-mods-and-resource-packs)
- [For developers of Dynamic Leaves](#for-developers-of-dynamic-leaves): how it works, building, testing

---

## What it does

### How leaves look

These are the rules coolcritter22 set for the look (2026-12-10 and 2026-12-11):

- **A leaf block in full leaf is the game's own.** It is drawn by the leaf model Dynamic Trees gives it, exactly as in a game without Dynamic Leaves, with the game's own faces, picture and shading.
- **Fewer leaves show by size and color only.** While leaves fall or come back, a leaf spot is drawn smaller: as a box of the same leaf picture, the pixels at the same places as on a whole block, as bright as a whole block in the same light. Nothing is thinned or made see-through. The color is Seasons' business.
- **Leaves grow strictly outward.** Of two leaf spots that touch, the one further out is never the larger. In autumn a crown shrinks from its edge inward, in spring it grows from its branches outward.
- **Small leaf spots connect.** A smaller leaf spot reaches the side of its block wherever a neighbor has something for it to lean on: a leaf block with leaves, a branch, a full block, or snow on top. So two small spots side by side are one shape, and so are a small spot and the whole leaf block it sits on. A spot with nothing to lean on would hang in the air, so it shows nothing (the order of the leaf calendar keeps that from happening on a tree).
- **Leaves are never smaller than half a block.** The smallest sizes are for buds.

A leaf spot of a bare tree is drawn as a small branch in the tree's own bark, built like the branches of Dynamic Trees, only thinner: a main twig two pixels thick grows out of the wood into the leaf spot, and up to three twigs one pixel thick leave it in different directions. There are sixteen of them, so no two neighbors look alike. The last leaves of autumn and the first of spring sit at the foot of that small branch, against the wood.

All kinds of leaves that Dynamic Trees itself adds go through the year this way if they are listed in `kinds`: oak, birch and dark oak by default.

The wood of the trees is Dynamic Trees' own: Dynamic Leaves changes their leaves, not their shape.

### The leaf calendar

Oak, birch and dark oak lose their leaves at the end of autumn and grow them back at the start of spring. Spruce, jungle, acacia, mangrove, cherry and azalea stay green. The days are those of the Calendar mod.

**Each place its own year.** Autumn, winter and spring are each place's own, as Seasons works them out from how warm the place is through the year, the same seasons that give it its colors. They need not be as long as the calendar's seasons, nor come at the same time:

- In plains the seasons are about the calendar's, so their trees are bare through the calendar's winter.
- A taiga's winter is long: its trees go bare days before those of the plains and leaf out days after them (with the calendar's default year of 56 days, a taiga is bare for about 26 days, the plains for 14).
- Where it is winter all year (snowy plains, snowy taiga, groves and the like), the trees that shed stand bare all year.
- Where the winter is very short, or a place has a cold spell but no winter of its own (a beach, a stony shore), the trees are bare for 2 days around the coldest days.
- Where Seasons says there is no winter at all (jungles, savannas, badlands, the desert, mangrove swamps, warm oceans), trees keep their leaves all year.
- **Climate by position** (Seasons 0.20.0 with Climate Zones): in such a world the year of a place comes from where it lies, not from its biome alone. Two oak woods in plains, one far north and one near spawn, go bare on different days: the northern one earlier and for longer. Each chunk has one climate, so a forest changes chunk by chunk, in steps too small to see across a landscape. Biomes that keep their own year stay as above: a snowy biome is bare all year wherever it lies, and a place without winter keeps its leaves. Without Climate Zones, everything goes by the biome as before.
- Height does not count: a tree on a hill goes by the year of its place, as Seasons' colors do.
- A tree on the border of two biomes goes by both: each leaf block by the place it stands in, as the game stores biomes, in cubes of 4 by 4 by 4 blocks. On the border of plains and a taiga the taiga half of a crown can stand bare for some days while the plains half is still in leaf. The tree's growth and rest go by the place of its root.

**Autumn.** The leaves fall during the last 7 days of the place's autumn. Not all trees go at once:

- Kinds start on different days: birch first, oak a day later, dark oak a day after oak.
- Trees of one kind start up to a day apart, depending on where they stand. Trees close to each other go together, so a forest thins in soft patches and not tree by tree at random.
- One tree takes about 4 days. Its crown shrinks from the far edge inward, one layer of leaf blocks after the other, so the leaves draw back toward the branches. The layers take turns: the thin outer layers go quickly, and the innermost one, right at the branches, which is most of a crown, takes half of the tree's days (`innerShare`). A leaf block gets smaller in steps: 14 pixels, 12, then 8 (half a block) for its last leaves, then it is gone.
- A smaller leaf block leans on what is next to it: its branch, the leaf blocks further in, which are never smaller, and snow that rests on top. Nothing is left floating in the air.
- When the place's winter begins, every tree there that sheds is bare.

**Winter.** A bare crown is drawn as small branches: every leaf spot next to wood carries one, in the bark of its tree, and the rest is air. That is 3 to 4 faces per leaf block instead of the 6 of the unmodded game. A small branch that grows level is 9 to 12 pixels long; one that stands straight up or hangs straight down is the short kind, so that nothing on a limb stands more than about half to two thirds of a block high. `winterTwigs` and `twigForks` set how many there are; with `winterTwigs = NONE` a bare crown costs next to nothing.

**Spring.** The leaves come back during the first 7 days of the place's spring, in the same order of kinds and patches. A tree first shows buds for a day: a small light green knot on the end of every main twig. Then the leaves come out at the branches and spread outward, layer by layer: a leaf block is first half a block (8 pixels) at the foot of its twig, then 12 pixels, then whole. On day 7 every tree is in full leaf.

The leaves do not change all the time but 4 times a day, and only the part of the landscape whose look really changed is drawn again, spread over some seconds.

### Real bare branches

Dynamic Trees keeps a tree alive through its leaf blocks: a twig only holds while leaf blocks surround its tip. So the leaf blocks of a bare tree cannot simply be removed, or the twigs would rot and the tree would grow back in another shape. Instead, a leaf spot that has lost its leaves holds a **bare block** ("Bare Twigs") until its leaves return. For the tree it is a leaf like any other. For everything else it is next to nothing:

- **You walk, shoot and look through it.** It has no collision and no outline: the crosshair goes through it to whatever is behind, and a block can be placed where it is. Animals and monsters take it for open air.
- **Light passes through it.** The ground under a bare tree is as bright as open land, and the last leaves inside a crown that is going bare are lit by the sky instead of standing in the dark.
- **Rain and snow fall through it.** Snow that lay on a leaf block goes with its leaves, and snow settles on the ground under bare trees.
- **It drops nothing.** A bare tree that is cut down gives its wood as always, and no leaves, seeds or sticks from its crown.
- **It burns like wood, not like leaves.** Fire eats its way into a bare crown as slowly as it eats logs, and does not run along the outside of it as it does along leaves. (It has to be able to burn at all: fire only starts in open air, and a bare block is not air, so a crown of bare blocks that could not burn would keep fire away from its own twigs.) Both numbers are settings.
- **Water stays where it is.** Water does not flow into a bare block, as it does not flow into leaves. A stream that a crown holds back in summer does not break through in winter.
- **The tree stays as it is.** Its twigs hold, a tree that grows in winter grows bare, and in spring every spot gets its leaf block back with nothing lost.

A spot holds its bare block from the stage "a few last leaves" in autumn until "first leaves" in spring, so the last and the first leaves of a crown already hang in open air. How a tree is drawn never depends on which of the two blocks is there: both are drawn by the same rule from the date.

The server swaps the blocks a little at a time, the trees nearest to the players first (see the settings under [`bareBranches`](#the-rules-of-the-world-configdynamicleaves-commontoml)). When a whole forest goes bare at once, for example when you come back in winter to land you last saw in summer, the trees around you are done within seconds and the ones far away some time later. Until a tree's turn comes it already looks bare, but still gives shade and can be stood on.

Every plain kind of Dynamic Trees leaves has a bare block, also those of addons. Palm fronds and the wart blocks of the Nether trees have none; if they are listed to shed, they change their look only.

### Leaves in the air

While the leaves fall, single leaves drift down out of the crowns around you: they start under a leaf block that is losing its leaves right now, in the color that tree has that day, turn as they sink, swing a little wider as they go, and lie still for a moment on the ground before they vanish. Nothing of this is sent anywhere and nothing is stored; each player's game finds its own leaves in the air around the player, so a forest costs no more than a single tree.

A leaf block that loses leaves while you look its way also lets a few go at that very moment (`burst`), so that a crown does not change without a sign. The calendar moves 4 times a day; at each of those moments the leaf blocks around you are gone through, the nearest first and a few per tick, and those in front of you that just lost leaves drop some. Blocks behind you are skipped.

On days when leaves fall nowhere in the world nothing is looked at at all. On the others, the game's own particle setting is followed: "decreased" halves the leaves, "minimal" switches them off. How many there are, how far they start and how many may be in the air at once are settings ([`fallingLeaves`](#the-look-configdynamicleaves-clienttoml)), and a player who wants none switches them off.

### The year of the tree itself

Dynamic Leaves tells Dynamic Trees what the season is, so the trees live by the same year as their leaves, each place by its own:

- **In its place's winter a tree rests.** Nothing grows, no seed falls from a crown by itself, and fruit that still hangs withers and drops. The trees of a taiga rest through its long winter. A setting (`growthInWinter`) lets trees grow all winter for anyone who would rather have that.
- **Saplings rest then too** (since 0.8.4). Bone meal does nothing on a sapling while its place is in winter: none is used up, and the player reads "Saplings rest in winter" above the hotbar; a dispenser's bone meal does nothing either. Nor does a sapling sprout by itself (one of Dynamic Trees sprouts about a minute after it is planted): one planted in winter waits for spring. Where it is winter all year, saplings wait for the calendar's summer. This goes for Dynamic Trees' own saplings and for the game's own saplings that Dynamic Trees turns into its trees when they grow (its setting `replaceVanillaSaplings`, which the pack turns on; a sapling planted while crouching, for one): in winter those stay saplings until spring. Only the server decides, so the hand swings as for any use of bone meal, and the hint says why nothing grew. With Dynamic Trees' own seasonal growth off (its setting `enableSeasonalGrowthFactor`), its trees grow in winter, and so do saplings.
- **Outside winter** Dynamic Trees' own curves of the year decide, along the place's own seasons, as they do with any seasons mod: growth is strongest in spring and summer, seeds fall mostly in autumn, and each fruit has its own best season.
- **Where it is winter all year** (snowy plains, snowy taiga, groves and the like) trees grow and bear in the calendar's summer and rest the rest of the year.
- **Where there is no winter** (deserts, jungles, savannas, anywhere Seasons says so), and where it is summer all year, trees grow and bear all year, exactly as in a game without seasons. A place with a cold spell but no winter of its own (a beach) never rests either, though its trees stand bare for 2 days.
- Dynamic Trees decides for itself which mod it listens to. Its setting `preferredSeasonMod` in `config/dynamictrees-common.toml` is `*` by default, which means the first seasons mod that is installed; `dynamicleaves` names Dynamic Leaves. With another seasons mod installed as well, set it to the one you want. Dynamic Leaves' own side can be switched off with `seasonSource`.

**Fruit and snow on a spot that goes bare.** Fruit hangs under a leaf block. When that block goes bare its fruit falls to the ground as a dropped item instead of hanging in a bare crown, and snow that lay on the crown falls down to the first block that can hold it, so the snow of a winter forest lies on the ground and not in the air. Snow does not settle on bare crowns while they are bare.

### The command

`/dynamicleaves` is for the owner of a world or an operator of a server (permission level 2):

| Command | What it does |
| --- | --- |
| `/dynamicleaves status` | Where the leaf calendar stands, how many of the world's biomes with a winter are in full leaf, bare, losing their leaves or getting them back, where the place you stand in is in its own leaf year, and what the server has done to the blocks of this world so far. |
| `/dynamicleaves bare on` / `off` | Switches `bareBlocks` on or off and writes it to the settings file. `on` is refused while a sweep runs. Switched on some other way during a sweep (on the settings screen or in the file), the bare blocks wait until the sweep has finished or is stopped. |
| `/dynamicleaves restore` | Gives every chunk that was ever written to disk its leaf blocks back, a few chunks per tick, and says how far it is while it runs. Switches `bareBlocks` off first. |
| `/dynamicleaves restore <chunks>` | The same with another number of chunks per tick, 1 to 64 (4 by default). |
| `/dynamicleaves restore status` / `stop` | How far the sweep is, and stopping it. |

`/dynamicleaves restore` is what to run before the mod is taken out of a world (see [Taking the mod out of a world](#taking-the-mod-out-of-a-world)). It reads every chunk of the world from disk and loads only the chunks that hold bare blocks, which takes a while on a big world; the server stays playable while it runs, because nothing in a tick waits for the disk.

### What it costs

In summer Dynamic Leaves draws nothing of its own: every leaf block is the game's, with the game's 6 faces (before 0.9.0 the shapes drew about 4 per leaf block, because faces between leaf blocks were left out; that saving is given up for the game's own look). While leaves fall or come back, no leaf spot is drawn from more faces of leaves than the 6 of a whole block: a smaller leaf spot is one box of 6 faces. The small branches of bare trees are bark and counted apart (`twigForks`). Measured on full-grown trees of Dynamic Trees, standing alone, in faces per leaf block with the default settings:

| Tree | Summer | Winter | Costliest day of the year |
| --- | --- | --- | --- |
| Oak | 6.0 | 3.9 | 6.7 |
| Birch | 6.0 | 3.5 | 6.5 |
| Dark oak | 6.0 | 3.0 | 6.2 |
| Spruce, jungle, acacia, cherry, mangrove, azalea | 6.0 | 6.0 | 6.0 |

(From one run of the game tests; Dynamic Trees grows every test tree a little differently.) The costliest days are in the week of new leaves in spring: a leaf spot next to wood then has its first leaves, a box of 6 faces, with its small branch still standing in it (17 faces with the default `twigForks`). With `winterTwigs = MORE` a bare crown costs more: oak 6.0, birch 5.7, dark oak 3.6. Where leaves cannot be see-through (the game's "fast" graphics, or Sodium's fast leaves), whole leaf blocks are the game's there too, and so is how it hides their faces.

The leaves in the air cost about as much as light rain at the default settings, and nothing at all on days when leaves fall nowhere in the world.

---

## Settings

There are two files. Both can also be changed in the game under Mods, Dynamic Leaves, Config, and both take effect as soon as they are changed, except `seasonSource`, which takes effect when the game is started again. On a server only the server's `dynamicleaves-common.toml` counts (it sends the leaf calendar to every player), so a player who changes the world settings on the screen there changes only their own worlds; the look in `dynamicleaves-client.toml` is always the player's own.

### The look: `config/dynamicleaves-client.toml`

Each player's own.

| Setting | Default | What it does |
| --- | --- | --- |
| `winterTwigs` | `NEAR` | Which leaf spots of a bare tree carry a small branch: `NONE` (the branches of Dynamic Trees only), `NEAR` (the spots next to wood) or `MORE` (also spots deep in the crown, see `twigDepth`). |
| `twigForks` | `3` | How many thinner twigs leave the main twig of a small branch, 0 to 3. The main twig costs 5 faces and each thinner one 4, on every leaf spot next to wood, all winter. Lower it if bare forests cost too many frames. |
| `twigDepth` | `3` | With `winterTwigs = MORE`: leaf spots at least this deep in the crown also carry a small branch, a thinner one that grows out of the leaf spot they hang on to (1 is the far edge, most trees go up to 4). |
| `fallSize` | `12` | The size in pixels (a block is 16) a leaf block shrinks to in autumn once most of its leaves are gone, 8 to 14. Before that it is halfway between this and a whole block. |
| `lastSize` | `8` | The size of a leaf block with its last leaves, 8 to 14, at the foot of its small branch. |
| `budSize` | `4` | The size of a bud, 3 to 8, or 0 for no buds. Buds are the only leaves smaller than half a block. |
| `firstSize` | `8` | The size of a leaf block with its first leaves in spring, 8 to 14. |
| `halfSize` | `12` | The size of a leaf block with half-grown leaves, 8 to 14. |

The settings `shape`, `fastLeaves`, `maxFaces`, `tipSides`, `clumpSides`, `cardWidth`, `cardHeight`, `tuftSize`, `tipSize` and `clumpSize` of 0.8.4 and before are gone with the shapes. A file that still holds them is rewritten once when the game starts, without them; the other values stay.

The leaves that drift down while the leaves fall have their own section, `fallingLeaves`:

| Setting | Default | What it does |
| --- | --- | --- |
| `fallingLeaves` | `true` | `false`: no leaves in the air, and nothing is looked at. |
| `amount` | `3` | How many leaves fall, 1 (a few) to 10 (a shower). |
| `distance` | `24` | How far from the player leaves start, in blocks, 8 to 48. |
| `most` | `200` | How many leaves may be in the air at once, 0 to 2000. The game's own weather holds a few hundred raindrops, so 200 leaves cost about as much as light rain. |
| `burst` | `3` | How many leaves a leaf block lets go when it loses leaves while you look its way, 0 to 8. 0 switches that off. |

### The rules of the world: `config/dynamicleaves-common.toml`

The file has three sections.

**`leafCalendar`**: when the leaves fall and come back, and for which trees. On a server these are the server's: it sends them to every player who joins, and again when the file changes. Days are days of the Calendar mod, and parts of a day are allowed. Autumn, winter and spring are each place's own (see [The leaf calendar](#the-leaf-calendar)).

| Setting | Default | What it does |
| --- | --- | --- |
| `enabled` | `true` | `false`: trees keep their leaves all year. |
| `fallDays` | `7` | The leaves fall during this many days at the end of a place's autumn. On the last of them, when the place's winter begins, every tree there that sheds is bare. |
| `returnDays` | `7` | The leaves come back during this many days at the start of a place's spring. On the last of them every tree there is in full leaf. |
| `treeDays` | `4` | How many of those days one tree takes. Lower than the two above, so that not all trees change at once. A tree that starts late takes fewer days, so that it is done in time. |
| `budDays` | `1` | In spring a tree first shows buds only. This many of its days go to the buds. |
| `shiftDays` | `1` | Trees of one kind start up to this many days apart, depending on where they stand. |
| `shiftPatch` | `16` | How many blocks across the patches are within which trees start close together. |
| `stepsPerDay` | `4` | How many times a day the leaves move on. More steps are smoother, but the landscape is drawn again more often while leaves fall or grow. |
| `innerShare` | `0.5` | A tree loses its leaves from the outside in and gets them back from the inside out, one layer of leaf blocks after the other. The innermost layer, right at the twigs, is most of a crown: this is the share of a tree's days it takes for its change, 0.1 to 0.9; the thin layers further out share the rest. |
| `deepest` | `4` | Dynamic Trees numbers leaf blocks by how well they are supplied: 1 at the far edge, higher toward the twig. This number or more counts as right at the twig. |
| `kinds` | birch, oak, dark oak | The kinds of leaves that fall, one line each: the leaf block's id and the day its kind starts on (0 for the first kinds, up to 60). Every kind goes from the edge of the crown inward, so the last leaves sit at the twigs. All other leaves stay green. |

The default list of kinds:

```toml
kinds = ["dynamictrees:birch_leaves, 0", "dynamictrees:oak_leaves, 1", "dynamictrees:dark_oak_leaves, 2"]
```

Lines written before 0.8.0 had a third part, the order (`outside_in` or `inside_out`). They are still read, and the third part is left out of account: every kind goes from the edge inward.

If the fall or the return is set longer than a place's autumn or spring, it is cut to that season's length. Where a place has only a short mild spell between two winters, the fall and the return share it.

**`bareBranches`**: how the server swaps leaf blocks for bare blocks. Only the server reads these.

| Setting | Default | What it does |
| --- | --- | --- |
| `bareBlocks` | `true` | `false`: leaf blocks are never swapped. Bare trees are then only drawn bare: they still give shade, hold snow and stop arrows. Bare blocks already in the world are turned back into leaf blocks as players come near. While `/dynamicleaves restore` runs, bare blocks stay off even if this is `true`, and come back once it is done. |
| `chunksPerTick` | `64` | The most chunks the server looks at in one tick. Most are done at a glance: a chunk without leaves, or one where nothing can be wrong at this time of year, costs next to nothing. |
| `changesPerTick` | `300` | The most blocks the server swaps in one tick. Every swap is sent to the players in view, whose games then work out the light anew. Lower this if players stutter when leaves fall; raise it if bare forests take too long to let the light through. |
| `millisPerTick` | `1.0` | The most time the server spends on this in one tick, in thousandths of a second. A tick lasts 50. |
| `twigsBurn` | `5` | How easily fire eats a bare block, 0 to 300. A log has 5, leaves have 30 to 60. With 0 bare blocks never burn, and fire cannot reach the twigs and branches inside a bare crown. |
| `twigsSpreadFire` | `0` | How easily fire starts in the open air next to a bare block, 0 to 300. A log has 5, leaves have 30 to 60. With 0 fire does not jump along the outside of a bare crown, though it can still eat its way in. |

**`trees`**: what the season does to the trees themselves, not to their leaves. Only the server reads these.

| Setting | Default | What it does |
| --- | --- | --- |
| `seasonSource` | `true` | `true`: Dynamic Leaves tells Dynamic Trees what the season is, so its trees rest in winter and bear fruit in season, each place by its own seasons (see [The year of the tree itself](#the-year-of-the-tree-itself)). `false`: Dynamic Trees is left as it is. A change takes effect when the game is started again (the settings screen says so): Dynamic Leaves signs up with Dynamic Trees once, when the game starts, and Dynamic Trees cannot take a sign-up back (it picks among the mods signed up each time a world opens). |
| `growthInWinter` | `false` | `true`: trees grow, drop seeds and bear fruit in winter as in the rest of the year. `false`: in its place's winter a tree rests, and saplings do not sprout (bone meal does nothing on them); where it is winter all year, they rest outside the calendar's summer. Only where there is a winter, and only with `seasonSource`. |

The setting `layeredLimbs` of 0.6.0 to 0.7.1 is gone with the limbs in layers, and `spotShare` and `depthWeight` of 0.8.4 and before are gone since 0.9.0 (leaf blocks now go strictly in order of their layer, see `innerShare`). A file that still holds them is rewritten once when the game starts, without them.

### Taking the mod out of a world

Bare blocks are blocks of Dynamic Leaves. If the mod is removed while a world holds them, the game turns them into air, and Dynamic Trees then lets the twigs of those trees rot and grow anew. To avoid that:

1. Run `/dynamicleaves restore`. It switches the bare blocks off and then gives every chunk that was ever written to disk its leaf blocks back, a few chunks per tick. It says how far it is while it runs, and you can keep playing.
2. Wait for the line that says it is done, then remove the mod. If that line says the bare blocks are switched on in the settings (someone switched them on while the sweep ran), switch them off with `/dynamicleaves bare off` and run the restore again. `/dynamicleaves restore stop` says the same when the sweep is stopped.

In summer there is nothing to do: no tree holds a bare block then. The sweep reads every chunk of the world from disk, and loads and saves the ones with bare blocks, so it takes a while on a world that has been played for long.

---

## Other mods and resource packs

- **Sodium**: works, and is what Dynamic Leaves is tested with. Whole leaf blocks are the game's, so Sodium draws and hides their faces as it always does; the faces of a smaller leaf spot are handed over without a side, so they never depend on how a renderer hides faces.
- **Seasons** (0.20.0 or newer): gives the leaf colors, says where there is a winter, and cuts every place's year into its own seasons, which the leaves and the trees go by. Seasons only colors the leaves: shrinking leaves and bare trees are Dynamic Leaves' alone, and the game's own leaf blocks (not Dynamic Trees) keep their leaves all year. A player's game gets the places' years from the server right after joining; until then every place with a winter goes by the calendar's year.
- **Calendar**: gives the days. Without a calendar for a world (before its date has arrived from the server) every tree is drawn in full leaf.
- **Dynamic Trees**: Dynamic Leaves patches two places in it. The first (since 0.8.1): right after Dynamic Trees has worked out a leaf block's new distance from its branch, which it keeps to itself, the change is passed on to the players who see that leaf, for every kind of leaves that goes bare. If a later Dynamic Trees changes that code, the patch is left out, the log says so once at the start, and a few leaves may be drawn one stage off in autumn and spring. The second (since 0.9.0): a leaf block that is drawn smaller than a whole block no longer darkens the faces around it for the game's soft shadows; without it, thin dark lines show on the leaf blocks next to smaller leaves.
- **Fowl Play** (and other mods that let birds stand on leaves): birds perch on leafy crowns as Fowl Play has them, but a bare block holds nobody up, birds included (since 0.8.4). Fowl Play lets birds stand on top of every block that is a leaf block to the game, which a bare block is for Dynamic Trees' sake; Dynamic Leaves patches the game's collision shapes so that a bare block always keeps its own, which is none. A bird perched where the leaves go bare falls, and Fowl Play's birds then fly off.
- **On a server**: the server and every player need Dynamic Leaves. The server holds the rules of the leaf calendar, sends them to the players and swaps the blocks of bare trees. A player with Dynamic Leaves can still join a server without it; the trees then go through the year as a look only, by the rules of the player's own file.
- **Snow mods and falling snow**: snow cannot lie on a bare crown, because nothing rests on a bare block. Snow that lay on a crown falls down with the leaves to the first block that can hold it, so a winter forest has its snow on the ground. Snow mods that lay snow on blocks (Snow! Real Magic and the like) are not hindered: they simply find nothing to lay it on up there.
- **Sodium**: works with and without it. So that smaller leaves take the same soft shadows as whole leaf blocks, Dynamic Leaves patches one place in the game's own drawing of blocks and the matching place in Sodium (its light notes per block, written against Sodium 0.8.13; since 0.9.0). If either changes, that patch is left out, the log says so once, ten seconds after the first smaller leaves were drawn, and smaller leaves are shaded somewhat darker than whole ones next to them.
- **Distant Horizons**: far crowns keep their leaves all year. Distant Horizons builds its own picture of the land from the blocks of a chunk and keeps it for land nobody has been near for months, so bare blocks would make a patchwork of it: bare where someone happened to walk in winter, leafy everywhere else. Dynamic Leaves hands it the leaf block wherever a bare block stands, as it builds that picture. Nothing of Distant Horizons is changed and nothing it has stored is written. Up close the crowns are bare as they should be; a season color of its own for far crowns is a later step.
- **Resource packs**: a whole leaf block is the game's, so a pack that changes the leaves changes it as always. The smaller leaf spots of autumn and spring and the buds use the same leaf picture, and the small branches are drawn in the bark of the tree's branches, whatever pack that comes from: nothing needs pictures of its own.
- **Fast graphics** (leaves that are not see-through): whole leaf blocks are the game's, solid as the game draws them there. The smaller leaf spots of autumn and spring are solid boxes of the same picture.
- **Leaves from other mods** (addons of Dynamic Trees): whole leaf blocks stay as their mod draws them. To let them fall in autumn as well, add their leaf block to `kinds` in `config/dynamicleaves-common.toml`; while they fall or come back they are drawn smaller with their own leaf picture, if they are drawn as a plain cube with one texture.
- **Trees that are not Dynamic Trees** (the game's own leaf blocks, placed by hand or by other mods) are not touched.

---

## Roadmap

| Version | What |
| --- | --- |
| 0.1.0 | Leaf shapes. |
| 0.2.0 | The leaf calendar as a look: leaves thin out and fall over the last days of autumn, bare twigs in winter, buds and young leaves over the first days of spring, in the new shapes. |
| 0.3.0 | Real bare branches: leaf blocks of bare trees are swapped for an empty stand-in, so rain, snow, light and players pass through winter crowns. |
| 0.4.0 | The rest of the year: leaves that drift down while they fall, trees that rest in winter and bear fruit in season, fruit and snow that come down with the leaves, `/dynamicleaves restore`, and far crowns that keep their leaves under Distant Horizons. |
| 0.5.0 | A better bare tree and a better fall: small branches in the tree's own bark instead of flat twig pictures, leaf blocks that get smaller as their leaves fall, and leaves let go by a leaf block that changes in view. |
| 0.6.0 | Trees shaped after real trees: level limbs in layers for oak and birch, leaves that thin from the outside of their picture, short upright twigs on bare trees. |
| 0.7.0 | The name Dynamic Leaves, and Dynamic Trees' own branches again by default; the limbs in layers stay as a setting. |
| 0.7.1 | The settings screen: every name readable and in full, and it says when a change takes effect. |
| 0.8.0 | Each place its own year: leaves and trees go by the seasons Seasons gives every biome. The limbs in layers are taken out, and the thinning of the leaf pictures moves here from Seasons. |
| 0.8.1 | Fixes from the code review of 2026-11-29: players' games know every leaf's distance from its branch, less work for the leaf model, the server and resource loading, and a restore that does not freeze the server and misses no chunk. |
| 0.8.3 | Fixes from a second review of 0.8.0: the leaf model skips its work again in summer, section by section; a year cut into a single season; more tests of each place's own year. |
| 0.8.4 | Fixes from the 0.7.1 playtest: birds fall from bare crowns, a sapling that sprouts in a bare spot is bare at once, saplings rest in winter. |
| 0.10.0 | Leaves follow the climate of their place (this version): with Seasons 0.20.0 and Climate Zones a place's leaf year comes from where it lies, not from its biome alone. |
| 0.9.0 | How leaves shrink and grow, reworked: whole leaf blocks are the game's own, fewer leaves show by size and color only, strictly outward, small spots join, never smaller than half a block. |

Ideas for later: a season color of its own for the far crowns of Distant Horizons, and leaves that gather on the ground.

The whole design is in `docs/build-plan.md` and the design document it links to. What the mod costs, measured, is in `docs/measurements.md`.

---

## For developers of Dynamic Leaves

### How it works

The look happens in the game client while it builds the picture of a chunk. The server holds the rules of the leaf calendar, sends them, and swaps leaf blocks for bare blocks and back.

- `season` package: the leaf calendar, plain whole-number arithmetic, the same on a server and a client. `LeafYear` is the leaf year of one place, made from its year as Seasons cuts it into local seasons (`PlaceYear`): when its trees are in full leaf, lose their leaves, stand bare and get them back. `LeafYears` holds the leaf years of all biomes of one side for one set of Seasons' years, and the calendar's year for biomes Seasons has no year for (and for every biome until the years are known). `LeafClock` is one step of the year: it knows where every place stands in its leaf year (a `LeafMoment`: full, falling, bare or coming back, and how far) and answers for a leaf block at a position which `LeafStage` it is at (full, thin, thinner, last leaves, bare, buds, first leaves, half grown). `SeasonSettings` are the rules, `LeafCalendar` holds the ones in use and makes the clock from the Calendar mod's date and Seasons' years.
- `shape` package: plain arithmetic, no drawing. `Surround` reads the six neighbors of a leaf block into one number (open sides, where the wood is, where the heart of the crown is, whether snow lies on top). `ShapeRules` turns that, the settings and the stage into a `Recipe`, one number that says which pieces the block gets. A block in full leaf gets no recipe (`Recipe.NONE`): it is the game's. `ShapeRules.boxBounds` says where a smaller leaf spot's box lies in its block, and `MiniBranch` the boxes of a small branch. `LeafLook` joins the clock, the biome of each block and the shape rules for one chunk-building thread.
- `client.model` package: `LeafModel` wraps the leaf block's own model. The game asks it once per block for the recipe (`getModelData`) and then for the faces (`getQuads`); for a block in full leaf it hands the question to the wrapped model, so the game draws the block as it always does. The faces of a recipe are built once (`QuadMaker`) and shared by every block with that recipe. `LeafModels` holds the settings and puts the wrappers in place when the game has loaded its models.
- `client.ClientLeafClock`: looks at the calendar and Seasons' years once a tick, swaps the clock when a step has passed or the years changed, and asks Seasons for a redraw when the look of any tree changed.
- `block` package: the bare blocks. `BareLeavesBlock` is a leaf block of Dynamic Trees with everything a player could notice taken away. `BareLeavesProperties` is its "leaf kind" for Dynamic Trees and passes every question (tree family, how water spreads, how well it burns) on to the kind of the leaf it stands in for. `Twins` makes one bare block for every plain leaf kind when the game registers blocks, pairs them up and tells every tree species that the bare blocks are leaves of its own.
- `world` package: `SpotRule` says which of its two blocks a leaf spot holds at a moment of the leaf calendar. `LeafWalker` (one per world, on the server) looks at the chunks in view of the players at every step of the calendar, and whenever the places' years change, and swaps what is wrong, within the limits of `WalkSettings`. `TreeSeasons` is the season Dynamic Leaves hands to Dynamic Trees: plain arithmetic on the date and the place's year, with no state of its own, because Dynamic Trees asks from several threads. `RestingSaplings` keeps saplings from sprouting while their place rests (since 0.8.4), on the server only: it cancels NeoForge's bone meal event, Dynamic Trees' own event before a sapling turns into a tree, and, ahead of every other listener, NeoForge's event for a growing tree when the sapling is one of the game's that Dynamic Trees would replace (Dynamic Trees takes such a sapling away before it plants its young tree). `Restore` is the sweep of `/dynamicleaves restore`: it reads the headers of the world's region files for the list of chunks that were ever written, has the game's chunk worker read their data off the server's thread, and loads and sweeps only the finished chunks whose data names a bare block.
- `mixin` package: the one patch into Dynamic Trees (`DynamicLeavesBlockMixin`, since 0.8.1), which hands every new distance of a leaf block to `world.LeafDistanceSync`, which passes it on to the players; the patches into the game's block states (`BlockStateBaseMixin`, since 0.8.4): one keeps a bare block without collision whatever other mods do to leaves (Fowl Play lets birds stand on them), and one tells the walker of every leaf block of Dynamic Trees put into the world or changed there; the soft shadow patches (since 0.9.0, see `shape.LeafShade`): a second one in `DynamicLeavesBlockMixin`, `ModelBlockRendererMixin` for the game's own drawing and `SodiumLightDataMixin` for Sodium's (both only in a game with a screen); and `DynamicLeavesMixinPlugin`, which warns in the log once at the start for each optional patch into Dynamic Trees that did not find its place (the two into the drawing code are checked while the game runs, `LeafModels.checkShadePatch`). `META-INF/accesstransformer.cfg` opens two parts of the game's chunk map for the restore sweep.
- `command` package: `DynamicLeavesCommand`, the `/dynamicleaves` command.
- `client.fall` package: the leaves that drift down in a player's game. `FallingLeaves` looks at a few places around the player at the end of every tick and starts a `FallingLeaf` under a leaf block that is losing its leaves; `FallSettings` are the player's settings for it.
- `compat` package: `DistantHorizons` looks whether that mod is installed, and only then loads `DistantHorizonsLink`, which hands Distant Horizons the leaf block wherever a bare block stands while it builds its far picture.
- `client.BareBlockStates`: a small resource pack made in memory that gives every bare block a block state file, so that the game does not report missing models. The models themselves are put in place by `LeafModels`: a bare block is drawn by the model of its leaf.
- `network` package: the rules of the world, sent to players when they join and when the file changes. The places' years are not sent by Dynamic Leaves: each side makes them from Seasons' years, which Seasons keeps the same on both.
- `util` package: `PosHash`, fixed random numbers per position.

Things that are easy to get wrong:

- The model is asked on several chunk-building threads at once. Settings and the clock are unchanging objects that are swapped as a whole; built faces are kept in a table that is read without a lock (`RecipeTable`); each thread has its own `LeafLook`.
- A recipe's faces are all given in the answer for "no side", so the game never hides one of them by a neighbor. This works the same in the game's own chunk builder and in Sodium. A block in full leaf is answered by the wrapped model, side by side, as always.
- Whether a smaller leaf spot leans on a neighbor depends on the neighbor's stage too: a leaf block holds its neighbors while it has any leaves. So the model works out the stage of each leaf neighbor, with the same rule.
- A face of a leaf box that is drawn back from the side of its block lies an eighth of a pixel in from its whole pixel (`ShapeRules.DRAWN_BACK`), and every face of a small branch on a quarter pixel: two faces in one plane would flicker, and under the last and first leaves a twig stands inside its box.
- Soft shadows on leaf boxes take three patches, or small leaves stand out from whole ones (`shape.LeafShade`). (1) A leaf block of Dynamic Trees always says it darkens the faces around it like a block that fills its place (0.2); while it is drawn smaller it answers 1.0 (`DynamicLeavesBlockMixin`), or the strip of a neighbor's face that shows past the box is a thin dark line. Only a game with a screen knows how a block is drawn, so the client sets the rule (`LeafModels.drawnSmaller`). (2) and (3) The game and Sodium both shade a face that lies inside its block from the blocks beside that block (Sodium in part, by depth), except in blocks one cannot walk into; `ModelBlockRendererMixin` and `SodiumLightDataMixin` add our leaf blocks to that exception, so a drawn-back face of a box is shaded exactly like a whole block's face on that side. All six faces of a box take soft shadows.
- The stage is never stored. It is worked out from the date, the year of the block's place, the kind of leaves and the position each time a chunk is drawn, so a chunk drawn today and its neighbor drawn tomorrow can differ by one step until the redraw reaches both. The redraw after a step is Seasons' (spread over some seconds).
- The place of a block is its biome as the game stores it, in cubes of 4 by 4 by 4 blocks (`getNoiseBiome`), not the blend the game draws grass colors with, so a server and a player's game agree on every block. `LeafLook` keeps where the last 64 cubes stand, so a chunk asks for few biomes.
- A server and a player's game hold different biome objects for the same biome. Everything that compares across the two (the self test) goes by the biome's name.
- Seasons makes a new set of years whenever its climate changes, and a player's game gets the server's climate right after joining. `LeafYears.forLevel` then makes new leaf years, the clock is made again, and the landscape is drawn again where its look changed.
- In a real world the clock is never "all in full leaf": a snowy biome is bare all year. So the leaf model and the walker both decide per chunk section, from the list of biomes the game keeps with each section. The walker skips searching a section whose places are all in full leaf or all bare. The leaf model works nothing out in a quiet section: one where every place listed in it and in the six sections around it is in full leaf or has no winter (the neighbors count because a leaf block's look depends on its neighbors' leaves). A list may name more than its section holds, never less: a biome that has left it, and in new land plains, the biome every section starts with, until its chunk has been saved and loaded again. So a section that counts as quiet is quiet, and a list that names too much only costs the shortcut.
- Callers that ask the model without its data (items, falling blocks, Dynamic Trees' falling tree) get the full leaf cube, whatever the season; for a bare block they get nothing, so a bare tree falls bare.
- The bare blocks are registered at the lowest priority. The game calls every mod once per priority, Dynamic Trees reads its tree packs at normal priority and registers its leaf blocks at the lowest, so only then do its blocks exist. The names of the bare blocks (`dynamicleaves:bare_<leaf block>`, with the mod id in front for other mods' leaves) are stored in worlds and must never change.
- A swap is written into the chunk quietly: the players are told and the light is worked out, but no neighbor is updated, because for the tree nothing has changed. A normal block change would wake every leaf block around it. Only what rested on a leaf that went bare is looked after (snow on top, a vine on its side).
- The walker only touches chunks whose changes the server passes on to players (ticket level 32 or lower, which covers everything in view). A change to any other chunk would never reach a player's game that holds an old copy of it.
- Dynamic Trees puts leaf blocks down itself: when a twig grows, when a sapling becomes a tree, when the supply of a leaf changes. Where that happens through a bare block, the block is asked which state to place and answers by the calendar. Where it happens through the species' own leaf block, the walker hears of the new leaf (since 0.8.4 from the game itself, for every leaf block of Dynamic Trees put into the world, also the first leaf of a sapling that sprouts, with no bare block beside it; before, only a bare block next to it noticed it) and puts the spot right in the next tick, ahead of its round, starting at the section of the noticed leaf and within the same limits per tick as all its work (a chunk it could not finish is taken up again where it stopped). Its own swaps are left out, and so is any other change of a leaf that keeps its supply number. A new supply number counts: while leaves fall or come back, the spots of a crown change on different days by their numbers, so it can make the block the wrong one of its pair. Whatever is missed is found at the next step of the calendar.
- The game works out which block a spot holds from the date and its place's year alone, never from what was there before, so nothing has to be stored and a world can be opened at any date.
- The walker counts the blocks of a section before it searches it. A section's palette is counted in one pass over its numbers (`PalettedContainer.count`), which is far cheaper than asking for every block of it; if the count says that no leaf and no bare block in it is at the wrong block for this date, the section is skipped. The section's own list of biomes says whether all its places are in full leaf, all bare, or neither; only in the last case is it searched block by block. In winter, when nothing changes for weeks, that is what a round over a bare forest costs.
- Dynamic Trees asks its seasons mod from worldgen worker threads and in the client (the tooltip of a seed), so `TreeSeasons` keeps nothing: it reads the date from the Calendar mod, the biome from the level and the place's year from Seasons, and works the answer out each time. Where Seasons says there is no winter, and where it is summer all year, it answers with Dynamic Trees' own "no climate zone" and no season number, which makes Dynamic Trees' own code give a factor of 1 all year, instead of a special case here. Dynamic Trees' code copes with no season number (its fruit and pods then skip their season checks).
- The biome is read as the game stores it, in cubes of 4 by 4 by 4 blocks (`getNoiseBiome`), which is the same reading the leaf blocks go by, so a tree never rests in a wood whose leaves stay. Reading the stored biome means reading the chunk, and a server hands a chunk out on its own thread only, so on a worker thread of a server the biome is worked out from the world's shape instead (`getUncachedNoiseBiome`), which is the same answer for land that is being made. Nothing here ever makes a worker thread wait for the server's thread.
- Dynamic Trees picks its seasons mod when it loads its own settings, which can be after Dynamic Leaves has started. The supplier is offered once while the game starts and the manager is set again when a server starts, so a late read of its settings finds Dynamic Leaves.
- Fruit hangs under a leaf block and is held up by any leaf block, bare ones too, so it does not fall by itself when its spot goes bare: the walker drops it, and a fruit that Dynamic Trees puts under a block that is already bare is noticed by that block and dropped in the next tick.
- Snow on a crown that goes bare is not simply removed, or a forest that is caught up in winter would have no snow on its floor. It is moved down to the first block that can hold it.
- `/dynamicleaves restore` must not make new land. A region file's header names the half-made chunks around the visited land as well as the finished ones, and asking the game for one of those in full makes it, with more half-made neighbors behind it, so a sweep would go on making land for as long as it ran. The sweep loads nothing to find out what a chunk is: it has the game's chunk worker read the chunk's data, off the server's thread, and only a chunk that was written as a finished one and whose sections list a bare block is asked for in full (held with a ticket of its own, swept, and let go). No bare block can stand in a chunk that was never finished. A chunk the game holds is judged by what it holds. At the start every world hands its changed chunks to the chunk worker, as at one of the game's own saves, and the sweep waits for that writing without holding up the server before it reads the region files, so that a chunk which is loaded but which nobody watches any more is in them as it stands. Before 0.8.1 the sweep began with a save that wrote everything at once on the server's thread and loaded chunks one by one, which froze a big world for seconds. A chunk the game is unloading is in none of its lists of chunks it holds and may not be written yet, so the sweep waits for the game to write it instead of reading an older copy (since 0.8.1). And once a world's region files are done, the chunks they did not name are looked at, the same way: every finished chunk the game holds or is unloading, and every chunk it unloaded while the sweep ran. Land the game made after the last save, and could not write at the start because its own work on it was not done, is in no region file yet, and may be unloaded and written while the sweep goes through the region files (since 0.8.1). A chunk the region files named is not looked at twice: no bare block appears while a sweep runs.
- The leaves in the air are not a particle type of the mod's own: a particle type is an entry in a registry that a server and a client have to agree on, and these leaves are each player's own business. The client makes them itself and hands them to the game's particle engine. The game only lets a mod's pictures into the particle atlas through such a type, so the leaf pictures live among the block pictures and are drawn the way the game draws the crumbs of a broken block (`ParticleRenderType.TERRAIN_SHEET`): cut out, with the block pictures bound.
- The link to Distant Horizons is called for every block of every chunk it takes in, on its own threads, about 100,000 times per chunk. The answer is one test of a block's class and, for a bare block, one lookup in a table that is written once per kind of block.

### Building

```
./gradlew build
```

The jar is written to `build/libs/`. The build needs Java 21 and nothing else: Dynamic Trees, Calendar and Seasons are in `libs/`. (Only the game tests with Fowl Play, below, download mods.)

**Updating the libraries:** put the new jar into `libs/` under the name `<mod>-<version>.jar` and change the version in `gradle.properties`.

The pictures of the leaves in the air are drawn by `tools/make_leaf_particles.py` (Python 3 with Pillow). They are part of the repository; the script is only needed to change them.

Distant Horizons is only needed to build against, never at runtime: `libs/distanthorizons-api-3.3.3.jar` holds its API alone, nothing of it goes into Dynamic Leaves' jar, and a game without the mod never loads the class that names it.

### Testing

```
./gradlew runGameTestServer
```

runs the 87 automatic tests (the `gametest` package) on a server without a screen: the rules for every possible set of neighbors at every stage (a block in full leaf is the game's, a smaller leaf spot is one box of 6 faces that leans on its neighbors and is never under half a block, and no face of it ever lies in a plane of the small branch inside it), the leaf calendar step by step (leaves grow strictly outward, and the layers of a crown take turns, the innermost with its share of the days), each place's own leaf year (the calendar's year gives exactly the leaf calendar of 0.7, a short winter and a place without one are bare for 2 days, a taiga through its long winter, winter or summer all year, two windows of 3 and 9 days that share a short mild spell in the ratio of their lengths, 120 random years each covered once and in order, with every day of a local winter bare, years that round to a single season, which go by the longest one, and winters that round to nothing, which are still bare for 2 days, the real years of plains, taiga, beach, snowy plains and desert, and new leaf years whenever Seasons makes new years of the places), real trees of every kind planted by command and taken through a whole year, where every leaf block in full leaf is the game's and no leaf spot is drawn from more faces of leaves than 6, the bare blocks (a tree goes bare and back with nothing lost, birds fall through them, grows while its crown is bare, a sapling that sprouts where the leaves are bare is bare two ticks later, as is a leaf block whose supply number changes to one the leaf calendar wants bare, is cut down bare, the light under it, a leaf block that is drawn smaller letting light by for the soft shadows around it, places without a winter, a snowy place whose trees stay bare in summer, a taiga laid over half an oak that loses its leaves days before the plains half, with the walker and the leaf model agreeing on every spot, the limits per tick, also for leaf blocks the walker was told about, the order in which it goes through the chunks, and every new distance of a leaf block that goes bare passed on to the players and to the walker, which swaps the block in the next tick if the distance asks for it), the leaf model's memories, which give what is worked out afresh, and its quiet sections, which give what is worked out block by block (a section is quiet only while it and each of the six sections around it list nothing but places in full leaf, and it is judged once per step of the calendar), and the year of the tree itself (the season Dynamic Trees is given, each place by its own year, also on real dates in a taiga, plains and snowy plains laid over the spot, trees that rest in their place's winter and grow in the calendar's summer where it is winter all year, saplings that take no bone meal and do not sprout in winter but do with `growthInWinter` on, with Dynamic Trees' seasonal growth off, in a desert and in spring, the game's own saplings that Dynamic Trees takes over, which stay saplings in winter and become its young trees in spring, fruit and snow that come down with the leaves, the shortcut over land that is already bare and what it saves, measured, the whole way out of `/dynamicleaves restore` from start to stop, the region header the sweep goes by, read from a region file written by hand (one cut short is passed over without a line in the log), how it knows a chunk with bare blocks by its data, a whole sweep that restores a chunk nobody holds, from disk and back, without making new land, its last pass, which restores land that no region file names yet, both land the game still holds and land it unloaded during the sweep, the sweep waiting for land the game is unloading as the last pass begins, and giving up on land that does not come, and a stopped sweep letting go of the chunk it was loading), and the settings screen (every name it looks up is in the language file and fits on its row, every section and setting is described, every choice has a tooltip of its own, no number shows a long tail of digits, and `seasonSource` keeps the value it had when the game started, as the screen says).

```
./gradlew runGameTestServer -Pdynamicleaves.withFowlPlay=true
```

runs the same tests with Fowl Play and the two mods it needs (SmartBrainLib, YACL) loaded, downloaded from Modrinth in the versions of the modpack (their Modrinth file ids are in `gradle.properties`). The test with birds then also puts a sparrow, a pigeon and a duck on the leaves, and fails if Fowl Play did not load.

On GitHub the workflow `.github/workflows/build.yml` builds the mod and runs these game tests, without and with Fowl Play, for every push and pull request, and keeps the jar as a download of the run.

```
./gradlew runClient -Pdynamicleaves.selfTest=true
```

runs the self test (the `dev` package) in a real game client. It plants a fixed scene, shows it in full leaf (also with fast graphics) and then day by day through autumn, winter and spring, checks what the chunk builder was handed, that the player's game holds the same blocks as the server, cuts the year of every biome the same way and finds the scene's place where each look expects it, how bright it is under the crowns, and in summer that the leaf model's quiet sections give what is worked out block by block, and what they save (timed against working every leaf block out, written to the log), and saves pictures to `run/screenshots/`. Put Sodium into `run/mods/` to test with Sodium. On a machine without a screen:

```
LIBGL_ALWAYS_SOFTWARE=1 xvfb-run -a -s "-screen 0 1600x900x24" ./gradlew runClient -Pdynamicleaves.selfTest=true
```

The result is the line with `[Dynamic Leaves self test] RESULT:` in the log.

To look at trees in the game there is a photo session (`dev.DevTreeShow`): it plants the trees a file lists on flat land and photographs them from the camera spots and on the dates the file lists. The file is written by hand, one thing per line:

```
tree dynamictrees:oak JJJJOOP07+vU 0 -13 0     species, growth code, x, z, quarter turns
view front 0.5 -55 8.5 180 -5                  name, then place and where to look (as for /tp)
date summer 7                                  a date of the Calendar mod
```

A growth code is one of Dynamic Trees' own stored shapes (`trees/<mod>/jo_codes/<species>.txt` in its jar, one per line after the `radius:`). Then:

```
./gradlew runClient -Pdynamicleaves.show=build/tree-show.txt
```

The pictures are `run/screenshots/show-<date>-<view>.png`, and the log ends with `[Dynamic Leaves tree show] RESULT: DONE`.

### Versions

`0.x.0` are the steps of the roadmap. Up to 0.6.0 the mod was called Foliage, with the mod id `foliage`. The version is set in `gradle.properties` (`mod_version`), and every change is noted in `CHANGELOG.md`.

### Licence

MIT, see `LICENSE`. By coolcritter22.
