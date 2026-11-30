package io.github.superveryfastcar.dynamicleaves.season;

import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.seasons.api.PlaceYear;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The leaf year of one place: when its trees are in full leaf, when their
 * leaves fall, when they stand bare and when the leaves come back. Made
 * from the place's own seasons as Seasons works them out
 * ({@link PlaceYear}), so that a taiga goes bare days before plains do and
 * a beach, which has no winter, only goes bare for a short spell.
 *
 * <h2>The rule</h2>
 * <ul>
 *   <li><b>Bare in the local winter.</b> Every stretch of local winter is a
 *       bare spell.</li>
 *   <li><b>Down when the winter begins.</b> The leaves fall in a window
 *       that ends where the bare spell begins, at the end of the local
 *       autumn. It is {@link SeasonSettings#fallDays} long, but never
 *       longer than the stretch before the bare spell (usually the local
 *       autumn).</li>
 *   <li><b>Back after the winter.</b> The leaves come back in a window that
 *       begins where the bare spell ends, at the start of the local
 *       spring: {@link SeasonSettings#returnDays}, but never longer than
 *       the stretch after the bare spell.</li>
 *   <li><b>Always a short bare spell</b> (coolcritter22, 2026-11-28: places
 *       without a winter still go bare around mid winter). Where the local
 *       winter is shorter than {@link #MIN_BARE_DAYS} days, the bare spell
 *       is that long, around the middle of the winter. Where there is no
 *       local winter at all (a beach, a stony shore), it is that long
 *       around the coldest moment, where the local autumn hands over to the
 *       local spring. A spell reaches at most half way into the stretch on
 *       either side of it; where that stretch is shorter than a unit of
 *       time (so it rounds to nothing), half way into the next one beyond
 *       it, so that even a winter between an autumn and a spring that all
 *       round to nothing is bare for those days.</li>
 *   <li><b>Winter all year</b> (a snowy biome): bare all year.
 *       <b>Summer all year</b>, or no winter and no cold moment: in full
 *       leaf all year.</li>
 *   <li><b>A year that rounds to one season.</b> Where every stretch but
 *       one is shorter than a unit of time, so that they all begin at the
 *       same unit, the year is the longest stretch's: bare all year if it
 *       is winter, else in full leaf. Seasons makes no such year from the
 *       climates of the unmodded biomes; a data pack's biome whose warmest
 *       day lies on the winter line might.</li>
 * </ul>
 * In between the windows the place is in full leaf. Two windows that would
 * overlap (a place with only a short warm stretch between two bare spells)
 * share the time between the spells in the ratio of their lengths.
 *
 * <p>For a place whose seasons are the calendar's ({@link #calendar}),
 * this is the leaf calendar of Dynamic Leaves before 0.8.0: leaves fall in
 * the last days of autumn, are back in the first days of spring, and the
 * trees are bare through winter.</p>
 *
 * <h2>Time</h2>
 * Positions in the year are in the units of {@link LeafClock}
 * ({@link LeafClock#UNIT} to a step), counted from the first moment of the
 * calendar's spring. Seasons measures its stretches in the year's phase,
 * where every calendar season is a quarter however many days it has; that
 * is turned into days with the calendar's season lengths.
 *
 * <p>A leaf year never changes once made. Server and players' games make
 * it from the same numbers and get the same answer.</p>
 */
public final class LeafYear {

    /**
     * The shortest bare spell in days, also where there is no local winter:
     * 2 days, as Seasons had it for its own bare trees (2 days of the
     * calendar's 56-day year).
     */
    public static final double MIN_BARE_DAYS = 2.0;

    /** The seasons in the order of the year, from the calendar's spring. */
    private static final Season[] YEAR_ORDER = {Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER};

    /** The calendar's own year as a place's year: each calendar season one stretch of a quarter. */
    private static final PlaceYear CALENDAR_YEAR = new PlaceYear(List.of(
            new PlaceYear.Stretch(Season.SPRING, 0.0, 0.25),
            new PlaceYear.Stretch(Season.SUMMER, 0.25, 0.25),
            new PlaceYear.Stretch(Season.AUTUMN, 0.5, 0.25),
            new PlaceYear.Stretch(Season.WINTER, 0.75, 0.25)));

    /** The length of the year in units. */
    private final long year;

    /**
     * The parts of the year, in order of their start, which runs from 0 to
     * just under {@link #year}. Together they cover the year once; the
     * last runs on round the end of the year into the first.
     */
    private final long[] starts;
    private final long[] lengths;
    private final LeafMoment.Phase[] phases;

    private LeafYear(long year, long[] starts, long[] lengths, LeafMoment.Phase[] phases) {
        this.year = year;
        this.starts = starts;
        this.lengths = lengths;
        this.phases = phases;
    }

    /**
     * The leaf year of a place whose seasons are the calendar's: the rule
     * of Dynamic Leaves before 0.8.0, and what a place goes by while
     * Seasons' years are not known (see {@link LeafYears}).
     *
     * @param settings the rules of the leaf calendar
     * @param rules    the Calendar mod's season lengths
     */
    public static LeafYear calendar(SeasonSettings settings, CalendarRules rules) {
        return of(CALENDAR_YEAR, settings, rules);
    }

    /**
     * The leaf year of a place.
     *
     * @param place    the place's year, cut into its own seasons by Seasons
     * @param settings the rules of the leaf calendar
     * @param rules    the Calendar mod's season lengths
     */
    public static LeafYear of(PlaceYear place, SeasonSettings settings, CalendarRules rules) {
        long dayUnits = (long) settings.stepsPerDay() * LeafClock.UNIT;
        long year = Math.max(1L, (long) rules.yearLength() * dayUnits);
        List<PlaceYear.Stretch> stretches = place.stretches();
        int n = stretches.size();
        if (!settings.enabled()) {
            return whole(year, LeafMoment.Phase.FULL);
        }
        if (n == 1) {
            return whole(year, phaseOf(stretches.get(0).season()));
        }

        // Where each stretch begins, in units. The lengths are taken from
        // one start to the next, so that the stretches cover the year
        // exactly, whatever the rounding.
        long[] from = new long[n];
        for (int k = 0; k < n; k++) {
            from[k] = Math.floorMod(unitsAt(stretches.get(k).start(), rules, dayUnits), year);
        }
        long[] length = new long[n];
        long covered = 0;
        for (int k = 0; k < n; k++) {
            length[k] = Math.floorMod(from[(k + 1) % n] - from[k], year);
            covered += length[k];
        }
        if (covered == 0) {
            // Every stretch begins at the same unit: all but one are
            // shorter than a unit, and that one is the whole year.
            return whole(year, phaseOf(longestSeason(stretches)));
        }

        // The bare spells, as {start, end} on a line that runs on past the
        // year's end (a start may also lie before 0).
        long minBare = Math.round(MIN_BARE_DAYS * dayUnits);
        List<long[]> spells = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            int before = (k + n - 1) % n;
            int after = (k + 1) % n;
            Season season = stretches.get(k).season();
            if (season == Season.WINTER) {
                long start = from[k];
                long end = from[k] + length[k];
                if (length[k] < minBare) {
                    // A short winter: the spell grows to its full length,
                    // as much before the winter's middle as after it.
                    long missing = minBare - length[k];
                    start -= Math.min(missing / 2, room(length, before, -1) / 2);
                    end += Math.min(missing - missing / 2, room(length, after, 1) / 2);
                }
                spells.add(new long[] {start, end});
            } else if (season == Season.AUTUMN && stretches.get(after).season() == Season.SPRING) {
                // No winter: the coldest moment is where autumn hands over to spring.
                long coldest = from[k] + length[k];
                spells.add(new long[] {coldest - Math.min(minBare / 2, room(length, k, -1) / 2),
                        coldest + Math.min(minBare - minBare / 2, room(length, after, 1) / 2)});
            }
        }
        if (spells.isEmpty()) {
            return whole(year, LeafMoment.Phase.FULL);
        }
        List<long[]> merged = merge(spells, year);
        if (merged.isEmpty()) {
            // Not to be reached: some stretch has a length (covered > 0), so
            // every spell has room on both sides. Kept as a guard, so that a
            // leaf year always has parts.
            return whole(year, phaseOf(longestSeason(stretches)));
        }
        if (merged.size() == 1 && merged.get(0)[1] >= year) {
            return whole(year, LeafMoment.Phase.BARE);
        }

        // Between one bare spell and the next: the return window, full
        // leaf, the fall window.
        long returnUnits = Math.round(settings.returnDays() * dayUnits);
        long fallUnits = Math.round(settings.fallDays() * dayUnits);
        Parts parts = new Parts(year);
        int m = merged.size();
        for (int i = 0; i < m; i++) {
            long bareStart = merged.get(i)[0];
            long bareEnd = bareStart + merged.get(i)[1];
            long nextStart = i + 1 < m ? merged.get(i + 1)[0] : merged.get(0)[0] + year;
            long gap = nextStart - bareEnd;
            // The return window lies in the stretch the spell ends in, the
            // fall window in the stretch the next spell begins after.
            int first = stretchAt(bareEnd, from, length, year);
            int last = stretchAt(nextStart - 1, from, length, year);
            long roomBack = length[first] - Math.floorMod(bareEnd - from[first], year);
            long roomFall = Math.floorMod(nextStart - 1 - from[last], year) + 1;
            long back = Math.min(returnUnits, Math.min(gap, roomBack));
            long fall = Math.min(fallUnits, Math.min(gap, roomFall));
            if (back + fall > gap) {
                long both = back + fall;
                back = gap * back / both;
                fall = gap - back;
            }
            parts.add(bareStart, bareEnd - bareStart, LeafMoment.Phase.BARE);
            parts.add(bareEnd, back, LeafMoment.Phase.RETURN);
            parts.add(bareEnd + back, gap - back - fall, LeafMoment.Phase.FULL);
            parts.add(nextStart - fall, fall, LeafMoment.Phase.FALL);
        }
        return parts.build();
    }

    /** A year that is one part from end to end. */
    private static LeafYear whole(long year, LeafMoment.Phase phase) {
        return new LeafYear(year, new long[] {0}, new long[] {year}, new LeafMoment.Phase[] {phase});
    }

    /** What a place shows all year when all its year is one season: bare in winter, else in full leaf. */
    private static LeafMoment.Phase phaseOf(Season season) {
        return season == Season.WINTER ? LeafMoment.Phase.BARE : LeafMoment.Phase.FULL;
    }

    /**
     * The room a bare spell has on one side of it: the length of the
     * stretch next to it on that side (the spell may take half of it), or,
     * where that rounds to nothing, of the nearest one beyond it that does
     * not.
     *
     * @param length    the lengths of the stretches in units, in order
     * @param k         the stretch next to the spell on that side
     * @param direction -1 to look back through the year, 1 to look on
     * @return 0 only if every stretch rounds to nothing
     */
    private static long room(long[] length, int k, int direction) {
        int n = length.length;
        for (int i = 0; i < n; i++) {
            long one = length[Math.floorMod(k + i * direction, n)];
            if (one > 0) {
                return one;
            }
        }
        return 0;
    }

    /** The season of the longest stretch of a year, by Seasons' own lengths (the first of equally long ones). */
    private static Season longestSeason(List<PlaceYear.Stretch> stretches) {
        PlaceYear.Stretch longest = stretches.get(0);
        for (PlaceYear.Stretch stretch : stretches) {
            if (stretch.length() > longest.length()) {
                longest = stretch;
            }
        }
        return longest.season();
    }

    /**
     * Joins bare spells that overlap or touch.
     *
     * @param spells {start, end} each, start anywhere on the line
     * @param year   the length of the year
     * @return {start, length} each, start from 0 to just under the year,
     *         in order of their start; a single spell of a whole year or
     *         more if the spells cover the year
     */
    private static List<long[]> merge(List<long[]> spells, long year) {
        List<long[]> ring = new ArrayList<>();
        for (long[] spell : spells) {
            long length = Math.min(year, Math.max(0, spell[1] - spell[0]));
            if (length > 0) {
                ring.add(new long[] {Math.floorMod(spell[0], year), length});
            }
        }
        ring.sort((a, b) -> Long.compare(a[0], b[0]));
        List<long[]> out = new ArrayList<>();
        for (long[] spell : ring) {
            long[] open = out.isEmpty() ? null : out.get(out.size() - 1);
            if (open != null && spell[0] <= open[0] + open[1]) {
                open[1] = Math.max(open[1], spell[0] + spell[1] - open[0]);
            } else {
                out.add(new long[] {spell[0], spell[1]});
            }
        }
        // The last spell may run on round the year's end into the first, and
        // once joined with it, on into the next one.
        while (out.size() > 1) {
            long[] firstSpell = out.get(0);
            long[] lastSpell = out.get(out.size() - 1);
            if (lastSpell[0] + lastSpell[1] < firstSpell[0] + year) {
                break;
            }
            lastSpell[1] = Math.max(lastSpell[1], firstSpell[0] + year + firstSpell[1] - lastSpell[0]);
            out.remove(0);
        }
        for (long[] spell : out) {
            if (spell[1] >= year) {
                return List.of(new long[] {0, year});
            }
        }
        return out;
    }

    /** The number of the stretch a position lies in (a stretch of no length holds none). */
    private static int stretchAt(long position, long[] from, long[] length, long year) {
        for (int k = 0; k < from.length; k++) {
            if (Math.floorMod(position - from[k], year) < length[k]) {
                return k;
            }
        }
        return 0;
    }

    /**
     * A position in the year, as the year's phase (each calendar season a
     * quarter), in units since the first moment of the calendar's spring.
     */
    static long unitsAt(double phase, CalendarRules rules, long dayUnits) {
        double quarters = (phase - Math.floor(phase)) * 4.0;
        int season = Math.min(3, (int) Math.floor(quarters));
        double days = 0.0;
        for (int s = 0; s < season; s++) {
            days += rules.seasonLength(YEAR_ORDER[s]);
        }
        days += (quarters - season) * rules.seasonLength(YEAR_ORDER[season]);
        return Math.round(days * dayUnits);
    }

    /**
     * Where the place stands at a moment of the year.
     *
     * @param sinceSpring units since the first moment of the calendar's
     *                    spring; any whole number, the year wraps around
     */
    public LeafMoment momentAt(long sinceSpring) {
        long at = Math.floorMod(sinceSpring, year);
        // The parts are in order of their start: the moment lies in the last
        // one that starts at or before it, or else in the last of all,
        // which runs on round the year's end.
        int part = starts.length - 1;
        for (int k = 0; k < starts.length; k++) {
            if (starts[k] <= at) {
                part = k;
            } else {
                break;
            }
        }
        LeafMoment.Phase phase = phases[part];
        if (phase == LeafMoment.Phase.FULL) {
            return LeafMoment.FULL;
        }
        if (phase == LeafMoment.Phase.BARE) {
            return LeafMoment.BARE;
        }
        return new LeafMoment(phase, Math.floorMod(at - starts[part], year), lengths[part]);
    }

    /** The length of the year in units. */
    public long yearUnits() {
        return year;
    }

    /** How many units of the year the place spends in a phase. For tests. */
    public long unitsIn(LeafMoment.Phase phase) {
        long total = 0;
        for (int k = 0; k < phases.length; k++) {
            if (phases[k] == phase) {
                total += lengths[k];
            }
        }
        return total;
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder("LeafYear[");
        for (int k = 0; k < starts.length; k++) {
            text.append(k == 0 ? "" : ", ").append(phases[k]).append(' ').append(starts[k]).append('+').append(lengths[k]);
        }
        return text.append(" of ").append(year).append(']').toString();
    }

    /** Collects the parts of a year in any order, leaving out parts of no length. */
    private static final class Parts {
        private final long year;
        private final List<long[]> spans = new ArrayList<>();
        private final List<LeafMoment.Phase> phases = new ArrayList<>();

        Parts(long year) {
            this.year = year;
        }

        void add(long start, long length, LeafMoment.Phase phase) {
            if (length > 0) {
                spans.add(new long[] {Math.floorMod(start, year), length});
                phases.add(phase);
            }
        }

        LeafYear build() {
            Integer[] order = new Integer[spans.size()];
            for (int i = 0; i < order.length; i++) {
                order[i] = i;
            }
            Arrays.sort(order, (a, b) -> Long.compare(spans.get(a)[0], spans.get(b)[0]));
            long[] starts = new long[order.length];
            long[] lengths = new long[order.length];
            LeafMoment.Phase[] kinds = new LeafMoment.Phase[order.length];
            for (int i = 0; i < order.length; i++) {
                starts[i] = spans.get(order[i])[0];
                lengths[i] = spans.get(order[i])[1];
                kinds[i] = phases.get(order[i]);
            }
            return new LeafYear(year, starts, lengths, kinds);
        }
    }
}
