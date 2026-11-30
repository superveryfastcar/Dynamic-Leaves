package io.github.superveryfastcar.dynamicleaves.world;

import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafMoment;
import io.github.superveryfastcar.dynamicleaves.season.LeafSchedule;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import javax.annotation.Nullable;
import net.minecraft.world.level.block.Block;

/**
 * The rule that says which of its two blocks a leaf spot holds at a
 * moment: the leaf block or the bare block.
 *
 * <p>A spot holds the bare block exactly when all of this is true:</p>
 * <ul>
 *   <li>bare branches are switched on ({@link WalkSettings#enabled});</li>
 *   <li>its kind of leaves sheds (it is listed in the leaf calendar);</li>
 *   <li>it stands where there is a winter;</li>
 *   <li>the leaf calendar puts it at a stage with few leaves or none
 *       ({@link LeafStage#bareBlock()}), by its place's own year.</li>
 * </ul>
 * In every other case it holds the leaf block.
 *
 * <p>The answer depends on nothing but the date, the places' years, the
 * kind, the place and the spot's supply number. Nothing is remembered:
 * whoever asks at the same moment gets the same answer, and a spot that
 * was missed is put right the next time someone looks.</p>
 */
public final class SpotRule {

    private SpotRule() {
    }

    /**
     * Whether a leaf spot holds the bare block.
     *
     * @param clock      the leaf calendar at this moment, or null if there
     *                   is none
     * @param enabled    whether bare branches are switched on
     * @param block      the block at the spot: a leaf block or a bare block
     * @param moment     where the spot's place stands in its year
     *                   ({@link LeafClock#moment} of its biome), or null
     *                   where there is no winter
     * @param x          the spot's position
     * @param y          the spot's position
     * @param z          the spot's position
     * @param depth      the spot's supply number (the {@code distance} of
     *                   its block state)
     */
    public static boolean bare(@Nullable LeafClock clock, boolean enabled, Block block, @Nullable LeafMoment moment,
                               int x, int y, int z, int depth) {
        LeafSchedule schedule = schedule(clock, enabled, block, moment);
        return schedule != null && (moment.bare() || clock.stage(moment, schedule, x, y, z, depth).bareBlock());
    }

    /**
     * Whether a leaf spot holds the bare block, with the delay of its
     * column worked out already ({@link LeafClock#shift}): the same answer
     * as {@link #bare(LeafClock, boolean, Block, LeafMoment, int, int, int, int)},
     * for the walker, which asks about every leaf of a column in turn.
     *
     * @param shift {@link LeafClock#shift} of the spot's column; only read
     *              while the place is in one of its two windows
     *              ({@link LeafMoment#changing}), so 0 will do outside them
     */
    public static boolean bare(@Nullable LeafClock clock, boolean enabled, Block block, @Nullable LeafMoment moment,
                               long shift, int x, int y, int z, int depth) {
        LeafSchedule schedule = schedule(clock, enabled, block, moment);
        return schedule != null && (moment.bare() || clock.stage(moment, schedule, shift, x, y, z, depth).bareBlock());
    }

    /**
     * The schedule of a spot's kind, or null if the spot holds its leaf
     * block whatever its stage: bare branches are off, there is no
     * calendar, its place has no winter or is in full leaf, or its kind
     * does not shed.
     */
    @Nullable
    private static LeafSchedule schedule(@Nullable LeafClock clock, boolean enabled, Block block, @Nullable LeafMoment moment) {
        if (!enabled || clock == null || moment == null || moment.full()) {
            return null;
        }
        return clock.schedule(block);
    }
}
