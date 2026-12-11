package io.github.superveryfastcar.dynamicleaves.gametest;

import static io.github.superveryfastcar.dynamicleaves.gametest.DynamicLeavesGameTests.check;
import static io.github.superveryfastcar.dynamicleaves.gametest.DynamicLeavesGameTests.failure;

import com.dtteam.dynamictrees.api.network.BranchDestructionData;
import com.dtteam.dynamictrees.block.branch.BranchBlock;
import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import com.dtteam.dynamictrees.block.leaves.LeavesProperties;
import com.dtteam.dynamictrees.block.leaves.ScruffyLeavesProperties;
import com.dtteam.dynamictrees.tree.TreeHelper;
import com.dtteam.dynamictrees.tree.species.Species;
import io.github.superveryfastcar.calendar.api.Calendar;
import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.calendar.api.ServerCalendar;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.DynamicLeavesConfig;
import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.block.Twins;
import io.github.superveryfastcar.dynamicleaves.gametest.DynamicLeavesGameTests.Tree;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafMoment;
import io.github.superveryfastcar.dynamicleaves.season.LeafSchedule;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.season.LeafYears;
import io.github.superveryfastcar.dynamicleaves.season.SeasonSettings;
import io.github.superveryfastcar.dynamicleaves.shape.LeafLook;
import io.github.superveryfastcar.dynamicleaves.shape.LeafShade;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeSettings;
import io.github.superveryfastcar.dynamicleaves.shape.WinterTwigs;
import io.github.superveryfastcar.dynamicleaves.shape.Surround;
import io.github.superveryfastcar.dynamicleaves.world.LeafDistanceSync;
import io.github.superveryfastcar.dynamicleaves.world.LeafWalker;
import io.github.superveryfastcar.dynamicleaves.world.SpotRule;
import io.github.superveryfastcar.dynamicleaves.world.TreeSeasons;
import io.github.superveryfastcar.dynamicleaves.world.WalkSettings;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Automatic tests for the bare blocks: the blocks that stand where leaf
 * blocks were while a tree has shed its leaves. They run with the other
 * game tests ({@code ./gradlew runGameTestServer}).
 *
 * <h2>What is tested</h2>
 * <ol>
 *   <li><b>The blocks</b>: every plain kind of leaves has a bare block,
 *       the two know each other, and a bare block is next to nothing for
 *       the game: no collision, no shade, no drops. Birds fall through
 *       it, also those of Fowl Play when it is loaded (since 0.8.4).</li>
 *   <li><b>The rule</b> for one spot, as arithmetic; the leaf model's
 *       memories, which must always give what is worked out afresh; its
 *       quiet sections, which must give what is worked out block by block
 *       (what they save is timed by the client self test); and the order
 *       in which the walker goes through the chunks.</li>
 *   <li><b>Real trees</b>: an oak goes bare and gets its leaves back with
 *       nothing lost, Dynamic Trees holds a bare crown exactly as it holds
 *       a crown in leaf, the ground under it is as bright as open land, a
 *       tree grows while its crown is bare, a sapling that sprouts where
 *       the leaves are bare is bare at once (since 0.8.4), so is a leaf
 *       block whose supply number changes to one that is bare, a bare tree that
 *       is cut down drops no leaves, and the walker that swaps the blocks
 *       keeps to its limits,
 *       also for leaf blocks it was told about. Parts of an oak in other
 *       places: where there is no winter its leaves stay, where it is
 *       winter all year they stay off, and in a taiga they fall days
 *       before those in plains.</li>
 *   <li><b>The players' games</b>: every new distance Dynamic Trees
 *       works out for a leaf block that goes bare is passed on to the
 *       players (the patch into Dynamic Trees).</li>
 * </ol>
 *
 * <h2>How the season is set</h2>
 * The walker is handed a leaf calendar made by hand
 * ({@link LeafWalker#fixClock}). The date of the test world is touched
 * only where Dynamic Trees needs it, because it grows trees and sprouts
 * saplings by the calendar ({@link #aTreeGrowsBareInWinter},
 * {@link #aSproutingTreeIsBareWhereTheCalendarSaysSo}), each in a batch of
 * its own. Every test hands the leaf calendar and the date back when it
 * ends, also when it fails.
 *
 * <h2>Why some tests take several ticks</h2>
 * The game works out light on a thread of its own, and the walker mends a
 * wrong block in the tick after it was noticed. A test that looks at
 * light waits until the game says the light is done; one that looks at
 * the walker's mending waits a few ticks.
 *
 * <p>These classes are left out of the released jar (see {@code build.gradle}).</p>
 */
@GameTestHolder(DynamicLeaves.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BareBranchGameTests {

    private static final SeasonSettings RULES = SeasonSettings.DEFAULT;
    private static final CalendarRules YEAR = CalendarRules.DEFAULT;
    private static final Direction[] DIRECTIONS = Direction.values();

    private BareBranchGameTests() {
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    /** The leaf calendar at the start of a day of a season (day 0 is the season's first), with the mod's own rules. */
    private static LeafClock clockOn(Season season, int day) {
        return LeafClock.of(RULES, YEAR, LeafCalendarGameTests.stepOn(RULES, YEAR, season, day));
    }

    /** A block by its name. */
    private static Block block(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name));
    }

    /** Hands the date and the settings back to the walker, and takes the test's tree away. */
    private static void tidy(@Nullable Tree tree) {
        LeafWalker.fixClock(null);
        LeafWalker.setSettings(DynamicLeavesConfig.walkSettings());
        if (tree != null) {
            tree.remove();
        }
    }

    /**
     * Runs a later part of a test. If the part fails, the walker and the
     * world are tidied first, so that the tests after it find them as
     * they should be.
     */
    private static void later(GameTestHelper helper, int ticks, @Nullable Tree tree, Runnable part) {
        helper.runAfterDelay(ticks, () -> {
            try {
                part.run();
            } catch (RuntimeException | Error failed) {
                tidy(tree);
                throw failed;
            }
        });
    }

    /**
     * Runs a later part of a test once the game has worked out the light
     * for every block change made so far. The game does that on a thread
     * of its own, and the test server does not wait between ticks, so a
     * fixed number of ticks would not do.
     */
    private static void whenLit(GameTestHelper helper, Tree tree, Runnable part) {
        ChunkPos at = new ChunkPos(tree.root);
        awaitLight(helper, tree, tree.level.getChunkSource().getLightEngine().waitForPendingTasks(at.x, at.z), part);
    }

    private static void awaitLight(GameTestHelper helper, Tree tree, CompletableFuture<?> lit, Runnable part) {
        later(helper, 1, tree, () -> {
            if (lit.isDone()) {
                part.run();
            } else {
                awaitLight(helper, tree, lit, part);
            }
        });
    }

    /** Every leaf block and bare block around a tree, by position, in a fixed order. */
    private static Map<BlockPos, BlockState> crown(Tree tree) {
        Map<BlockPos, BlockState> found = new LinkedHashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y <= Tree.HEIGHT; y++) {
            for (int x = -Tree.REACH; x <= Tree.REACH; x++) {
                for (int z = -Tree.REACH; z <= Tree.REACH; z++) {
                    pos.setWithOffset(tree.root, x, y, z);
                    BlockState state = tree.level.getBlockState(pos);
                    if (state.getBlock() instanceof DynamicLeavesBlock) {
                        found.put(pos.immutable(), state);
                    }
                }
            }
        }
        return found;
    }

    /** How many of the blocks are bare blocks. */
    private static int bareCount(Collection<BlockState> states) {
        int count = 0;
        for (BlockState state : states) {
            count += state.getBlock() instanceof BareLeavesBlock ? 1 : 0;
        }
        return count;
    }

    /**
     * For every piece of wood of a tree: how much its neighbors hold it
     * up, counted the way Dynamic Trees counts before it lets a twig rot.
     * A twig tip rots when too few leaf blocks of its own family are
     * around it.
     */
    private static Map<BlockPos, Integer> support(Tree tree) {
        Map<BlockPos, Integer> found = new LinkedHashMap<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y <= Tree.HEIGHT; y++) {
            for (int x = -Tree.REACH; x <= Tree.REACH; x++) {
                for (int z = -Tree.REACH; z <= Tree.REACH; z++) {
                    pos.setWithOffset(tree.root, x, y, z);
                    BlockState state = tree.level.getBlockState(pos);
                    BranchBlock branch = TreeHelper.getBranch(state);
                    if (branch == null) {
                        continue;
                    }
                    int radius = branch.getRadius(state);
                    int sum = 0;
                    for (Direction side : DIRECTIONS) {
                        BlockPos near = pos.relative(side);
                        BlockState other = tree.level.getBlockState(near);
                        sum += TreeHelper.getTreePart(other).branchSupport(other, tree.level, branch, near, side, radius);
                    }
                    found.put(pos.immutable(), sum);
                }
            }
        }
        return found;
    }

    /**
     * Brings the supply numbers of a crown to rest: every leaf block
     * works out its number from its neighbors again, until none changes.
     * A tree that was just planted may still have a few that are off.
     *
     * <p>The crown is not aged in full for this. A leaf block that ages
     * also grows new leaves into free spots at random and dies where it
     * is too dark, so a crown in leaf never comes to rest; that is how
     * Dynamic Trees shapes a crown, and nothing a test can wait for.</p>
     *
     * @return the crown at rest
     */
    private static Map<BlockPos, BlockState> settle(Tree tree) {
        for (int round = 0; round < 16; round++) {
            boolean changed = false;
            for (Map.Entry<BlockPos, BlockState> spot : crown(tree).entrySet()) {
                BlockState state = spot.getValue();
                DynamicLeavesBlock leaves = (DynamicLeavesBlock) state.getBlock();
                changed |= leaves.updateHydro(tree.level, spot.getKey(), state, false) != state.getValue(LeavesBlock.DISTANCE);
            }
            if (!changed) {
                return crown(tree);
            }
        }
        throw failure("the supply numbers of the " + tree.species + " do not come to rest");
    }

    /**
     * Has the walker look at every chunk that holds one of the spots,
     * right now and without limits.
     *
     * @return how many blocks it swapped
     */
    private static int walk(ServerLevel level, Collection<BlockPos> spots) {
        LongLinkedOpenHashSet chunks = new LongLinkedOpenHashSet();
        for (BlockPos spot : spots) {
            chunks.add(ChunkPos.asLong(spot));
        }
        LeafWalker walker = LeafWalker.of(level);
        int swapped = 0;
        for (long chunk : chunks) {
            int count = walker.walkNow(new ChunkPos(chunk));
            check(count >= 0, "the chunk " + new ChunkPos(chunk) + " of the test's tree is in the walker's reach");
            swapped += count;
        }
        return swapped;
    }

    /**
     * The spots on the ground under a crown, one for each column of leaf
     * blocks that has no wood in it: the lowest air block above whatever
     * lies under the leaves.
     */
    private static List<BlockPos> groundUnder(Tree tree, Collection<BlockPos> leaves) {
        Map<Long, Integer> lowest = new LinkedHashMap<>();
        for (BlockPos leaf : leaves) {
            lowest.merge(ChunkPos.asLong(leaf.getX(), leaf.getZ()), leaf.getY(), Math::min);
        }
        List<BlockPos> spots = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        columns:
        for (Map.Entry<Long, Integer> column : lowest.entrySet()) {
            int x = ChunkPos.getX(column.getKey());
            int z = ChunkPos.getZ(column.getKey());
            for (int y = tree.root.getY(); y <= tree.root.getY() + Tree.HEIGHT; y++) {
                if (TreeHelper.isBranch(tree.level.getBlockState(pos.set(x, y, z)))) {
                    continue columns;
                }
            }
            int y = column.getValue() - 1;
            while (y > tree.level.getMinBuildHeight() && tree.level.getBlockState(pos.set(x, y, z)).isAir()) {
                y--;
            }
            spots.add(new BlockPos(x, y + 1, z));
        }
        return spots;
    }

    /** The light of the sky at each of the spots. */
    private static int[] skyLight(ServerLevel level, List<BlockPos> spots) {
        int[] light = new int[spots.size()];
        for (int i = 0; i < light.length; i++) {
            light[i] = level.getBrightness(LightLayer.SKY, spots.get(i));
        }
        return light;
    }

    /** What the leaf model would draw at each of the spots right now, as recipes. */
    private static int[] recipes(LeafLook look, LeafClock clock, ServerLevel level, List<BlockPos> spots) {
        int[] recipes = new int[spots.size()];
        for (int i = 0; i < recipes.length; i++) {
            BlockPos spot = spots.get(i);
            recipes[i] = look.recipe(ShapeSettings.DEFAULT, clock, level, level, spot, level.getBlockState(spot));
        }
        return recipes;
    }

    // ------------------------------------------------------------------
    // The blocks
    // ------------------------------------------------------------------

    /** Every plain kind of leaves has a bare block; the two know each other, and Dynamic Trees takes both for the same leaves. */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules")
    public static void everyPlainKindHasItsBareBlock(GameTestHelper helper) {
        // The names are stored in worlds. These must never change.
        for (String name : List.of("oak", "birch", "spruce", "jungle", "acacia", "dark_oak", "cherry", "azalea", "mangrove")) {
            Block leaf = block("dynamictrees:" + name + "_leaves");
            check(leaf instanceof DynamicLeavesBlock, "Dynamic Trees has " + name + " leaves");
            check(block("dynamicleaves:bare_" + name + "_leaves") instanceof BareLeavesBlock, "the bare block of " + name + " leaves is dynamicleaves:bare_" + name + "_leaves");
            check(Twins.bareOf(leaf) == block("dynamicleaves:bare_" + name + "_leaves"), "and it is the twin of the " + name + " leaves");
        }
        check(Twins.bareName(ResourceLocation.parse("dynamictrees:oak_leaves")).toString().equals("dynamicleaves:bare_oak_leaves"),
                "a leaf block of Dynamic Trees keeps its plain name");
        check(Twins.bareName(ResourceLocation.parse("dtplus:cactus/saguaro_leaves")).toString().equals("dynamicleaves:bare_dtplus_cactus_saguaro_leaves"),
                "a leaf block of another mod has the mod's id in front, and no slashes");

        LeafClock winter = clockOn(Season.WINTER, 3);
        int pairs = 0;
        for (LeavesProperties kind : LeavesProperties.REGISTRY.getAll()) {
            DynamicLeavesBlock leaf = kind.getDynamicLeavesBlock().orElse(null);
            if (leaf == null || leaf.getLeavesProperties() != kind) {
                continue;
            }
            String what = String.valueOf(kind.getRegistryName());
            boolean plain = kind.getClass() == LeavesProperties.class || kind.getClass() == ScruffyLeavesProperties.class;
            BareLeavesBlock bare = Twins.bareOf(leaf);
            check((bare != null) == plain, "exactly the plain kinds of leaves have a bare block: " + what);
            if (bare == null) {
                check(Twins.twinOf(leaf) == null, "a kind without a bare block is in no pair: " + what);
                continue;
            }
            pairs++;
            check(Twins.twinOf(leaf) == bare && Twins.twinOf(bare) == leaf && Twins.bareOf(bare) == null, "the two blocks of a pair know each other: " + what);
            check(bare.leaf() == leaf && bare.kind().leaf() == kind, "the bare block knows its leaf: " + what);
            check(BuiltInRegistries.BLOCK.getKey(bare).equals(Twins.bareName(BuiltInRegistries.BLOCK.getKey(leaf))), "the bare block is named by the rule: " + what);
            check(bare.getDescriptionId().equals("block.dynamicleaves.bare_leaves"), "all bare blocks share one name for players: " + what);
            // For Dynamic Trees the bare block is a leaf of the same tree.
            check(bare.getLeavesProperties() == bare.kind() && bare.kind().getDynamicLeavesBlock().orElse(null) == bare, "kind and block belong together: " + what);
            check(bare.kind().getFamily() == kind.getFamily(), "the same tree family: " + what);
            check(bare.kind().getCellKit() == kind.getCellKit(), "water spreads the same way: " + what);
            check(bare.kind().getFlammability() == DynamicLeavesConfig.twigsBurn() && bare.kind().getFireSpreadSpeed() == DynamicLeavesConfig.twigsSpreadFire(),
                    "it burns as the settings say, not as its leaf does: " + what);
            check(bare.kind().getLightRequirement() == kind.getLightRequirement() && bare.kind().getSmotherLeavesMax() == kind.getSmotherLeavesMax(),
                    "the same numbers for light and for smothering: " + what);
            for (Species species : Species.REGISTRY.getAll()) {
                if (species.isValid()) {
                    check(species.isValidLeafBlock(leaf) == species.isValidLeafBlock(bare),
                            species.getRegistryName() + " takes the bare block for its own exactly if it takes the leaf: " + what);
                    if (species.isValidLeafBlock(leaf)) {
                        check(species.getValidLeafBlock(species.getLeafBlockIndex(bare)) == bare && species.getValidLeafBlock(species.getLeafBlockIndex(leaf)) == leaf,
                                species.getRegistryName() + " keeps the two apart in its list: " + what);
                    }
                }
            }
            // The leaf calendar gives both the same schedule.
            check(winter.schedule(bare) == winter.schedule(leaf), "leaf and bare block have the same schedule: " + what);
            // Swapping keeps what the block state holds.
            for (int supply = 1; supply <= 7; supply++) {
                for (int marks = 0; marks < 4; marks++) {
                    BlockState state = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, supply)
                            .setValue(LeavesBlock.PERSISTENT, (marks & 1) != 0).setValue(LeavesBlock.WATERLOGGED, (marks & 2) != 0);
                    BlockState swapped = Twins.swap(state, bare);
                    check(swapped.getBlock() == bare && swapped.getValue(LeavesBlock.DISTANCE) == supply
                                    && swapped.getValue(LeavesBlock.PERSISTENT) == ((marks & 1) != 0) && swapped.getValue(LeavesBlock.WATERLOGGED) == ((marks & 2) != 0),
                            "a swap keeps the supply number and the marks: " + what);
                    check(Twins.swap(swapped, leaf) == state, "and a swap back gives the same block state: " + what);
                }
            }
        }
        check(pairs >= 12 && pairs == Twins.bareBlocks().size(), "all pairs are listed: " + pairs + " found, " + Twins.bareBlocks().size() + " listed");
        check(Twins.twinOf(Blocks.OAK_LEAVES) == null && Twins.twinOf(Blocks.AIR) == null, "the game's own leaves are in no pair");
        Species oak = Species.REGISTRY.get(ResourceLocation.parse("dynamictrees:oak"));
        check(oak != null && oak.isValidLeafBlock(Twins.bareOf(block("dynamictrees:oak_leaves"))), "the oak takes bare oak blocks for its own");
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: {} pairs of a leaf block and a bare block", pairs);
        helper.succeed();
    }

    /**
     * Soft shadows (0.9.0): a leaf block of Dynamic Trees that is drawn
     * smaller than a whole block lets light by, so it no longer darkens
     * the faces around it ({@link LeafShade}, through the patch into
     * Dynamic Trees); and the faces drawn inside our leaf blocks are
     * shaded like the faces of whole blocks. How a block is drawn is only
     * known to a game with a screen, so the test stands in for it with a
     * rule of its own.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules")
    public static void smallLeavesLetLightBy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos small = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos whole = small.above(2);
        BlockState oak = block("dynamictrees:oak_leaves").defaultBlockState();
        check(oak.getBlock() instanceof DynamicLeavesBlock, "oak leaves are a leaf block of Dynamic Trees");
        LeafShade.Rule before = LeafShade.setRule(null);
        try {
            check(!LeafShade.letsLightBy(oak, level, small) && oak.getShadeBrightness(level, small) == 0.2F,
                    "without a rule (a server without a screen) Dynamic Trees answers as always");
            LeafShade.setRule((state, blocks, pos) -> pos.equals(small));
            check(oak.getShadeBrightness(level, small) == 1.0F, "a leaf block that is drawn smaller lets light by");
            check(oak.getShadeBrightness(level, whole) == 0.2F, "a whole leaf block still darkens the faces around it");
        } finally {
            LeafShade.setRule(before);
        }
        BlockState bare = block("dynamicleaves:bare_oak_leaves").defaultBlockState();
        check(LeafShade.shadedLikeWhole(oak) && LeafShade.shadedLikeWhole(bare),
                "faces inside a leaf block of Dynamic Trees and inside a bare block are shaded like a whole block's");
        check(!LeafShade.shadedLikeWhole(Blocks.OAK_LEAVES.defaultBlockState()) && !LeafShade.shadedLikeWhole(Blocks.STONE_SLAB.defaultBlockState())
                        && !LeafShade.shadedLikeWhole(Blocks.AIR.defaultBlockState()),
                "no other block is touched");
        helper.succeed();
    }

    /** For the game a bare block is next to nothing: nothing bumps into it, it throws no shade, it drops nothing. */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules", skyAccess = true)
    public static void aBareBlockIsNextToNothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block leaf = block("dynamictrees:oak_leaves");
        BareLeavesBlock bare = Twins.bareOf(leaf);
        check(bare != null, "oak leaves have a bare block");
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        int openHeight = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        check(openHeight <= pos.getY(), "the test's spot is under the open sky");

        // Flags 2 and 16: tell the players, but let no neighbor react. A leaf
        // block in thin air would otherwise be removed by Dynamic Trees.
        BlockState leafState = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 3);
        level.setBlock(pos, leafState, 2 | 16);
        check(level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) == pos.getY() + 1, "a leaf block stops rain and snow");
        check(level.getPathTypeCache().getOrCompute(level, pos) == PathType.LEAVES, "animals take a leaf block for leaves");
        int leafBurns = leafState.getFlammability(level, pos, Direction.UP);
        int leafSpreads = leafState.getFireSpreadSpeed(level, pos, Direction.UP);

        BlockState state = Twins.swap(leafState, bare);
        level.setBlock(pos, state, 2 | 16);
        check(level.getBlockState(pos) == state, "the bare block is placed");
        check(state.getCollisionShape(level, pos).isEmpty() && state.getShape(level, pos).isEmpty(), "no collision and no outline");
        check(state.getBlockSupportShape(level, pos).isEmpty(), "nothing rests on it");
        check(!state.blocksMotion() && !state.isSuffocating(level, pos) && !state.isSolidRender(level, pos) && !state.canOcclude(),
                "it is not solid in any sense");
        check(state.canBeReplaced(), "a block can be placed where it is");
        check(state.getPistonPushReaction() == PushReaction.DESTROY, "a piston pushes through it");
        check(state.getLightBlock(level, pos) == 0 && state.propagatesSkylightDown(level, pos), "light passes undimmed");
        check(state.getShadeBrightness(level, pos) == 1.0F, "no shade on the corners of its neighbors");
        check(!state.isRandomlyTicking(), "it never ticks at random");
        check(state.getBlockPathType(level, pos, null) == PathType.OPEN && level.getPathTypeCache().getOrCompute(level, pos) == PathType.OPEN,
                "animals take it for open air");
        check(level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) == openHeight, "rain and snow fall through it");
        check(Block.getDrops(state, level, pos, null).isEmpty(), "it drops nothing");
        check(bare.getCloneItemStack(level, pos, state).isEmpty(), "it cannot be picked");
        // Fire: slower than leaves in both ways, but it can burn, or its twig could never catch fire.
        int burns = state.getFlammability(level, pos, Direction.UP);
        int spreads = state.getFireSpreadSpeed(level, pos, Direction.UP);
        check(burns == DynamicLeavesConfig.DEFAULT_TWIGS_BURN && spreads == DynamicLeavesConfig.DEFAULT_TWIGS_SPREAD_FIRE,
                "its fire numbers are the settings: " + burns + " and " + spreads);
        check(burns > 0 && burns < leafBurns && spreads < leafSpreads,
                "fire eats it, more slowly than its leaf (" + leafBurns + "), and does not jump along it as along leaves (" + leafSpreads + ")");
        check(state.isFlammable(level, pos, Direction.UP), "fire can hold on to it, so it reaches the twigs behind");
        check(state.getFluidState().isEmpty(), "it holds no water unless marked so");
        BlockState wet = state.setValue(LeavesBlock.WATERLOGGED, true);
        check(wet.getLightBlock(level, pos) == 1 && wet.getBlockPathType(level, pos, null) == PathType.WATER, "with water in it, it is water");

        // With nobody keeping to the leaf calendar by hand, the block still belongs to a pair: fit() gives the right one.
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        try {
            check(LeafWalker.fit(level, pos, state) == leafState && LeafWalker.fit(level, pos, leafState) == leafState, "in summer the spot holds the leaf block");
            LeafWalker.fixClock(clockOn(Season.WINTER, 3));
            check(LeafWalker.fit(level, pos, state) == state && LeafWalker.fit(level, pos, leafState) == state, "in winter the bare block");
            BlockState spruce = block("dynamictrees:spruce_leaves").defaultBlockState();
            check(LeafWalker.fit(level, pos, spruce) == spruce, "a kind that keeps its leaves keeps its leaf block");
            BlockState stone = Blocks.STONE.defaultBlockState();
            check(LeafWalker.fit(level, pos, stone) == stone, "any other block is left as it is");
        } finally {
            LeafWalker.fixClock(null);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        helper.succeed();
    }

    /**
     * Birds do not stand on bare blocks (bug FP-2 of the 0.7.1 playtest:
     * "Sparrow is floating mid air. When hit, starts acting normally
     * again"). Fowl Play lets its birds, and the game's chickens and
     * parrots, stand on top of every block that is a leaf block to the game
     * (its patch on the game's collision shapes), and a bare block is one
     * for Dynamic Trees' sake. So a bird perched on a crown kept standing
     * where the leaves went bare, on nothing that can be seen, until
     * something made it fly. Since 0.8.4 the patch
     * {@code mixin.BlockStateBaseMixin} answers for bare blocks first.
     *
     * <p>Here a chicken (and with Fowl Play loaded, which the game tests do
     * with {@code -Pdynamicleaves.withFowlPlay=true}, a sparrow, a pigeon
     * and a duck, which Fowl Play lets stand on leaves as on a full block)
     * stands on a small platform of oak leaves in summer, over a stone
     * floor. Winter comes, the walker makes the leaves bare, and every bird
     * falls through. Asked directly, a bare block has no collision for a
     * bird above it either. The birds can neither fly nor walk during the
     * test ({@link #keepInPlace}), so only the blocks under them decide
     * where they end up. Before the fix, with Fowl Play 1.2.4, all four
     * stayed standing. A run that asked for Fowl Play fails here if Fowl
     * Play did not load.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_birds", skyAccess = true, timeoutTicks = 400)
    public static void birdsFallThroughBareBlocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block leaf = block("dynamictrees:oak_leaves");
        BareLeavesBlock bare = Twins.bareOf(leaf);
        check(bare != null, "oak leaves have a bare block");
        BlockState leafState = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 3);
        BlockState bareState = Twins.swap(leafState, bare);
        List<EntityType<?>> kinds = new ArrayList<>(List.of(EntityType.CHICKEN));
        // A run that asked for Fowl Play (-Pdynamicleaves.withFowlPlay=true, which sets this property) must have it,
        // or the test would pass with the chicken alone.
        check(ModList.get().isLoaded("fowlplay") || !Boolean.getBoolean("dynamicleaves.dev.withFowlPlay"),
                "the run asked for Fowl Play, so Fowl Play is loaded");
        if (ModList.get().isLoaded("fowlplay")) {
            for (String name : List.of("fowlplay:sparrow", "fowlplay:pigeon", "fowlplay:duck")) {
                EntityType<?> kind = BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(name)).orElse(null);
                check(kind != null, "Fowl Play is loaded and has the " + name);
                kinds.add(kind);
            }
        }
        // One platform of 3 by 3 leaves per bird, 3 blocks above a stone floor,
        // in the four corners of the test's area.
        List<BlockPos> middles = new ArrayList<>();
        List<BlockPos> leaves = new ArrayList<>();
        List<Entity> birds = new ArrayList<>();
        Runnable tidyUp = () -> {
            LeafWalker.fixClock(null);
            for (Entity bird : birds) {
                bird.discard();
            }
            for (BlockPos middle : middles) {
                for (BlockPos spot : BlockPos.betweenClosed(middle.offset(-1, -3, -1), middle.offset(1, 0, 1))) {
                    level.setBlock(spot, Blocks.AIR.defaultBlockState(), 2 | 16);
                }
            }
        };
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        try {
            for (int i = 0; i < kinds.size(); i++) {
                BlockPos middle = helper.absolutePos(new BlockPos(1 + 4 * (i % 2), 3, 1 + 4 * (i / 2)));
                middles.add(middle);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        BlockPos spot = middle.offset(dx, 0, dz);
                        // Flags 2 and 16: a leaf block in thin air would otherwise be removed by Dynamic Trees.
                        level.setBlock(spot, leafState, 2 | 16);
                        level.setBlock(spot.below(3), Blocks.STONE.defaultBlockState(), 2 | 16);
                        leaves.add(spot);
                    }
                }
                Entity bird = kinds.get(i).create(level);
                check(bird != null, "a " + kinds.get(i) + " can be made");
                bird.moveTo(middle.getX() + 0.5, middle.getY() + 1.0, middle.getZ() + 0.5, 0.0F, 0.0F);
                if (bird instanceof Mob mob) {
                    mob.setPersistenceRequired();
                    keepInPlace(mob);
                }
                check(level.addFreshEntity(bird), name(bird) + " is in the world");
                birds.add(bird);
            }
        } catch (RuntimeException | Error failed) {
            tidyUp.run();
            throw failed;
        }
        helper.runAfterDelay(20, () -> {
            try {
                for (int i = 0; i < birds.size(); i++) {
                    Entity bird = birds.get(i);
                    check(standsOn(bird, middles.get(i)), name(bird) + " stands on its leaves in summer (at "
                            + bird.position() + ", on the ground: " + bird.onGround() + ")");
                }
                LeafWalker.fixClock(clockOn(Season.WINTER, 3));
                check(walk(level, leaves) == leaves.size(), "in winter the walker makes all " + leaves.size() + " leaves bare");
                check(leaves.stream().allMatch(spot -> level.getBlockState(spot).getBlock() instanceof BareLeavesBlock), "they are bare blocks now");
            } catch (RuntimeException | Error failed) {
                tidyUp.run();
                throw failed;
            }
            helper.runAfterDelay(60, () -> {
                try {
                    // Every bird is looked at before the test fails, so that the
                    // log names all that stood on bare blocks.
                    List<String> wrong = new ArrayList<>();
                    for (int i = 0; i < birds.size(); i++) {
                        Entity bird = birds.get(i);
                        BlockPos middle = middles.get(i);
                        if (standsOn(bird, middle) || bird.getY() >= middle.getY()) {
                            // Kept short: the game writes the failure into a book, whose pages hold 1024 characters.
                            wrong.add(name(bird) + " has not fallen through (" + String.format(Locale.ROOT, "%.2f", bird.getY() - middle.getY())
                                    + " above the bare blocks, on the ground: " + bird.onGround() + ")");
                        }
                        // Asked directly, for a bird of the same kind just above a bare block.
                        Entity above = bird.getType().create(level);
                        check(above != null, "another " + name(bird) + " can be made");
                        above.moveTo(middle.getX() + 0.5, middle.getY() + 1.0, middle.getZ() + 0.5, 0.0F, 0.0F);
                        VoxelShape shape = bareState.getCollisionShape(level, middle, CollisionContext.of(above));
                        if (!shape.isEmpty()) {
                            wrong.add(name(bird) + " finds a floor " + shape.max(Direction.Axis.Y) + " high in a bare block");
                        }
                    }
                    check(wrong.isEmpty(), "birds fall through bare blocks: " + String.join("; ", wrong));
                } finally {
                    tidyUp.run();
                }
                helper.succeed();
            });
        });
    }

    /**
     * Keeps a bird of the test where it was put, so that only the blocks
     * under it decide where it ends up: it can neither take off nor walk
     * off its platform, but it still falls. Fowl Play's birds take off only
     * with at least 1.5 health ({@code FlyingBirdEntity.canStartFlying}), and
     * a bird in the air stands on nothing, so each gets 1; a fall of three
     * blocks does not hurt it. With no speed of its own it cannot walk.
     *
     * @param bird a bird just made, not yet in the world
     */
    private static void keepInPlace(Mob bird) {
        bird.setHealth(1.0F);
        for (Holder<Attribute> speed : List.of(Attributes.MOVEMENT_SPEED, Attributes.FLYING_SPEED)) {
            AttributeInstance value = bird.getAttribute(speed);
            if (value != null) {
                value.setBaseValue(0.0);
            }
        }
    }

    /** Whether a bird stands on the platform of leaves (or bare blocks) around a middle spot. */
    private static boolean standsOn(Entity bird, BlockPos middle) {
        double above = bird.getY() - middle.getY();
        return bird.onGround() && above >= 0.4 && above <= 1.01
                && Math.abs(bird.getX() - (middle.getX() + 0.5)) < 1.5 && Math.abs(bird.getZ() - (middle.getZ() + 0.5)) < 1.5;
    }

    /** The name of an entity's kind, for the log. */
    private static String name(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    /**
     * A tree that sprouts where the leaf calendar wants bare blocks is bare
     * at once (bug DL-7 of the 0.7.1 playtest: "a bonemealed acorn (dynamic
     * trees) has invisible leaves in winter. shouldnt have leaves at
     * all!"). When a sapling sprouts, Dynamic Trees puts the young tree's
     * first leaf block straight into the world, and with no bare block
     * beside it nothing told the walker: the leaf block stood until the
     * next step of the leaf calendar, drawn as bare twigs but with the
     * outline of a whole leaf block.
     *
     * <p>Here a sapling sprouts on the first day of spring, when every spot
     * in plains is still bare or in bud and saplings may sprout. The leaf
     * calendar is held there ({@link LeafWalker#fixClock}), and the walker
     * has finished its round before the sapling sprouts, so only the new
     * leaf block itself can bring the walker. Two ticks later the young
     * tree's leaf block must be its bare block.</p>
     *
     * <p>The test changes the date of the test world, so it has a batch of
     * its own; the date, the clock and the blocks are put back when it
     * ends, also when it fails.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_sprouting", timeoutTicks = 400)
    public static void aSproutingTreeIsBareWhereTheCalendarSaysSo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerCalendar calendar = Calendar.of(level.getServer());
        long today = calendar.date().epochDay();
        Species oak = Species.REGISTRY.get(ResourceLocation.parse("dynamictrees:oak"));
        check(oak != null && oak.isValid() && oak.getSapling().isPresent(), "Dynamic Trees has the oak and its sapling");
        BlockPos soil = helper.absolutePos(new BlockPos(2, 1, 2));
        BlockPos sapling = soil.above();
        BlockPos leaf = sapling.above();
        String box = (soil.getX() - 2) + " " + soil.getY() + " " + (soil.getZ() - 2) + " " + (soil.getX() + 2) + " " + (soil.getY() + 4)
                + " " + (soil.getZ() + 2);
        Runnable tidyUp = () -> {
            LeafWalker.fixClock(null);
            calendar.setEpochDay(today);
            for (BlockPos spot : List.of(leaf, sapling, soil)) {
                level.setBlock(spot, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        };
        long rounds = LeafWalker.of(level).counters()[LeafWalker.ROUNDS];
        try {
            calendar.setDate(calendar.date().year(), Season.SPRING, 1);
            fillBiome(level, box, "minecraft:plains");
            LeafWalker.fixClock(clockOn(Season.SPRING, 0));
            level.setBlock(soil, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        } catch (RuntimeException | Error failed) {
            tidyUp.run();
            throw failed;
        }
        // The new clock starts a round of the walker in its next tick: the sapling sprouts once that round is over.
        whenWalkerIdle(helper, level, rounds, 100, tidyUp, () -> {
            try {
                BlockState leafState = oak.getLeavesProperties().getDynamicLeavesState();
                check(Twins.bareOf(leafState.getBlock()) != null, "oak leaves have a bare block");
                check(LeafWalker.fit(level, leaf, leafState) != leafState,
                        "on the first day of spring the leaf calendar wants a bare block where the young tree's leaf will be");
                level.setBlock(sapling, oak.getSapling().get().defaultBlockState(), 3);
                check(!TreeSeasons.saplingsRest(level, sapling), "on the first day of spring a sapling in plains may sprout");
                check(oak.transitionToTree(level, sapling), "the sapling sprouts");
                BlockState placed = level.getBlockState(leaf);
                check(placed.getBlock() instanceof DynamicLeavesBlock, "Dynamic Trees puts a leaf block on the young tree, found " + placed);
                check(LeafWalker.of(level).urgentFrom(new ChunkPos(leaf)) >= 0, "the walker has heard of the new leaf block");
            } catch (RuntimeException | Error failed) {
                tidyUp.run();
                throw failed;
            }
            helper.runAfterDelay(2, () -> {
                try {
                    BlockState now = level.getBlockState(leaf);
                    check(now.getBlock() instanceof BareLeavesBlock, "two ticks later the young tree's leaf block is its bare block, found " + now);
                    check(TreeHelper.isBranch(level.getBlockState(sapling)) && TreeHelper.isRooty(level.getBlockState(soil)),
                            "and the young tree still stands");
                } finally {
                    tidyUp.run();
                }
                helper.succeed();
            });
        });
    }

    /**
     * A leaf block whose supply number changes to one the leaf calendar
     * wants bare is swapped in the next tick (found in the second review of
     * 0.8.4). The rule for a spot depends on its supply number: while a
     * place's leaves fall or come back, the spots of one crown change on
     * different days by their numbers. Dynamic Trees works out new numbers
     * for the leaf blocks of a tree as it grows, and the walker heard of new
     * leaf blocks but not of a block that only got a new number, so such a
     * block kept the wrong look until the next step of the calendar.
     *
     * <p>Here the leaf calendar is held on a day of autumn or spring on which
     * one supply number keeps an oak leaf block in plains and another wants
     * its bare block, at the test's spot. Once the walker has finished its
     * round on that day, a leaf block with the first number is put there:
     * it is right, and brings nobody. Then its number is changed to the
     * second: the walker must hear of it, and two ticks later the spot must
     * hold the bare block with the new number.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_supply_change", timeoutTicks = 400)
    public static void aLeafWhoseSupplyNumberChangesIsLookedAt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos spot = helper.absolutePos(new BlockPos(2, 3, 2));
        String box = (spot.getX() - 2) + " " + (spot.getY() - 2) + " " + (spot.getZ() - 2) + " " + (spot.getX() + 2) + " "
                + (spot.getY() + 2) + " " + (spot.getZ() + 2);
        Species oak = Species.REGISTRY.get(ResourceLocation.parse("dynamictrees:oak"));
        check(oak != null && oak.isValid(), "Dynamic Trees has the oak");
        BlockState leaf = oak.getLeavesProperties().getDynamicLeavesState();
        check(Twins.bareOf(leaf.getBlock()) != null, "oak leaves have a bare block");
        Runnable tidyUp = () -> {
            LeafWalker.fixClock(null);
            level.setBlock(spot, Blocks.AIR.defaultBlockState(), 2 | 16);
        };
        BlockState[] pair = new BlockState[2];
        try {
            fillBiome(level, box, "minecraft:plains");
            // The first day, of autumn then spring, with a number that keeps the leaf block and one that wants the bare block.
            search:
            for (Season season : new Season[] {Season.AUTUMN, Season.SPRING}) {
                for (int day = 0; day < YEAR.seasonLength(season); day++) {
                    LeafWalker.fixClock(clockOn(season, day));
                    for (int keep = 1; keep <= 7; keep++) {
                        for (int bare = 1; bare <= 7; bare++) {
                            BlockState kept = leaf.setValue(LeavesBlock.DISTANCE, keep);
                            BlockState shed = leaf.setValue(LeavesBlock.DISTANCE, bare);
                            if (LeafWalker.fit(level, spot, kept) == kept && LeafWalker.fit(level, spot, shed) != shed) {
                                pair[0] = kept;
                                pair[1] = shed;
                                DynamicLeaves.LOGGER.info("Dynamic Leaves test: on {} day {} at {}, supply number {} keeps the leaf block and {} wants the bare block",
                                        season, day, spot, keep, bare);
                                break search;
                            }
                        }
                    }
                }
            }
            check(pair[0] != null, "on some day of autumn or spring one supply number keeps an oak leaf block in plains and another does not");
        } catch (RuntimeException | Error failed) {
            tidyUp.run();
            throw failed;
        }
        LeafWalker walker = LeafWalker.of(level);
        ChunkPos chunk = new ChunkPos(spot);
        long rounds = walker.counters()[LeafWalker.ROUNDS];
        // The clock just held starts a round of the walker in its next tick: the leaf block comes once that round is over.
        whenWalkerIdle(helper, level, rounds, 100, tidyUp, () -> {
            try {
                level.setBlock(spot, pair[0], 2 | 16);
                check(walker.urgentFrom(chunk) < 0, "a new leaf block that is right by the leaf calendar brings nobody");
                level.setBlock(spot, pair[1], 2 | 16);
                check(walker.urgentFrom(chunk) >= 0, "a new supply number that makes it wrong brings the walker");
            } catch (RuntimeException | Error failed) {
                tidyUp.run();
                throw failed;
            }
            helper.runAfterDelay(2, () -> {
                try {
                    BlockState now = level.getBlockState(spot);
                    check(now.getBlock() instanceof BareLeavesBlock
                                    && now.getValue(LeavesBlock.DISTANCE).intValue() == pair[1].getValue(LeavesBlock.DISTANCE).intValue(),
                            "two ticks later the spot holds the bare block with the new number, found " + now);
                } finally {
                    tidyUp.run();
                }
                helper.succeed();
            });
        });
    }

    /**
     * Runs something once the walker has started a new round and has no
     * chunk left to look at in it, looking once a tick. If that has not
     * happened after so many ticks, the test fails (after tidying up).
     *
     * @param rounds how many rounds the walker had started before
     * @param ticks  how many ticks to wait at most
     * @param tidyUp what puts the test's changes back, run before it fails
     * @param then   what to run once the walker is idle
     */
    private static void whenWalkerIdle(GameTestHelper helper, ServerLevel level, long rounds, int ticks, Runnable tidyUp,
                                       Runnable then) {
        LeafWalker walker = LeafWalker.of(level);
        if (walker.counters()[LeafWalker.ROUNDS] > rounds && walker.pending() == 0) {
            then.run();
            return;
        }
        if (ticks <= 0) {
            tidyUp.run();
            throw failure("the walker did not finish a new round: " + walker.pending() + " chunks still to look at");
        }
        helper.runAfterDelay(1, () -> whenWalkerIdle(helper, level, rounds, ticks - 1, tidyUp, then));
    }

    // ------------------------------------------------------------------
    // The rule for one spot
    // ------------------------------------------------------------------

    /**
     * A spot holds the bare block exactly while its stage is one of the
     * four around winter, in a place with a winter, by where that place
     * stands in its own year.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules")
    public static void theRuleForOneSpot(GameTestHelper helper) {
        for (LeafStage stage : LeafStage.values()) {
            boolean expected = stage == LeafStage.LAST || stage == LeafStage.BARE || stage == LeafStage.BUDS || stage == LeafStage.FIRST;
            check(stage.bareBlock() == expected, "the stage " + stage + (expected ? " has" : " does not have") + " the bare block");
            check(!(stage.bareBlock() && stage.covers()), "a spot with the bare block never covers its neighbors: " + stage);
            check(!stage.leafless() || stage.bareBlock(), "a spot without leaves has the bare block: " + stage);
        }
        Block oak = block("dynamictrees:oak_leaves");
        Block bareOak = Twins.bareOf(oak);
        Block spruce = block("dynamictrees:spruce_leaves");
        LeafClock summer = clockOn(Season.SUMMER, 3);
        LeafClock winter = clockOn(Season.WINTER, 3);
        check(summer.allFull() && winter.calendarMoment().bare(), "summer is all in leaf, winter all bare");
        LeafMoment inSummer = summer.calendarMoment();
        LeafMoment inWinter = winter.calendarMoment();
        check(inSummer.full() && inWinter.bare(), "a place whose seasons are the calendar's is in leaf in summer and bare in winter");
        check(!SpotRule.bare(null, true, oak, inWinter, 1, 70, 1, 3), "without a calendar every spot holds its leaf");
        check(!SpotRule.bare(winter, false, oak, inWinter, 1, 70, 1, 3), "switched off, every spot holds its leaf");
        check(!SpotRule.bare(summer, true, oak, inSummer, 1, 70, 1, 3), "in summer every spot holds its leaf");
        check(!SpotRule.bare(winter, true, oak, null, 1, 70, 1, 3), "where there is no winter every spot holds its leaf");
        check(!SpotRule.bare(winter, true, spruce, inWinter, 1, 70, 1, 3), "a kind that keeps its leaves holds its leaf");
        check(!SpotRule.bare(winter, true, Blocks.STONE, inWinter, 1, 70, 1, 3), "a block that is no leaf is never bare");
        check(SpotRule.bare(winter, true, oak, inWinter, 1, 70, 1, 3) && SpotRule.bare(winter, true, bareOak, inWinter, 1, 70, 1, 3),
                "in winter an oak's spot is bare, asked of either block");
        // What counts is where the spot's own place stands in its year, not the calendar.
        check(SpotRule.bare(summer, true, oak, LeafMoment.BARE, 1, 70, 1, 3),
                "in the calendar's summer, a spot whose place is in its own winter is bare");
        check(!SpotRule.bare(winter, true, oak, LeafMoment.FULL, 1, 70, 1, 3),
                "in the calendar's winter, a spot whose place is in full leaf holds its leaf");

        // Through autumn and spring: the rule is the stage of the spot, and it turns once each way.
        LeafSchedule schedule = winter.schedule(oak);
        check(schedule != null, "oak leaves shed by the mod's own rules");
        long year = LeafCalendarGameTests.stepsPerYear(RULES, YEAR);
        long summerStep = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.SUMMER, 3);
        for (int number = 0; number < 400; number++) {
            int x = number * 7 - 900;
            int y = 64 + number % 23;
            int z = 300 - number * 13;
            int depth = 1 + number % 4;
            int turns = 0;
            boolean before = false;
            for (long step = summerStep; step < summerStep + year; step++) {
                LeafClock clock = LeafClock.of(RULES, YEAR, step);
                LeafMoment moment = clock.calendarMoment();
                boolean bare = SpotRule.bare(clock, true, oak, moment, x, y, z, depth);
                check(bare == clock.stage(moment, schedule, x, y, z, depth).bareBlock(), "the rule is the stage of the spot, at step " + step);
                check(bare == SpotRule.bare(clock, true, bareOak, moment, x, y, z, depth), "the same for both blocks, at step " + step);
                // The walker and the leaf model work the delay of a column out once and hand it on; that must change nothing.
                long shift = moment.changing() ? clock.shift(x, z) : 0;
                check(bare == SpotRule.bare(clock, true, oak, moment, shift, x, y, z, depth),
                        "the same with the delay of the column handed in, at step " + step);
                check(clock.stage(moment, schedule, shift, x, y, z, depth) == clock.stage(moment, schedule, x, y, z, depth),
                        "and the same stage, at step " + step);
                turns += bare != before ? 1 : 0;
                before = bare;
            }
            check(turns == 2 && !before, "a spot goes bare once and gets its leaf back once a year, spot " + number + ": " + turns + " turns");
        }
        helper.succeed();
    }

    /**
     * The leaf model remembers the stage of each leaf block of the chunk
     * section it draws, and the delay of each column ({@link LeafLook}).
     * What it remembers must always be what it would work out afresh:
     * through autumn and spring, for spots asked about in any order and on
     * both sides of section borders, for different leaf blocks asked about
     * at one spot, and for the recipes of a whole crown, where every leaf
     * block also asks about its neighbors.
     *
     * <p>Everything happens within one tick, so the walker never touches
     * the tree, and the tree is gone again before any other test of the
     * batch goes on.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules")
    public static void theLeafModelRemembersRightly(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafLook look = LeafLook.forThread();
        Block oak = block("dynamictrees:oak_leaves");
        Block birch = block("dynamictrees:birch_leaves");
        // Three leaf blocks for every spot: two kinds, and two depths in the crown.
        BlockState[] states = {
                oak.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1),
                birch.defaultBlockState().setValue(LeavesBlock.DISTANCE, 4),
                oak.defaultBlockState().setValue(LeavesBlock.DISTANCE, 6)};
        // A box of spots around a corner where eight chunk sections meet.
        BlockPos origin = helper.absolutePos(new BlockPos(3, 1, 3));
        int cornerX = (origin.getX() >> 4 << 4) + 16;
        int cornerY = (origin.getY() >> 4 << 4) + 16;
        int cornerZ = (origin.getZ() >> 4 << 4) + 16;
        List<BlockPos> box = new ArrayList<>();
        for (int dx = -4; dx < 4; dx++) {
            for (int dy = -3; dy < 3; dy++) {
                for (int dz = -4; dz < 4; dz++) {
                    box.add(new BlockPos(cornerX + dx, cornerY + dy, cornerZ + dz));
                }
            }
        }
        long year = LeafCalendarGameTests.stepsPerYear(RULES, YEAR);
        long[][] windows = {
                {LeafCalendarGameTests.stepOn(RULES, YEAR, Season.AUTUMN, 4), LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 1)},
                {LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 13), LeafCalendarGameTests.stepOn(RULES, YEAR, Season.SPRING, 9) + year}};

        // Single spots, every spot with every block, in a new scrambled order at every step.
        Random random = new Random(9L);
        List<int[]> questions = new ArrayList<>();
        for (int spot = 0; spot < box.size(); spot++) {
            for (int kind = 0; kind < states.length; kind++) {
                questions.add(new int[] {spot, kind});
            }
        }
        EnumSet<LeafStage> seen = EnumSet.noneOf(LeafStage.class);
        int spotSteps = 0;
        for (long[] window : windows) {
            for (long step = window[0]; step <= window[1]; step++, spotSteps++) {
                // A new clock is a new moment: the leaf model starts with empty memories.
                LeafClock clock = LeafClock.of(RULES, YEAR, step);
                Collections.shuffle(questions, random);
                for (int[] question : questions) {
                    BlockPos spot = box.get(question[0]);
                    BlockState state = states[question[1]];
                    LeafStage remembered = look.stage(clock, level, state, spot.getX(), spot.getY(), spot.getZ());
                    LeafStage afresh = afresh(clock, level, state, spot);
                    check(remembered == afresh, "the leaf model gives the stage worked out afresh: " + remembered + " for " + afresh
                            + ", " + state + " at " + spot + ", step " + step);
                    seen.add(afresh);
                }
            }
        }
        check(seen.size() >= 6, "the spots went through most stages, so the memories were tried on all of them: " + seen);

        // A whole crown: recipes asked for front to back, back to front, and each with memories of its own.
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        try {
            List<BlockPos> spots = new ArrayList<>(settle(tree).keySet());
            List<BlockPos> backwards = new ArrayList<>(spots);
            Collections.reverse(backwards);
            int count = spots.size();
            int steps = 0;
            for (long[] window : windows) {
                for (long step = window[0]; step <= window[1]; step += 3) {
                    int[] forward = recipes(look, LeafClock.of(RULES, YEAR, step), level, spots);
                    int[] backward = recipes(look, LeafClock.of(RULES, YEAR, step), level, backwards);
                    for (int i = 0; i < count; i++) {
                        BlockPos spot = spots.get(i);
                        // A clock of its own for every spot: the leaf model starts each with empty memories.
                        int alone = look.recipe(ShapeSettings.DEFAULT, LeafClock.of(RULES, YEAR, step), level, level, spot, level.getBlockState(spot));
                        check(forward[i] == alone && backward[count - 1 - i] == alone,
                                "the recipe does not depend on what was asked before, at " + spot + ", step " + step);
                    }
                    steps++;
                }
            }
            DynamicLeaves.LOGGER.info("Dynamic Leaves test: the leaf model remembered rightly for {} spots over {} steps and for the {} spots of an oak over {} steps",
                    box.size() * states.length, spotSteps, count, steps);
        } finally {
            tree.remove();
        }
        helper.succeed();
    }

    /** The stage of a leaf block worked out from the leaf calendar alone, without the leaf model and its memories. */
    private static LeafStage afresh(LeafClock clock, ServerLevel level, BlockState state, BlockPos spot) {
        LeafSchedule schedule = clock.schedule(state.getBlock());
        LeafMoment moment = clock.moment(level.getNoiseBiome(spot.getX() >> 2, spot.getY() >> 2, spot.getZ() >> 2).value());
        if (clock.allFull() || schedule == null || moment == null || moment.full()) {
            return LeafStage.FULL;
        }
        return clock.stage(moment, schedule, spot.getX(), spot.getY(), spot.getZ(), Surround.depth(state));
    }

    /**
     * The walker starts each round with the chunks nearest to a player:
     * in the order of their distance from the nearest player, chunks at
     * the same distance by their numbers. Held against a plain sort that
     * works the distances out as it compares, as the walker did before
     * 0.8.1, with many players and many chunks at equal distances.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules")
    public static void theNearestChunksComeFirst(GameTestHelper helper) {
        Random random = new Random(3L);
        for (int round = 0; round < 60; round++) {
            int players = 1 + random.nextInt(round % 10 == 0 ? 40 : 5);
            int[] playerX = new int[players];
            int[] playerZ = new int[players];
            for (int i = 0; i < players; i++) {
                playerX[i] = random.nextInt(61) - 30;
                playerZ[i] = random.nextInt(61) - 30;
            }
            LongOpenHashSet distinct = new LongOpenHashSet();
            int wanted = random.nextInt(600);
            while (distinct.size() < wanted) {
                distinct.add(ChunkPos.asLong(random.nextInt(81) - 40, random.nextInt(81) - 40));
            }
            long[] chunks = distinct.toLongArray();
            Long[] expected = new Long[chunks.length];
            for (int i = 0; i < chunks.length; i++) {
                expected[i] = chunks[i];
            }
            Arrays.sort(expected, (a, b) -> {
                int byDistance = Long.compare(nearest(a, playerX, playerZ), nearest(b, playerX, playerZ));
                return byDistance != 0 ? byDistance : Long.compare(a, b);
            });
            LeafWalker.sortNearestFirst(chunks, playerX, playerZ);
            for (int i = 0; i < chunks.length; i++) {
                check(chunks[i] == expected[i], "round " + round + ": chunk " + i + " of " + chunks.length + " is "
                        + new ChunkPos(chunks[i]) + ", the plain sort puts " + new ChunkPos(expected[i]) + " there");
            }
        }
        LeafWalker.sortNearestFirst(new long[0], new int[] {0}, new int[] {0});
        helper.succeed();
    }

    /** How far a chunk is from the nearest of the players, squared, worked out the plain way. */
    private static long nearest(long chunk, int[] playerX, int[] playerZ) {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < playerX.length; i++) {
            long dx = ChunkPos.getX(chunk) - playerX[i];
            long dz = ChunkPos.getZ(chunk) - playerZ[i];
            best = Math.min(best, dx * dx + dz * dz);
        }
        return best;
    }

    // ------------------------------------------------------------------
    // Real trees
    // ------------------------------------------------------------------

    /**
     * A big oak in winter and back in summer. Every leaf block becomes
     * its bare block with the same supply number, and back; Dynamic Trees
     * holds every twig exactly as before and changes nothing when it ages
     * the bare crown; rain falls through; the ground under the crown gets
     * the full light of the sky, and the old shade back in summer.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_oak", skyAccess = true, timeoutTicks = 6000)
    public static void anOakGoesBareAndBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafWalker walker = LeafWalker.of(level);
        LeafClock summerClock = clockOn(Season.SUMMER, 3);
        LeafClock winterClock = clockOn(Season.WINTER, 3);
        LeafWalker.fixClock(summerClock);
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        Map<BlockPos, BlockState> summer;
        Map<BlockPos, Integer> held;
        List<BlockPos> ground;
        try {
            summer = settle(tree);
            held = support(tree);
            ground = groundUnder(tree, summer.keySet());
            check(summer.size() >= 200 && bareCount(summer.values()) == 0, "the oak stands in full leaf: " + summer.size() + " leaf blocks");
            check(held.size() >= 30 && ground.size() >= 30, "it has wood, and ground under its crown: " + held.size() + ", " + ground.size());
            check(walk(level, summer.keySet()) == 0, "in summer the walker changes nothing");
        } catch (RuntimeException | Error failed) {
            tidy(tree);
            throw failed;
        }
        BlockPos someLeaf = summer.keySet().iterator().next();
        int[][] shade = new int[1][];

        // The parts of the test, the last first; each waits for the light of the one before.
        Runnable inLeafAgain = () -> {
            check(Arrays.equals(skyLight(level, ground), shade[0]), "the shade under the crown is exactly as before the winter");
            tidy(tree);
            helper.succeed();
        };

        Runnable bareLight = () -> {
            int[] light = skyLight(level, ground);
            for (int i = 0; i < light.length; i++) {
                check(light[i] == 15, "under the bare crown the ground has the full light of the sky at " + ground.get(i) + ": " + light[i]);
            }
            // Summer again.
            long[] before = walker.counters();
            LeafWalker.fixClock(summerClock);
            int swapped = walk(level, summer.keySet());
            long[] after = walker.counters();
            check(swapped == summer.size() && after[1] - before[1] == swapped && after[0] == before[0],
                    "every bare block is swapped back, once: " + swapped + " of " + summer.size());
            check(crown(tree).equals(summer), "the crown is exactly as it was before the winter");
            check(support(tree).equals(held), "and so is the hold of every piece of wood");
            check(level.getPathTypeCache().getOrCompute(level, someLeaf) == PathType.LEAVES, "animals take the spot for leaves again");
            whenLit(helper, tree, inLeafAgain);
        };

        Runnable inLeaf = () -> {
            shade[0] = skyLight(level, ground);
            int shaded = 0;
            for (int light : shade[0]) {
                shaded += light < 15 ? 1 : 0;
            }
            check(shaded * 2 >= ground.size(), "in leaf, most of the ground under the crown is in shade: " + shaded + " of " + ground.size());
            check(level.getPathTypeCache().getOrCompute(level, someLeaf) == PathType.LEAVES, "animals take a leaf block for leaves");
            for (BlockPos spot : ground) {
                check(level.getHeight(Heightmap.Types.MOTION_BLOCKING, spot.getX(), spot.getZ()) > spot.getY(), "in leaf, the crown keeps rain off the ground at " + spot);
            }

            // Winter.
            long[] before = walker.counters();
            LeafWalker.fixClock(winterClock);
            int swapped = walk(level, summer.keySet());
            long[] after = walker.counters();
            check(swapped == summer.size() && after[0] - before[0] == swapped && after[1] == before[1],
                    "every leaf block is swapped for its bare block, once: " + swapped + " of " + summer.size());
            Map<BlockPos, BlockState> winter = crown(tree);
            check(winter.keySet().equals(summer.keySet()), "the crown has the same spots as before");
            for (Map.Entry<BlockPos, BlockState> spot : summer.entrySet()) {
                BlockState leaf = spot.getValue();
                BlockState now = winter.get(spot.getKey());
                check(now == Twins.swap(leaf, Twins.bareOf(leaf.getBlock())), "the bare block of the same kind with the same supply number, at " + spot.getKey());
                check(LeafWalker.fit(level, spot.getKey(), leaf) == now && LeafWalker.fit(level, spot.getKey(), now) == now, "and it is the block the rule wants, at " + spot.getKey());
            }
            check(support(tree).equals(held), "Dynamic Trees holds every piece of wood exactly as in summer");
            check(level.getPathTypeCache().getOrCompute(level, someLeaf) == PathType.OPEN, "animals now take the spot for open air");
            for (BlockPos spot : ground) {
                check(level.getHeight(Heightmap.Types.MOTION_BLOCKING, spot.getX(), spot.getZ()) == spot.getY(), "rain and snow now reach the ground at " + spot);
            }
            // Dynamic Trees ages the bare crown: nothing may change, no twig may go.
            TreeHelper.ageVolume(level, tree.root, Tree.REACH, Tree.HEIGHT, 3, false);
            check(crown(tree).equals(winter), "ageing a bare crown changes none of its blocks");
            check(support(tree).equals(held), "and loses no wood");
            check(walk(level, summer.keySet()) == 0, "a second look swaps nothing");
            whenLit(helper, tree, bareLight);
        };

        whenLit(helper, tree, inLeaf);
    }

    /**
     * An oak and a birch through autumn and spring, a few steps of the
     * leaf calendar at a time. At every step each spot holds the block
     * its stage asks for, the leaf model draws every spot the same before
     * and after its block is swapped, and no spot ever swaps back and
     * forth.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_steps", skyAccess = true)
    public static void stepByStepThroughAutumnAndSpring(GameTestHelper helper) {
        for (String species : List.of("dynamictrees:oak", "dynamictrees:birch")) {
            LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
            Tree tree = Tree.plant(helper, species, species.endsWith("oak") ? DynamicLeavesGameTests.BIG_OAK : Tree.storedCode(species, 0));
            try {
                throughAutumnAndSpring(tree);
            } finally {
                tidy(tree);
            }
        }
        helper.succeed();
    }

    private static void throughAutumnAndSpring(Tree tree) {
        ServerLevel level = tree.level;
        LeafWalker walker = LeafWalker.of(level);
        LeafLook look = LeafLook.forThread();
        Map<BlockPos, BlockState> summer = settle(tree);
        List<BlockPos> spots = new ArrayList<>(summer.keySet());
        check(spots.size() >= 40, "the " + tree.species + " has leaves: " + spots.size());

        // Autumn: from before the first leaf falls to the first day of winter.
        long[] counted = walker.counters();
        int bare = 0;
        int[] spread = new int[2];
        long from = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.AUTUMN, 4);
        long to = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 1);
        for (long step = from; step <= to; step++) {
            int now = oneStep(tree, look, summer, spots, step);
            check(now >= bare, "in autumn no spot gets its leaf block back, at step " + step + ": " + now + " after " + bare);
            note(spread, bare, now, spots.size());
            bare = now;
        }
        check(bare == spots.size(), "by winter every spot of the " + tree.species + " holds its bare block: " + bare + " of " + spots.size());
        int autumnSteps = spread[STEPS];
        int autumnMost = spread[MOST];
        gradual(tree, spread, spots.size(), "the blocks go bare");
        long[] afterAutumn = walker.counters();
        check(afterAutumn[0] - counted[0] == spots.size() && afterAutumn[1] == counted[1], "each spot was swapped exactly once in autumn");

        // Spring: from the last day of winter until all leaves are back.
        spread = new int[2];
        from = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 13);
        to = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.SPRING, 9) + LeafCalendarGameTests.stepsPerYear(RULES, YEAR);
        for (long step = from; step <= to; step++) {
            int now = oneStep(tree, look, summer, spots, step);
            check(now <= bare, "in spring no spot goes bare again, at step " + step + ": " + now + " after " + bare);
            note(spread, bare, now, spots.size());
            bare = now;
        }
        check(bare == 0 && crown(tree).equals(summer), "when spring is over the " + tree.species + " is exactly as it was in summer");
        gradual(tree, spread, spots.size(), "the leaves come back");
        long[] afterSpring = walker.counters();
        check(afterSpring[1] - afterAutumn[1] == spots.size() && afterSpring[0] == afterAutumn[0], "each spot was swapped back exactly once in spring");
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: the {} swapped its {} spots over {} steps in autumn ({} at the busiest) "
                        + "and {} steps in spring ({} at the busiest)",
                tree.species, spots.size(), autumnSteps, autumnMost, spread[STEPS], spread[MOST]);
    }

    /** Where {@link #note} keeps how many steps changed something, and the most one step changed. */
    private static final int STEPS = 0;
    private static final int MOST = 1;

    /**
     * Counts one step of {@link #throughAutumnAndSpring} into {@code spread}:
     * how many steps swapped at least one spot, and how many spots the
     * busiest step swapped.
     */
    private static void note(int[] spread, int before, int now, int all) {
        int moved = Math.abs(now - before);
        if (moved > 0) {
            spread[STEPS]++;
            spread[MOST] = Math.max(spread[MOST], moved);
        }
    }

    /**
     * Checks that a crown changed over a good part of its window and not
     * in one go. The numbers are kept well below what the rule gives, so
     * that the test does not depend on where in the world the tree stands:
     * the delay of a place
     * ({@link io.github.superveryfastcar.dynamicleaves.season.SeasonSettings#shiftDays})
     * makes the exact numbers differ from plot to plot.
     */
    private static void gradual(Tree tree, int[] spread, int all, String what) {
        check(spread[STEPS] >= 4, "on the " + tree.species + " " + what + " a few at a time, not all at once: "
                + spread[STEPS] + " steps swapped a spot");
        check(spread[MOST] <= all * 2 / 3, "and no single step swaps most of the crown at once: "
                + spread[MOST] + " of " + all + " spots");
    }

    /**
     * Sets the leaf calendar to one step, has the walker put the tree in
     * step, and checks every spot.
     *
     * @return how many spots hold their bare block
     */
    private static int oneStep(Tree tree, LeafLook look, Map<BlockPos, BlockState> summer, List<BlockPos> spots, long step) {
        ServerLevel level = tree.level;
        LeafClock clock = LeafClock.of(RULES, YEAR, step);
        LeafWalker.fixClock(clock);
        // The blocks still stand as the step before left them. The look must not wait for the swap.
        int[] before = recipes(look, clock, level, spots);
        walk(level, spots);
        check(Arrays.equals(before, recipes(look, clock, level, spots)),
                "the leaf model draws every spot the same before and after its block is swapped, at step " + step);
        int bare = 0;
        for (BlockPos spot : spots) {
            BlockState leaf = summer.get(spot);
            BlockState now = level.getBlockState(spot);
            LeafStage stage = look.stage(clock, level, leaf, spot.getX(), spot.getY(), spot.getZ());
            check(look.stage(clock, level, now, spot.getX(), spot.getY(), spot.getZ()) == stage, "both blocks of a spot are at the same stage, at " + spot + ", step " + step);
            boolean isBare = now.getBlock() instanceof BareLeavesBlock;
            check(isBare == stage.bareBlock(), "the spot holds the block its stage " + stage + " asks for, at " + spot + ", step " + step);
            check(now == (isBare ? Twins.swap(leaf, Twins.bareOf(leaf.getBlock())) : leaf), "with the supply number it had in summer, at " + spot + ", step " + step);
            bare += isBare ? 1 : 0;
        }
        check(walk(level, spots) == 0, "a second look swaps nothing, at step " + step);
        return bare;
    }

    /**
     * A young oak on good soil grows while the leaf calendar has its crown
     * bare (as at the start of spring, or in winter with the setting
     * {@code growthInWinter} on). What Dynamic Trees puts into the bare
     * crown while it grows is bare a tick later, without anybody looking at
     * the chunk; so is a leaf block that something else puts into the
     * crown. No twig is lost.
     *
     * <p>The walker goes by a winter's leaf calendar made by hand. Dynamic
     * Trees grows the oak by the calendar's date, which Dynamic Leaves
     * tells it as the season, so the date is midsummer while the oak grows
     * (in a batch of its own) and is put back right after. Before 0.8.4 the
     * test took the test world's own date, and failed whenever that was in
     * winter, when trees rest.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_growth", skyAccess = true, timeoutTicks = 200)
    public static void aTreeGrowsBareInWinter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerCalendar calendar = Calendar.of(level.getServer());
        long today = calendar.date().epochDay();
        LeafWalker walker = LeafWalker.of(level);
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", Tree.storedCode("dynamictrees:oak", 1000), 15);
        int[] woodBefore = new int[1];
        long[][] counted = new long[1][];
        try {
            Map<BlockPos, BlockState> young = settle(tree);
            check(young.size() >= 8, "the young oak has leaves: " + young.size());
            woodBefore[0] = support(tree).size();
            LeafWalker.fixClock(clockOn(Season.WINTER, 3));
            check(walk(level, young.keySet()) == young.size(), "the young oak goes bare");
            counted[0] = walker.counters();
            int grownAsLeaf = 0;
            calendar.setDate(calendar.date().year(), Season.SUMMER, 7);
            try {
                for (int pulse = 0; pulse < 120; pulse++) {
                    TreeHelper.growPulse(level, tree.root);
                }
            } finally {
                calendar.setEpochDay(today);
            }
            Map<BlockPos, BlockState> grown = crown(tree);
            grownAsLeaf = grown.size() - bareCount(grown.values());
            int wood = support(tree).size();
            check(wood > woodBefore[0], "the oak grew with a bare crown: " + woodBefore[0] + " pieces of wood before, " + wood + " after");
            check(grown.size() > young.size(), "and its crown with it: " + young.size() + " spots before, " + grown.size() + " after");
            DynamicLeaves.LOGGER.info("Dynamic Leaves test: a young oak grew from {} to {} pieces of wood and from {} to {} crown spots with a bare crown; {} spots were put down as leaf blocks",
                    woodBefore[0], wood, young.size(), grown.size(), grownAsLeaf);
        } catch (RuntimeException | Error failed) {
            tidy(tree);
            throw failed;
        }

        BlockPos[] planted = new BlockPos[1];
        later(helper, 3, tree, () -> {
            Map<BlockPos, BlockState> crown = crown(tree);
            check(bareCount(crown.values()) == crown.size(), "a tick later every spot of the grown crown is bare: "
                    + (crown.size() - bareCount(crown.values())) + " leaf blocks left of " + crown.size());
            check(walk(level, crown.keySet()) == 0, "and a look at the chunks finds nothing to swap");
            // Somebody puts a leaf block into the bare crown. It is put in
            // next to a bare block, because that is what notices it: the
            // bare block is told that a leaf block has appeared beside it
            // and has its chunk looked at first thing in the next tick. A
            // spot with no bare neighbor would only be put right by the
            // next round over the chunks in reach, which is not what this
            // test is about.
            Map.Entry<BlockPos, BlockState> spot = besideABareBlock(level, crown);
            check(spot != null, "the grown crown has a spot with a bare block next to it");
            planted[0] = spot.getKey();
            counted[0] = walker.counters();
            level.setBlock(planted[0], Twins.swap(spot.getValue(), Twins.twinOf(spot.getValue().getBlock())), 3);
            check(!(level.getBlockState(planted[0]).getBlock() instanceof BareLeavesBlock), "a leaf block is put into the bare crown");
        });

        later(helper, 6, tree, () -> {
            check(level.getBlockState(planted[0]).getBlock() instanceof BareLeavesBlock, "a tick later the walker has made it bare");
            check(walker.counters()[LeafWalker.TO_BARE] - counted[0][LeafWalker.TO_BARE] == 1,
                    "and has swapped nothing else");
            // Spring comes: the leaves are back on all that grew, and the tree stays whole when it ages.
            Map<BlockPos, BlockState> crown = crown(tree);
            Map<BlockPos, Integer> held = support(tree);
            LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
            check(walk(level, crown.keySet()) == crown.size(), "in summer every spot gets its leaf block");
            check(support(tree).equals(held), "with every piece of wood held as before");
            tidy(tree);
            helper.succeed();
        });
    }

    /**
     * One spot of a crown that has a bare block right next to it, or null
     * if no spot has. A leaf block put there is noticed by that bare block
     * ({@code BareLeavesBlock.updateShape}), which is the way back into
     * step for a block that something else puts into a bare crown.
     */
    @Nullable
    private static Map.Entry<BlockPos, BlockState> besideABareBlock(ServerLevel level,
                                                                    Map<BlockPos, BlockState> crown) {
        for (Map.Entry<BlockPos, BlockState> spot : crown.entrySet()) {
            for (Direction side : Direction.values()) {
                if (level.getBlockState(spot.getKey().relative(side)).getBlock() instanceof BareLeavesBlock) {
                    return spot;
                }
            }
        }
        return null;
    }

    /**
     * A bare oak is cut down. Dynamic Trees takes the bare blocks away
     * with the wood as it takes leaves, remembers each as the bare block
     * it was (so that the falling tree is drawn bare), and no leaves, no
     * seeds and no sticks drop out of the bare crown. What it leaves
     * behind of the crown goes by itself.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_cut", skyAccess = true, timeoutTicks = 300)
    public static void aBareTreeIsCutDown(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", Tree.storedCode("dynamictrees:oak", 6));
        try {
            Map<BlockPos, BlockState> summer = settle(tree);
            LeafWalker.fixClock(clockOn(Season.WINTER, 3));
            check(walk(level, summer.keySet()) == summer.size(), "the oak goes bare");
            BlockPos cut = tree.root.above();
            BranchBlock trunk = TreeHelper.getBranch(level.getBlockState(cut));
            check(trunk != null, "the oak has a trunk");
            BranchDestructionData felled = trunk.destroyBranchFromNode(level, cut, Direction.DOWN, false, null);
            check(felled.getNumLeaves() * 10 >= summer.size() * 9, "nearly all of the crown falls with the trunk: " + felled.getNumLeaves() + " of " + summer.size());
            for (int index = 0; index < felled.getNumLeaves(); index++) {
                BlockState remembered = felled.getLeavesBlockState(index);
                check(remembered != null && remembered.getBlock() instanceof BareLeavesBlock, "the falling tree remembers a bare block as a bare block");
            }
            check(felled.leavesDrops.isEmpty(), "nothing drops out of a bare crown: " + felled.leavesDrops.size() + " stacks");
            check(support(tree).isEmpty(), "no wood is left standing");
        } catch (RuntimeException | Error failed) {
            tidy(tree);
            throw failed;
        }
        // What is left of the crown has no twig any more, and goes as leaves would.
        helper.succeedWhen(() -> {
            int left = crown(tree).size();
            if (left > 0) {
                throw new GameTestAssertException("bare blocks without a twig go by themselves; " + left + " are still there");
            }
            tidy(tree);
        });
    }

    /**
     * What rests on a leaf block when it goes bare: snow on top goes with
     * the leaves, and a vine on its side lets go. Nothing comes back by
     * itself in summer but the leaf.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules", skyAccess = true)
    public static void whatRestsOnALeafGoesWithIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block leaf = block("dynamictrees:oak_leaves");
        BlockPos pos = helper.absolutePos(new BlockPos(3, 1, 3));
        BlockState leafState = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 2);
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        try {
            level.setBlock(pos, leafState, 2 | 16);
            level.setBlock(pos.above(), Blocks.SNOW.defaultBlockState(), 2 | 16);
            level.setBlock(pos.north(), Blocks.VINE.defaultBlockState().setValue(VineBlock.SOUTH, true), 2 | 16);
            level.setBlock(pos.east(), Blocks.STONE.defaultBlockState(), 2 | 16);
            check(walk(level, List.of(pos)) == 0 && level.getBlockState(pos) == leafState && level.getBlockState(pos.above()).is(Blocks.SNOW)
                    && level.getBlockState(pos.north()).is(Blocks.VINE), "in summer all stays as it was placed");
            LeafWalker.fixClock(clockOn(Season.WINTER, 3));
            check(walk(level, List.of(pos)) == 1 && level.getBlockState(pos).getBlock() instanceof BareLeavesBlock, "in winter the leaf block goes bare");
            check(level.getBlockState(pos.above()).isAir(), "the snow on it is gone");
            check(level.getBlockState(pos.north()).isAir(), "the vine on its side has let go");
            check(level.getBlockState(pos.east()).is(Blocks.STONE), "a solid block next to it is left alone");
            LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
            check(walk(level, List.of(pos)) == 1 && level.getBlockState(pos) == leafState, "in summer the leaf is back");
            check(level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.north()).isAir(), "and nothing else");
        } finally {
            LeafWalker.fixClock(null);
            for (BlockPos used : List.of(pos, pos.above(), pos.north(), pos.east())) {
                level.setBlock(used, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        helper.succeed();
    }

    /**
     * A bare block that has no business where it stands gets its leaf
     * back, whatever the season: its kind was taken off the list of kinds
     * that shed, the list is empty, or shedding is switched off.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules", skyAccess = true)
    public static void aStrayBareBlockGetsItsLeafBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block leaf = block("dynamictrees:oak_leaves");
        BareLeavesBlock bare = Twins.bareOf(leaf);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 1, 3));
        BlockState leafState = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 4);
        BlockState bareState = Twins.swap(leafState, bare);
        long winterStep = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 3);
        SeasonSettings onlyBirch = RULES.withKinds(Map.of(ResourceLocation.parse("dynamictrees:birch_leaves"), new LeafSchedule(0)));
        try {
            for (SeasonSettings rules : List.of(onlyBirch, RULES.withKinds(Map.of()), RULES.withEnabled(false))) {
                level.setBlock(pos, bareState, 2 | 16);
                LeafWalker.fixClock(LeafClock.of(RULES, YEAR, winterStep));
                check(walk(level, List.of(pos)) == 0 && level.getBlockState(pos) == bareState, "in winter an oak's bare block stays");
                LeafWalker.fixClock(LeafClock.of(rules, YEAR, winterStep));
                check(walk(level, List.of(pos)) == 1 && level.getBlockState(pos) == leafState,
                        "the oak's bare block gets its leaf back: " + (rules == onlyBirch ? "oaks no longer shed" : rules.enabled() ? "no kind sheds" : "shedding is off"));
                check(LeafWalker.fit(level, pos, bareState) == leafState, "and the rule for one spot says the same");
            }
        } finally {
            LeafWalker.fixClock(null);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        helper.succeed();
    }

    /**
     * The walker at work by itself, tick after tick, with a low limit:
     * it never swaps more blocks in a tick than the setting allows, and
     * still gets the whole tree done. Then the bare blocks are switched
     * off in the settings, and every leaf comes back in the middle of
     * winter.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_limits", skyAccess = true, timeoutTicks = 600)
    public static void theWalkerKeepsToItsLimits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafWalker walker = LeafWalker.of(level);
        int limit = 25;
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        Map<BlockPos, BlockState> summer;
        try {
            summer = settle(tree);
            check(summer.size() >= 10 * limit, "the oak has many times more leaf blocks than the limit: " + summer.size());
            LeafWalker.setSettings(new WalkSettings(true, 64, limit, 50.0));
            LeafWalker.fixClock(clockOn(Season.WINTER, 3));
        } catch (RuntimeException | Error failed) {
            tidy(tree);
            throw failed;
        }
        long[] last = walker.counters();
        int[] ticks = new int[2];
        boolean[] switchedOff = new boolean[1];
        helper.onEachTick(() -> {
            long[] now = walker.counters();
            long swapped = now[0] + now[1] - last[0] - last[1];
            last[0] = now[0];
            last[1] = now[1];
            if (swapped > limit) {
                tidy(tree);
                throw failure("the walker swapped " + swapped + " blocks in one tick, the limit is " + limit);
            }
            ticks[switchedOff[0] ? 1 : 0] += swapped > 0 ? 1 : 0;
        });
        helper.succeedWhen(() -> {
            Map<BlockPos, BlockState> crown = crown(tree);
            int bare = bareCount(crown.values());
            if (!switchedOff[0]) {
                if (bare < crown.size()) {
                    throw new GameTestAssertException("the walker gets the whole oak bare; " + bare + " of " + crown.size() + " so far");
                }
                check(crown.keySet().equals(summer.keySet()), "the crown has the same spots as before");
                check(ticks[0] >= summer.size() / limit, "it took the walker at least " + summer.size() / limit + " ticks: " + ticks[0]);
                // Winter stays, but bare blocks are switched off: the leaves come back.
                LeafWalker.setSettings(new WalkSettings(false, 64, limit, 50.0));
                switchedOff[0] = true;
            }
            if (bare > 0) {
                throw new GameTestAssertException("switched off, every leaf block comes back; " + bare + " bare blocks so far");
            }
            if (!crown.equals(summer)) {
                tidy(tree);
                throw failure("the crown is exactly as it was before");
            }
            DynamicLeaves.LOGGER.info("Dynamic Leaves test: with a limit of {} swaps per tick the walker took {} ticks to make {} leaf blocks bare and {} ticks to bring them back",
                    limit, ticks[0], summer.size(), ticks[1]);
            tidy(tree);
        });
    }

    /** The limit of swaps per tick in {@link #noticedLeavesKeepToTheLimits}. */
    private static final int URGENT_LIMIT = 4;

    /**
     * Leaf blocks put into a bare crown are noticed, and their chunk is
     * looked at ahead of the walker's round. That look keeps to the same
     * limit of swaps per tick as the rest of the walker's work; it starts
     * at the lowest section where a leaf block was noticed, not at the
     * bottom of the chunk; and where the limit stops it, it goes on in the
     * next tick from the section it stopped in.
     *
     * <p>In a batch of its own, because it changes the walker's settings
     * and waits for the walker to run out of work.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_urgent", skyAccess = true, timeoutTicks = 900)
    public static void noticedLeavesKeepToTheLimits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafWalker walker = LeafWalker.of(level);
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = plantAcrossASectionBorder(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        try {
            Map<BlockPos, BlockState> summer = settle(tree);
            LeafWalker.fixClock(clockOn(Season.WINTER, 3));
            check(walk(level, summer.keySet()) == summer.size(), "the oak goes bare");
            LeafWalker.setSettings(new WalkSettings(true, 64, URGENT_LIMIT, 50.0));
        } catch (RuntimeException | Error failed) {
            tidy(tree);
            throw failed;
        }
        // The new clock and the new settings start a round over every chunk
        // in reach. Its end is waited for, so that afterwards only the
        // chunk where leaf blocks are noticed is at work.
        whenIdle(helper, tree, walker, 600, () -> putLeavesIntoTheBareCrown(helper, tree, walker));
    }

    /**
     * Plants a tree so that the border between two sections of 16 blocks
     * runs through the middle of its crown: first where the tests plant
     * trees, to measure the crown, then once more that much higher, on a
     * block of dirt in the air. (Where the crown of a tree on the floor of
     * the test's area lies against the section borders depends on the
     * height of the test world's floor.)
     */
    private static Tree plantAcrossASectionBorder(GameTestHelper helper, String species, String code) {
        Tree measured = Tree.plant(helper, species, code);
        check(!measured.leaves.isEmpty(), "the tree has leaf blocks");
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        for (BlockPos pos : measured.leaves) {
            low = Math.min(low, pos.getY());
            high = Math.max(high, pos.getY());
        }
        measured.remove();
        int middle = Math.floorDiv(low + high, 2);
        // The next border above the middle, 1 to 16 blocks up.
        int raise = SectionPos.sectionToBlockCoord(SectionPos.blockToSectionCoord(middle) + 1) - middle;
        return Tree.plant(helper, species, code, 0, raise);
    }

    /** Runs a later part of a test once the walker has got through its round: no chunk is waiting for a look. */
    private static void whenIdle(GameTestHelper helper, Tree tree, LeafWalker walker, int ticksLeft, Runnable part) {
        later(helper, 1, tree, () -> {
            if (walker.pending() == 0) {
                part.run();
                return;
            }
            check(ticksLeft > 0, "the walker gets through its round: " + walker.pending() + " chunks still to look at");
            whenIdle(helper, tree, walker, ticksLeft - 1, part);
        });
    }

    /**
     * The part of {@link #noticedLeavesKeepToTheLimits} after the round:
     * a few leaf blocks go into a lower section of one chunk of the bare
     * crown and many into a higher one, each next to a bare block, which
     * notices it.
     */
    private static void putLeavesIntoTheBareCrown(GameTestHelper helper, Tree tree, LeafWalker walker) {
        ServerLevel level = tree.level;
        Map<BlockPos, BlockState> crown = crown(tree);
        check(bareCount(crown.values()) == crown.size(), "the whole crown is bare");
        // The spots of the crown by chunk, and in each chunk by section, lowest first. Only a leaf
        // block next to a bare block is noticed (see aTreeGrowsBareInWinter), so only such spots count.
        Map<Long, TreeMap<Integer, List<BlockPos>>> bySection = new LinkedHashMap<>();
        for (BlockPos pos : crown.keySet()) {
            if (besideABare(level, pos)) {
                bySection.computeIfAbsent(ChunkPos.asLong(pos), chunk -> new TreeMap<>())
                        .computeIfAbsent(level.getSectionIndex(pos.getY()), section -> new ArrayList<>()).add(pos);
            }
        }
        // A chunk with two spots in one section and three times the limit in a higher one.
        ChunkPos chunk = null;
        int lower = -1;
        int upper = -1;
        for (Map.Entry<Long, TreeMap<Integer, List<BlockPos>>> one : bySection.entrySet()) {
            Integer low = null;
            for (Map.Entry<Integer, List<BlockPos>> section : one.getValue().entrySet()) {
                if (low == null && section.getValue().size() >= 2) {
                    low = section.getKey();
                } else if (low != null && section.getValue().size() >= 3 * URGENT_LIMIT) {
                    chunk = new ChunkPos(one.getKey());
                    lower = low;
                    upper = section.getKey();
                }
            }
            if (chunk != null) {
                break;
            }
        }
        check(chunk != null, "the oak's crown has a chunk with spots in two sections, enough of them in the higher one");
        List<BlockPos> chosen = new ArrayList<>(bySection.get(chunk.toLong()).get(lower).subList(0, 2));
        chosen.addAll(bySection.get(chunk.toLong()).get(upper).subList(0, 3 * URGENT_LIMIT));
        long[] start = walker.counters();
        int placed = 0;
        int lowestPlaced = Integer.MAX_VALUE;
        for (BlockPos spot : chosen) {
            // A leaf block put in before may have taken the place of the only bare block next to this spot.
            if (!besideABare(level, spot)) {
                continue;
            }
            BlockState bare = level.getBlockState(spot);
            level.setBlock(spot, Twins.swap(bare, Twins.twinOf(bare.getBlock())), 3);
            placed++;
            lowestPlaced = Math.min(lowestPlaced, level.getSectionIndex(spot.getY()));
        }
        check(placed > 2 * URGENT_LIMIT && lowestPlaced == lower, "leaf blocks were put into both sections: " + placed + " in all");
        check(walker.urgentFrom(chunk) == lower, "the chunk waits for a look from the lowest section a leaf block was noticed in ("
                + lower + "), not from the bottom: " + walker.urgentFrom(chunk));
        watchTheNoticedChunk(helper, tree, walker, chunk, upper, placed, start, start.clone(), new int[2]);
    }

    /** Whether a spot has a bare block right next to it. */
    private static boolean besideABare(ServerLevel level, BlockPos spot) {
        for (Direction side : DIRECTIONS) {
            if (level.getBlockState(spot.relative(side)).getBlock() instanceof BareLeavesBlock) {
                return true;
            }
        }
        return false;
    }

    /**
     * Looks at the walker after each tick until it has made every leaf
     * block put into the crown bare again.
     *
     * @param upper  the higher of the two sections leaf blocks went into
     * @param placed how many leaf blocks were put in
     * @param start  the walker's counters before they were put in
     * @param last   the walker's counters after the tick before
     * @param ticks  the ticks in which the walker swapped something, and the ticks looked at
     */
    private static void watchTheNoticedChunk(GameTestHelper helper, Tree tree, LeafWalker walker, ChunkPos chunk, int upper,
                                             int placed, long[] start, long[] last, int[] ticks) {
        later(helper, 1, tree, () -> {
            long[] now = walker.counters();
            long swapped = now[LeafWalker.TO_BARE] + now[LeafWalker.TO_LEAF] - last[LeafWalker.TO_BARE] - last[LeafWalker.TO_LEAF];
            System.arraycopy(now, 0, last, 0, now.length);
            check(swapped <= URGENT_LIMIT, "the walker swapped " + swapped + " blocks in one tick, the limit is " + URGENT_LIMIT);
            long done = now[LeafWalker.TO_BARE] - start[LeafWalker.TO_BARE];
            ticks[1]++;
            if (swapped > 0) {
                ticks[0]++;
                if (done < placed) {
                    // Stopped by the limit with leaf blocks left in the higher section: on from there, not from the bottom of the chunk.
                    check(walker.urgentFrom(chunk) == upper, "after a tick that reached the limit the walker goes on in the section it stopped in ("
                            + upper + "): " + walker.urgentFrom(chunk));
                }
            }
            if (done < placed) {
                check(ticks[1] < 100, "the walker gets the noticed leaf blocks done: " + done + " of " + placed + " after " + ticks[1] + " ticks");
                watchTheNoticedChunk(helper, tree, walker, chunk, upper, placed, start, last, ticks);
                return;
            }
            check(done == placed && now[LeafWalker.TO_LEAF] == start[LeafWalker.TO_LEAF],
                    "the walker swapped exactly the leaf blocks put in, and nothing back: " + done + " of " + placed);
            check(walker.urgentFrom(chunk) == -1, "and the chunk waits for no further look");
            check(ticks[0] >= (placed + URGENT_LIMIT - 1) / URGENT_LIMIT, "it took at least as many ticks as the limit asks for: " + ticks[0]);
            Map<BlockPos, BlockState> crown = crown(tree);
            check(bareCount(crown.values()) == crown.size(), "the crown is all bare again");
            DynamicLeaves.LOGGER.info("Dynamic Leaves test: with a limit of {} swaps per tick the walker made {} noticed leaf blocks bare in {} ticks",
                    URGENT_LIMIT, placed, ticks[0]);
            tidy(tree);
            helper.succeed();
        });
    }

    /**
     * Part of an oak stands where there is no winter (a desert, laid over
     * the east side of the tree). In winter only the rest of it goes
     * bare; and when the desert is laid over a tree that is bare, the
     * leaves come back there.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_biome", skyAccess = true)
    public static void whereThereIsNoWinterLeavesStay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafLook look = LeafLook.forThread();
        LeafClock winterClock = clockOn(Season.WINTER, 3);
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        BlockPos root = tree.root;
        String east = (root.getX() + 2) + " " + root.getY() + " " + (root.getZ() - 15) + " " + (root.getX() + 15) + " " + (root.getY() + 40) + " " + (root.getZ() + 15);
        try {
            Map<BlockPos, BlockState> summer = settle(tree);
            // First the whole tree bare, then the desert comes.
            LeafWalker.fixClock(winterClock);
            check(walk(level, summer.keySet()) == summer.size(), "the oak goes bare");
            fillBiome(level, east, "minecraft:desert");
            int back = walk(level, summer.keySet());
            int inDesert = 0;
            for (Map.Entry<BlockPos, BlockState> spot : summer.entrySet()) {
                BlockPos pos = spot.getKey();
                boolean winterHere = SeasonsApi.hasWinter(level.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).value());
                inDesert += winterHere ? 0 : 1;
                BlockState now = level.getBlockState(pos);
                check((now.getBlock() instanceof BareLeavesBlock) == winterHere, "a spot is bare exactly where there is a winter, at " + pos);
                check(now == (winterHere ? Twins.swap(spot.getValue(), Twins.bareOf(spot.getValue().getBlock())) : spot.getValue()), "with its supply number, at " + pos);
                // The leaf model reads the place the same way.
                check(look.stage(winterClock, level, now, pos.getX(), pos.getY(), pos.getZ()).bareBlock() == winterHere, "and the leaf model draws it so, at " + pos);
            }
            check(inDesert >= summer.size() / 6 && inDesert <= summer.size() * 5 / 6, "the desert covers a good part of the crown, not all: " + inDesert + " of " + summer.size());
            check(back == inDesert, "the walker gave the leaves back exactly there: " + back);
            // The other way round: in summer all in leaf, then winter with the desert in place.
            LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
            check(walk(level, summer.keySet()) == summer.size() - inDesert && crown(tree).equals(summer), "in summer the whole oak is in leaf");
            LeafWalker.fixClock(winterClock);
            check(walk(level, summer.keySet()) == summer.size() - inDesert, "in winter only the part outside the desert goes bare");
        } finally {
            fillBiome(level, east, "minecraft:plains");
            tidy(tree);
        }
        check(SeasonsApi.hasWinter(level.getNoiseBiome(root.getX() >> 2, root.getY() >> 2, root.getZ() >> 2).value()), "the test world has its winter back");
        helper.succeed();
    }

    /**
     * Part of an oak stands where it is winter all year (snowy plains, laid
     * over the east side of the tree). By the places' own years, in the
     * calendar's summer that part is bare while the rest, in plains, is in
     * full leaf; the leaf model reads the places the same way; and when
     * the plains come back, so do the leaves. Sections that hold both
     * places are looked at block by block, the others by their lists.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_snowy", skyAccess = true)
    public static void whereItIsWinterAllYearLeavesStayOff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafLook look = LeafLook.forThread();
        LeafYears years = LeafYears.forLevel(level, RULES, YEAR, null);
        check(!years.byCalendar(), "the server knows the years of the places");
        LeafClock summerClock = LeafClock.of(years, LeafCalendarGameTests.stepOn(RULES, YEAR, Season.SUMMER, 7));
        LeafWalker.fixClock(summerClock);
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        BlockPos root = tree.root;
        String east = (root.getX() + 2) + " " + root.getY() + " " + (root.getZ() - 15) + " " + (root.getX() + 15) + " " + (root.getY() + 40) + " " + (root.getZ() + 15);
        try {
            Map<BlockPos, BlockState> summer = settle(tree);
            walk(level, summer.keySet());
            check(bareCount(crown(tree).values()) == 0, "in the calendar's summer the oak in plains is in full leaf");
            fillBiome(level, east, "minecraft:snowy_plains");
            int gone = walk(level, summer.keySet());
            int snowy = 0;
            for (Map.Entry<BlockPos, BlockState> spot : summer.entrySet()) {
                BlockPos pos = spot.getKey();
                Biome biome = level.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).value();
                LeafMoment moment = summerClock.moment(biome);
                boolean bareHere = moment != null && moment.bare();
                snowy += bareHere ? 1 : 0;
                BlockState now = level.getBlockState(pos);
                check((now.getBlock() instanceof BareLeavesBlock) == bareHere, "a spot is bare exactly where its place is in its winter, at " + pos);
                check(now == (bareHere ? Twins.swap(spot.getValue(), Twins.bareOf(spot.getValue().getBlock())) : spot.getValue()),
                        "with its supply number, at " + pos);
                check(look.stage(summerClock, level, now, pos.getX(), pos.getY(), pos.getZ()).bareBlock() == bareHere,
                        "and the leaf model draws it so, at " + pos);
            }
            check(snowy >= summer.size() / 6 && snowy <= summer.size() * 5 / 6,
                    "the snowy plains cover a good part of the crown, not all: " + snowy + " of " + summer.size());
            check(gone == snowy, "the walker made exactly those bare: " + gone);
            check(walk(level, summer.keySet()) == 0, "a second look finds nothing more to do");
            // Next to the snowy plains no section is quiet: each section of the crown holds some of them or
            // shares a side with one that does. The recipes are those worked out block by block.
            List<BlockPos> spots = bySection(summer.keySet());
            long[] before = look.quietCounters();
            int[] withQuiet = recipes(look, LeafClock.of(years, summerClock.step()), level, spots);
            long[] after = look.quietCounters();
            check(after[0] == before[0] && after[1] > before[1], "next to the snowy plains no section of the crown is quiet: "
                    + (after[0] - before[0]) + " quiet, " + (after[1] - before[1]) + " not");
            int[] blockByBlock = recipesBlockByBlock(look, LeafClock.of(years, summerClock.step()), level, spots);
            for (int i = 0; i < spots.size(); i++) {
                check(withQuiet[i] == blockByBlock[i], "the recipe at the edge of the snowy plains is the one worked out block by block, at "
                        + spots.get(i));
            }
            fillBiome(level, east, "minecraft:plains");
            check(walk(level, summer.keySet()) == snowy && crown(tree).equals(summer), "with the plains back, the leaves come back");
        } finally {
            fillBiome(level, east, "minecraft:plains");
            tidy(tree);
        }
        helper.succeed();
    }

    /**
     * Part of an oak stands in a taiga (laid over the east side of the
     * tree), whose leaves fall days before those of plains. On a day of
     * the calendar's autumn when the taiga is in its fall window, its part
     * of the crown half done, and plains are still in full leaf, the
     * walker makes bare exactly the spots that the taiga's own year has
     * done with, the leaf model draws every spot as the walker holds it
     * (the taiga's part shows both: spots on the bare block, with their
     * last few leaves, and spots still on the leaf block), and the part
     * in plains stays in full leaf. By the calendar's year alone the whole
     * oak would be in full leaf on that day.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_taiga", skyAccess = true)
    public static void aTaigaLosesItsLeavesFirst(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafLook look = LeafLook.forThread();
        LeafYears years = LeafYears.forLevel(level, RULES, YEAR, null);
        check(!years.byCalendar(), "the server knows the years of the places");
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        Biome taiga = biomes.getOrThrow(Biomes.TAIGA);
        Biome plains = biomes.getOrThrow(Biomes.PLAINS);
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        BlockPos root = tree.root;
        String east = (root.getX() + 2) + " " + root.getY() + " " + (root.getZ() - 15) + " " + (root.getX() + 15) + " " + (root.getY() + 40) + " " + (root.getZ() + 15);
        try {
            Map<BlockPos, BlockState> summer = settle(tree);
            fillBiome(level, east, "minecraft:taiga");
            List<BlockPos> inTaiga = new ArrayList<>();
            for (BlockPos pos : summer.keySet()) {
                if (level.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).value() == taiga) {
                    inTaiga.add(pos);
                }
            }
            check(inTaiga.size() >= summer.size() / 6 && inTaiga.size() <= summer.size() * 5 / 6,
                    "the taiga covers a good part of the crown, not all: " + inTaiga.size() + " of " + summer.size());

            // The first step of the calendar's autumn at which the taiga's part is part bare, part not, by the rule.
            long found = -1;
            for (long step = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.AUTUMN, 0);
                 step < LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 0) && found < 0; step++) {
                LeafClock clock = LeafClock.of(years, step);
                LeafMoment there = clock.moment(taiga);
                if (!there.falling() || !clock.moment(plains).full()) {
                    continue;
                }
                int bare = 0;
                for (BlockPos pos : inTaiga) {
                    BlockState state = summer.get(pos);
                    bare += SpotRule.bare(clock, true, state.getBlock(), there, pos.getX(), pos.getY(), pos.getZ(),
                            state.getValue(LeavesBlock.DISTANCE)) ? 1 : 0;
                }
                if (bare > inTaiga.size() / 10 && bare < inTaiga.size() * 9 / 10) {
                    found = step;
                }
            }
            check(found >= 0, "on some day of the calendar's autumn the taiga's part is losing its leaves while plains are in full leaf");
            LeafClock fall = LeafClock.of(years, found);
            check(LeafClock.of(LeafYears.calendar(RULES, YEAR), found).calendarMoment().full(),
                    "by the calendar's year alone every tree is in full leaf on that day");
            LeafWalker.fixClock(fall);
            int swapped = walk(level, summer.keySet());
            int bare = 0;
            EnumSet<LeafStage> stagesInTaiga = EnumSet.noneOf(LeafStage.class);
            for (Map.Entry<BlockPos, BlockState> spot : summer.entrySet()) {
                BlockPos pos = spot.getKey();
                BlockState before = spot.getValue();
                Biome biome = level.getNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2).value();
                LeafMoment moment = fall.moment(biome);
                boolean wanted = SpotRule.bare(fall, true, before.getBlock(), moment, pos.getX(), pos.getY(), pos.getZ(),
                        before.getValue(LeavesBlock.DISTANCE));
                bare += wanted ? 1 : 0;
                BlockState now = level.getBlockState(pos);
                check((now.getBlock() instanceof BareLeavesBlock) == wanted, "the walker holds the spot as its place's own year wants it, at "
                        + pos + " in " + biomes.getKey(biome));
                LeafStage stage = look.stage(fall, level, now, pos.getX(), pos.getY(), pos.getZ());
                check(stage.bareBlock() == wanted, "and the leaf model draws it so, at " + pos);
                if (biome == taiga) {
                    stagesInTaiga.add(stage);
                } else {
                    check(stage == LeafStage.FULL && !wanted, "the part in plains is in full leaf, at " + pos);
                }
            }
            check(bare > 0 && swapped == bare, "the walker made exactly the spots bare that the taiga's year has done with: "
                    + swapped + " of " + bare);
            // A spot that has just gone over to the bare block shows its last few leaves (LeafStage.LAST), not none yet.
            check(stagesInTaiga.stream().anyMatch(LeafStage::bareBlock) && stagesInTaiga.stream().anyMatch(stage -> !stage.bareBlock()),
                    "the taiga's part shows spots on the bare block and spots still on the leaf block: " + stagesInTaiga);
        } finally {
            fillBiome(level, east, "minecraft:plains");
            tidy(tree);
        }
        helper.succeed();
    }

    /**
     * Somewhere it is winter all year (snowy plains), so the leaf calendar
     * as a whole is never all in full leaf, and the leaf model decides for
     * each chunk section whether it can skip the work ({@link LeafLook},
     * quiet sections). Over an oak in plains in the calendar's summer every
     * section is quiet, and every recipe, in the plain look and in the
     * default one, is the one without any leaf calendar, as in the summer
     * before 0.8.0. On every fifth step of the year the recipes are the
     * same as those worked out block by block, with quiet sections
     * switched off.
     *
     * <p>What quiet sections save is timed by the client self test
     * ({@code dev.DevSelfTest}), in a player's game: on a server every
     * look at a chunk from the server thread goes through the server's
     * own small memory of chunks, which a test of the leaf model would
     * time instead.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_quiet", timeoutTicks = 400)
    public static void quietSectionsGiveTheSameRecipes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafLook look = LeafLook.forThread();
        LeafYears years = LeafYears.forLevel(level, RULES, YEAR, null);
        check(!years.byCalendar(), "the server knows the years of the places");
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        LeafClock summer = LeafClock.of(years, LeafCalendarGameTests.stepOn(RULES, YEAR, Season.SUMMER, 7));
        check(!summer.allFull() && summer.moment(biomes.getOrThrow(Biomes.SNOWY_PLAINS)).bare(),
                "somewhere it is winter all year, so the leaf calendar as a whole is not all in full leaf");
        check(summer.moment(biomes.getOrThrow(Biomes.PLAINS)).full(), "plains are in full leaf in the calendar's summer");
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        try {
            List<BlockPos> spots = bySection(settle(tree).keySet());
            for (ShapeSettings shape : List.of(ShapeSettings.DEFAULT, ShapeSettings.DEFAULT.withWinterTwigs(WinterTwigs.MORE))) {
                // A new clock for the same step: the leaf model starts with empty memories.
                LeafClock clock = LeafClock.of(years, summer.step());
                long[] before = look.quietCounters();
                for (BlockPos spot : spots) {
                    BlockState state = level.getBlockState(spot);
                    check(look.recipe(shape, clock, level, level, spot, state) == look.recipe(shape, null, null, level, spot, state),
                            "in the summer of plains a leaf block is drawn as without a leaf calendar, at " + spot + ", " + shape);
                }
                long[] after = look.quietCounters();
                check(after[0] > before[0] && after[1] == before[1], "every section of the crown is quiet, " + shape + ": "
                        + (after[0] - before[0]) + " quiet, " + (after[1] - before[1]) + " not");
            }

            for (long step = 0; step < LeafCalendarGameTests.stepsPerYear(RULES, YEAR); step += 5) {
                // Every other step the spots go the other way round, so that the section asked about first
                // with a new clock is the one asked about last with the clock before.
                List<BlockPos> order = step / 5 % 2 == 0 ? spots : spots.reversed();
                int[] withQuiet = recipes(look, LeafClock.of(years, step), level, order);
                int[] blockByBlock = recipesBlockByBlock(look, LeafClock.of(years, step), level, order);
                for (int i = 0; i < order.size(); i++) {
                    check(withQuiet[i] == blockByBlock[i], "the recipe is the one worked out block by block, at " + order.get(i)
                            + ", step " + step);
                }
            }
        } finally {
            LeafLook.useQuietSections(true);
            tidy(tree);
        }
        helper.succeed();
    }

    /**
     * A chunk section is quiet only when it and each of the six sections
     * it shares a side with list no place that may show anything but full
     * leaf ({@link LeafLook}, quiet sections): a leaf block at the edge of
     * a section hides its faces by the leaves of its neighbors in the
     * next one. Over a section of plains in the calendar's summer, snowy
     * plains (bare all year) are laid over one whole neighbor section at a
     * time, on each of the six sides: the section is not quiet while they
     * are there, and quiet again once the plains are back. The same for a
     * cube of 4 blocks inside the section itself.
     *
     * <p>And what the leaf model found holds for one clock only: asked
     * twice with the same clock it judges a section once; asked next with
     * a clock of the calendar's winter, when plains are bare, it judges the
     * same section again and finds it not quiet, and the leaf block there
     * is drawn as worked out on its own.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_quiet_sides", timeoutTicks = 400)
    public static void aQuietSectionLooksAtItsSixNeighbours(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafLook look = LeafLook.forThread();
        LeafYears years = LeafYears.forLevel(level, RULES, YEAR, null);
        check(!years.byCalendar(), "the server knows the years of the places");
        long summer = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.SUMMER, 7);
        long winter = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 3);
        // The section above the one the test stands in, and a leaf block in its middle (asked about, not placed).
        SectionPos section = SectionPos.of(helper.absolutePos(new BlockPos(1, 1, 1))).offset(0, 1, 0);
        BlockPos spot = section.center();
        BlockState leaf = block("dynamictrees:oak_leaves").defaultBlockState();
        check(quietAt(look, years, summer, level, spot, leaf), "a section of plains in the calendar's summer is quiet");
        int[][] sides = {{-1, 0, 0}, {1, 0, 0}, {0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}};
        for (int[] side : sides) {
            SectionPos next = section.offset(side[0], side[1], side[2]);
            String box = next.minBlockX() + " " + next.minBlockY() + " " + next.minBlockZ() + " "
                    + next.maxBlockX() + " " + next.maxBlockY() + " " + next.maxBlockZ();
            String where = "the section on side " + Arrays.toString(side);
            fillBiome(level, box, "minecraft:snowy_plains");
            try {
                check(!quietAt(look, years, summer, level, spot, leaf), "with snowy plains in " + where + ", a section is not quiet");
            } finally {
                fillBiome(level, box, "minecraft:plains");
            }
            check(quietAt(look, years, summer, level, spot, leaf), "with the plains back in " + where + ", it is quiet again");
        }
        String cube = spot.getX() + " " + spot.getY() + " " + spot.getZ() + " " + (spot.getX() + 3) + " " + (spot.getY() + 3) + " "
                + (spot.getZ() + 3);
        fillBiome(level, cube, "minecraft:snowy_plains");
        try {
            check(!quietAt(look, years, summer, level, spot, leaf), "with a cube of snowy plains in it, a section is not quiet");
        } finally {
            fillBiome(level, cube, "minecraft:plains");
        }
        check(quietAt(look, years, summer, level, spot, leaf), "with the plains back in it, it is quiet again");

        // The memory of quiet: one judgement per section and clock, none carried over to the next clock.
        LeafClock summerClock = LeafClock.of(years, summer);
        LeafClock winterClock = LeafClock.of(years, winter);
        long[] before = look.quietCounters();
        look.recipe(ShapeSettings.DEFAULT, summerClock, level, level, spot, leaf);
        look.recipe(ShapeSettings.DEFAULT, summerClock, level, level, spot, leaf);
        long[] between = look.quietCounters();
        check(between[0] == before[0] + 1 && between[1] == before[1], "with one clock the section is judged once, quiet: "
                + (between[0] - before[0]) + " quiet, " + (between[1] - before[1]) + " not");
        int inWinter = look.recipe(ShapeSettings.DEFAULT, winterClock, level, level, spot, leaf);
        long[] after = look.quietCounters();
        check(after[0] == between[0] && after[1] == between[1] + 1, "with the next clock, of the calendar's winter, it is judged "
                + "again and is not quiet: " + (after[0] - between[0]) + " quiet, " + (after[1] - between[1]) + " not");
        LeafLook.useQuietSections(false);
        try {
            check(inWinter == look.recipe(ShapeSettings.DEFAULT, LeafClock.of(years, winter), level, level, spot, leaf),
                    "and the leaf block is drawn as worked out on its own");
        } finally {
            LeafLook.useQuietSections(true);
        }
        helper.succeed();
    }

    /**
     * Whether the leaf model finds the section of a spot quiet at a step of
     * the leaf calendar, asked with a new clock, so that it remembers
     * nothing; checks that it judged the section once.
     */
    private static boolean quietAt(LeafLook look, LeafYears years, long step, ServerLevel level, BlockPos spot, BlockState leaf) {
        long[] before = look.quietCounters();
        look.recipe(ShapeSettings.DEFAULT, LeafClock.of(years, step), level, level, spot, leaf);
        long[] after = look.quietCounters();
        check(after[0] + after[1] == before[0] + before[1] + 1, "the leaf model judged the section of " + spot + " once");
        return after[0] > before[0];
    }

    /** Spots in the order the game's chunk builder takes them: section by section, then by position. */
    private static List<BlockPos> bySection(Collection<BlockPos> spots) {
        List<BlockPos> sorted = new ArrayList<>(spots);
        sorted.sort(Comparator.comparingLong((BlockPos pos) -> SectionPos.asLong(pos)).thenComparingLong(BlockPos::asLong));
        return sorted;
    }

    /** The recipes of some spots with quiet sections switched off: every leaf block worked out on its own. */
    private static int[] recipesBlockByBlock(LeafLook look, LeafClock clock, ServerLevel level, List<BlockPos> spots) {
        LeafLook.useQuietSections(false);
        try {
            return recipes(look, clock, level, spots);
        } finally {
            LeafLook.useQuietSections(true);
        }
    }

    /** Lays a biome over a box of the world, by the game's own command. */
    static void fillBiome(ServerLevel level, String box, String biome) {
        MinecraftServer server = level.getServer();
        boolean[] succeeded = {false};
        server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withLevel(level).withSuppressedOutput().withCallback((success, value) -> succeeded[0] = success),
                "fillbiome " + box + " " + biome);
        check(succeeded[0], "the game lays " + biome + " over " + box);
    }

    // ------------------------------------------------------------------
    // The players' games
    // ------------------------------------------------------------------

    /**
     * Every new distance from its branch that Dynamic Trees works out for a
     * leaf block of a kind that goes bare reaches the players who see it
     * (since 0.8.1). The players' games draw a leaf spot's stage in autumn
     * and spring by that distance, the same way the walker on the server
     * swaps its blocks by it. Dynamic Trees writes the new distance without
     * telling the players, and Dynamic Leaves' patch into Dynamic Trees
     * ({@code mixin.DynamicLeavesBlockMixin}) passes it on.
     *
     * <p>Seen here through the patch's count of changes passed on
     * ({@link LeafDistanceSync#passedOn}): the count goes up when an oak
     * leaf block gets a new distance. It stays the same when the distance
     * does not change, while the world is being generated, and for a bare
     * block, which tells the players itself (the same answer as for a kind
     * without a bare block: neither has a bare block of its own). A count
     * that stays put for the oak means that the patch is not in place:
     * Dynamic Trees changed, and the log says so when the game starts.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_rules")
    public static void playersHearOfNewLeafDistances(GameTestHelper helper) {
        Tree tree = Tree.plant(helper, "dynamictrees:oak", Tree.storedCode("dynamictrees:oak", 0));
        try {
            ServerLevel level = tree.level;
            Map.Entry<BlockPos, BlockState> leaf = null;
            for (Map.Entry<BlockPos, BlockState> spot : settle(tree).entrySet()) {
                if (!(spot.getValue().getBlock() instanceof BareLeavesBlock)) {
                    leaf = spot;
                    break;
                }
            }
            check(leaf != null, "the oak has a leaf block");
            BlockPos pos = leaf.getKey();
            BlockState right = leaf.getValue();
            DynamicLeavesBlock oakLeaves = (DynamicLeavesBlock) right.getBlock();
            BareLeavesBlock bare = Twins.bareOf(oakLeaves);
            check(bare != null, "oak leaves have a bare block");
            int distance = right.getValue(LeavesBlock.DISTANCE);
            BlockState off = right.setValue(LeavesBlock.DISTANCE, distance == 1 ? 2 : distance - 1);

            // An old distance is put in without telling anyone or anything, the way a
            // player's game could hold one; Dynamic Trees then works out the right one.
            level.setBlock(pos, off, Block.UPDATE_KNOWN_SHAPE);
            long before = LeafDistanceSync.passedOn();
            int worked = oakLeaves.updateHydro(level, pos, off, false);
            check(worked == distance, "Dynamic Trees works out the distance again: " + worked + " (it was " + distance + ")");
            check(level.getBlockState(pos).getValue(LeavesBlock.DISTANCE) == distance, "and writes it");
            check(LeafDistanceSync.passedOn() > before, "the new distance is passed on to the players");

            // Nothing new: Dynamic Trees writes nothing, and there is nothing to pass on.
            long settled = LeafDistanceSync.passedOn();
            oakLeaves.updateHydro(level, pos, level.getBlockState(pos), false);
            check(LeafDistanceSync.passedOn() == settled, "a distance that did not change is not passed on");

            // While the world is being generated nobody sees the land.
            level.setBlock(pos, off, Block.UPDATE_KNOWN_SHAPE);
            oakLeaves.updateHydro(level, pos, off, true);
            check(level.getBlockState(pos).getValue(LeavesBlock.DISTANCE) == distance, "while the world is generated Dynamic Trees writes the distance too");
            check(LeafDistanceSync.passedOn() == settled, "but it is not passed on");

            // A bare block tells the players about its new distance itself, so the patch leaves it alone.
            BlockState offBare = Twins.swap(off, bare);
            level.setBlock(pos, offBare, Block.UPDATE_KNOWN_SHAPE);
            bare.updateHydro(level, pos, offBare, false);
            check(level.getBlockState(pos).getValue(LeavesBlock.DISTANCE) == distance, "a bare block gets its new distance");
            check(LeafDistanceSync.passedOn() == settled, "and the patch does not pass it on a second time");
            level.setBlock(pos, right, Block.UPDATE_KNOWN_SHAPE);
        } finally {
            tidy(tree);
        }
        helper.succeed();
    }

    /**
     * A new distance from Dynamic Trees reaches the walker too, not only the
     * players (since 0.8.1): if a leaf block's new distance asks for its
     * bare block, the walker swaps it in the next tick, and the server
     * agrees at once with what the players' games draw. Before, the server
     * kept the leaf block until the next step of the leaf calendar.
     *
     * <p>Here, at a step of autumn: a leaf block of an oak that holds a
     * distance at which it is still a leaf block. Dynamic Trees works out its
     * right distance, at which the spot is bare at this step, and writes it.
     * One tick later it is a bare block. The spot is picked with no bare
     * block next to it: a bare block next to it would notice the leaf block
     * on its own ({@code BareLeavesBlock.updateShape}), with or without this
     * fix.</p>
     *
     * <p>In a batch of its own: it fixes the walker's date, and waits for the
     * walker to get through the round the new date starts.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_bare_distance", timeoutTicks = 900)
    public static void theWalkerHearsOfNewLeafDistances(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafWalker walker = LeafWalker.of(level);
        LeafWalker.fixClock(clockOn(Season.SUMMER, 3));
        Tree tree = Tree.plant(helper, "dynamictrees:oak", DynamicLeavesGameTests.BIG_OAK);
        BlockPos spot;
        BlockState right;
        BlockState off;
        try {
            Map<BlockPos, BlockState> summer = settle(tree);
            check(bareCount(summer.values()) == 0, "in summer the oak holds no bare block");
            long[] found = stepWithALoneTurningSpot(level, summer);
            check(found != null, "in autumn a leaf spot of the oak turns at one of two distances next to each other "
                    + "while no spot next to it is bare");
            spot = BlockPos.of(found[1]);
            right = summer.get(spot);
            off = right.setValue(LeavesBlock.DISTANCE, (int) found[2]);
            LeafWalker.fixClock(LeafClock.of(RULES, YEAR, found[0]));
            walk(level, summer.keySet());
        } catch (RuntimeException | Error failed) {
            tidy(tree);
            throw failed;
        }
        // The new date starts a round over every chunk in reach. Its end is
        // waited for, so that afterwards nothing but the new distance can
        // bring the walker to the spot.
        whenIdle(helper, tree, walker, 600, () -> {
            DynamicLeavesBlock oakLeaves = (DynamicLeavesBlock) right.getBlock();
            BareLeavesBlock bare = Twins.bareOf(oakLeaves);
            check(level.getBlockState(spot).getBlock() == bare, "at this step the spot is bare at its own distance");
            for (Direction side : DIRECTIONS) {
                check(!(level.getBlockState(spot.relative(side)).getBlock() instanceof BareLeavesBlock),
                        "no spot next to it is bare (" + side + ")");
            }
            // The old distance is put in without telling anyone, as a leaf block, the block
            // it asks for at this step; then Dynamic Trees works out the right one.
            level.setBlock(spot, off, Block.UPDATE_KNOWN_SHAPE);
            check(LeafWalker.fit(level, spot, off) == off, "at the old distance the leaf block is the right block at this step");
            int worked = oakLeaves.updateHydro(level, spot, off, false);
            check(worked == right.getValue(LeavesBlock.DISTANCE), "Dynamic Trees works out the distance again: " + worked);
            BlockState written = level.getBlockState(spot);
            check(written.getBlock() == oakLeaves && written.getValue(LeavesBlock.DISTANCE) == worked,
                    "and writes it into the leaf block: " + written);
            check(LeafWalker.fit(level, spot, written) != written, "at the new distance the spot asks for its bare block");
            later(helper, 3, tree, () -> {
                BlockState now = level.getBlockState(spot);
                check(now.getBlock() == bare && now.getValue(LeavesBlock.DISTANCE) == worked,
                        "a few ticks later the walker has swapped in the bare block: " + now);
                tidy(tree);
                helper.succeed();
            });
        });
    }

    /**
     * Looks through autumn for a step at which a leaf spot of a crown at
     * rest is bare at its own distance and holds its leaf at a distance
     * one more or one less, while every leaf spot next to it holds its
     * leaf: for {@link #theWalkerHearsOfNewLeafDistances}. Asks the walker
     * itself ({@link LeafWalker#fit}), with the date fixed at each step in
     * turn, so the answer is the one the walker gives.
     *
     * @return the step, the spot ({@link BlockPos#asLong}) and the other
     *         distance; or null if there is none
     */
    @Nullable
    private static long[] stepWithALoneTurningSpot(ServerLevel level, Map<BlockPos, BlockState> crown) {
        long from = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.AUTUMN, 0);
        long to = LeafCalendarGameTests.stepOn(RULES, YEAR, Season.WINTER, 1);
        for (long step = from; step <= to; step++) {
            LeafWalker.fixClock(LeafClock.of(RULES, YEAR, step));
            spots:
            for (Map.Entry<BlockPos, BlockState> entry : crown.entrySet()) {
                BlockPos spot = entry.getKey();
                BlockState state = entry.getValue();
                if (LeafWalker.fit(level, spot, state) == state) {
                    continue;
                }
                for (Direction side : DIRECTIONS) {
                    BlockState next = crown.get(spot.relative(side));
                    if (next != null && LeafWalker.fit(level, spot.relative(side), next) != next) {
                        continue spots;
                    }
                }
                int distance = state.getValue(LeavesBlock.DISTANCE);
                for (int other : new int[] {distance + 1, distance - 1}) {
                    if (other >= 1 && other <= 7) {
                        BlockState moved = state.setValue(LeavesBlock.DISTANCE, other);
                        if (LeafWalker.fit(level, spot, moved) == moved) {
                            return new long[] {step, spot.asLong(), other};
                        }
                    }
                }
            }
        }
        return null;
    }
}
