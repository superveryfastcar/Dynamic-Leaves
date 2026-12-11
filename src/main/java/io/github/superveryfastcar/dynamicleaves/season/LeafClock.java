package io.github.superveryfastcar.dynamicleaves.season;

import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.dynamicleaves.block.Twins;
import io.github.superveryfastcar.dynamicleaves.util.PosHash;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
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
 *   <li><b>The spot.</b> Inside the tree's stretch the leaf spots change
 *       shell by shell: all spots with the same supply number of Dynamic
 *       Trees together, and one shell only once the one before it is
 *       done ({@link #spot}). In autumn a spot goes FULL, THIN, THINNER,
 *       LAST, BARE, the far edge of the crown first. In spring the tree
 *       first shows buds on all its spots ({@link SeasonSettings#budDays});
 *       then each spot goes BUDS, FIRST, HALF, FULL, those at the twigs
 *       first.</li>
 * </ul>
 *
 * <h2>Strictly outward</h2>
 * coolcritter22's rule (2026-12-10): of two leaf spots that touch, the
 * one further out never has more leaves than the one further in. So the
 * order of the spots is their supply number and nothing else, with no
 * scatter from spot to spot, and the shells do not overlap in time: when
 * a shell begins to change, every shell before it has finished.
 *
 * <p>The shells do not get the same time. The supply number stops at
 * {@link SeasonSettings#deepest}, so the innermost shell is everything
 * from there to the twigs, which is most of a crown, while the shells
 * further out are one block thin. With equal time the edge of the crown
 * would change for most of a tree's days and then nearly all of it within
 * one. The innermost shell therefore takes a share of its own
 * ({@link SeasonSettings#innerShare}, half by default), and the others
 * share the rest equally.</p>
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

    /** Keeps the delay per place apart from other fixed numbers made from a position. */
    private static final long SHIFT_SALT = 0x4C65_6166_5368_6966L;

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

    /**
     * Where each leaf year of a climate by position stands at this step,
     * filled the first time a place of that climate is asked about. Never
     * changed once in use: a new entry makes a new map, which is swapped
     * in. Compared by identity of the leaf year.
     */
    private volatile Reference2ObjectOpenHashMap<LeafYear, LeafMoment> byPlaceYear = new Reference2ObjectOpenHashMap<>();

    /** Whether every place is in full leaf, and whether leaves fall anywhere. */
    private final boolean allFull;
    private final boolean falling;

    /** A day, a tree's stretch, the buds' part of it and the longest delay, in units. */
    private final long dayUnits;
    private final long treeSpan;
    private final long budSpan;
    private final long shiftSpan;

    /** {@link SeasonSettings#innerShare} on the scale of {@link #WHOLE}. */
    private final int innerShare;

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
        this.innerShare = (int) Math.round(settings.innerShare() * WHOLE);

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
        boolean fall = false;
        if (yearOfBiome == null) {
            this.byBiome = null;
            LeafMoment calendar = moments[0];
            full = calendar.full();
            fall = calendar.falling();
        } else {
            Map<Biome, LeafMoment> map = new IdentityHashMap<>(yearOfBiome.size() * 2);
            for (Map.Entry<Biome, LeafYear> entry : yearOfBiome.entrySet()) {
                LeafMoment moment = byYear.get(entry.getValue());
                map.put(entry.getKey(), moment);
                full &= moment.full();
                fall |= moment.falling();
            }
            this.byBiome = map;
        }
        if (years.byPosition()) {
            // A climate by position: places of any climate can turn up,
            // and their years are only made when first asked for, so
            // nothing can be said about every place at once.
            full = false;
            fall = true;
        }
        this.allFull = full;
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

    /**
     * Where a place stands in its leaf year at this step: in a world with
     * a climate by position the moment of the place's own climate
     * ({@link LeafYears#at}), everywhere else the moment of its biome
     * ({@link #moment(Biome)}). In such a world the year of a place is the
     * same for all blocks of a chunk, so a caller may ask with any block
     * of the chunk.
     *
     * @param biome  a biome of the side the leaf years were made for, at the place
     * @param blockX the place
     * @param blockZ the place
     * @return its moment, or null if it has no winter
     */
    @Nullable
    public LeafMoment moment(Biome biome, int blockX, int blockZ) {
        if (byBiome == null || !years.byPosition()) {
            return moment(biome);
        }
        LeafYear year = years.at(biome, blockX, blockZ);
        if (year == null) {
            return null;
        }
        LeafMoment moment = byBiome.get(biome);
        if (moment != null && years.of(biome) == year) {
            return moment;
        }
        return momentOf(year);
    }

    /** Where a leaf year of a climate by position stands at this step; worked out once per year and clock. */
    private LeafMoment momentOf(LeafYear year) {
        LeafMoment moment = byPlaceYear.get(year);
        if (moment == null) {
            moment = year.momentAt(sinceSpring);
            synchronized (this) {
                Reference2ObjectOpenHashMap<LeafYear, LeafMoment> next = new Reference2ObjectOpenHashMap<>(byPlaceYear);
                next.put(year, moment);
                byPlaceYear = next;
            }
        }
        return moment;
    }

    /** Where a place whose seasons are the calendar's stands at this step. */
    public LeafMoment calendarMoment() {
        return moments[0];
    }

    /**
     * Whether every leaf spot everywhere is in full leaf at this step: the
     * summer of every place, or shedding is switched off. Always false in
     * a world with a climate by position, where a place of any climate
     * can turn up.
     */
    public boolean allFull() {
        return allFull;
    }

    /**
     * Whether leaves are falling somewhere at this step: some place is in
     * the window at the end of its autumn. Spots of a tree whose turn has
     * not come are still in full leaf, and those that are done are bare;
     * this says only that somewhere leaves are coming down. Always true in
     * a world with a climate by position.
     */
    public boolean falling() {
        return falling;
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
        // The climates by position met so far (both clocks read the same
        // set of years, so the same list). A climate not met yet has
        // nothing drawn from it that could be out of date.
        for (LeafYear year : years.placeYears()) {
            LeafMoment mine = momentOf(year);
            LeafMoment theirs = other.momentOf(year);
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
                int spot = spot(tree, false, depth);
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
                int spot = spot(tree, true, depth);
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
     * How far a leaf spot is through its own change, given how far its
     * tree is. The spots of a tree change shell by shell (see the class
     * notes): the innermost shell takes {@link SeasonSettings#innerShare}
     * of the tree's stretch, the shells further out share the rest
     * equally, and each shell takes its whole part for the change of its
     * spots. In autumn the far edge of the crown has the first part and
     * the innermost shell the last; in spring it is the other way round.
     *
     * @param tree      how far the tree is through its stretch, 0 to {@link #WHOLE}
     * @param twigFirst true if the spots right at the twigs go first (the
     *                  leaves of spring), false if the far edge of the
     *                  crown goes first (the fall of autumn)
     * @param depth     the supply number Dynamic Trees keeps for the leaf block
     * @return 0 or less: not begun; {@link #WHOLE} or more: done
     */
    private int spot(int tree, boolean twigFirst, int depth) {
        int deepest = settings.deepest();
        int deep = Math.max(1, Math.min(deepest, depth));
        int start;
        int end;
        if (deep == deepest) {
            start = twigFirst ? 0 : WHOLE - innerShare;
            end = start + innerShare;
        } else {
            // The shells further out, counted in the order of their turns.
            int shells = deepest - 1;
            int turn = twigFirst ? shells - deep : deep - 1;
            int first = twigFirst ? innerShare : 0;
            int outer = WHOLE - innerShare;
            start = first + turn * outer / shells;
            end = first + (turn + 1) * outer / shells;
        }
        // The smallest share and the most shells leave every shell a part of some length.
        return (tree - start) * WHOLE / (end - start);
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
