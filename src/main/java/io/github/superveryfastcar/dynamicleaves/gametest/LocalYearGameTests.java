package io.github.superveryfastcar.dynamicleaves.gametest;

import static io.github.superveryfastcar.dynamicleaves.gametest.DynamicLeavesGameTests.check;

import io.github.superveryfastcar.calendar.api.Calendar;
import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.command.DynamicLeavesCommand;
import io.github.superveryfastcar.dynamicleaves.season.LeafCalendar;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafMoment;
import io.github.superveryfastcar.dynamicleaves.season.LeafYear;
import io.github.superveryfastcar.dynamicleaves.season.LeafYears;
import io.github.superveryfastcar.dynamicleaves.season.SeasonSettings;
import io.github.superveryfastcar.dynamicleaves.world.LeafWalker;
import io.github.superveryfastcar.seasons.api.PlaceYear;
import io.github.superveryfastcar.seasons.api.PlaceYears;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import io.github.superveryfastcar.seasons.climate.SeasonClimate;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Automatic tests for the leaf years of the places (version 0.8.0): every
 * biome sheds and buds by its own seasons as Seasons works them out
 * ({@link LeafYear}, {@link LeafYears}), and a {@link LeafClock} knows
 * where every place stands at a step. They run with the other game tests
 * ({@code ./gradlew runGameTestServer}).
 *
 * <h2>What is tested</h2>
 * <ol>
 *   <li><b>The arithmetic</b>, with places' years made by hand: a place
 *       whose seasons are the calendar's sheds exactly as every place did
 *       before 0.8.0; a short winter, and no winter at all, still give a
 *       bare spell of two days; a taiga is bare through its long winter;
 *       winter all year is bare all year and summer all year never bare;
 *       two windows that would overlap share the time between two bare
 *       spells in the ratio of their lengths; and any year, however odd,
 *       is covered once, its parts following each other in the right
 *       order and its winters bare from end to end, also years that round
 *       to a single season.</li>
 *   <li><b>The test world</b>: Seasons' real years, as the server has
 *       them. Every biome with a winter has a leaf year, those without
 *       none; biomes with the same year share one; plains go by the
 *       calendar, a taiga is bare longer, a beach two days, snowy plains
 *       all year. A clock has every place at the moment of its own
 *       year. When Seasons makes new years, the leaf years and the
 *       walker's clock are made anew.</li>
 * </ol>
 *
 * <p>How the walker and the leaf models follow the places' years on a real
 * tree is tested in {@link BareBranchGameTests}; that the player's game
 * and the server agree, by the self test in the {@code dev} package.</p>
 */
@GameTestHolder(DynamicLeaves.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LocalYearGameTests {

    private static final SeasonSettings RULES = SeasonSettings.DEFAULT;
    private static final CalendarRules YEAR = CalendarRules.DEFAULT;

    /** A day of the mod's own rules, in the units of the leaf calendar. */
    private static final long DAY = (long) RULES.stepsPerDay() * LeafClock.UNIT;

    /** The calendar's year: 56 days. */
    private static final long YEAR_UNITS = YEAR.yearLength() * DAY;

    /** A taiga's year, as Seasons cuts it: a long winter round the calendar's, a short summer. */
    private static final PlaceYear TAIGA = new PlaceYear(List.of(
            new PlaceYear.Stretch(Season.SPRING, 0.11, 0.208),
            new PlaceYear.Stretch(Season.SUMMER, 0.318, 0.114),
            new PlaceYear.Stretch(Season.AUTUMN, 0.432, 0.208),
            new PlaceYear.Stretch(Season.WINTER, 0.64, 0.47)));

    /** A beach's year: no winter, the autumn hands over to the spring at the turn of the year. */
    private static final PlaceYear BEACH = new PlaceYear(List.of(
            new PlaceYear.Stretch(Season.SPRING, 0.0, 0.2),
            new PlaceYear.Stretch(Season.SUMMER, 0.2, 0.6),
            new PlaceYear.Stretch(Season.AUTUMN, 0.8, 0.2)));

    private LocalYearGameTests() {
    }

    // ------------------------------------------------------------------
    // Small helpers
    // ------------------------------------------------------------------

    /** Where a phase of the year lies, in units, for the calendar's 14-day seasons. */
    private static long at(double phase) {
        return Math.round(phase * YEAR_UNITS);
    }

    /** The first unit of a year at which a place is in a phase, from a unit on (or -1 if never). */
    private static long firstFrom(LeafYear year, long from, LeafMoment.Phase phase) {
        for (long unit = from; unit < from + year.yearUnits(); unit++) {
            if (year.momentAt(unit).phase() == phase) {
                return Math.floorMod(unit, year.yearUnits());
            }
        }
        return -1;
    }

    // ------------------------------------------------------------------
    // The arithmetic
    // ------------------------------------------------------------------

    /**
     * A place whose seasons are the calendar's sheds exactly as every place
     * did before 0.8.0: the return window at the start of spring, the fall
     * window at the end of autumn, each as long as the rules say but no
     * longer than its season, bare all winter. Checked for any rules and
     * season lengths whose winter is at least the shortest bare spell.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void theCalendarsYearIsTheRuleOfBefore(GameTestHelper helper) {
        SeasonSettings[] settingsList = {
                RULES, RULES.withDays(30, 30, 30), RULES.withDays(0.25, 0.25, 0.25), RULES.withDays(3, 9, 2),
                RULES.withStepsPerDay(1), RULES.withStepsPerDay(48), RULES.withEnabled(false)};
        CalendarRules[] rulesList = {YEAR, new CalendarRules(2, 5, 3, 9, false), new CalendarRules(10, 3, 7, 2, true),
                new CalendarRules(30, 2, 30, 4, true)};
        int checked = 0;
        for (SeasonSettings settings : settingsList) {
            for (CalendarRules rules : rulesList) {
                long day = (long) settings.stepsPerDay() * LeafClock.UNIT;
                long spring = rules.seasonLength(Season.SPRING) * day;
                long autumn = rules.seasonLength(Season.AUTUMN) * day;
                long year = rules.yearLength() * day;
                // The rule of 0.7, word for word.
                long returnEnd = Math.min(Math.round(settings.returnDays() * day), spring);
                long fallEnd = (long) (rules.seasonLength(Season.SPRING) + rules.seasonLength(Season.SUMMER)
                        + rules.seasonLength(Season.AUTUMN)) * day;
                long fallStart = fallEnd - Math.min(Math.round(settings.fallDays() * day), autumn);
                LeafYear leafYear = LeafYear.calendar(settings, rules);
                check(leafYear.yearUnits() == year, "the year is as long as the calendar's: " + leafYear);
                long stride = Math.max(1, day / 64);
                for (long unit = 0; unit < year; unit += stride) {
                    LeafMoment expected;
                    if (!settings.enabled()) {
                        expected = LeafMoment.FULL;
                    } else if (unit < returnEnd) {
                        expected = new LeafMoment(LeafMoment.Phase.RETURN, unit, returnEnd);
                    } else if (unit < fallStart) {
                        expected = LeafMoment.FULL;
                    } else if (unit < fallEnd) {
                        expected = new LeafMoment(LeafMoment.Phase.FALL, unit - fallStart, fallEnd - fallStart);
                    } else {
                        expected = LeafMoment.BARE;
                    }
                    LeafMoment moment = leafYear.momentAt(unit);
                    check(moment.equals(expected), "the calendar's year by " + settings + " in " + rules + " at unit " + unit
                            + ": " + moment + ", before 0.8.0 " + expected);
                    // The year wraps around.
                    check(leafYear.momentAt(unit + year).equals(moment) && leafYear.momentAt(unit - 3 * year).equals(moment),
                            "a year on and back, the same moment");
                    checked++;
                }
            }
        }
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: the calendar's leaf year agrees with the rule of 0.7 at {} moments", checked);
        helper.succeed();
    }

    /** A winter shorter than two days still gives a bare spell of two days, as much before its middle as after. */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void aShortWinterIsBareForTwoDays(GameTestHelper helper) {
        long minBare = Math.round(LeafYear.MIN_BARE_DAYS * DAY);
        // The calendar with a one-day winter: the spell runs from half a day before it to half a day after it.
        CalendarRules shortWinter = new CalendarRules(14, 14, 14, 1, true);
        LeafYear year = LeafYear.calendar(RULES, shortWinter);
        long winterStart = 42 * DAY;
        long yearUnits = 43 * DAY;
        check(year.unitsIn(LeafMoment.Phase.BARE) == minBare, "the spell lasts two days: " + year);
        check(year.momentAt(winterStart - DAY / 2).bare() && year.momentAt(winterStart - DAY / 2 - 1).falling(),
                "it begins half a day before the winter, where the fall window ends: " + year);
        check(year.momentAt(yearUnits + DAY / 2 - 1).bare() && year.momentAt(yearUnits + DAY / 2).phase() == LeafMoment.Phase.RETURN
                        && year.momentAt(yearUnits + DAY / 2).into() == 0,
                "it ends half a day into spring, where the return window opens: " + year);
        // The same from a place's year: a winter of a day in the middle of the calendar's.
        double oneDay = 1.0 / 56.0;
        PlaceYear place = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.SPRING, 0.0, 0.25),
                new PlaceYear.Stretch(Season.SUMMER, 0.25, 0.25),
                new PlaceYear.Stretch(Season.AUTUMN, 0.5, 0.375 - oneDay / 2),
                new PlaceYear.Stretch(Season.WINTER, 0.875 - oneDay / 2, oneDay),
                new PlaceYear.Stretch(Season.SPRING, 0.875 + oneDay / 2, 0.125 - oneDay / 2)));
        LeafYear local = LeafYear.of(place, RULES, YEAR);
        long middle = at(0.875);
        check(Math.abs(local.unitsIn(LeafMoment.Phase.BARE) - minBare) <= 1, "a place's one-day winter is bare for two days: " + local);
        check(local.momentAt(middle - DAY + 2).bare() && local.momentAt(middle + DAY - 2).bare()
                        && !local.momentAt(middle - DAY - 2).bare() && !local.momentAt(middle + DAY + 2).bare(),
                "a day either side of the winter's middle: " + local);
        helper.succeed();
    }

    /**
     * A place without a winter (a beach) is bare for two days round its
     * coldest moment, where its autumn hands over to its spring; its leaves
     * fall in the days before and come back in the days after.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void aPlaceWithoutWinterIsBareForTwoDays(GameTestHelper helper) {
        LeafYear beach = LeafYear.of(BEACH, RULES, YEAR);
        long minBare = Math.round(LeafYear.MIN_BARE_DAYS * DAY);
        long fall = Math.round(RULES.fallDays() * DAY);
        long back = Math.round(RULES.returnDays() * DAY);
        check(beach.unitsIn(LeafMoment.Phase.BARE) == minBare, "a beach is bare for two days: " + beach);
        check(beach.momentAt(0).bare() && beach.momentAt(-DAY).bare() && beach.momentAt(DAY - 1).bare(),
                "a day either side of the turn of autumn into spring: " + beach);
        LeafMoment falling = beach.momentAt(-DAY - 1);
        check(falling.falling() && falling.window() == fall && falling.into() == fall - 1, "the leaves fall in the 7 days before: " + falling);
        LeafMoment budding = beach.momentAt(DAY);
        check(budding.phase() == LeafMoment.Phase.RETURN && budding.into() == 0 && budding.window() == back,
                "and come back in the 7 days after: " + budding);
        check(beach.unitsIn(LeafMoment.Phase.FULL) == YEAR_UNITS - minBare - fall - back, "in full leaf the rest of the year");
        helper.succeed();
    }

    /**
     * A taiga is bare through its whole long winter, which begins days
     * before the calendar's; its leaves fall in the week before that
     * winter and come back in the week after it.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void aTaigaIsBareThroughItsLongWinter(GameTestHelper helper) {
        LeafYear taiga = LeafYear.of(TAIGA, RULES, YEAR);
        LeafYear plains = LeafYear.calendar(RULES, YEAR);
        long winterStart = at(0.64);
        long winterEnd = at(0.11);
        long week = 7 * DAY;
        check(taiga.unitsIn(LeafMoment.Phase.BARE) == YEAR_UNITS - winterStart + winterEnd, "bare all its winter: " + taiga);
        check(taiga.momentAt(winterStart).bare() && taiga.momentAt(winterStart - 1).falling()
                        && taiga.momentAt(winterStart - week).falling() && taiga.momentAt(winterStart - week - 1).full(),
                "its leaves fall in the week before its winter: " + taiga);
        check(taiga.momentAt(winterEnd - 1).bare() && taiga.momentAt(winterEnd).equals(new LeafMoment(LeafMoment.Phase.RETURN, 0, week))
                        && taiga.momentAt(winterEnd + week).full(),
                "and come back in the week after it: " + taiga);
        long taigaBare = firstFrom(taiga, YEAR_UNITS / 2, LeafMoment.Phase.BARE);
        long plainsBare = firstFrom(plains, YEAR_UNITS / 2, LeafMoment.Phase.BARE);
        check(plainsBare - taigaBare > 5 * DAY, "a taiga goes bare days before plains: " + taigaBare + " and " + plainsBare);
        helper.succeed();
    }

    /** Winter all year is bare all year; summer all year, or shedding switched off, is never bare. */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void oneSeasonAllYear(GameTestHelper helper) {
        LeafYear snowy = LeafYear.of(new PlaceYear(List.of(new PlaceYear.Stretch(Season.WINTER, 0.0, 1.0))), RULES, YEAR);
        LeafYear hot = LeafYear.of(new PlaceYear(List.of(new PlaceYear.Stretch(Season.SUMMER, 0.0, 1.0))), RULES, YEAR);
        LeafYear off = LeafYear.of(TAIGA, RULES.withEnabled(false), YEAR);
        for (long unit = 0; unit < YEAR_UNITS; unit += DAY / 3) {
            check(snowy.momentAt(unit) == LeafMoment.BARE, "winter all year: bare all year, at " + unit);
            check(hot.momentAt(unit) == LeafMoment.FULL, "summer all year: in full leaf all year, at " + unit);
            check(off.momentAt(unit) == LeafMoment.FULL, "shedding switched off: in full leaf all year, at " + unit);
        }
        check(snowy.unitsIn(LeafMoment.Phase.BARE) == YEAR_UNITS && hot.unitsIn(LeafMoment.Phase.FULL) == YEAR_UNITS, "one part each");
        helper.succeed();
    }

    /**
     * Two windows that would overlap, between two bare spells close
     * together (a data pack's year with two winters), share the time
     * between the spells in the ratio of their lengths: equally when both
     * are as long, one part to three when the leaves are to fall in 3 days
     * and come back in 9.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void windowsShareAShortGap(GameTestHelper helper) {
        PlaceYear twoWinters = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.WINTER, 0.0, 0.4),
                new PlaceYear.Stretch(Season.SPRING, 0.4, 0.1),
                new PlaceYear.Stretch(Season.WINTER, 0.5, 0.5)));
        LeafYear year = LeafYear.of(twoWinters, RULES, YEAR);
        long gap = at(0.5) - at(0.4);
        long back = year.unitsIn(LeafMoment.Phase.RETURN);
        long fall = year.unitsIn(LeafMoment.Phase.FALL);
        check(back + fall == gap && Math.abs(back - fall) <= 1, "the two windows share the gap equally: " + year);
        check(year.unitsIn(LeafMoment.Phase.FULL) == 0, "and leave no full leaf: " + year);
        check(year.unitsIn(LeafMoment.Phase.BARE) == YEAR_UNITS - gap, "the winters are one bare spell, over the year's end: " + year);

        // A mild spell of 11.2 days, longer than either window, shorter than the two together.
        PlaceYear longerSpell = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.WINTER, 0.0, 0.4),
                new PlaceYear.Stretch(Season.SPRING, 0.4, 0.2),
                new PlaceYear.Stretch(Season.WINTER, 0.6, 0.4)));
        LeafYear uneven = LeafYear.of(longerSpell, RULES.withDays(3, 9, RULES.treeDays()), YEAR);
        long spell = at(0.6) - at(0.4);
        check(spell > 9 * DAY && spell < 12 * DAY, "the spell is longer than the return window, shorter than both: " + spell);
        long unevenBack = uneven.unitsIn(LeafMoment.Phase.RETURN);
        long unevenFall = uneven.unitsIn(LeafMoment.Phase.FALL);
        check(unevenBack + unevenFall == spell, "the two windows fill the spell: " + uneven);
        // Three quarters of the spell to the return window, rounded down; the rest to the fall.
        check(Math.abs(4 * unevenBack - 3 * spell) < 4, "the leaves come back in three quarters of it and fall in one: " + uneven);
        check(uneven.momentAt(at(0.4)).phase() == LeafMoment.Phase.RETURN && uneven.momentAt(at(0.6) - 1).falling(),
                "back first, then falling: " + uneven);
        helper.succeed();
    }

    /**
     * Any year, however odd, is covered once: its parts add up to the year,
     * and they follow each other only as leaves can: bare, back, full,
     * falling, bare. Inside a window the moment moves on with the time,
     * and the whole of every stretch of local winter is bare. So are years
     * that round to a single season: every stretch but one shorter than a
     * unit, or a winter that rounds to nothing between stretches that do.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void anyYearIsCoveredOnce(GameTestHelper helper) {
        Random random = new Random(0x4C656166L);
        Season[] seasons = Season.values();
        int years = 0;
        for (int round = 0; round < 120; round++) {
            int count = 1 + random.nextInt(6);
            double[] cuts = new double[count];
            for (int k = 0; k < count; k++) {
                cuts[k] = random.nextDouble();
            }
            java.util.Arrays.sort(cuts);
            List<PlaceYear.Stretch> stretches = new ArrayList<>();
            for (int k = 0; k < count; k++) {
                double start = cuts[k];
                double length = (k + 1 < count ? cuts[k + 1] : cuts[0] + 1.0) - start;
                if (length <= 0.0) {
                    continue;
                }
                stretches.add(new PlaceYear.Stretch(seasons[random.nextInt(4)], start, count == 1 ? 1.0 : length));
            }
            if (stretches.isEmpty()) {
                continue;
            }
            PlaceYear place = new PlaceYear(stretches);
            SeasonSettings settings = RULES.withDays(0.5 + random.nextInt(20), 0.5 + random.nextInt(20), 1 + random.nextInt(5));
            coveredOnce(LeafYear.of(place, settings, YEAR), place);
            years++;
        }
        check(years > 100, "enough odd years were made: " + years);

        // Years that round to one season. A ten-millionth of a year is far
        // less than a unit (a unit is about 1/57,000 of the year). Such a
        // year goes by its longest season, not by the first one listed.
        double hair = 1.0e-7;
        PlaceYear nearlyAllWinter = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.WINTER, 0.0, 1.0 - hair),
                new PlaceYear.Stretch(Season.SPRING, 1.0 - hair, hair)));
        PlaceYear nearlyAllSummer = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.SPRING, 0.3, hair),
                new PlaceYear.Stretch(Season.SUMMER, 0.3 + hair, 1.0 - hair)));
        PlaceYear springListedFirst = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.SPRING, 0.3, hair),
                new PlaceYear.Stretch(Season.WINTER, 0.3 + hair, 1.0 - hair)));
        Map<PlaceYear, LeafMoment.Phase> oneSeason = Map.of(
                nearlyAllWinter, LeafMoment.Phase.BARE, nearlyAllSummer, LeafMoment.Phase.FULL, springListedFirst, LeafMoment.Phase.BARE);
        for (Map.Entry<PlaceYear, LeafMoment.Phase> odd : oneSeason.entrySet()) {
            LeafYear year = LeafYear.of(odd.getKey(), RULES, YEAR);
            check(year.unitsIn(odd.getValue()) == year.yearUnits(), "a year that rounds to one season is " + odd.getValue()
                    + " all year: " + year + " from " + odd.getKey());
            coveredOnce(year, odd.getKey());
        }

        // A winter, or a cold moment without one, that rounds to nothing is
        // still bare for its 2 days, whether the stretches next to it have
        // a length or round to nothing too: then the spell reaches into the
        // summers beyond them.
        PlaceYear winterBetweenSummers = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.SUMMER, 0.0, 0.5),
                new PlaceYear.Stretch(Season.WINTER, 0.5, hair),
                new PlaceYear.Stretch(Season.SUMMER, 0.5 + hair, 0.5 - hair)));
        PlaceYear winterOfNothing = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.SUMMER, 0.0, 0.5),
                new PlaceYear.Stretch(Season.AUTUMN, 0.5, hair),
                new PlaceYear.Stretch(Season.WINTER, 0.5 + hair, hair),
                new PlaceYear.Stretch(Season.SPRING, 0.5 + 2 * hair, hair),
                new PlaceYear.Stretch(Season.SUMMER, 0.5 + 3 * hair, 0.5 - 3 * hair)));
        PlaceYear coldMomentOfNothing = new PlaceYear(List.of(
                new PlaceYear.Stretch(Season.SUMMER, 0.0, 0.5),
                new PlaceYear.Stretch(Season.AUTUMN, 0.5, hair),
                new PlaceYear.Stretch(Season.SPRING, 0.5 + hair, hair),
                new PlaceYear.Stretch(Season.SUMMER, 0.5 + 2 * hair, 0.5 - 2 * hair)));
        for (PlaceYear blip : List.of(winterBetweenSummers, winterOfNothing, coldMomentOfNothing)) {
            LeafYear year = LeafYear.of(blip, RULES, YEAR);
            long twoDays = Math.round(LeafYear.MIN_BARE_DAYS * year.yearUnits() / YEAR.yearLength());
            check(year.unitsIn(LeafMoment.Phase.BARE) == twoDays, "a winter that rounds to nothing is bare for 2 days ("
                    + twoDays + " units): " + year + " from " + blip);
            check(year.unitsIn(LeafMoment.Phase.FALL) > 0 && year.unitsIn(LeafMoment.Phase.RETURN) > 0,
                    "with its leaves falling before and coming back after, in the summers around it: " + year);
            coveredOnce(year, blip);
        }
        helper.succeed();
    }

    /**
     * Checks that a leaf year covers its year once and in order, unit by
     * unit, and that every stretch of local winter in the place's year is
     * bare from end to end.
     */
    private static void coveredOnce(LeafYear year, PlaceYear place) {
        // Straight from bare to falling only where two bare spells are a few units apart and the return window rounds away.
        Set<String> allowed = Set.of("BARE>RETURN", "RETURN>FULL", "RETURN>FALL", "FULL>FALL", "FALL>BARE", "BARE>FALL");
        long units = year.yearUnits();
        long total = 0;
        for (LeafMoment.Phase phase : LeafMoment.Phase.values()) {
            total += year.unitsIn(phase);
        }
        check(total == units, "the parts add up to the year: " + year + " from " + place);
        // Unit by unit: a window may be only a few units long.
        LeafMoment before = year.momentAt(-1);
        for (long unit = 0; unit < units; unit++) {
            LeafMoment now = year.momentAt(unit);
            check(!now.changing() || now.into() >= 0 && now.into() < now.window(), "a window's moment lies inside it: " + now + " in " + year);
            if (now.phase() != before.phase()) {
                check(allowed.contains(before.phase() + ">" + now.phase()), "leaves go " + before.phase() + " to " + now.phase()
                        + " only as they can, at " + unit + " in " + year + " from " + place);
            } else if (now.changing() && unit >= 1) {
                check(now.into() > before.into() || now.into() == 0, "inside a window the moment moves on, at " + unit + " in " + year);
            }
            before = now;
        }
        // Every unit of a local winter is bare: a unit in from either end, so that rounding cannot tip it.
        for (PlaceYear.Stretch stretch : place.stretches()) {
            if (stretch.season() != Season.WINTER) {
                continue;
            }
            long first = Math.round(stretch.start() * units) + 1;
            long last = Math.round((stretch.start() + stretch.length()) * units) - 2;
            for (long unit = first; unit <= last; unit++) {
                check(year.momentAt(unit).bare(), "every unit of a local winter is bare, at " + unit + " in " + year + " from " + place);
            }
        }
    }

    // ------------------------------------------------------------------
    // The test world: Seasons' real years
    // ------------------------------------------------------------------

    /**
     * Every biome with a winter has a leaf year and those without none;
     * biomes with the same year from Seasons share one; plains go by the
     * calendar's seasons, a taiga is bare longer, a beach two days and
     * snowy plains all year. The set is kept while nothing changes.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void everyBiomeHasItsLeafYear(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        PlaceYears places = SeasonsApi.placeYears(level);
        check(places != null, "the server knows the years of the places");
        LeafYears years = LeafYears.forLevel(level, RULES, YEAR, null);
        check(!years.byCalendar() && years.all().get(0) == years.calendarYear(), "the places go by their own years: " + years.all().size());
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        Map<PlaceYear, LeafYear> shared = new IdentityHashMap<>();
        int withWinter = 0;
        for (Biome biome : biomes) {
            LeafYear year = years.of(biome);
            String name = String.valueOf(biomes.getKey(biome));
            check((year != null) == SeasonsApi.hasWinter(biome), "a leaf year exactly where there is a winter: " + name);
            if (year == null) {
                continue;
            }
            withWinter++;
            check(years.all().contains(year), "the leaf year of " + name + " is one of the set");
            PlaceYear place = places.of(biome);
            if (place != null) {
                LeafYear before = shared.putIfAbsent(place, year);
                check(before == null || before == year, "biomes with the same year share one leaf year: " + name);
            } else {
                check(year == years.calendarYear(), "a biome with a winter but no year of its own goes by the calendar's: " + name);
            }
        }
        check(withWinter > 10, "many biomes have a winter: " + withWinter);
        check(new java.util.HashSet<>(years.all()).size() == years.all().size(), "no leaf year is listed twice");

        LeafYear plains = years.of(biome(biomes, Biomes.PLAINS));
        LeafYear taiga = years.of(biome(biomes, Biomes.TAIGA));
        LeafYear beach = years.of(biome(biomes, Biomes.BEACH));
        LeafYear snowy = years.of(biome(biomes, Biomes.SNOWY_PLAINS));
        check(years.of(biome(biomes, Biomes.DESERT)) == null, "a desert has no leaf year: its trees keep their leaves");
        check(plains != null && taiga != null && beach != null && snowy != null, "plains, taiga, beach and snowy plains have leaf years");
        DynamicLeaves.LOGGER.info("Dynamic Leaves test: leaf years of plains {}, taiga {}, beach {}, snowy plains {}", plains, taiga, beach, snowy);
        // Plains have the calendar's seasons (Seasons' 14 days each): bare from within half a day of the calendar's winter to its end.
        LeafYear calendar = years.calendarYear();
        long plainsBare = firstFrom(plains, YEAR_UNITS / 2, LeafMoment.Phase.BARE);
        long calendarBare = firstFrom(calendar, YEAR_UNITS / 2, LeafMoment.Phase.BARE);
        check(Math.abs(plainsBare - calendarBare) <= DAY / 2, "plains go bare with the calendar's winter: " + plainsBare + " and " + calendarBare);
        check(Math.abs(plains.unitsIn(LeafMoment.Phase.BARE) - calendar.unitsIn(LeafMoment.Phase.BARE)) <= DAY,
                "and stay bare as long: " + plains + " and " + calendar);
        check(taiga.unitsIn(LeafMoment.Phase.BARE) > plains.unitsIn(LeafMoment.Phase.BARE) + 5 * DAY, "a taiga is bare days longer than plains");
        check(firstFrom(taiga, YEAR_UNITS / 2, LeafMoment.Phase.BARE) < plainsBare - 2 * DAY, "and goes bare days earlier");
        check(beach.unitsIn(LeafMoment.Phase.BARE) == Math.round(LeafYear.MIN_BARE_DAYS * DAY), "a beach is bare for two days: " + beach);
        check(snowy.unitsIn(LeafMoment.Phase.BARE) == snowy.yearUnits(), "snowy plains are bare all year: " + snowy);

        // The set is kept while nothing changes, and made anew when the rules do.
        check(LeafYears.forLevel(level, RULES, YEAR, years) == years, "asked again with nothing changed, the same set");
        LeafYears other = LeafYears.forLevel(level, RULES.withDays(3, 3, 2), YEAR, years);
        check(other != years && !other.sameAs(years) && other.sameAs(LeafYears.forLevel(level, RULES.withDays(3, 3, 2), YEAR, null)),
                "other rules, another set; the same rules, the same years");
        check(LeafYears.calendar(RULES, YEAR).sameAs(LeafYears.calendar(RULES, YEAR)) && !LeafYears.calendar(RULES, YEAR).sameAs(years),
                "by the calendar alone, sets with the same rules are the same, and not the same as the places' years");
        LeafYears byCalendar = LeafYears.calendar(RULES, YEAR);
        check(byCalendar.byCalendar() && byCalendar.all().size() == 1, "by the calendar alone there is one leaf year");
        // A player's game goes by the calendar until the server sends the years; then it takes the places' own.
        LeafYears afterwards = LeafYears.forLevel(level, RULES, YEAR, byCalendar);
        check(afterwards != byCalendar && !afterwards.byCalendar() && afterwards.sameAs(years),
                "from the calendar's year to the places' own, once Seasons has them");
        check(byCalendar.of(biome(biomes, Biomes.TAIGA)) == byCalendar.calendarYear(), "by the calendar alone, a taiga goes by the calendar's year");
        check(byCalendar.of(biome(biomes, Biomes.DESERT)) == null, "and a desert by none");
        helper.succeed();
    }

    /**
     * A clock has every place at the moment of its own year, at every step:
     * biomes without a winter at none, snowy plains bare. Nowhere is
     * everything in full leaf, because somewhere it is winter all year.
     * {@code /dynamicleaves status} counts the places with a winter by where
     * they stand, as the clock has them; run as a command, its first line
     * says so for the clock of the world's own date.
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year")
    public static void aClockKnowsWhereEveryPlaceStands(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        LeafYears years = LeafYears.forLevel(level, RULES, YEAR, null);
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        Biome snowy = biome(biomes, Biomes.SNOWY_PLAINS);
        Biome desert = biome(biomes, Biomes.DESERT);
        long steps = (long) YEAR.yearLength() * RULES.stepsPerDay();
        LeafClock previous = null;
        for (long step = 0; step < steps; step += 3) {
            LeafClock clock = LeafClock.of(years, step);
            long sinceSpring = step * LeafClock.UNIT;
            boolean anyFalling = false;
            boolean allFull = true;
            // How many places with a winter are full, bare, losing their leaves and getting them back.
            int[] counted = new int[4];
            for (Biome biome : biomes) {
                LeafYear year = years.of(biome);
                LeafMoment moment = clock.moment(biome);
                check(year == null ? moment == null : moment.equals(year.momentAt(sinceSpring)),
                        "the clock has " + biomes.getKey(biome) + " where its year has it, at step " + step);
                anyFalling |= moment != null && moment.falling();
                allFull &= moment == null || moment.full();
                if (moment != null) {
                    counted[moment.full() ? 0 : moment.bare() ? 1 : moment.falling() ? 2 : 3]++;
                }
            }
            check(clock.moment(desert) == null && clock.moment(snowy).bare(), "a desert has no winter, snowy plains are bare, at step " + step);
            check(clock.falling() == anyFalling && clock.allFull() == allFull && !clock.allFull(),
                    "the clock's summary agrees with its places, at step " + step);
            String status = DynamicLeavesCommand.places(level, clock);
            check(status.equals("Biomes with a winter: " + counted[0] + " in full leaf, " + counted[1] + " bare, " + counted[2]
                    + " losing their leaves, " + counted[3] + " getting them back"), "/dynamicleaves status counts them so: " + status);
            check(clock.equals(LeafClock.of(years, step)) && clock.hashCode() == LeafClock.of(years, step).hashCode(),
                    "two clocks for the same step and years are the same");
            if (previous != null) {
                check(clock.looksDifferentFrom(LeafClock.of(LeafYears.calendar(RULES, YEAR), step)),
                        "a clock by other years may look different, at step " + step);
                // The calendar's own year is one of the set too.
                boolean quiet = previous.calendarMoment().phase() == clock.calendarMoment().phase() && !clock.calendarMoment().changing();
                for (Biome biome : biomes) {
                    LeafMoment was = previous.moment(biome);
                    LeafMoment now = clock.moment(biome);
                    quiet &= was == null || was.phase() == now.phase() && !now.changing();
                }
                check(!quiet || !clock.looksDifferentFrom(previous), "a step where every place stays quiet changes nothing, at step " + step);
            }
            previous = clock;
        }
        LeafClock today = LeafCalendar.clockOf(level, LeafCalendar.serverSettings());
        String expected = "Leaf calendar: " + today + ". " + DynamicLeavesCommand.places(level, today) + ".";
        String first = firstLineOf(helper, "dynamicleaves status");
        check(expected.equals(first), "/dynamicleaves status begins with the counts of today's clock: " + first);
        helper.succeed();
    }

    /** Runs a command as an operator at the test's place and gives back the first line it answered, or null. */
    private static String firstLineOf(GameTestHelper helper, String line) {
        MinecraftServer server = helper.getLevel().getServer();
        List<String> said = new ArrayList<>();
        CommandSourceStack source = new CommandSourceStack(new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                said.add(message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        }, Vec3.atLowerCornerOf(helper.absolutePos(BlockPos.ZERO)), Vec2.ZERO, helper.getLevel(),
                Commands.LEVEL_OWNERS, "Dynamic Leaves test", Component.literal("Dynamic Leaves test"), server, null);
        server.getCommands().performPrefixedCommand(source, line);
        return said.isEmpty() ? null : said.get(0);
    }

    /**
     * When Seasons makes new years of the places, Dynamic Leaves makes new
     * leaf years from them, and its walker goes by a new clock and starts
     * a new round through the chunks in reach. Here Seasons is told that
     * the biomes changed, so it makes the same years anew: the new leaf
     * years give every biome what the old ones gave.
     *
     * <p>Seasons is reached through its own code here
     * ({@link SeasonClimate}), not its API, because only that can make it
     * build its years again. In a batch of its own: every test that reads
     * the leaf years would get new ones from under it.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_local_year_renewed")
    public static void newYearsOfThePlacesMakeNewLeafYears(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // The walker goes by the date, as in a game (every other test hands it back so too).
        LeafWalker.fixClock(null);
        SeasonSettings rules = LeafCalendar.serverSettings();
        CalendarRules calendarRules = Calendar.of(level).rules();
        PlaceYears before = SeasonsApi.placeYears(level);
        check(before != null, "the server knows the years of the places");
        LeafYears years = LeafYears.forLevel(level, rules, calendarRules, null);
        LeafWalker walker = LeafWalker.of(level);
        LeafClock clock = walker.clock();
        check(clock.years().sameAs(years), "the walker goes by the leaf years in use");
        long rounds = walker.counters()[LeafWalker.ROUNDS];

        SeasonClimate.serverBiomesChanged();
        SeasonClimate.refreshServer(level.getServer());
        PlaceYears after = SeasonsApi.placeYears(level);
        check(after != null && after != before, "Seasons made new years of the places");
        LeafYears renewed = LeafYears.forLevel(level, rules, calendarRules, years);
        check(renewed != years && !renewed.sameAs(years), "from new years of the places, new leaf years");
        check(LeafYears.forLevel(level, rules, calendarRules, renewed) == renewed, "which are kept while nothing changes again");
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        for (Biome biome : biomes) {
            check(String.valueOf(years.of(biome)).equals(String.valueOf(renewed.of(biome))),
                    "the same years of the places give the same leaf year, for " + biomes.getKey(biome));
        }
        LeafClock renewedClock = walker.clock();
        check(renewedClock != clock && renewedClock.years().sameAs(renewed) && renewedClock.step() == clock.step(),
                "the walker goes by a new clock with the new leaf years, at the same step");
        // In its next tick the walker sees the new clock and goes through every chunk in reach again.
        helper.runAfterDelay(1, () -> {
            check(walker.counters()[LeafWalker.ROUNDS] > rounds, "the walker started a new round: "
                    + walker.counters()[LeafWalker.ROUNDS] + " after " + rounds);
            helper.succeed();
        });
    }

    /** A biome of the side's list by its key. */
    private static Biome biome(Registry<Biome> biomes, ResourceKey<Biome> key) {
        return biomes.getOrThrow(key);
    }
}
