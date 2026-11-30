package io.github.superveryfastcar.dynamicleaves.season;

import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.dynamicleaves.block.Twins;
import io.github.superveryfastcar.dynamicleaves.util.PosHash;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The leaf calendar at one moment: answers which {@link LeafStage} a leaf
 * spot shows.
 *
 * <h2>The rule</h2>
 * <ul>
 *   <li><b>The place.</b> Every biome has its own leaf year, made from its
 *       own seasons ({@link LeafYear}, {@link LeafYears}): its leaves fall
 *       in a window at the end of its local autumn, it is bare through its
 *       local winter, and the leaves come back in a window at the start of
 *       its local spring. At a step each biome stands somewhere in its own
 *       year ({@link #moment}): in full leaf, bare, or some way into one of
 *       the two windows. Biomes without a winter keep their leaves.</li>
 *   <li><b>The tree.</b> Inside a window each tree takes its own stretch
 *       ({@link SeasonSettings#treeDays}). It starts later by the day its
 *       kind starts on ({@link LeafSchedule#startDay}) plus a delay that
 *       depends on where it stands ({@link SeasonSettings#shiftDays}, from
 *       a smooth pattern over the map). A stretch that would run past the
 *       window is cut short, so every tree is done when the window ends.</li>
 *   <li><b>The spot.</b> Inside the tree's stretch each leaf spot has its
 *       turn, by how deep it sits in the crown and a little scatter
 *       ({@link SeasonSettings#depthWeight}), and takes a share of the
 *       stretch for its own change ({@link SeasonSettings#spotShare}). In
 *       autumn it goes FULL, THIN, THINNER, LAST, BARE, the far edge of the
 *       crown first. In spring the tree first shows buds on all its spots
 *       ({@link SeasonSettings#budDays}); then each spot goes BUDS, FIRST,
 *       HALF, FULL, those at the twigs first.</li>
 * </ul>
 *
 * <h2>Time</h2>
 * The leaves move on in steps, a few per day
 * ({@link SeasonSettings#stepsPerDay}). A clock stands for one step of the
 * year; within a step nothing changes. Inside the rule, time is counted in
 * 256ths of a step, so that delays of a part of a step still put trees in
 * an order.
 *
 * <h2>The same everywhere</h2>
 * The rule is whole-number arithmetic on the settings, the season lengths,
 * the places' years, the step and the position. A server and every
 * player's game get the same answer, and so does any thread. A clock
 * never changes once made; a new step means a new clock. Where each biome
 * stands is worked out once, when the clock is made.
 */
public final class LeafClock {

    /** The parts a step is cut into for the arithmetic. */
    public static final int UNIT = 256;

    /** The scale of shares inside the rule: 1024 stands for "all of it". */
    private static final int WHOLE = 1024;

    /** Keeps the delay per place and the scatter per spot apart from other fixed numbers made from a position. */
    private static final long SHIFT_SALT = 0x4C65_6166_5368_6966L;
    private static final long SPOT_SALT = 0x4C65_6166_5370_6F74L;

    private final LeafYears years;
    private final SeasonSettings settings;
    private final CalendarRules rules;
    private final long step;

    /** Units since the first moment of the calendar's spring. */
    private final long sinceSpring;

    /** Where each leaf year of {@link #years} stands at this step, in the order of {@link LeafYears#all}. */
    private final LeafMoment[] moments;

    /** Where every biome with a winter stands, or null if they all go by the calendar's year. Never changed. */
    @Nullable
    private final Map<Biome, LeafMoment> byBiome;

    /** Whether every place is in full leaf, whether every place with a winter is bare, whether leaves fall anywhere. */
    private final boolean allFull;
    private final boolean allBare;
    private final boolean falling;

    /** A day, a tree's stretch, the buds' part of it and the longest delay, in units. */
    private final long dayUnits;
    private final long treeSpan;
    private final long budSpan;
    private final long shiftSpan;

    /** {@link SeasonSettings#spotShare} and {@link SeasonSettings#depthWeight} on the scale of {@link #WHOLE}. */
    private final int spotShare;
    private final int depthWeight;

    /** The leaf blocks that shed, their bare blocks, and the schedule of each, side by side. Few, so a plain search is fastest. */
    private final Block[] kindBlocks;
    private final LeafSchedule[] kindSchedules;

    private LeafClock(LeafYears years, long step) {
        this.years = years;
        this.settings = years.settings();
        this.rules = years.rules();
        this.step = step;
        int stepsPerDay = settings.stepsPerDay();
        this.dayUnits = (long) stepsPerDay * UNIT;
        this.treeSpan = units(settings.treeDays());
        this.budSpan = units(settings.budDays());
        this.shiftSpan = units(settings.shiftDays());
        this.spotShare = Math.max(1, (int) Math.round(settings.spotShare() * WHOLE));
        this.depthWeight = (int) Math.round(settings.depthWeight() * WHOLE);

        // Where the step lies, counted from the first day of spring.
        long yearSteps = (long) rules.yearLength() * stepsPerDay;
        long springStart = (long) (rules.firstDayOfYear(Season.SPRING) - 1) * stepsPerDay;
        this.sinceSpring = Math.floorMod(step - springStart, yearSteps) * UNIT;

        // Where every leaf year stands now; the biomes share these.
        List<LeafYear> all = years.all();
        this.moments = new LeafMoment[all.size()];
        Map<LeafYear, LeafMoment> byYear = new IdentityHashMap<>();
        for (int i = 0; i < moments.length; i++) {
            moments[i] = all.get(i).momentAt(sinceSpring);
            byYear.put(all.get(i), moments[i]);
        }
        Map<Biome, LeafYear> yearOfBiome = years.byBiome();
        boolean full = true;
        boolean bare = true;
        boolean fall = false;
        if (yearOfBiome == null) {
            this.byBiome = null;
            LeafMoment calendar = moments[0];
            full = calendar.full();
            bare = calendar.bare();
            fall = calendar.falling();
        } else {
            Map<Biome, LeafMoment> map = new IdentityHashMap<>(yearOfBiome.size() * 2);
            for (Map.Entry<Biome, LeafYear> entry : yearOfBiome.entrySet()) {
                LeafMoment moment = byYear.get(entry.getValue());
                map.put(entry.getKey(), moment);
                full &= moment.full();
                bare &= moment.bare();
                fall |= moment.falling();
            }
            this.byBiome = map;
            // Without any biome that has a winter, nothing is ever bare.
            bare &= !map.isEmpty();
        }
        this.allFull = full;
        this.allBare = bare;
        this.falling = fall;

        // The leaf blocks named in the settings that the game knows, each
        // followed by its bare block if it has one: a spot keeps its
        // schedule whichever of the two blocks stands there.
        int count = 0;
        Block[] blocks = new Block[settings.kinds().size() * 2];
        LeafSchedule[] schedules = new LeafSchedule[blocks.length];
        for (Map.Entry<ResourceLocation, LeafSchedule> kind : settings.kinds().entrySet()) {
            Block block = BuiltInRegistries.BLOCK.get(kind.getKey());
            if (block != Blocks.AIR) {
                blocks[count] = block;
                schedules[count] = kind.getValue();
                count++;
                Block bareBlock = Twins.bareOf(block);
                if (bareBlock != null) {
                    blocks[count] = bareBlock;
                    schedules[count] = kind.getValue();
                    count++;
                }
            }
        }
        this.kindBlocks = Arrays.copyOf(blocks, count);
        this.kindSchedules = Arrays.copyOf(schedules, count);
    }

    /**
     * The clock for one step of the year, by the places' own leaf years.
     *
     * @param years the leaf years of the side
     * @param step  the step of the year, from {@link #stepOf}; any whole
     *              number, the year wraps around
     */
    public static LeafClock of(LeafYears years, long step) {
        return new LeafClock(years, step);
    }

    /**
     * The clock for one step of the year by the calendar alone: every
     * place with a winter goes by the calendar's year
     * ({@link LeafYears#calendar}). For tests, and the rule of Dynamic
     * Leaves before 0.8.0.
     *
     * @param settings the rules of the leaf calendar
     * @param rules    the Calendar mod's season lengths
     * @param step     the step of the year, from {@link #stepOf}; any whole
     *                 number, the year wraps around
     */
    public static LeafClock of(SeasonSettings settings, CalendarRules rules, long step) {
        return new LeafClock(LeafYears.calendar(settings, rules), step);
    }

    /**
     * Which step of the year a moment lies in.
     *
     * @param settings  the rules of the leaf calendar
     * @param dayOfYear the day of the year, 1 for the first
     * @param tickOfDay the tick of the day counted from midnight, 0 to 23999
     * @return the step, 0 for the first of the year
     */
    public static long stepOf(SeasonSettings settings, int dayOfYear, int tickOfDay) {
        int stepsPerDay = settings.stepsPerDay();
        int stepOfDay = Math.min(stepsPerDay - 1, Math.max(0, tickOfDay) * stepsPerDay / CalendarRules.TICKS_PER_DAY);
        return (long) (dayOfYear - 1) * stepsPerDay + stepOfDay;
    }

    /** The leaf years this clock reads. */
    public LeafYears years() {
        return years;
    }

    /** The rules this clock was made from. */
    public SeasonSettings settings() {
        return settings;
    }

    /** The season lengths this clock was made from. */
    public CalendarRules rules() {
        return rules;
    }

    /** The step of the year this clock stands for. */
    public long step() {
        return step;
    }

    /**
     * Where a biome stands in its leaf year at this step.
     *
     * @param biome a biome of the side the leaf years were made for
     * @return its moment, or null if it has no winter (its trees keep their leaves)
     */
    @Nullable
    public LeafMoment moment(Biome biome) {
        if (byBiome == null) {
            return SeasonsApi.hasWinter(biome) ? moments[0] : null;
        }
        return byBiome.get(biome);
    }

    /** Where a place whose seasons are the calendar's stands at this step. */
    public LeafMoment calendarMoment() {
        return moments[0];
    }

    /**
     * Whether every leaf spot everywhere is in full leaf at this step: the
     * summer of every place, or shedding is switched off.
     */
    public boolean allFull() {
        return allFull;
    }

    /**
     * Whether leaves are falling somewhere at this step: some place is in
     * the window at the end of its autumn. Spots of a tree whose turn has
     * not come are still in full leaf, and those that are done are bare;
     * this says only that somewhere leaves are coming down.
     */
    public boolean falling() {
        return falling;
    }

    /** Whether every leaf spot of a tree that sheds is bare at this step, in every place with a winter. */
    public boolean allBare() {
        return allBare;
    }

    /**
     * Whether a step from this clock to another can change what any leaf
     * spot shows. False only when every place lies in the same quiet part
     * of its year (in full leaf, or bare) at both, under the same rules
     * and the same leaf years.
     */
    public boolean looksDifferentFrom(@Nullable LeafClock other) {
        if (other == null) {
            return !allFull;
        }
        if (!years.sameAs(other.years)) {
            return true;
        }
        for (int i = 0; i < moments.length; i++) {
            LeafMoment mine = moments[i];
            LeafMoment theirs = other.moments[i];
            if (mine.phase() != theirs.phase() || mine.changing() && step != other.step) {
                return true;
            }
        }
        return false;
    }

    /**
     * The schedule of a leaf block or of its bare block, or null if the
     * kind does not shed.
     *
     * @param block any block
     */
    @Nullable
    public LeafSchedule schedule(Block block) {
        Block[] blocks = kindBlocks;
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == block) {
                return kindSchedules[i];
            }
        }
        return null;
    }

    /** Whether any leaf block sheds under these rules. */
    public boolean hasKinds() {
        return kindBlocks.length > 0;
    }

    /**
     * What a leaf spot shows at this step.
     *
     * @param moment   where the spot's place stands in its year
     *                 ({@link #moment} of its biome)
     * @param schedule the schedule of the spot's kind of leaves
     * @param x        the leaf block's position
     * @param y        the leaf block's position
     * @param z        the leaf block's position
     * @param depth    the supply number Dynamic Trees keeps for the leaf
     *                 block (its {@code distance}): 1 at the far edge of
     *                 the crown, higher toward the twig
     * @return the stage
     */
    public LeafStage stage(LeafMoment moment, LeafSchedule schedule, int x, int y, int z, int depth) {
        return stage(moment, schedule, moment.changing() ? shift(x, z) : 0, x, y, z, depth);
    }

    /**
     * What a leaf spot shows at this step, with the delay of its column
     * worked out already: the same answer as
     * {@link #stage(LeafMoment, LeafSchedule, int, int, int, int)}. For
     * callers that ask about many spots of one column, such as the leaf
     * model building a chunk section and the walker looking at one: the
     * delay is the costly part of the rule, and it is the same for every
     * spot of the column.
     *
     * @param moment   where the spot's place stands in its year
     * @param schedule the schedule of the spot's kind of leaves
     * @param shift    {@link #shift} of the spot's column; only read while
     *                 the place is in one of its two windows
     *                 ({@link LeafMoment#changing}), so 0 will do outside them
     * @param x        the leaf block's position
     * @param y        the leaf block's position
     * @param z        the leaf block's position
     * @param depth    the supply number Dynamic Trees keeps for the leaf block
     * @return the stage
     */
    public LeafStage stage(LeafMoment moment, LeafSchedule schedule, long shift, int x, int y, int z, int depth) {
        switch (moment.phase()) {
            case FULL:
                return LeafStage.FULL;
            case BARE:
                return LeafStage.BARE;
            case FALL: {
                long window = moment.window();
                long begin = begin(schedule, shift);
                long span = span(begin, window);
                long since = moment.into() - Math.min(begin, window - span);
                if (since <= 0) {
                    return LeafStage.FULL;
                }
                int tree = (int) Math.min(WHOLE, since * WHOLE / span);
                // The far edge of the crown goes first, the last leaves hang on at the twigs.
                int spot = spot(tree, order(false, depth, x, y, z));
                if (spot <= 0) {
                    return LeafStage.FULL;
                }
                if (spot < WHOLE / 3) {
                    return LeafStage.THIN;
                }
                if (spot < WHOLE * 2 / 3) {
                    return LeafStage.THINNER;
                }
                return spot < WHOLE ? LeafStage.LAST : LeafStage.BARE;
            }
            case RETURN:
            default: {
                long window = moment.window();
                long begin = begin(schedule, shift);
                long span = span(begin, window);
                long since = moment.into() - Math.min(begin, window - span);
                if (since < 0) {
                    return LeafStage.BARE;
                }
                // The buds take the first part of the tree's stretch, but leave the leaves at least a step.
                long buds = Math.max(0, Math.min(budSpan, span - UNIT));
                if (since < buds) {
                    return LeafStage.BUDS;
                }
                int tree = (int) Math.min(WHOLE, (since - buds) * WHOLE / (span - buds));
                int spot = spot(tree, order(true, depth, x, y, z));
                if (spot <= 0) {
                    return LeafStage.BUDS;
                }
                if (spot < WHOLE / 2) {
                    return LeafStage.FIRST;
                }
                return spot < WHOLE ? LeafStage.HALF : LeafStage.FULL;
            }
        }
    }

    /**
     * How many units the trees of a column start after their kind does:
     * the delay of the place, from a smooth pattern over the map
     * ({@link SeasonSettings#shiftDays}, {@link SeasonSettings#shiftPatch}).
     * It is the same for every spot of the column and every kind of
     * leaves, so a caller that asks about many spots of one column can
     * work it out once and hand it to
     * {@link #stage(LeafMoment, LeafSchedule, long, int, int, int, int)}.
     *
     * @param x the column's x
     * @param z the column's z
     * @return 0 to the longest delay, in units
     */
    public long shift(int x, int z) {
        return shiftSpan == 0 ? 0 : PosHash.smooth(SHIFT_SALT, x, z, settings.shiftPatch()) * shiftSpan / 255;
    }

    /**
     * How many units after its window opened the tree at a place wants to
     * start: the start of its kind plus the delay of the place.
     *
     * @param shift the delay of the place, {@link #shift}
     */
    private long begin(LeafSchedule schedule, long shift) {
        return units(schedule.startDay()) + shift;
    }

    /**
     * How long a tree's stretch is: the set length, or as much of it as is
     * left of the window after its start, but never less than a step (or
     * the whole window, if that is shorter).
     */
    private long span(long begin, long window) {
        long left = window - begin;
        long span = Math.min(treeSpan, Math.max(left, UNIT));
        return Math.max(1, Math.min(span, window));
    }

    /**
     * A spot's turn inside its tree's stretch: 0 for the first spots, just
     * under {@link #WHOLE} for the last.
     *
     * @param twigFirst true if the spots right at the twigs go first (the
     *                  leaves of spring), false if the far edge of the
     *                  crown goes first (the fall of autumn)
     */
    private int order(boolean twigFirst, int depth, int x, int y, int z) {
        int deepest = settings.deepest();
        int deep = Math.max(1, Math.min(deepest, depth));
        // 0 at the far edge of the crown, WHOLE - 1 right at the twig.
        int place = (deep - 1) * (WHOLE - 1) / (deepest - 1);
        if (twigFirst) {
            place = WHOLE - 1 - place;
        }
        int scatter = PosHash.bits(PosHash.hash(SPOT_SALT, x, y, z), 10);
        return (place * depthWeight + scatter * (WHOLE - depthWeight)) >> 10;
    }

    /**
     * How far a spot is through its own change, given how far its tree is.
     * A spot whose turn is {@code order} starts when the tree has done the
     * matching part of the time that is not one spot's share, and then
     * takes one share. At 0 no spot has begun, at {@link #WHOLE} all are
     * done.
     *
     * @param tree  how far the tree is through its stretch, 0 to {@link #WHOLE}
     * @param order the spot's turn, 0 to just under {@link #WHOLE}
     * @return 0 or less: not begun; {@link #WHOLE} or more: done
     */
    private int spot(int tree, int order) {
        return (tree * WHOLE - order * (WHOLE - spotShare)) / spotShare;
    }

    /** A span of days in units. */
    private long units(double days) {
        return Math.round(days * dayUnits);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof LeafClock clock && step == clock.step && years.sameAs(clock.years);
    }

    @Override
    public int hashCode() {
        return Long.hashCode(step) * 31 + settings.hashCode();
    }

    @Override
    public String toString() {
        LeafMoment calendar = moments[0];
        return "LeafClock[step " + step + (years.byCalendar() ? ", by the calendar" : ", " + (moments.length - 1) + " leaf years")
                + ", calendar's year " + calendar.phase()
                + (calendar.changing() ? " " + calendar.into() + " of " + calendar.window() : "") + "]";
    }
}
