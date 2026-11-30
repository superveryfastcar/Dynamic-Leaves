package io.github.superveryfastcar.dynamicleaves.shape;

import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafMoment;
import io.github.superveryfastcar.dynamicleaves.season.LeafSchedule;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Works out how the leaf block at a position looks at one moment of the
 * leaf calendar: the stage it is at, and the pieces it is drawn from.
 *
 * <p>This is the one place where the calendar ({@link LeafClock}), the
 * biome's own year and the shape rules ({@link ShapeRules}) come together.
 * The leaf model asks it for every leaf block of every chunk it builds;
 * the tests ask it for single blocks.</p>
 *
 * <h2>One per thread</h2>
 * A worker keeps a position holder and small memories, so that a question
 * makes no garbage and nothing is worked out twice that need not be:
 * <ul>
 *   <li>where the places stand in their years, so that a biome is looked
 *       up only once per small cube of blocks;</li>
 *   <li>the stage of each leaf block of the chunk section being drawn. A
 *       leaf block's look depends on how many leaves its six neighbors
 *       have, so while a section is built every leaf block is asked about
 *       up to seven times: once for itself and once by each neighbor. Its
 *       stage is worked out the first time and then remembered;</li>
 *   <li>the delay of the trees of each column of that section
 *       ({@link LeafClock#shift}), the costly part of a stage, which is the
 *       same for every block of the column.</li>
 * </ul>
 * What is remembered holds for one clock and one world; a new step of the
 * calendar or another world empties the memories. That is why each thread
 * has its own ({@link #forThread}); a worker must not be shared between
 * threads.
 *
 * <h2>Each place its own year</h2>
 * Every biome goes by its own leaf year ({@link LeafClock#moment}): a
 * taiga is bare while plains are still losing their leaves. Trees only
 * shed where Seasons says the biome has a winter
 * ({@link SeasonsApi#hasWinter}). The biome is read the way the game
 * stores it, in cubes of 4 by 4 by 4 blocks, not the way it blends biomes
 * for colors. A server and a player's game hold the same stored biomes, so
 * they agree on every block.
 */
public final class LeafLook implements Surround.LeafCover {

    private static final ThreadLocal<LeafLook> PER_THREAD = ThreadLocal.withInitial(LeafLook::new);

    /** How many places the memory of moments holds: one per 4-block cube of a chunk section. */
    private static final int MEMORY = 64;

    /** For looking at the neighbors. */
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    /**
     * The memory of moments: which 4-block cube each slot is about,
     * whether the slot holds an answer, and the answer (where the cube's
     * place stands in its year, or null where there is no winter).
     */
    private final long[] cubes = new long[MEMORY];
    private final boolean[] known = new boolean[MEMORY];
    private final LeafMoment[] moments = new LeafMoment[MEMORY];

    /** How many leaf spots the memory of stages holds: one per block of a chunk section. */
    private static final int SPOTS = 4096;

    /**
     * The memory of stages: which position and which block state each slot
     * is about, and the stage worked out for them (no state: the slot is
     * empty). Each block of a chunk section has a slot of its own, so
     * within one section nothing pushes anything out. Only blocks of the
     * section being drawn are kept: a neighbor just outside it is asked
     * about once in this section and would only push out a block of it.
     */
    private final long[] spotPositions = new long[SPOTS];
    private final BlockState[] spotStates = new BlockState[SPOTS];
    private final LeafStage[] spotStages = new LeafStage[SPOTS];

    /** How many columns the memory of delays holds: one per column of a chunk section. */
    private static final int COLUMNS = 256;

    /** The memory of delays: which column each slot is about, whether it holds an answer, and the delay ({@link LeafClock#shift}). */
    private final long[] columns = new long[COLUMNS];
    private final boolean[] columnKnown = new boolean[COLUMNS];
    private final long[] columnShifts = new long[COLUMNS];

    /** The chunk section of the block being drawn, in sections: the memories of stages and delays keep only its blocks. */
    private int sectionX;
    private int sectionY;
    private int sectionZ;

    /** What the memories were filled from. They are emptied when either changes. */
    private WeakReference<LevelReader> rememberedBiomes = new WeakReference<>(null);
    @Nullable
    private LeafClock rememberedClock;

    /** The question being answered, for {@link #leaves}. Only set while {@link #recipe} runs. */
    @Nullable
    private LeafClock clock;
    @Nullable
    private LevelReader biomes;

    private LeafLook() {
    }

    /** The worker of the thread that asks. */
    public static LeafLook forThread() {
        return PER_THREAD.get();
    }

    /**
     * The stage of the leaf calendar a leaf block is at.
     *
     * @param clock  the leaf calendar at this moment, or null if there is
     *               none (then every leaf block is in full leaf)
     * @param biomes where to read biomes from, or null if nowhere (then
     *               no place has a winter)
     * @param state  the leaf block
     * @param x      its position
     * @param y      its position
     * @param z      its position
     */
    public LeafStage stage(@Nullable LeafClock clock, @Nullable LevelReader biomes, BlockState state, int x, int y, int z) {
        if (clock == null || biomes == null || clock.allFull()) {
            return LeafStage.FULL;
        }
        begin(clock, biomes);
        inSection(x, y, z);
        LeafStage stage = stageOf(state, x, y, z);
        end();
        return stage;
    }

    /**
     * The recipe the leaf block at a position is drawn by.
     *
     * @param settings the player's shape settings
     * @param clock    the leaf calendar at this moment, or null if there
     *                 is none (then every leaf block is in full leaf)
     * @param biomes   where to read biomes from, or null if nowhere (then
     *                 no place has a winter)
     * @param blocks   the blocks around (a chunk being built, or a world)
     * @param pos      the leaf block's position
     * @param state    the leaf block
     * @return the recipe ({@link Recipe}), or {@link Recipe#NONE} for a
     *         block that is drawn by the model it had before: one in full
     *         leaf while the shape is {@link LeafShape#PLAIN}
     */
    public int recipe(ShapeSettings settings, @Nullable LeafClock clock, @Nullable LevelReader biomes,
                      BlockGetter blocks, BlockPos pos, BlockState state) {
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        // Outside the months in which leaves fall, lie on the ground or come back, nothing below costs anything.
        boolean seasonal = clock != null && biomes != null && !clock.allFull() && clock.hasKinds();
        LeafStage stage = LeafStage.FULL;
        if (seasonal) {
            begin(clock, biomes);
            inSection(x, y, z);
            stage = stageOf(state, x, y, z);
        }
        boolean plain = settings.shape() == LeafShape.PLAIN;
        if (plain && stage == LeafStage.FULL) {
            end();
            return Recipe.NONE;
        }
        // In the plain look leaf blocks never hide each other's faces. In the
        // others a neighbor hides a face only while it has most of its leaves.
        Surround.LeafCover cover = plain ? Surround.NO_LEAF_COVERS : seasonal ? this : null;
        int surround = Surround.read(blocks, pos, state, cursor, cover);
        end();
        boolean twigSpot = ShapeRules.twigSpot(settings, surround, Surround.depth(state));
        return ShapeRules.recipe(settings, surround, ShapeRules.variant(x, y, z), stage, twigSpot);
    }

    /**
     * How much of a neighboring leaf block is there at the moment in
     * question. It hides what lies behind it unless it is of a kind that
     * sheds, stands where its place's year has it lose most of its
     * leaves; and it has nothing to speak of from its last leaves of
     * autumn to its first of spring.
     */
    @Override
    public int leaves(BlockState state, int x, int y, int z) {
        LeafStage stage = stageOf(state, x, y, z);
        return stage.covers() ? Surround.COVERS : stage.bareBlock() ? Surround.NOTHING : Surround.LEAVES;
    }

    /**
     * The stage of a leaf block, between {@link #begin} and {@link #end}:
     * from the memory of stages if the block was asked about before, at
     * this moment and as this very block state, else worked out.
     */
    private LeafStage stageOf(BlockState state, int x, int y, int z) {
        boolean kept = x >> 4 == sectionX && y >> 4 == sectionY && z >> 4 == sectionZ;
        int slot = (x & 15) | (z & 15) << 4 | (y & 15) << 8;
        long pos = BlockPos.asLong(x, y, z);
        // Block states are made once and shared, so the same state is the same object.
        if (kept && spotStates[slot] == state && spotPositions[slot] == pos) {
            return spotStages[slot];
        }
        LeafStage stage = workOut(state, x, y, z);
        if (kept) {
            spotPositions[slot] = pos;
            spotStates[slot] = state;
            spotStages[slot] = stage;
        }
        return stage;
    }

    /** Works out the stage of a leaf block, between {@link #begin} and {@link #end}. */
    private LeafStage workOut(BlockState state, int x, int y, int z) {
        LeafSchedule schedule = clock.schedule(state.getBlock());
        if (schedule == null) {
            return LeafStage.FULL;
        }
        LeafMoment moment = momentAt(x, y, z);
        if (moment == null || moment.full()) {
            return LeafStage.FULL;
        }
        // The delay of the column only counts in the two windows; elsewhere the stage does not read it.
        long shift = moment.changing() ? shiftAt(x, z) : 0;
        return clock.stage(moment, schedule, shift, x, y, z, Surround.depth(state));
    }

    /**
     * The delay of the trees of a column ({@link LeafClock#shift}), from
     * the memory of delays for a column of the section being drawn.
     */
    private long shiftAt(int x, int z) {
        if (x >> 4 != sectionX || z >> 4 != sectionZ) {
            return clock.shift(x, z);
        }
        int slot = (x & 15) | (z & 15) << 4;
        long column = (long) x << 32 | (z & 0xFFFF_FFFFL);
        if (columnKnown[slot] && columns[slot] == column) {
            return columnShifts[slot];
        }
        long shift = clock.shift(x, z);
        columns[slot] = column;
        columnKnown[slot] = true;
        columnShifts[slot] = shift;
        return shift;
    }

    /** Notes the chunk section of the block being drawn: the memories keep the blocks and columns of this section. */
    private void inSection(int x, int y, int z) {
        sectionX = x >> 4;
        sectionY = y >> 4;
        sectionZ = z >> 4;
    }

    /** Takes up a question, and empties the memories if it is about another world or another moment. */
    private void begin(LeafClock clock, LevelReader biomes) {
        this.clock = clock;
        this.biomes = biomes;
        // Compared by identity: a new moment is a new clock object. Emptying
        // the memories at every step of the calendar also keeps them from
        // going stale when a server changes which biomes have a winter.
        if (rememberedClock != clock || rememberedBiomes.get() != biomes) {
            Arrays.fill(known, false);
            Arrays.fill(moments, null);
            Arrays.fill(spotStates, null);
            Arrays.fill(spotStages, null);
            Arrays.fill(columnKnown, false);
            rememberedClock = clock;
            rememberedBiomes = new WeakReference<>(biomes);
        }
    }

    /** Lets go of the world, so that a thread that rests does not keep a world alive that the player has left. */
    private void end() {
        this.biomes = null;
    }

    /**
     * Where the place of a block stands in its year, between
     * {@link #begin} and {@link #end}: the moment of its biome, or null
     * where there is no winter.
     */
    @Nullable
    private LeafMoment momentAt(int x, int y, int z) {
        int cubeX = x >> 2;
        int cubeY = y >> 2;
        int cubeZ = z >> 2;
        int slot = (cubeX & 3) | (cubeY & 3) << 2 | (cubeZ & 3) << 4;
        long cube = BlockPos.asLong(cubeX, cubeY, cubeZ);
        if (known[slot] && cubes[slot] == cube) {
            return moments[slot];
        }
        LeafMoment moment = clock.moment(biomes.getNoiseBiome(cubeX, cubeY, cubeZ).value());
        cubes[slot] = cube;
        known[slot] = true;
        moments[slot] = moment;
        return moment;
    }
}
