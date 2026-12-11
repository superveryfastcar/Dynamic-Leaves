# Changelog

All notable changes to Dynamic Leaves (called Foliage up to 0.6.0), newest first. The version numbers are
explained in the README under "Versions".

## 0.10.0

Leaves follow the climate of their place (design C1, "climate by position",
approved by coolcritter22 on 2026-12-11). Needs Seasons 0.20.0.

- **Each place by where it lies.** In a world with Climate Zones, Seasons
  works out every place's year from the climate where it lies (its mean
  temperature and how far it swings through the year), not from its biome
  alone. Dynamic Leaves goes by that year: two oaks in plains, one in a cold
  place far north and one in a mild place near spawn, go bare on different
  days. The bare blocks of the server, the look of leaves in the players'
  games, the leaves that fall, and the rest of Dynamic Trees' trees all go by
  it. A place's climate is the same for a whole chunk.
- **What stays by the biome.** A place whose biome keeps its own year does as
  before: snowy biomes are bare all year wherever they lie, places without a
  winter keep their leaves. A world without Climate Zones goes by its biomes
  exactly as in 0.9.0.
- **A player's game that has not got a far place's climate yet** draws it by
  its biome for a moment; Seasons sends the climate of the land around a
  player as they move, and the leaves are drawn again when it comes.
- `/dynamicleaves status` says where the leaves stand at your own place (the
  counts after it are still by biome, as their text says).
- The leaf look of a player's game works a place out again as soon as its
  climate comes, with no wait for the next step of the leaf calendar: it
  empties its memories when Seasons' places stamp changes
  (`PlaceYears.placesStamp`, new in Seasons 0.20.0).
- For developers: `LeafYears.at(biome, x, z)` and `LeafClock.moment(biome,
  x, z)` give the year and moment of a place; the old by-biome questions are
  still there. A clock in a world with a climate by position never says that
  every place is in full leaf, since a place of any climate can turn up.
- Built with Seasons 0.20.0 in `libs`.

## 0.9.0

How leaves shrink and grow, reworked after the 0.7.1 playtest. coolcritter22
turned down the look of 2026-12-06 ("the leaf textures look terrible") and set
these rules (2026-12-10 and 2026-12-11), which this version follows:

- **A leaf block in full leaf is the game's own again.** "Regular leaves are
  good as they are, we just need to sort out the small ones." A leaf block in
  full leaf is drawn by the model Dynamic Trees gives it, exactly as in a game
  without Dynamic Leaves. The shapes (shell, bushy, tufts, mixed) with their
  outer faces, leaf planes, round leaf cards and clumps are gone, and so is
  the shape choice.
- **Fewer leaves show by size and color only.** While leaves fall or come
  back, a leaf spot is drawn smaller: one box of the same leaf picture, the
  pixels at the same places as on a whole block and as bright, never a
  thinned, see-through or lightened picture. The made pictures of thinned,
  last, young and half-grown leaves are gone, and so is the atlas source that
  made them (`dynamicleaves:leaf_parts`): a resource pack or mod that listed
  its leaves there for Dynamic Leaves should drop that file. Buds use the
  plain leaf picture.
- **Leaves grow strictly outward.** Of two leaf spots that touch, the one
  further out is never the larger: a crown shrinks from its edge inward and
  grows back from its branches outward. The layers of a crown take turns
  instead of overlapping, and the innermost one, right at the branches, which
  is most of a crown, takes half of a tree's days (coolcritter22's pick:
  "inner leaves get half the days"). New world setting `innerShare` (0.5);
  `spotShare` and `depthWeight` are gone.
- **Small leaf spots connect.** A smaller leaf spot reaches the side of its
  block wherever a neighbor gives it something to lean on (a leaf block with
  leaves, a branch, a full block, snow on top), so small spots side by side
  are one shape.
- **Smaller leaves take the same soft shadows as whole leaf blocks**
  (coolcritter22, 2026-12-11: "we still have the weird brightness
  differences", "do they not receive shadow information the same way??").
  They did not: a leaf block of Dynamic Trees darkens the faces around it
  like a block that fills its place even while it is drawn smaller, which
  drew thin dark lines on the leaf blocks next to a small box; and the game
  shades a face inside a block as if it lay at the bottom of a hole, so the
  box faces were first near black and then, with their soft shadows switched
  off, lighter and flatter than the whole blocks around them. Now a leaf
  block that is drawn smaller lets light by, and every face of a leaf box is
  shaded exactly like the face of a whole block on that side, in the game's
  own drawing and in Sodium. Three small patches do it (see the README under
  "Other mods" and "Things that are easy to get wrong"); each is left out
  with a line in the log if the code it patches changes.
- **Leaves are never smaller than half a block** ("the super small ones
  should probably only be reserved for buds"). The sizes of the leaf spots
  are 8 to 14 pixels; the defaults are 14, 12 and 8 in autumn and 8 and 12 in
  spring. Buds (3 to 8) are the only smaller leaves.
- A face of a leaf box that is drawn back from the side of its block lies an
  eighth of a pixel in from its pixel, so it never shares a plane with the
  small branch that stands in it under the last and first leaves (two faces
  in one plane flicker). A game test checks every size, every set of joined
  sides and every small branch.

**What it costs.** In summer every leaf block is the game's again, with the
game's 6 faces, where the shapes drew about 4 per leaf block of a full crown
(they left out the faces between leaf blocks). That saving is given up for
the game's own look. While leaves fall or come back, no leaf spot is drawn
from more faces of leaves than 6.

**Settings.** The look settings `shape`, `fastLeaves`, `maxFaces`,
`tipSides`, `clumpSides`, `cardWidth`, `cardHeight`, `tuftSize`, `tipSize` and
`clumpSize` are gone, and the sizes `fallSize`, `lastSize`, `firstSize` and
`halfSize` now go from 8 to 14. In the world settings `spotShare` and
`depthWeight` are gone and `innerShare` is new. Both files are rewritten once
when the game starts (the log says "Correcting"): the values that are left
stay, and NeoForge keeps a copy of the old file. A file with sizes under 8
gets 8.

## 0.8.4

Fixes from the 0.7.1 playtest (2026-12-02).

- **Birds no longer stand in the air where a crown went bare.** Fowl
  Play lets its birds, and the game's chickens and parrots, stand on top
  of every block that is a leaf block to the game, and a bare block is
  one, for Dynamic Trees' sake. So a sparrow perched on a crown when its
  leaves fell kept standing on nothing that can be seen, until something
  made it fly (bug FP-2 of the playtest: "Sparrow is floating mid air").
  Bare blocks now hold nobody up, whatever another mod says about
  leaves: a bird perched where the leaves go bare falls, and Fowl Play's
  birds take off once they have fallen more than a block. Leafy crowns
  are not changed, so birds still perch on them. This is the mod's first
  patch into the game itself (`BlockStateBaseMixin`): for a bare block
  the game's collision shape is the bare block's own (none). The patch
  wraps the whole method, so its answer comes before Fowl Play's patch
  and any other mod's, whatever their priority, and a Fowl Play update
  cannot bring the bug back that way.
- **A sapling that sprouts where the leaves are bare is bare at once.**
  When a sapling of Dynamic Trees sprouts, Dynamic Trees puts the young
  tree's first leaf block straight into the world, and nothing swapped it
  for its bare block until the next step of the leaf calendar: drawn as
  bare twigs but with the outline of a whole leaf block (bug DL-7: "a
  bonemealed acorn has invisible leaves in winter"). The walker now
  hears of every leaf block of Dynamic Trees put into the world (a second
  patch in `BlockStateBaseMixin`) and puts a wrong one right in the next
  tick; that also covers Dynamic Trees' commands and tree shapes. It also
  hears of a leaf or bare block that gets a new supply number from
  Dynamic Trees (as a tree grows): while leaves fall or come back, the
  spots of a crown change on different days by their numbers, so such a
  block can need the other look, which it used to get only at the next
  step of the leaf calendar.
- **Saplings rest in winter** (coolcritter22's answer on DL-7: "No, trees
  rest in winter"). While a sapling's place is in its winter, bone meal
  does nothing on it: none is used up, and the player reads "Saplings
  rest in winter" above the hotbar. A dispenser's bone meal does nothing
  either. Nor does the sapling sprout by itself: a sapling of Dynamic
  Trees used to turn into a young tree about a minute after it was
  planted, in any season, so without this a sapling bone meal could not
  move would have sprouted a minute later anyway. In spring both work
  again. Where it is winter all year, saplings wait for the calendar's
  summer, as the trees do; where there is no winter (deserts, jungles)
  nothing changes. With `growthInWinter` on, saplings grow in winter too,
  and so they do when Dynamic Trees' own `enableSeasonalGrowthFactor` is
  off (its trees then grow all winter).
  - The same goes for the game's own saplings that Dynamic Trees turns
    into its trees when they grow (its setting `replaceVanillaSaplings`,
    which the pack turns on; for a sapling planted while crouching, put
    there by a command or a structure, or planted before the setting was
    on). In winter they take no bone meal and stay saplings when they
    would grow. Without this such a sapling simply vanished in winter:
    Dynamic Trees takes the sapling away before it plants its young
    tree, and the young tree was refused.
  - Only the server decides whether a sapling rests, because the rule
    rests on settings each game reads from its own files. So the hand
    swings as for any use of bone meal, and the hint says why nothing
    grew.
- The world settings file (`config/dynamicleaves-common.toml`) is
  rewritten once when the game starts, because the description of
  `growthInWinter` now names the saplings (the log says "Correcting"). The
  values in it stay as they are, and NeoForge keeps a copy of the old
  file.
- 5 new game tests (95 in all):
  - A chicken, and with Fowl Play loaded a sparrow, a pigeon and a duck,
    stand on a platform of oak leaves in summer; winter comes, the walker
    makes the leaves bare, and every bird falls through. Before the fix,
    with Fowl Play 1.2.4, all four stayed standing: 0.75 blocks above the
    bare blocks, the duck a full block.
  - A sapling sprouts on a day when the leaf calendar wants a bare block
    where its leaf goes: two ticks later the leaf is the bare block.
    Before the fix it was still the leaf block.
  - An oak sapling in winter in plains takes no bone meal (none used up,
    the hint heard once, a dispenser's bone meal kept) and does not sprout
    at its random ticks; with `growthInWinter` on, with Dynamic Trees'
    seasonal growth off, in a desert, and in spring it sprouts. Without the
    new rest it sprouted at once.
  - With `replaceVanillaSaplings` on, the game's oak sapling in winter in
    plains takes no bone meal and stays a sapling when the game grows it;
    in spring the same growing makes it a young tree of Dynamic Trees.
    Without the fix the sapling was gone (air).
  - A leaf block whose supply number changes to one the leaf calendar
    wants bare is the bare block two ticks later. Before the fix the
    walker did not hear of it.
- The game tests now run with Fowl Play too:
  `./gradlew runGameTestServer -Pdynamicleaves.withFowlPlay=true`, also
  in the GitHub checks. Fowl Play and the two mods it needs
  (SmartBrainLib, YACL) are downloaded from Modrinth for that run only
  and never go into the jar. A run that asks for Fowl Play fails if Fowl
  Play did not load, instead of passing without its birds.
- The game test of a tree growing while its crown is bare
  (`aTreeGrowsBareInWinter`) no longer takes the test world's own date:
  Dynamic Trees grows trees by the calendar, so it failed whenever that
  date was in winter. It sets midsummer while the oak grows.
- The game tests' log reader (`LogLines`) left settings behind on the
  mod's logger, and every test that ran after the one using it wrote
  nothing to the log, not even why a check did not hold. It now takes
  them away when it closes.
- The game test of `/dynamicleaves restore` and its stop
  (`theRestoreCommandRunsAndStops`) failed once on GitHub: it ran out of
  ticks (20,000, about three seconds on a test server, which does not wait
  between ticks) while it still waited for NeoForge's file watcher. Its
  limit is now far above its waits in real time, as for the sweep's other
  tests.

## 0.8.3

Fixes from a second review of 0.8.0 (2026-11-30). Nothing changes in how
the trees look or when their leaves fall.

- **In summer the leaf model skips its work again.** Since 0.8.0 the
  snowy places are bare all year, so the leaf calendar as a whole is
  never all in full leaf, and the shortcut that skipped all work while
  every tree was in full leaf never came into play: all summer every
  leaf block of every chunk section was worked out, together with the
  stage of each of its leaf neighbors. The leaf model now decides per
  chunk section: where every place listed in the section and in the six
  sections around it is in full leaf or has no winter, the section is
  quiet and nothing is worked out block by block. It goes by the list of
  biomes the game keeps with each section, as the server's walker does.
  The recipes are the same as those worked out block by block (checked
  on every fifth step of the year). In the self test the recipes of the
  big oak's 1,641 leaf blocks take 619 millionths of a second with quiet
  sections against 759 worked out block by block, and 605 without a leaf
  calendar, as before 0.8.0 (with Sodium: 600, 731 and 588).
- **A year cut into a single season no longer breaks the leaf calendar.**
  If Seasons cut a place's year so that one season took all of it but a
  sliver shorter than a unit of the leaf calendar (1/256 of a step),
  every season rounded to nothing and the leaf year had no parts: making
  the clock would have failed on the server's tick and in every player's
  game. Such a year now goes wholly to its longest season: bare if that
  is winter, in full leaf otherwise. A winter that rounds to nothing
  between an autumn and a spring that round to nothing too left the leaf
  year without parts in the same way; it is now bare for 2 days, as
  every short winter is: where the stretch next to a short bare spell
  rounds to nothing, the spell reaches half way into the next stretch
  that has a length. No biome of the climate Seasons ships gives such
  years; a biome of another mod could.
- **`/dynamicleaves status` counts the places.** Its first line said
  "every tree in full leaf" or "every tree that sheds is bare", which
  since 0.8.0 could not be true while snowy places are bare all year. It
  now counts the biomes with a winter: so many in full leaf, so many
  bare, so many losing their leaves, so many getting them back.
- **A resting thread lets go of a world's leaf calendar.** The leaf model
  of each chunk-building thread kept the last leaf calendar it drew by,
  with all the places' years and the list of biomes, after the player
  had left the world, until that thread drew a leaf again. It now holds
  it weakly and lets go of it when it is done.
- Docs: a tree on the border of two biomes goes by both, block by block
  (README, the leaf calendar); seeds begin about a third of the way into
  summer, few at first, and fall at the full rate from the end of summer
  through all of autumn, Dynamic Trees' default (the code comments said
  late summer and early autumn); falling leaves look at nothing on days
  when leaves fall nowhere in the world; a section's list of biomes may
  name more than it holds (a biome that has left it, and in new land
  plains, the biome every section starts with), which only costs the
  shortcut. `LeafClock.allBare`, which only the tests still used once
  the status counts the places, is gone.
- 5 new game tests (90 in all with those of 0.8.1): a taiga laid over
  half an oak loses its leaves days before the plains half, with the
  walker and the leaf model agreeing on every spot; quiet sections give
  the same recipes as block by block; a section is quiet only while it
  and each of the six sections around it list nothing but places in full
  leaf, and the leaf model judges it again with every new clock; trees
  rest by their place's own year on real dates (a taiga in its winter
  while plains grow, snowy plains that grow in the calendar's summer and
  not in its spring); and new years of the places make new leaf years.
  Old tests now also cover two windows of 3 and 9 days that share a
  short spell in the ratio of their lengths, every day of a local winter
  bare in 120 random years, years that round to a single season (by the
  longest one) and winters that round to nothing (bare for 2 days), the
  counts of the status, also as the command says them, and no quiet
  section next to snowy plains laid over an oak. The self test now
  compares the leaf year of every biome between the player's game and
  the server (the notes of 0.8.0 said it did; it compared only the
  scene's place), holds the recipes of quiet sections against those
  worked out block by block, and times them; the times only go to the
  log, so that a busy machine cannot fail it.

## 0.8.2

Fixes from a fresh review of the settings screen work (2026-11-30).
Nothing changes for players except one answer of a command.

- **`/dynamicleaves restore stop` warns** when the bare blocks were
  switched on in the settings while the sweep ran (on the settings screen
  or in the file). They come back as soon as the sweep stops, near the
  players first, so the world is not ready for Dynamic Leaves to be taken
  out. The sweep's own last line already said so when it finished.
- **Tests:** the restore test now checks that bare blocks switched on from
  the settings screen during a sweep really wait: the walker, a single
  leaf spot and the sweep of a chunk all keep the leaves, the player who
  started the sweep is told once, and stopping the sweep brings the bare
  blocks back. The test also always puts the setting back, and waits for
  NeoForge to read the settings file back before it ends, so that it
  cannot change the settings of a later test.
- **Tests:** the season source test now also checks that Dynamic Leaves,
  when it takes its place as Dynamic Trees' season source, goes by the
  setting as it was when the game started, not by a change made on the
  screen since ("Game needs to be restarted").

## 0.8.1

Fixes from the code review of 2026-11-29, with those that were left for
a closer look (and checked again in a second review). Nothing changes in
the settings or in how the trees look.

- **Players' games know every leaf's distance from its branch.** In
  autumn and spring a player's game draws each leaf spot's stage by how
  far the leaf is from its branch, and the server swaps the real blocks
  by the same number. Dynamic Trees works that number out anew whenever
  a crown changes (a tree grows, a branch is cut), but writes it without
  telling the players, because to Dynamic Trees a leaf looks the same at
  any distance. So a player's game could keep an old number for months
  and, when autumn came, draw a leaf as bare that the server still keeps
  as a leaf block, or as leafy where the server has made it bare (and
  the same in spring). Dynamic Leaves now passes every new number on to
  the players who see the leaf, for every kind of leaves that goes bare,
  and to the server's walker: if the new number asks for the other block
  of the pair, the walker swaps it in the next tick, so the server agrees
  with what the players see at once instead of at the next step of the
  leaf calendar. This is the mod's first patch into Dynamic Trees (a mixin, after the
  write in `DynamicLeavesBlock.updateHydro`). If a later Dynamic Trees
  changes that code, the patch is left out, the log says so once at the
  start, and a few leaves may be drawn a stage off, as before.
- **`/dynamicleaves restore` no longer misses a chunk the game is
  unloading.** Such a chunk is no longer among the chunks the game holds,
  and the game may not have written its newest form yet, so the sweep
  could read an older copy from disk. If that copy had no bare blocks the
  chunk was passed over, and its bare blocks stayed when the mod was
  taken out. The sweep now waits until the game has written it (at most
  a minute, as for every chunk).
- **`/dynamicleaves restore` also sweeps land that no region file names
  yet.** Land the game made after the last save, and could not write
  when the sweep began because its own work on that land was not done,
  was in no region file and was never looked at. Once a world's region
  files are done, the sweep now looks at the chunks they did not name,
  and says so ("the region files are done, last the chunks they did not
  name"): every finished chunk the game holds, every finished chunk it
  is unloading at that moment, and every chunk it unloaded while the
  sweep went through the region files. A chunk the region files named is
  not looked at twice, and the last pass keeps to the chunks per tick
  the command was given.
- A region file shorter than its table of contents, which the game can
  leave behind, is passed over quietly. It put a warning with the whole
  error into the log.
- The mod opens two parts of the game's chunk map for reading (an access
  transformer): the chunks the game is unloading, and the list of chunks
  it holds.
- **The leaf model works each leaf block out once per section.** A leaf
  block's look depends on how many leaves its six neighbors have, so
  while a chunk section was built every leaf block's stage was worked out
  up to seven times, each time with the costly delay of its column. The
  stage of each leaf block of the section, and the delay of each column,
  are now remembered while the section is built. The server's walker
  works the delay of a column out once per chunk too.
- **Noticed leaf blocks keep to the walker's limits.** A chunk in which a
  bare block noticed a new leaf block was looked at with no time limit,
  outside the count of chunks per tick, and from its bottom again in
  every tick. It now counts like every other chunk, stops when the
  tick's time is up, starts at the section where the leaf block was
  noticed, and goes on where it stopped.
- **The walker's round starts faster with many players.** Putting the
  chunks in reach in order, nearest to a player first, worked every
  chunk's distance out anew in each comparison: tens of milliseconds in
  one tick, four times a day, on a server with 30 players. Each distance
  is now worked out once.
- **Faster resource loading with large leaf pictures.** The pixels of a
  leaf texture were sorted seven times per texture, as boxed numbers. The
  order is now worked out once per texture and shared by all its
  pictures, and plain numbers are sorted. The pictures are the same to
  the last pixel; this only matters for packs with large textures.
- **`/dynamicleaves restore` no longer freezes a big world.** It began
  with a save that wrote every chunk at once on the server's thread,
  then loaded the chunks one by one, waiting for each. Now the worlds
  hand their changed chunks to the game's chunk worker as at one of the
  game's own saves, the sweep waits for that without holding up the
  server, the chunk worker reads each chunk's data off the server's
  thread, and only the finished chunks whose data names a bare block are
  loaded, held with a ticket of their own until they are swept. Nothing
  in a tick waits for the disk. A chunk that does not come within a
  minute is left as it is and counted in the last message.
- A comment said that a player without Dynamic Leaves could join a world
  that has it. They cannot: the bare blocks are blocks of the mod.
- 12 new game tests (85 in all): the leaf model's memories against
  stages worked out afresh, in any order; the walker's order of chunks
  against a plain sort; noticed leaf blocks within the limits; the new
  picture sort against the old one; how the sweep knows a chunk with
  bare blocks by its data; a whole sweep over a chunk nobody holds, from
  disk and back, without making new land; every new distance of an oak
  leaf block passed on to the players, and none for an unchanged
  distance, during world generation or for a bare block; a new distance
  that asks for the bare block swapped in by the walker in the next
  tick; the last pass of the restore sweeping land that is made while
  the sweep goes through the region files, both land the game still
  holds and land it unloaded meanwhile; the sweep waiting for land the
  game is unloading when the last pass begins, and sweeping it once it
  is written; the sweep giving up on land that does not come within a
  minute (counted in ticks), saying so, and going on; and stopping a
  sweep letting go of a chunk it is loading. Region files cut short or
  empty name no chunk, and the test counts the log lines to show it
  happens quietly.
- The self test now holds that the player's game has every leaf's
  distance as the server has it (it allowed one in fifty to differ).

## 0.8.0

Every place goes through its own year, and what was left of features
that are no longer used is gone (coolcritter22's decisions of
2026-11-29).

- **Each place its own leaf year.** The leaves fall at the end of each
  place's own autumn, stay off through its own winter and come back at the
  start of its own spring, as Seasons works these seasons out for every
  biome from how warm it is through the year (the same seasons that give
  it its colors). Plains keep about the calendar's year. A taiga, whose
  winter is long, goes bare about 6 days before the plains and leafs out
  about 6 days after them (with the calendar's default year of 56 days).
  Where it is winter all year (snowy plains, snowy taiga, groves) the
  trees that shed stand bare all year. Where the winter is shorter than
  2 days, or a place has a cold spell but no winter of its own (a beach, a
  stony shore), the trees are bare for 2 days around the coldest days, as
  Seasons' own bare trees were. Places without a winter (jungles,
  savannas, badlands, the desert, mangrove swamps, warm oceans) keep their
  leaves. Height does not count, as for Seasons' colors.
- `fallDays` and `returnDays` are cut to the length of the place's own
  autumn and spring; where a place has only a short mild spell between two
  winters, the fall and the return share it.
- **The trees rest in their own place's winter too.** The season Dynamic
  Leaves hands to Dynamic Trees is the place's own: the local season, and
  how far into it. A tree rests in its local winter, and Dynamic Trees'
  curves of the year follow the local seasons. Where it is winter all
  year, trees grow and bear in the calendar's summer and rest the rest of
  the year. Where there is no winter, or it is summer all year, Dynamic
  Trees gets no season at all, as in a game without seasons. Dynamic
  Trees' cold climate is no longer used: a cold place's own year already
  has a long winter and a short summer.
- **Needs Seasons 0.16.0 or newer**, which gives every place's year
  (`SeasonsApi.placeYears`). Seasons no longer thins leaves or makes bare
  trees: the thinning of the leaf pictures and their smaller copies for
  far away moved here (`shape.LeafThinning`,
  `client.sprite.CoverageKeepingContents`) and work as before, every
  picture pixel for pixel the same.
- **Removed: the limbs in layers** of 0.6.0, off since 0.7.0
  (coolcritter22 chose Dynamic Trees' own branches). Gone with them: the
  setting `layeredLimbs`, the growth rule `dynamicleaves:layered`, the
  stored shapes (`tree_shapes` data), their tests and the shape tools in
  `tools/limbs/`. Trees that grew limbs in layers keep their wood. The
  photo session for trees (`dev.DevTreeShow`) stays; its file is now
  written by hand (see the README).
- **Removed: the order `inside_out`** for a kind of leaves. Every kind
  goes from the edge of the crown inward, as all of them did since 0.5.0.
  A line of `kinds` is now just the leaf block and its day, for example
  `"dynamictrees:oak_leaves, 1"`. A line written before, with the order as
  a third part, is still read; the order is left out of account.
- **Removed: stepping aside for Serene Seasons.** Serene Seasons was only
  a stand-in and is no longer in the pack.
- `/dynamicleaves status` also says where the place you stand in is in
  its own leaf year.
- The rules a server sends to players have a new form (network version
  2), so a server and its players must all have 0.8.0.
- The world settings file (`config/dynamicleaves-common.toml`) is
  rewritten once when the game starts, because descriptions changed and
  `layeredLimbs` is gone (the log says "Correcting"). The values in it
  stay as they are, and NeoForge keeps a copy of the old file. Each
  sentence of a description now stands on a line of its own, so the
  tooltips of the settings screen break where the sentences do.
- README: the faces per leaf block of a bare tree are the ones measured
  since 0.5.0 (oak 3.9, birch 3.5, dark oak 2.9 to 3.0), not those of the
  flat twigs of 0.4.0.
- Tests: new game tests for the leaf year of a place (the calendar's year
  gives exactly the leaf calendar of 0.7 for many rules and season
  lengths, short and missing winters, a taiga, one season all year, two
  windows that share a short spell, 120 random years each covered once and
  in order, and the real years of plains, taiga, beach, snowy plains and
  desert from Seasons), a snowy place whose trees stay bare in summer, the
  season of the trees place by place, and the thinning of the pictures.
  The tests of the limbs and of the order are gone. The self test checks
  that the player's game and the server cut every place's year the same
  way and that the scene's place is where each look expects it. After a
  day of the fall it counts the falling leaves of a look from the moment
  the player's game has the new date, so the last leaves of autumn that
  come down as the first day of winter begins are not taken for leaves
  falling in winter.

## 0.7.1

The in-game settings screen (Mods > Dynamic Leaves > Config) shows a name
for every setting and tells the truth about when a change takes effect.

- Six settings showed their raw names: `twigsBurn`, `twigsSpreadFire`, the
  `trees` section, `seasonSource`, `growthInWinter` and `layeredLimbs`.
- `seasonSource` is marked as taking effect when the game is started
  again, and the screen says so after a change. Switching it off already
  worked that way: Dynamic Leaves signs up with Dynamic Trees once, when
  the game starts, and Dynamic Trees cannot take a sign-up back. Switching
  it on used to take effect when the next world opened; now it also waits
  for the game to start again, so that both ways work alike.
- Thirteen settings have shorter names on the screen, because their old
  names were cut off there with "...", for example "Bare trees let light
  through" for `bareBlocks`. The names in the settings files are unchanged.
- The two choice settings (`shape` and `winterTwigs`) have a tooltip of
  their own that names their choices readably, and a description that
  mentions another setting gives that setting's name on the screen too.
- Bare blocks switched on on the settings screen (or in the file) while
  `/dynamicleaves restore` runs no longer undo the restore: they wait until
  the restore has finished or is stopped, and the restore says so.
  `/dynamicleaves bare on` still refuses while it runs.
- The page of the world's rules says that on a server only the server's
  file counts.
- The settings files are rewritten once when the game starts, because their
  descriptions changed (the log says "Correcting"). The values in them stay
  as they are, and NeoForge keeps a copy of the old file.
- Two new game tests: every name the settings screen looks up is in the
  language file and fits on its row (with every section and setting
  described, every choice explained and every number readable), and
  `seasonSource` keeps the value of the game's start. The test of
  `/dynamicleaves restore` also switches the bare blocks on the way the
  screen does while the restore runs.

## 0.7.0

The mod is now called Dynamic Leaves: the link between Dynamic Trees and
Seasons, for what the seasons do to the leaves of the trees.

- **New name.** Mod id `dynamicleaves` (was `foliage`), package
  `io.github.superveryfastcar.dynamicleaves`, settings files
  `config/dynamicleaves-client.toml` and `config/dynamicleaves-common.toml`,
  command `/dynamicleaves`. A world that had Foliage loses its bare blocks
  and its settings: run `/foliage restore` with 0.6.0 before you update.
- **Dynamic Trees' own branches again.** The limbs in layers of 0.6.0 are
  off by default (`layeredLimbs = false`); the setting turns them on. The
  short upright twigs of bare trees and the leaves that thin from the
  outside stay.

## 0.6.0

Trees shaped after real trees, after the pictures of 0.5.0.

- **Limbs in layers.** Oak, apple oak, swamp oak, birch and tall birch have
  a straight trunk and level limbs that leave it layer above layer, from
  low on the trunk to just under the top, each with side limbs at right
  angles. Off the trunk no wood goes up, and no limb sticks out from under
  the crown. The crowns have about as many leaf blocks as before. Trees
  that come with new land take one of 140 stored shapes per kind; trees
  that grow from a sapling grow by the new rule `foliage:layered`. Trees
  that already stand keep their wood. New setting `layeredLimbs` (section
  `trees` of `config/foliage-common.toml`, default on).
- **Shapes are data.** A data pack can replace the shapes or give other
  trees limbs in layers: `tree_shapes/<species namespace>/<species>.txt`,
  in the format of Dynamic Trees' own shape files. A tree pack can name
  the growth rule in a species file.
- **Leaves thin from the outside.** The leaves of a leaf picture that lie
  outside its middle go first and evenly, and the middle stays dense to
  the end. The round leaf cards thin from their own rim in the same way,
  and the small clumps, tufts and buds show the middle of the picture.
- **Short upright twigs.** A small branch of a bare tree that stands
  straight up or hangs straight down is now the short kind: with the
  limb's own stub it is 8 to 10 pixels of upright wood instead of 15 to
  19. Level ones are as they were.
- For developers: `tools/limbs/layers.py` writes the shapes, and
  `./gradlew runClient -Pfoliage.show=<file>` photographs trees in the
  game. 66 game tests.

## 0.5.0

A better bare tree and a better fall, after the first pictures of 0.4.0.

- **Small branches instead of flat twigs.** A leaf spot of a bare tree that
  touches wood now holds a small branch in the bark of its own tree, built
  the way Dynamic Trees builds its branches, only thinner: a main twig two
  pixels thick that grows out of the wood into the leaf spot, and up to
  three twigs one pixel thick that leave it in different directions.
  Sixteen different ones, so neighbors do not look alike. The 24 flat twig
  pictures and their script are gone; the bark is taken from the tree's
  branch, whatever resource pack it comes from. New setting `twigForks`
  (0 to 3). `winterTwigs = MORE` gives leaf spots deeper in the crown a
  thinner small branch that grows out of the spot they hang on to.
- **Leaf blocks get smaller as their leaves fall.** A leaf block first
  thins, then draws back toward its branch as a smaller clump, then is a
  small tuft of last leaves on the end of a twig, then is gone. The flat
  planes of a few specks are gone, and so is the jump from specks to twigs.
  The second leaf picture of autumn is fuller (half of the leaves gone
  instead of two thirds). Last leaves hang on twigs or against a neighbor
  that is still in leaf, never in the air next to a bare spot. Spring runs
  the same way backward: a bud on the end of every main twig, a tuft of
  first leaves there, a half-grown clump, the full crown. New settings
  `fallSize`, `lastSize`, `budSize`.
- **Birch sheds from the far edge inward now, like oak and dark oak.** It
  used to go from the twigs outward, which left a ring of leaf blocks in
  the air around a bare middle. The order is still a setting per kind
  (`kinds` in `config/foliage-common.toml`). A settings file written by an
  earlier version keeps its birch line: change `inside_out` to
  `outside_in` there, or delete the file.
- **Leaves let go when a leaf block changes in view.** A leaf block that
  loses leaves while the player looks its way drops a few at that moment
  (`burst` in the section `fallingLeaves`, default 3, 0 for none), under
  the same cap as the other leaves in the air. Blocks behind the player
  are skipped, and the look around is spread over ticks.
- **What it costs.** A bare crown used to be nearly free (0.7 to 0.9 faces
  per leaf block). Small branches are real boxes: winter now costs 3.0
  (dark oak) to 3.9 (oak) faces per leaf block, half to two thirds of the
  6 of the unmodded game. The costliest day of the year is 5.2 to 5.8, so
  every tree stays under the 6 of the plain cubes on every day.
  `twigForks` and `winterTwigs` bring winter down for those who need it
  (`winterTwigs = NONE`: next to nothing); `winterTwigs = MORE` goes over
  6 on some trees. The numbers are in `docs/measurements.md`.
- The game's settings screen has names for the settings of the falling
  leaves, which were missing in 0.4.0.
- Resource packs and addons that listed `twigs` for their leaves in
  `assets/minecraft/atlases/blocks.json` need not change anything: the
  field is ignored.

## 0.4.0

The rest of the year: the air, the tree itself, and the way out.

- Single leaves drift down from the crowns while the leaves fall, in each
  player's own game: in the color that tree has that day, turning as they
  sink and lying still for a moment on the ground. Nothing is sent and
  nothing is stored, and outside the days when leaves fall nothing is
  looked at. New settings in `config/foliage-client.toml`, section
  `fallingLeaves`: `fallingLeaves`, `amount`, `distance`, `most`. The
  game's own particle setting is followed.
- Foliage tells Dynamic Trees what the season is: in winter a tree rests
  (no growth, no seeds, and fruit that still hangs withers), outside winter
  Dynamic Trees' own curves of the year decide, and where Seasons says
  there is no winter the trees grow and bear all year. New settings in
  `config/foliage-common.toml`, section `trees`: `seasonSource` and
  `growthInWinter`. Which seasons mod Dynamic Trees listens to stays its
  own choice (`preferredSeasonMod`).
- Fruit under a leaf spot that goes bare drops to the ground instead of
  hanging in a bare crown, and snow that lay on the crown falls down to
  the first block that can hold it, so the snow of a winter forest lies on
  the floor.
- `/foliage restore` gives a whole world its leaf blocks back, a few chunks
  per tick, including land nobody visits. It is the way to take the mod out
  of a world. Also `/foliage status` and `/foliage bare on|off`.
- Distant Horizons: far crowns keep their leaves all year, so a forest in
  the distance is whole instead of a patchwork of what someone happened to
  see in winter. Nothing of Distant Horizons is changed, and nothing it has
  stored is written.
- A round of the server over land that is already bare now counts the
  blocks of a chunk section in one pass instead of searching it, which is
  what the weeks of winter cost.
- Foliage reads the biome the same way everywhere now (as the game stores
  it, in cubes of 4 by 4 by 4 blocks), so a tree never rests in a wood
  whose leaves stay, and a worker thread of a server never waits for the
  server's own thread to hand it a chunk.

## 0.3.0

Real bare branches.

- While a leaf spot has no leaves (from "a few last leaves" in autumn to
  "first leaves" in spring), its leaf block is swapped for a bare block
  ("Bare Twigs"), and swapped back when the leaves return. For Dynamic
  Trees the bare block is a leaf of the same tree, so twigs hold and the
  tree keeps its shape. For everything else it is next to nothing: no
  collision, no outline, no shade, no drops. Fire eats it as slowly as
  wood and does not run along it as along leaves (settings `twigsBurn`
  and `twigsSpreadFire`).
- Light passes through bare crowns: the ground under a bare tree is as
  bright as open land, and the last leaves inside a half-bare crown are no
  longer drawn too dark. Rain and snow fall through, and snow that lay on a
  leaf goes with it.
- A tree that grows in winter grows bare. A bare tree that is cut down
  falls bare and drops nothing from its crown.
- Every plain kind of Dynamic Trees leaves (also those of addons) has a
  bare block, named `foliage:bare_<leaf block>`.
- The server swaps the blocks a little at a time, nearest trees first. New
  settings in `config/foliage-common.toml`, section `bareBranches`:
  `bareBlocks`, `chunksPerTick`, `changesPerTick`, `millisPerTick`,
  `twigsBurn`, `twigsSpreadFire`.
- **Players now need Foliage to join a server that has it.** Before the mod
  is taken out of a world, the bare blocks should be turned back into
  leaves: see "Taking the mod out of a world" in the README.
- Fixed: the log no longer gets a warning about a missing twig picture
  (`twigs_..._4`) for every kind of leaves at start.
- Not yet: snow on the branches of bare trees, falling leaves, a command to
  restore a whole world, a check with Distant Horizons.

## 0.2.0

The leaf calendar, as a look.

- Oak, birch and dark oak lose their leaves during the last 7 days of
  autumn and grow them back during the first 7 days of spring, wherever
  Seasons says there is a winter. Kinds start on different days, trees of
  one kind up to a day apart (close trees together), and a crown changes
  leaf block by leaf block: from its edge inward in autumn (birch from the
  twigs outward), from the twigs outward in spring.
- A leaf block goes through full, thin, thinner, a few last leaves and
  bare; in spring through buds, first leaves, half-grown leaves and full.
  Each stage has its own pieces and its own pictures, made from the leaf
  textures that are loaded.
- Bare trees are drawn as twigs on their branches: 0.7 to 0.9 faces per leaf
  block instead of 6. The costliest day of the year (new leaves in spring)
  needs 5.1 to 5.3.
- The rules of the leaf calendar are settings of the world in
  `config/foliage-common.toml` (12 of them, among them the list of kinds
  that shed). A server sends them to its players.
- New settings of the look in `config/foliage-client.toml`: which leaf
  spots of a bare tree carry a twig, and the sizes of the clumps of first
  and half-grown leaves.
- The numbers the pictures of the year are made by can be changed by a
  resource pack (field `pictures` of the atlas source).
- Needs Seasons 0.4.0. Seasons' own look of thinning trees is switched off
  for the leaves Foliage draws.
- Still only a look: the leaf blocks of a bare tree are in the world as
  before. Snow lies on them, they give shade and can be walked on, and the
  leaves left deep inside a half-bare crown are drawn too dark.

## 0.1.0

The first version: leaf shapes.

- The leaves of Dynamic Trees are drawn from outer faces, inner leaf planes,
  round leaf cards and small clumps, chosen by where a leaf block sits in
  the crown. Five shapes to choose from: plain, shell, bushy, tufts and
  mixed (the default).
- Leaf blocks buried in a crown are not drawn, and no face is drawn between
  two leaf blocks. No leaf block is drawn from more faces than in the
  unmodded game (6). Measured on full-grown trees standing alone: 3.5 to
  4.3 faces per leaf block for oak, birch, dark oak, jungle and cherry, 5.3
  to 5.6 for spruce.
- Leaf cards are made from the leaf textures that are loaded, so resource
  packs keep working.
- Settings in `config/foliage-client.toml`: the shape, a "fewest faces"
  switch, the most faces per leaf block, and the numbers the shapes are
  drawn by.
- While Seasons shows leaves thinning out (late autumn to early spring), the
  new shapes step aside and leaves look as they did before.
- Nothing in the world changes: only how leaves are drawn.
