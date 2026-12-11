package io.github.superveryfastcar.dynamicleaves.gametest;

import static io.github.superveryfastcar.dynamicleaves.gametest.DynamicLeavesGameTests.check;

import com.dtteam.dynamictrees.block.branch.BranchBlock;
import com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock;
import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.network.LeafCalendarPayload;
import io.github.superveryfastcar.dynamicleaves.season.LeafCalendar;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafSchedule;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.season.SeasonSettings;
import io.github.superveryfastcar.dynamicleaves.shape.LeafLook;
import io.github.superveryfastcar.dynamicleaves.shape.MiniBranch;
import io.github.superveryfastcar.dynamicleaves.shape.Recipe;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeRules;
import io.github.superveryfastcar.dynamicleaves.shape.ShapeSettings;
import io.github.superveryfastcar.dynamicleaves.shape.Surround;
import io.github.superveryfastcar.dynamicleaves.shape.WinterTwigs;
import io.github.superveryfastcar.dynamicleaves.util.PosHash;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Automatic tests for the leaf calendar: when a leaf spot shows what, and
 * what it is drawn from at each stage. Like {@link DynamicLeavesGameTests} they
 * run with {@code ./gradlew runGameTestServer}.
 *
 * <h2>Why no test changes the date</h2>
 * All tests share one world and run side by side, and the date belongs to
 * the world. A test that moved the date would pull the ground from under
 * the others. The leaf calendar does not need it: a {@link LeafClock} is
 * made for any step of the year by hand, and the tests walk through the
 * year by making one clock after another.
 *
 * <p>How a real tree goes through the year is tested with the trees of
 * {@link DynamicLeavesGameTests}; what the game client draws, by the self test in
 * the {@code dev} package.</p>
 */
@GameTestHolder(DynamicLeaves.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LeafCalendarGameTests {

    private static final Direction[] DIRECTIONS = Direction.values();

    /** The seasons of the Calendar mod as it ships: four of 14 days, the year starts with spring. */
    private static final CalendarRules YEAR = CalendarRules.DEFAULT;

    /** The schedules of the three kinds that shed by default. */
    private static final LeafSchedule BIRCH = new LeafSchedule(0);
    private static final LeafSchedule OAK = new LeafSchedule(1);
    private static final LeafSchedule DARK_OAK = new LeafSchedule(2);

    /** The order of the stages in autumn and in spring; a spot only ever moves forward in it. */
    private static final List<LeafStage> FALL = List.of(LeafStage.FULL, LeafStage.THIN, LeafStage.THINNER, LeafStage.LAST, LeafStage.BARE);
    private static final List<LeafStage> RETURN = List.of(LeafStage.BARE, LeafStage.BUDS, LeafStage.FIRST, LeafStage.HALF, LeafStage.FULL);

    private LeafCalendarGameTests() {
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    /** The first step of a day of a season (day 0 is the season's first), for the rules given. */
    static long stepOn(SeasonSettings settings, CalendarRules rules, Season season, int day) {
        return (long) (rules.firstDayOfYear(season) - 1 + day) * settings.stepsPerDay();
    }

    /** How many steps a year has. */
    static long stepsPerYear(SeasonSettings settings, CalendarRules rules) {
        return (long) rules.yearLength() * settings.stepsPerDay();
    }

    /** A made-up leaf spot: a position and a depth in the crown, fixed for a number. */
    private record Spot(int x, int y, int z, int depth) {

        static Spot number(int number) {
            long hash = PosHash.hash(0x53706F74L, number, 17);
            return new Spot((int) (hash & 1023) - 512, 60 + (int) (hash >> 10 & 63), (int) (hash >> 16 & 1023) - 512, 1 + (int) (hash >> 26 & 3));
        }

        /** What the spot shows by a clock, in a place whose seasons are the calendar's. */
        LeafStage at(LeafClock clock, LeafSchedule schedule) {
            return clock.stage(clock.calendarMoment(), schedule, x, y, z, depth);
        }
    }

    // ------------------------------------------------------------------
    // The calendar as arithmetic
    // ------------------------------------------------------------------

    /** The step of the year follows the day and the time of day. */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void stepsFollowTheClock(GameTestHelper helper) {
        SeasonSettings settings = SeasonSettings.DEFAULT;
        check(settings.stepsPerDay() == 4, "the mod's own rules move the leaves on 4 times a day");
        check(LeafClock.stepOf(settings, 1, 0) == 0, "the year starts with step 0");
        check(LeafClock.stepOf(settings, 1, 5999) == 0 && LeafClock.stepOf(settings, 1, 6000) == 1, "a step lasts a quarter of a day");
        check(LeafClock.stepOf(settings, 1, 23999) == 3 && LeafClock.stepOf(settings, 2, 0) == 4, "the last step of a day, the first of the next");
        check(LeafClock.stepOf(settings, 3, 99999) == 11 && LeafClock.stepOf(settings, 3, -5) == 8, "a time of day out of range stays within its day");
        SeasonSettings once = settings.withStepsPerDay(1);
        check(LeafClock.stepOf(once, 5, 0) == 4 && LeafClock.stepOf(once, 5, 23999) == 4, "with one step a day, the step is the day");
        // The year wraps around: a clock a whole year on shows the same.
        long year = stepsPerYear(settings, YEAR);
        for (long step = 0; step < year; step += 7) {
            LeafClock clock = LeafClock.of(settings, YEAR, step);
            LeafClock next = LeafClock.of(settings, YEAR, step + year);
            LeafClock before = LeafClock.of(settings, YEAR, step - year);
            for (int number = 0; number < 20; number++) {
                Spot spot = Spot.number(number);
                check(spot.at(clock, OAK) == spot.at(next, OAK) && spot.at(clock, OAK) == spot.at(before, OAK),
                        "a year on and a year back, a spot shows the same, at step " + step);
            }
        }
        helper.succeed();
    }

    /**
     * The whole year, step by step, for many made-up leaf spots of each
     * kind: full in summer, bare in winter, and in between every spot
     * moves forward through the stages and never back.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void theYearStepByStep(GameTestHelper helper) {
        SeasonSettings settings = SeasonSettings.DEFAULT;
        long year = stepsPerYear(settings, YEAR);
        int perDay = settings.stepsPerDay();
        long returnEnd = stepOn(settings, YEAR, Season.SPRING, 7);
        long fallStart = stepOn(settings, YEAR, Season.WINTER, 0) - 7L * perDay;
        long winterStart = stepOn(settings, YEAR, Season.WINTER, 0);
        check(stepOn(settings, YEAR, Season.SPRING, 0) == 0, "the Calendar mod's year starts with spring");
        int spots = 400;
        Map<String, LeafSchedule> kinds = new LinkedHashMap<>();
        kinds.put("birch", BIRCH);
        kinds.put("oak", OAK);
        kinds.put("dark oak", DARK_OAK);
        Map<String, Double> meanFallStart = new LinkedHashMap<>();
        for (Map.Entry<String, LeafSchedule> kind : kinds.entrySet()) {
            LeafSchedule schedule = kind.getValue();
            int[] fallPlace = new int[spots];
            int[] returnPlace = new int[spots];
            long firstChange = 0;
            int[][] seen = new int[2][5];
            LeafClock previous = null;
            for (long step = 0; step < year; step++) {
                LeafClock clock = LeafClock.of(settings, YEAR, step);
                String when = kind.getKey() + " at step " + step;
                boolean inReturn = step < returnEnd;
                boolean inFall = step >= fallStart && step < winterStart;
                check(clock.allFull() == (step >= returnEnd && step < fallStart), "all in full leaf exactly between the two windows: " + when);
                check(clock.calendarMoment().bare() == (step >= winterStart), "all bare exactly in winter: " + when);
                if (previous != null) {
                    boolean quiet = !inReturn && !inFall && step != returnEnd && step != fallStart && step != winterStart;
                    check(clock.looksDifferentFrom(previous) == !quiet, "a step changes the look exactly in and at the ends of the windows: " + when);
                }
                previous = clock;
                for (int number = 0; number < spots; number++) {
                    Spot spot = Spot.number(number);
                    LeafStage stage = spot.at(clock, schedule);
                    check(stage == spot.at(clock, schedule), "the same question gives the same answer: " + when);
                    if (inReturn) {
                        int place = RETURN.indexOf(stage);
                        check(place >= returnPlace[number], "in spring a spot only moves forward, but went from "
                                + RETURN.get(returnPlace[number]) + " to " + stage + ": " + when);
                        returnPlace[number] = place;
                        seen[0][place]++;
                    } else if (inFall) {
                        int place = FALL.indexOf(stage);
                        check(place >= fallPlace[number], "in autumn a spot only moves forward, but went from "
                                + FALL.get(fallPlace[number]) + " to " + stage + ": " + when);
                        if (place > 0 && fallPlace[number] == 0) {
                            firstChange += step - fallStart;
                        }
                        fallPlace[number] = place;
                        seen[1][place]++;
                    } else {
                        check(stage == (step >= winterStart ? LeafStage.BARE : LeafStage.FULL), "outside the windows: full in summer, bare in winter: " + when);
                    }
                }
                if (step == 0) {
                    for (int number = 0; number < spots; number++) {
                        check(returnPlace[number] <= 1, "on the first step of spring nothing is out but buds: " + when);
                    }
                }
            }
            for (int number = 0; number < spots; number++) {
                // A spot may hold its last few leaves until the very last step of autumn; winter takes them.
                check(fallPlace[number] >= 3, "by the end of autumn every spot is down to its last leaves or bare (" + kind.getKey() + ")");
                check(returnPlace[number] >= 3, "by the end of the first week of spring every spot is half grown or full (" + kind.getKey() + ")");
            }
            for (int place = 0; place < 5; place++) {
                check(seen[0][place] > 0, kind.getKey() + " shows " + RETURN.get(place) + " in spring");
                check(seen[1][place] > 0, kind.getKey() + " shows " + FALL.get(place) + " in autumn");
            }
            meanFallStart.put(kind.getKey(), firstChange / (double) spots / perDay);
        }
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: days into the fall at which a leaf spot starts to thin, on average: {}", meanFallStart);
        double birch = meanFallStart.get("birch");
        double oak = meanFallStart.get("oak");
        double darkOak = meanFallStart.get("dark oak");
        check(birch + 0.5 < oak && oak + 0.5 < darkOak, "birch goes first, then oak, then dark oak: " + meanFallStart);
        helper.succeed();
    }

    /**
     * Within one tree the spots go in order of their depth in the crown:
     * from the far edge inward in autumn, so that the last leaves hang on
     * at the twigs, and from the twigs outward in spring. One shell of the
     * crown changes after the other, and the innermost takes its share of
     * the tree's days.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void spotsGoInOrder(GameTestHelper helper) {
        // No delay by place, so that all made-up spots belong to "one tree".
        SeasonSettings settings = new SeasonSettings(true, 7, 7, 4, 1, 0, 16, 4, SeasonSettings.DEFAULT_INNER_SHARE, 4, Map.of());
        long fallStart = stepOn(settings, YEAR, Season.WINTER, 0) - 28;
        LeafSchedule schedule = new LeafSchedule(0);
        // When, on average, the spots of each depth have lost all leaves, and when they are in full leaf again.
        double[] bareAt = new double[5];
        double[] fullAt = new double[5];
        int[] count = new int[5];
        for (int number = 0; number < 2000; number++) {
            Spot spot = Spot.number(number);
            count[spot.depth()]++;
            for (long step = 0; step <= 28; step++) {
                if (spot.at(LeafClock.of(settings, YEAR, fallStart + step), schedule) != LeafStage.BARE) {
                    bareAt[spot.depth()] += 1;
                }
                if (spot.at(LeafClock.of(settings, YEAR, step), schedule) != LeafStage.FULL) {
                    fullAt[spot.depth()] += 1;
                }
            }
        }
        for (int depth = 1; depth <= 4; depth++) {
            check(count[depth] > 300, "enough made-up spots of depth " + depth);
            bareAt[depth] /= count[depth];
            fullAt[depth] /= count[depth];
        }
        String what = "steps until bare by depth 1 to 4: " + String.format(Locale.ROOT, "%.1f %.1f %.1f %.1f; until full: %.1f %.1f %.1f %.1f",
                bareAt[1], bareAt[2], bareAt[3], bareAt[4], fullAt[1], fullAt[2], fullAt[3], fullAt[4]);
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: {}", what);
        for (int depth = 1; depth < 4; depth++) {
            check(bareAt[depth] + 0.5 < bareAt[depth + 1], "in autumn the far edge is bare first. " + what);
            check(fullAt[depth] > fullAt[depth + 1] + 0.5, "in spring the spots at the twigs are in leaf first. " + what);
        }
        // Without a delay by place, spots of one depth change together: the order is the depth and nothing else.
        for (long step = 0; step < stepsPerYear(settings, YEAR); step++) {
            LeafClock clock = LeafClock.of(settings, YEAR, step);
            LeafStage[] byDepth = new LeafStage[5];
            for (int number = 0; number < 200; number++) {
                Spot spot = Spot.number(number);
                LeafStage stage = spot.at(clock, OAK);
                check(byDepth[spot.depth()] == null || byDepth[spot.depth()] == stage, "without delay, one depth is one stage, at step " + step);
                byDepth[spot.depth()] = stage;
            }
        }
        // The shells take turns: never two of them in the middle of their change at once, and the
        // innermost, which is most of a crown, takes its share of the tree's days (innerShare).
        for (double share : new double[] {SeasonSettings.DEFAULT_INNER_SHARE, 0.25, SeasonSettings.MIN_INNER_SHARE, SeasonSettings.MAX_INNER_SHARE}) {
            SeasonSettings shells = new SeasonSettings(true, 7, 7, 4, 1, 0, 16, 16, share, 4, Map.of());
            for (boolean spring : new boolean[] {false, true}) {
                long from = spring ? 0 : stepOn(shells, YEAR, Season.WINTER, 0) - 7 * shells.stepsPerDay();
                int changing = 0;
                int innerChanging = 0;
                for (long step = from; step < from + 7 * shells.stepsPerDay(); step++) {
                    LeafClock clock = LeafClock.of(shells, YEAR, step);
                    int midway = 0;
                    boolean inner = false;
                    for (int depth = 1; depth <= shells.deepest(); depth++) {
                        LeafStage stage = clock.stage(clock.calendarMoment(), OAK, 0, 0, 64, 0, depth);
                        boolean between = spring ? stage == LeafStage.FIRST || stage == LeafStage.HALF
                                : stage != LeafStage.FULL && stage != LeafStage.BARE;
                        if (between) {
                            midway++;
                            inner |= depth == shells.deepest();
                        }
                    }
                    String when = (spring ? "spring" : "autumn") + " step " + step + ", inner share " + share;
                    check(midway <= 1, "one shell changes at a time, not " + midway + ": " + when);
                    changing += midway;
                    innerChanging += inner ? 1 : 0;
                }
                double innerPart = innerChanging / (double) Math.max(1, changing);
                String turns = (spring ? "spring" : "autumn") + ": the innermost shell changes in " + innerChanging + " of " + changing
                        + " steps, inner share " + share;
                DynamicLeaves.LOGGER.info("Dynamic Leaves test: {}", turns);
                check(changing > 20 && Math.abs(innerPart - share) < 0.1, "the innermost shell takes its share of the tree's days: " + turns);
            }
        }
        helper.succeed();
    }

    /**
     * Leaves grow strictly outward (coolcritter22's rule of 2026-12-10): of
     * two leaf spots that touch, the one further out, which is the one with
     * the lower supply number of Dynamic Trees, is never the larger. Checked
     * with the mod's own rules at every step of the year, for spots side by
     * side in every direction, so also across the delay that differs from
     * column to column.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void leavesGrowStrictlyOutward(GameTestHelper helper) {
        SeasonSettings settings = SeasonSettings.DEFAULT;
        ShapeSettings sizes = ShapeSettings.DEFAULT;
        int pairs = 0;
        int unequal = 0;
        for (long step = 0; step < stepsPerYear(settings, YEAR); step++) {
            LeafClock clock = LeafClock.of(settings, YEAR, step);
            if (clock.allFull()) {
                continue;
            }
            for (int number = 0; number < 300; number++) {
                Spot outer = Spot.number(number);
                if (outer.depth() == settings.deepest()) {
                    continue;
                }
                Direction side = Direction.values()[number % 6];
                for (int deeper = outer.depth() + 1; deeper <= settings.deepest(); deeper++) {
                    Spot inner = new Spot(outer.x() + side.getStepX(), outer.y() + side.getStepY(), outer.z() + side.getStepZ(), deeper);
                    int outerSize = ShapeRules.stageSize(sizes, outer.at(clock, OAK));
                    int innerSize = ShapeRules.stageSize(sizes, inner.at(clock, OAK));
                    check(outerSize <= innerSize, "a leaf spot is never larger than the one it hangs on: " + outerSize + " on " + innerSize
                            + " at step " + step + ", " + outer + " next to " + inner);
                    pairs++;
                    if (outerSize != innerSize) {
                        unequal++;
                    }
                }
            }
        }
        check(pairs > 10_000 && unequal > 1_000, "enough pairs were looked at while they differed: " + unequal + " of " + pairs);
        helper.succeed();
    }

    /** Trees start apart by where they stand, but by no more than the rules allow, and neighbors start together. */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void treesStartApart(GameTestHelper helper) {
        // Strictly by depth and all of a tree at once, so that the only thing that differs between places is the delay.
        SeasonSettings settings = new SeasonSettings(true, 7, 7, 4, 1, 1, 16, 4, 0.5, 4, Map.of());
        long fallStart = stepOn(settings, YEAR, Season.WINTER, 0) - 28;
        int earliest = Integer.MAX_VALUE;
        int latest = 0;
        int nextDoorApart = 0;
        for (int x = 0; x < 64; x++) {
            for (int z = 0; z < 64; z++) {
                int here = firstFallStep(settings, fallStart, x * 5, z * 5);
                check(here <= 28, "every tree starts within the window");
                earliest = Math.min(earliest, here);
                latest = Math.max(latest, here);
                // A tree is asked about all its columns: one block on must be nearly the same moment.
                int beside = firstFallStep(settings, fallStart, x * 5 + 1, z * 5);
                nextDoorApart = Math.max(nextDoorApart, Math.abs(here - beside));
            }
        }
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: birches start to shed between step {} and step {} of the fall; next-door columns at most {} step(s) apart",
                earliest, latest, nextDoorApart);
        check(latest - earliest >= 2, "trees do not all start in the same step: " + earliest + " to " + latest);
        check(latest - earliest <= settings.stepsPerDay() + 1, "but no more than the allowed day apart: " + earliest + " to " + latest);
        check(nextDoorApart <= 1, "columns next to each other start together: " + nextDoorApart);
        // Without a delay all start in the same step.
        SeasonSettings together = new SeasonSettings(true, 7, 7, 4, 1, 0, 16, 4, 0.5, 4, Map.of());
        int first = firstFallStep(together, fallStart, 0, 0);
        for (int number = 0; number < 200; number++) {
            Spot spot = Spot.number(number);
            check(firstFallStep(together, fallStart, spot.x(), spot.z()) == first, "without a delay every tree starts in the same step");
        }
        helper.succeed();
    }

    /** The first step of the fall at which a birch spot at the far edge of a crown is no longer in full leaf. */
    private static int firstFallStep(SeasonSettings settings, long fallStart, int x, int z) {
        for (int step = 0; step <= 28; step++) {
            LeafClock clock = LeafClock.of(settings, YEAR, fallStart + step);
            if (clock.stage(clock.calendarMoment(), BIRCH, x, 70, z, 1) != LeafStage.FULL) {
                return step;
            }
        }
        return 99;
    }

    /** Seasons shorter than the windows, shedding switched off, and long or late stretches: every tree is still done in time. */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void oddRulesStillWork(GameTestHelper helper) {
        SeasonSettings standard = SeasonSettings.DEFAULT;
        SeasonSettings[] rulesOfLeaves = {
                standard,
                standard.withDays(30, 30, 30),
                standard.withDays(0.25, 0.25, 0.25),
                standard.withDays(3, 3, 20),
                standard.withStepsPerDay(1),
                standard.withStepsPerDay(48),
                new SeasonSettings(true, 2, 2, 1, 30, 30, 1, 3, 0.5, 7, Map.of())};
        CalendarRules[] years = {YEAR, new CalendarRules(1, 1, 1, 1, true), new CalendarRules(2, 5, 3, 9, false), new CalendarRules(30, 2, 30, 1, true)};
        LeafSchedule late = new LeafSchedule(LeafSchedule.MAX_START_DAY);
        for (SeasonSettings settings : rulesOfLeaves) {
            for (CalendarRules rules : years) {
                long year = stepsPerYear(settings, rules);
                long winterStart = stepOn(settings, rules, Season.WINTER, 0);
                long summerStart = stepOn(settings, rules, Season.SUMMER, 0);
                long autumnStart = stepOn(settings, rules, Season.AUTUMN, 0);
                for (LeafSchedule schedule : new LeafSchedule[] {BIRCH, OAK, DARK_OAK, late}) {
                    int[] fallPlace = new int[60];
                    int[] returnPlace = new int[60];
                    for (long step = 0; step < year; step++) {
                        LeafClock clock = LeafClock.of(settings, rules, step);
                        String when = settings + " in " + rules + " at step " + step;
                        for (int number = 0; number < 60; number++) {
                            Spot spot = Spot.number(number);
                            LeafStage stage = spot.at(clock, schedule);
                            if (step >= winterStart) {
                                check(stage == LeafStage.BARE, "all winter every spot is bare: " + when);
                            } else if (step >= summerStart && step < autumnStart) {
                                check(stage == LeafStage.FULL, "all summer every spot is in full leaf: " + when);
                            } else if (step < summerStart) {
                                check(RETURN.indexOf(stage) >= returnPlace[number], "spring only moves forward: " + when);
                                returnPlace[number] = RETURN.indexOf(stage);
                            } else {
                                check(FALL.indexOf(stage) >= fallPlace[number], "autumn only moves forward: " + when);
                                fallPlace[number] = FALL.indexOf(stage);
                            }
                        }
                    }
                }
                // Switched off: nothing ever changes.
                SeasonSettings off = settings.withEnabled(false);
                for (long step = 0; step < year; step += Math.max(1, year / 97)) {
                    LeafClock clock = LeafClock.of(off, rules, step);
                    check(clock.allFull() && !clock.calendarMoment().bare() && Spot.number(3).at(clock, OAK) == LeafStage.FULL
                            && !clock.looksDifferentFrom(null), "switched off, every spot is in full leaf all year");
                }
            }
        }
        helper.succeed();
    }

    /** Numbers outside their range are pulled back into it, and the list of kinds is read from and written to lines of text. */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void rulesStayInRange(GameTestHelper helper) {
        SeasonSettings wild = new SeasonSettings(true, -4, 9999, Double.NaN, -1, 99, 0, 500, 7.0, 99, null);
        check(wild.fallDays() == SeasonSettings.MIN_DAYS && wild.returnDays() == SeasonSettings.MAX_DAYS, "the windows in range");
        check(wild.treeDays() == 4.0, "a number that is none becomes the mod's own: " + wild.treeDays());
        check(wild.budDays() == 0.0 && wild.shiftDays() == SeasonSettings.MAX_EXTRA_DAYS, "buds and delay in range");
        check(wild.shiftPatch() == SeasonSettings.MIN_PATCH && wild.stepsPerDay() == SeasonSettings.MAX_STEPS, "patch and steps in range");
        check(wild.innerShare() == SeasonSettings.MAX_INNER_SHARE && wild.deepest() == SeasonSettings.MAX_DEEPEST, "share and depth in range");
        check(wild.kinds().isEmpty(), "no kinds is an empty list");
        check(new LeafSchedule(-3).startDay() == 0.0 && new LeafSchedule(Double.NaN).startDay() == 0.0, "a schedule out of range is pulled back");
        check(new LeafSchedule(1e9).startDay() == LeafSchedule.MAX_START_DAY, "a kind starts at most " + LeafSchedule.MAX_START_DAY + " days in");

        SeasonSettings standard = SeasonSettings.DEFAULT;
        check(standard.enabled() && standard.fallDays() == 7.0 && standard.returnDays() == 7.0,
                "the mod's own rules: leaves fall over 7 days and come back over 7");
        check(standard.kinds().size() == 3
                        && BIRCH.equals(standard.kinds().get(ResourceLocation.parse("dynamictrees:birch_leaves")))
                        && OAK.equals(standard.kinds().get(ResourceLocation.parse("dynamictrees:oak_leaves")))
                        && DARK_OAK.equals(standard.kinds().get(ResourceLocation.parse("dynamictrees:dark_oak_leaves"))),
                "oak, birch and dark oak shed: " + standard.kinds());
        for (ResourceLocation id : standard.kinds().keySet()) {
            check(BuiltInRegistries.BLOCK.get(id) instanceof DynamicLeavesBlock, id + " is a leaf block of Dynamic Trees");
        }
        // The lines of the settings file.
        List<String> lines = SeasonSettings.defaultKindLines();
        check(lines.size() == 3 && lines.contains("dynamictrees:oak_leaves, 1") && lines.contains("dynamictrees:birch_leaves, 0"),
                "the kinds as lines: " + lines);
        check(SeasonSettings.parseKinds(lines).equals(standard.kinds()), "lines read back give the same kinds");
        check(SeasonSettings.isKindLine("some_mod:maple_leaves") && SeasonSettings.isKindLine(" a:b , 2.5 "), "the day may be left out, spaces do not matter");
        Map.Entry<ResourceLocation, LeafSchedule> maple = SeasonSettings.parseKind("some_mod:maple_leaves,2.5");
        check(maple != null && maple.getKey().toString().equals("some_mod:maple_leaves") && maple.getValue().startDay() == 2.5,
                "a line with a part of a day");
        check(SeasonSettings.formatKind(maple.getKey(), maple.getValue()).equals("some_mod:maple_leaves, 2.5"), "and written back");
        // A settings file from before 0.8.0 named an order as a third part. It is still read, and the order left out.
        for (String old : List.of("dynamictrees:oak_leaves, 1, outside_in", " a:b , 2.5 , INSIDE_OUT ", "a:b, 0, Inside_Out")) {
            Map.Entry<ResourceLocation, LeafSchedule> read = SeasonSettings.parseKind(old);
            check(SeasonSettings.isKindLine(old) && read != null && read.getValue().equals(new LeafSchedule(Double.parseDouble(old.split(",")[1].trim()))),
                    "a line of a settings file from before 0.8.0 is still read, without its order: " + old);
        }
        check(SeasonSettings.parseKinds(List.of("dynamictrees:oak_leaves, 1, outside_in", "dynamictrees:birch_leaves, 0, outside_in",
                        "dynamictrees:dark_oak_leaves, 2, outside_in")).equals(standard.kinds()),
                "the list of kinds of a settings file from before 0.8.0 gives the mod's own kinds");
        for (Object bad : new Object[] {"", " ", "Not An Id", "a:b, x", "a:b, -1", "a:b, 61", "a:b, 1, sideways", "a:b, 1, outside_in, more", 5, null}) {
            check(!SeasonSettings.isKindLine(bad), "not a line of the list of kinds: " + bad);
        }
        Map<ResourceLocation, LeafSchedule> twice = SeasonSettings.parseKinds(List.of("a:b, 1", "nonsense here", "a:b, 3, inside_out"));
        check(twice.size() == 1 && twice.get(ResourceLocation.parse("a:b")).equals(new LeafSchedule(3)),
                "a block named twice keeps its last line, a bad line is left out: " + twice);
        check(standard.withEnabled(false).withEnabled(true).equals(standard) && standard.withKinds(Map.of()).kinds().isEmpty()
                && standard.withStepsPerDay(8).stepsPerDay() == 8 && standard.withDays(3, 5, 2).returnDays() == 5.0, "changed copies");
        // A clock only knows the kinds whose blocks exist.
        LeafClock clock = LeafClock.of(standard.withKinds(Map.of(ResourceLocation.parse("nobody:nothing"), OAK)), YEAR, 0);
        check(!clock.hasKinds() && clock.schedule(Blocks.OAK_LEAVES) == null, "a kind whose block does not exist is left out");
        LeafClock usual = LeafClock.of(standard, YEAR, 0);
        check(usual.hasKinds() && OAK.equals(usual.schedule(BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:oak_leaves"))))
                && usual.schedule(Blocks.OAK_LEAVES) == null && usual.schedule(Blocks.STONE) == null,
                "the clock finds the schedule of Dynamic Trees' oak leaves and of nothing else");
        helper.succeed();
    }

    /** The rules arrive at a player's game exactly as the server has them. */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void rulesTravelUnchanged(GameTestHelper helper) {
        SeasonSettings odd = new SeasonSettings(false, 3.5, 11.25, 2.75, 0.5, 0.125, 77, 9, 0.5, 6,
                Map.of(ResourceLocation.parse("some_mod:maple_leaves"), new LeafSchedule(2.5),
                        ResourceLocation.parse("dynamictrees:oak_leaves"), new LeafSchedule(0)));
        for (SeasonSettings settings : new SeasonSettings[] {SeasonSettings.DEFAULT, odd, SeasonSettings.DEFAULT.withKinds(Map.of())}) {
            ByteBuf buffer = Unpooled.buffer();
            LeafCalendarPayload.STREAM_CODEC.encode(buffer, new LeafCalendarPayload(settings));
            LeafCalendarPayload back = LeafCalendarPayload.STREAM_CODEC.decode(buffer);
            check(back.settings().equals(settings), "sent " + settings + ", arrived " + back.settings());
            check(buffer.readableBytes() == 0, "nothing of the message is left over");
            buffer.release();
        }
        check(LeafCalendarPayload.TYPE.id().toString().equals("dynamicleaves:leaf_calendar"), "the message's name");
        // What a game draws by: its own file until a server sends rules, the server's from then on.
        check(!LeafCalendar.hasSentSettings() && LeafCalendar.clientSettings().equals(LeafCalendar.serverSettings()),
                "without a message from a server, a game uses its own settings file");
        helper.succeed();
    }

    // ------------------------------------------------------------------
    // The pieces at each stage
    // ------------------------------------------------------------------

    /**
     * What a leaf spot is drawn from at every stage, for every possible
     * set of open sides, with and without wood (that comes to the block's
     * side or does not), a heart side, snow on top and a mini branch: the
     * game's own block in full leaf, a leaf box of the stage's size while
     * there are leaves, and a mini branch, with a bud before the first
     * leaves, while there are none.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void piecesAtEveryStage(GameTestHelper helper) {
        ShapeSettings standard = ShapeSettings.DEFAULT;
        for (int open = 0; open < 64; open++) {
            for (int wood = -1; wood < 6; wood++) {
                for (int heart = -1; heart < 6; heart += 3) {
                    for (int loaded = 0; loaded < 2; loaded++) {
                        int around = Surround.of(open, wood < 0 ? null : DIRECTIONS[wood], heart < 0 ? null : DIRECTIONS[heart], loaded == 1);
                        // The branch touches the block on the side it is on, as Surround.read finds it.
                        if (wood >= 0) {
                            around = Surround.withWoodSides(around, 1 << wood);
                        }
                        for (int variant = 0; variant < Recipe.VARIANTS; variant += 5) {
                            checkPieces(standard, around, variant);
                            // Next to a branch whose wood comes right to the block's side.
                            if (wood >= 0) {
                                checkPieces(standard, Surround.woodReaches(around, true), variant);
                            }
                            // The leaf block it hangs on to has lost its leaves or does not have them yet.
                            if (heart >= 0) {
                                checkPieces(standard, Surround.heartBare(around, true), variant);
                            }
                        }
                    }
                }
            }
        }
        // Without buds, with fewer thinner twigs, and with other sizes.
        for (int open = 1; open < 64; open += 7) {
            int around = Surround.withWoodSides(Surround.of(open, Direction.DOWN, null, false), 1 << Direction.DOWN.ordinal());
            checkPieces(standard.withBudSize(0), around, 3);
            for (int forks = 0; forks <= MiniBranch.MAX_FORKS; forks++) {
                checkPieces(standard.withTwigForks(forks), around, 3);
            }
            checkPieces(new ShapeSettings(WinterTwigs.MORE, 1, 14, 14, 1, 8, 14, 14), around, 7);
        }
        // Which spots have a mini branch.
        for (int depth = 1; depth <= 7; depth++) {
            for (int wood = -1; wood < 6; wood++) {
                int around = Surround.of(12, wood < 0 ? null : DIRECTIONS[wood], Direction.DOWN, false);
                check(!ShapeRules.twigSpot(standard.withWinterTwigs(WinterTwigs.NONE), around, depth), "no twigs: no spot has one");
                check(ShapeRules.twigSpot(standard.withWinterTwigs(WinterTwigs.NEAR), around, depth) == (wood >= 0), "twigs near branches: where a branch touches");
                check(ShapeRules.twigSpot(standard.withWinterTwigs(WinterTwigs.MORE), around, depth) == (wood >= 0 || depth >= standard.twigDepth()),
                        "more twigs: where a branch touches, or deep in the crown");
                // Deep in the crown, but with no leaf spot to grow out of: none.
                int alone = Surround.of(12, wood < 0 ? null : DIRECTIONS[wood], null, false);
                check(ShapeRules.twigSpot(standard.withWinterTwigs(WinterTwigs.MORE), alone, depth) == (wood >= 0),
                        "more twigs: a spot that touches no wood needs a deeper leaf spot to grow out of");
                // Where a mini branch starts.
                int expected = wood < 0 ? MiniBranch.DEEP : MiniBranch.REACH;
                check(ShapeRules.twigBase(around) == expected, "a mini branch starts inside a branch whose bark lies behind the side, "
                        + "and in the middle of a leaf spot where there is no wood");
                check(ShapeRules.twigBase(Surround.woodReaches(around, true)) == (wood < 0 ? MiniBranch.DEEP : MiniBranch.FLUSH),
                        "and at the block's side where the wood comes that far");
            }
        }
        check(standard.winterTwigs() == WinterTwigs.NEAR && standard.twigDepth() == 3, "the mod's own choice: twigs near branches");
        check(standard.twigForks() == MiniBranch.MAX_FORKS && standard.budSize() == 4,
                "the mod's own choice: three thinner twigs, buds of 4");
        check(standard.fallSize() == 12 && standard.lastSize() == 8 && standard.firstSize() == 8 && standard.halfSize() == 12,
                "the mod's own sizes: 14, 12 and 8 in autumn, 8 and 12 in spring");
        // coolcritter22 (2026-12-10): "the super small ones should probably only be reserved for buds".
        for (LeafStage stage : LeafStage.values()) {
            int size = ShapeRules.stageSize(standard, stage);
            check(size == 0 || size >= ShapeSettings.MIN_LEAVES, "leaves are never smaller than half a block: " + stage + " " + size);
        }
        ShapeSettings tiny = new ShapeSettings(WinterTwigs.NEAR, 3, 1, 1, 3, 4, 1, 1);
        check(tiny.firstSize() == ShapeSettings.MIN_LEAVES && tiny.halfSize() == ShapeSettings.MIN_LEAVES
                        && tiny.fallSize() == ShapeSettings.MIN_LEAVES && tiny.lastSize() == ShapeSettings.MIN_LEAVES,
                "a size below half a block is read as half a block: " + tiny);
        check(standard.budSize() < ShapeSettings.MIN_LEAVES, "only a bud is smaller");
        helper.succeed();
    }

    /** The checks of {@link #piecesAtEveryStage} for one leaf spot. */
    private static void checkPieces(ShapeSettings settings, int around, int variant) {
        int open = Surround.open(around);
        int forks = settings.twigForks();
        Direction grow = Surround.grow(around);
        int base = ShapeRules.twigBase(around);
        int branchFaces = MiniBranch.faceCount(base, forks);
        check(Surround.woodReaches(Surround.woodReaches(around, true)) && !Surround.woodReaches(Surround.woodReaches(around, false))
                && Surround.open(Surround.woodReaches(around, true)) == open && Surround.wood(Surround.woodReaches(around, true)) == Surround.wood(around),
                "the mark for wood at the block's side is kept and changes nothing else");
        // What a leaf box leans on: covered sides, the sides a branch touches, and the top if something rests there.
        int joined = ~open & Recipe.OPEN_MASK | Surround.woodSides(around) | (Surround.loaded(around) ? 1 << Direction.UP.ordinal() : 0);
        for (LeafStage stage : LeafStage.values()) {
            for (int twig = 0; twig < 2; twig++) {
                boolean twigSpot = twig == 1;
                int recipe = ShapeRules.recipe(settings, around, variant, stage, twigSpot);
                String what = stage + (twigSpot ? " twig spot" : "") + " open " + open + " wood " + Surround.wood(around)
                        + (Surround.woodReaches(around) ? " at the side" : "") + " heart " + Surround.heart(around)
                        + (Surround.heartBare(around) ? " (bare)" : "") + (Surround.loaded(around) ? " loaded" : "") + " variant " + variant
                        + " " + settings;
                if (stage == LeafStage.FULL) {
                    check(recipe == Recipe.NONE, "in full leaf the game draws the block as it is: " + what);
                    continue;
                }
                check(recipe >= 0, "a recipe is never negative: " + what);
                check(Recipe.stage(recipe) == stage, "the stage is kept: " + what);
                int count = Recipe.quadCount(recipe, forks);
                check(count == Recipe.leafQuadCount(recipe) + Recipe.twigFaces(recipe, forks), "all faces are those of the leaves and those of the mini branch: " + what);
                if (stage.leafless()) {
                    check(!Recipe.boxed(recipe) && Recipe.open(recipe) == open && Recipe.variant(recipe) == variant, "open sides and variant kept: " + what);
                    if (!twigSpot || open == 0) {
                        check(count == 0, "without leaves and without a mini branch, or buried: nothing: " + what);
                        continue;
                    }
                    boolean bud = stage == LeafStage.BUDS && settings.budSize() != 0;
                    check(Recipe.twig(recipe) == grow && Recipe.twigBase(recipe) == base, "without leaves: the mini branch, growing away from the branch: " + what);
                    check(Recipe.bud(recipe) == (bud ? settings.budSize() : 0) && count == branchFaces + (bud ? Recipe.FACES_PER_BUD : 0),
                            "and nothing else, but a bud on the end of the main twig before the first leaves: " + what);
                    continue;
                }
                int size = ShapeRules.stageSize(settings, stage);
                check(size >= ShapeSettings.MIN_LEAVES && size < ShapeRules.WHOLE_BLOCK, "with fewer leaves a spot is smaller than a block, but at least half: " + what);
                if (joined == 0) {
                    check(count == 0 && !Recipe.boxed(recipe), "a box with nothing to lean on would hang in the air: nothing is drawn: " + what);
                    continue;
                }
                check(Recipe.boxed(recipe) && Recipe.boxSize(recipe) == size && Recipe.boxJoined(recipe) == joined,
                        "a leaf box of the stage's size, joined wherever there is something to lean on: " + what);
                boolean showsTwig = twigSpot && stage.bareBlock();
                check((Recipe.twig(recipe) != null) == showsTwig, "a mini branch under the last and the first leaves only: " + what);
                if (showsTwig) {
                    check(Recipe.twig(recipe) == grow && Recipe.twigBase(recipe) == base && Recipe.variant(recipe) == variant
                                    && count == Recipe.FACES_PER_BOX + branchFaces,
                            "the box sits at the foot of the mini branch: " + what);
                } else {
                    check(Recipe.variant(recipe) == 0 && count == Recipe.FACES_PER_BOX,
                            "a box alone has six faces and no variant, so that all such boxes share their faces: " + what);
                }
            }
        }
        // A spot only shrinks while it loses its leaves, and only grows while it gets them.
        check(ShapeRules.stageSize(settings, LeafStage.FULL) >= ShapeRules.stageSize(settings, LeafStage.THIN)
                        && ShapeRules.stageSize(settings, LeafStage.THIN) >= ShapeRules.stageSize(settings, LeafStage.THINNER)
                        && ShapeRules.stageSize(settings, LeafStage.THINNER) >= ShapeRules.stageSize(settings, LeafStage.LAST)
                        && ShapeRules.stageSize(settings, LeafStage.LAST) > ShapeRules.stageSize(settings, LeafStage.BARE),
                "in autumn a spot shrinks stage by stage: " + settings);
        check(ShapeRules.stageSize(settings, LeafStage.BUDS) < ShapeRules.stageSize(settings, LeafStage.FIRST)
                        && ShapeRules.stageSize(settings, LeafStage.FIRST) <= ShapeRules.stageSize(settings, LeafStage.HALF)
                        && ShapeRules.stageSize(settings, LeafStage.HALF) <= ShapeRules.stageSize(settings, LeafStage.FULL),
                "in spring a spot grows stage by stage: " + settings);
    }

    /**
     * Read from real blocks: a leaf block in full leaf is the game's own,
     * a kind that does not shed stays so all year, a leaf block that has
     * lost its leaves no longer covers the side of its neighbor, and a
     * spot with its last leaves leans on what still has some.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_calendar")
    public static void bareNeighborsOpenSides(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Block oak = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:oak_leaves"));
        Block spruce = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:spruce_leaves"));
        check(oak instanceof DynamicLeavesBlock && spruce instanceof DynamicLeavesBlock, "Dynamic Trees' oak and spruce leaves exist");
        BlockPos leaf = helper.absolutePos(new BlockPos(3, 3, 3));
        check(SeasonsApi.hasWinter(level.getNoiseBiome(leaf.getX() >> 2, leaf.getY() >> 2, leaf.getZ() >> 2).value()),
                "the test world has a winter where the tests stand (" + level.getBiome(leaf).unwrapKey().orElse(null) + ")");
        // Flags 2 and 16: tell the clients, but let no neighbor react.
        level.setBlock(leaf, oak.defaultBlockState().setValue(LeavesBlock.DISTANCE, 2), 2 | 16);
        level.setBlock(leaf.east(), oak.defaultBlockState().setValue(LeavesBlock.DISTANCE, 3), 2 | 16);
        level.setBlock(leaf.west(), spruce.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2 | 16);
        level.setBlock(leaf.below(), Blocks.STONE.defaultBlockState(), 2 | 16);
        BlockState state = level.getBlockState(leaf);
        check(state.is(oak) && level.getBlockState(leaf.east()).is(oak) && level.getBlockState(leaf.west()).is(spruce), "the leaf blocks are placed");

        SeasonSettings rules = SeasonSettings.DEFAULT;
        LeafClock summer = LeafClock.of(rules, YEAR, stepOn(rules, YEAR, Season.SUMMER, 3));
        LeafClock winter = LeafClock.of(rules, YEAR, stepOn(rules, YEAR, Season.WINTER, 3));
        LeafLook look = LeafLook.forThread();
        ShapeSettings standard = ShapeSettings.DEFAULT;
        int x = leaf.getX();
        int y = leaf.getY();
        int z = leaf.getZ();

        // Summer, and no clock at all: the game's own leaf block.
        check(look.recipe(standard, summer, level, level, leaf, state) == Recipe.NONE && look.recipe(standard, null, level, level, leaf, state) == Recipe.NONE
                        && look.recipe(standard, winter, null, level, leaf, state) == Recipe.NONE,
                "in summer, without a clock and without biomes a leaf block is drawn by the model it had before");
        check(look.stage(summer, level, state, x, y, z) == LeafStage.FULL, "in summer it is in full leaf");
        int summerSides = Surround.open(Surround.read(level, leaf, state));
        check(summerSides == (1 << Direction.UP.ordinal() | 1 << Direction.NORTH.ordinal() | 1 << Direction.SOUTH.ordinal()),
                "in summer leaf blocks and stone cover their sides; up, north and south are open");

        // The oak block hangs on to the deeper oak block to its east. Whether that one has leaves is passed on.
        BlockPos.MutableBlockPos holder = new BlockPos.MutableBlockPos();
        int nextToLeaves = Surround.read(level, leaf, state, holder, (other, a, b, c) -> Surround.LEAVES);
        int nextToNothing = Surround.read(level, leaf, state, holder, (other, a, b, c) -> Surround.NOTHING);
        check(Surround.heart(nextToLeaves) == Direction.EAST && !Surround.isOpen(nextToLeaves, Direction.EAST)
                        && !Surround.heartBare(nextToLeaves) && !Surround.supportBare(nextToLeaves),
                "a neighbor toward the heart with fewer leaves still covers the side between them and has leaves to lean on");
        check(Surround.heart(nextToNothing) == Direction.EAST && Surround.heartBare(nextToNothing) && Surround.supportBare(nextToNothing),
                "a neighbor toward the heart without leaves is told apart");
        check(!Surround.heartBare(Surround.read(level, leaf, state)) && !Surround.isOpen(Surround.read(level, leaf, state), Direction.EAST),
                "in full leaf the neighbor toward the heart covers and has its leaves");
        int lastNextToLeaves = ShapeRules.recipe(standard, nextToLeaves, 0, LeafStage.LAST, false);
        int lastNextToNothing = ShapeRules.recipe(standard, nextToNothing, 0, LeafStage.LAST, false);
        int east = 1 << Direction.EAST.ordinal();
        int west = 1 << Direction.WEST.ordinal();
        int down = 1 << Direction.DOWN.ordinal();
        check(Recipe.boxed(lastNextToLeaves) && Recipe.boxSize(lastNextToLeaves) == standard.lastSize()
                        && Recipe.boxJoined(lastNextToLeaves) == (east | west | down),
                "the last leaves lean on the neighbors that still have leaves and on the stone: " + Recipe.boxJoined(lastNextToLeaves));
        check(Recipe.boxed(lastNextToNothing) && Recipe.boxJoined(lastNextToNothing) == down,
                "and no longer on neighbors without leaves: only the stone is left to lean on");

        // Winter: the oak neighbor is bare and covers nothing; the spruce still does.
        int inWinter = look.recipe(standard, winter, level, level, leaf, state);
        check(Recipe.stage(inWinter) == LeafStage.BARE && look.stage(winter, level, state, x, y, z) == LeafStage.BARE, "in winter the oak leaf block is bare");
        check(Recipe.open(inWinter) == (summerSides | east), "the bare oak neighbor no longer covers the east side");
        check(Recipe.quadCount(inWinter, standard.twigForks()) == 0, "a bare block away from any branch shows nothing");
        BlockState spruceState = level.getBlockState(leaf.west());
        check(look.stage(winter, level, spruceState, x - 1, y, z) == LeafStage.FULL, "spruce keeps its leaves");
        check(look.recipe(standard, winter, level, level, leaf.west(), spruceState) == Recipe.NONE,
                "and is drawn by the model it had before all winter");

        // A branch next to it makes it a twig spot.
        Block branch = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:oak_branch"));
        if (branch instanceof BranchBlock wood) {
            // The thinnest branch: Dynamic Trees joins it to its leaves with a stub, so the wood comes to the block's side.
            level.setBlock(leaf.north(), wood.getStateForRadius(1), 2 | 16);
            int thin = Surround.read(level, leaf, state);
            check(Surround.wood(thin) == Direction.NORTH && Surround.woodReaches(thin), "the thinnest branch reaches the side of its leaf block with a stub");
            int withTwig = look.recipe(standard, winter, level, level, leaf, state);
            check(Recipe.twig(withTwig) == Direction.SOUTH && Recipe.twigBase(withTwig) == MiniBranch.FLUSH
                            && Recipe.quadCount(withTwig, standard.twigForks()) == MiniBranch.faceCount(MiniBranch.FLUSH, standard.twigForks()),
                    "next to a thin branch the bare block shows a mini branch that starts at the block's side and grows away from the branch");
            check(Recipe.quadCount(withTwig, standard.twigForks()) == 17, "a main twig of five faces and three thinner ones of four each");
            check(Recipe.quadCount(look.recipe(standard.withWinterTwigs(WinterTwigs.NONE), winter, level, level, leaf, state), standard.twigForks()) == 0,
                    "unless twigs are switched off");
            // A thicker branch has no stub: its bark lies behind the block's side, and the mini branch starts inside the wood.
            level.setBlock(leaf.north(), wood.getStateForRadius(3), 2 | 16);
            int thick = Surround.read(level, leaf, state);
            check(Surround.wood(thick) == Direction.NORTH && !Surround.woodReaches(thick), "a thicker branch does not reach the side of its leaf block");
            int reaching = look.recipe(standard, winter, level, level, leaf, state);
            check(Recipe.twig(reaching) == Direction.SOUTH && Recipe.twigBase(reaching) == MiniBranch.REACH,
                    "next to a thicker branch the mini branch starts inside the wood");
            // One that fills its block is right at the side again.
            level.setBlock(leaf.north(), wood.getStateForRadius(8), 2 | 16);
            check(Surround.woodReaches(Surround.read(level, leaf, state)), "a trunk that fills its block is right at the side");
        } else {
            DynamicLeaves.LOGGER.warn("Dynamic Leaves test: no block dynamictrees:oak_branch, the twig spot check is left out");
        }

        for (BlockPos pos : List.of(leaf, leaf.east(), leaf.west(), leaf.below(), leaf.north())) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        helper.succeed();
    }
}
