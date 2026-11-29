package io.github.superveryfastcar.dynamicleaves.season;

import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.seasons.api.PlaceYear;
import io.github.superveryfastcar.seasons.api.PlaceYears;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;

/**
 * The leaf years of all biomes of one side ({@link LeafYear}), made from
 * Seasons' years of the places ({@link SeasonsApi#placeYears}) by one set
 * of rules. A {@link LeafClock} reads them for each step.
 *
 * <h2>Which biomes</h2>
 * <ul>
 *   <li>A biome without a winter ({@link SeasonsApi#hasWinter} false: a
 *       desert, a jungle, any biome of another dimension) has no leaf
 *       year: its trees keep their leaves.</li>
 *   <li>A biome with a winter goes by the leaf year made from its own
 *       year. Biomes with the same year share one leaf year.</li>
 *   <li>A biome with a winter for which Seasons has no year (no climate)
 *       goes by the calendar's year.</li>
 * </ul>
 *
 * <h2>Before Seasons' years are known</h2>
 * A player's game gets the years from the server's climate right after
 * joining; a server has them once the world's data is loaded. Until then
 * every biome with a winter goes by the calendar's year
 * ({@link #calendar}), which is the rule of Dynamic Leaves before 0.8.0.
 * The tests use that too, wherever they ask for a clock by the calendar
 * alone.
 *
 * <h2>When a new set is made</h2>
 * Seasons makes a new set of years whenever the climate, its winter and
 * summer lines or the biome lists change. {@link #forLevel} makes new leaf
 * years exactly then, or when the rules of the leaf calendar or the
 * season lengths change, or when the side's list of biomes is another one
 * (a player who joins another server); otherwise it hands back the set it
 * was given. So the identity of a set is its version, as for Seasons' own.
 *
 * <p>A set never changes once made, so any thread may read it.</p>
 */
public final class LeafYears {

    private final SeasonSettings settings;
    private final CalendarRules rules;

    /** Seasons' years this set was made from, or null for the calendar's year everywhere. Compared by identity. */
    @Nullable
    private final PlaceYears source;

    /** The side's list of biomes the set was made for, or null for the calendar's year everywhere. Compared by identity. */
    @Nullable
    private final Registry<Biome> biomes;

    /** The calendar's year by these rules. */
    private final LeafYear calendarYear;

    /** Every distinct leaf year of the set, the calendar's first. */
    private final List<LeafYear> years;

    /** The leaf year of every biome with a winter, or null for the calendar's year everywhere. */
    @Nullable
    private final Map<Biome, LeafYear> byBiome;

    private LeafYears(SeasonSettings settings, CalendarRules rules, @Nullable PlaceYears source,
                      @Nullable Registry<Biome> biomes) {
        this.settings = settings;
        this.rules = rules;
        this.source = source;
        this.biomes = biomes;
        this.calendarYear = LeafYear.calendar(settings, rules);
        List<LeafYear> all = new ArrayList<>();
        all.add(calendarYear);
        if (source == null || biomes == null) {
            this.byBiome = null;
        } else {
            Map<PlaceYear, LeafYear> made = new IdentityHashMap<>();
            Map<Biome, LeafYear> map = new IdentityHashMap<>();
            for (Biome biome : biomes) {
                if (!SeasonsApi.hasWinter(biome)) {
                    continue;
                }
                PlaceYear place = source.of(biome);
                LeafYear year = calendarYear;
                if (place != null) {
                    year = made.get(place);
                    if (year == null) {
                        year = LeafYear.of(place, settings, rules);
                        made.put(place, year);
                        all.add(year);
                    }
                }
                map.put(biome, year);
            }
            this.byBiome = map;
        }
        this.years = Collections.unmodifiableList(all);
    }

    /**
     * Leaf years by the calendar alone: every biome with a winter goes by
     * the calendar's year, whatever Seasons says of its seasons.
     *
     * @param settings the rules of the leaf calendar
     * @param rules    the Calendar mod's season lengths
     */
    public static LeafYears calendar(SeasonSettings settings, CalendarRules rules) {
        return new LeafYears(settings, rules, null, null);
    }

    /**
     * The leaf years for a side as it stands now: {@code before} if it
     * still holds, else a new set.
     *
     * @param level    any level of the side (its {@code isClientSide()}
     *                 decides which side's years are read)
     * @param settings the rules of the leaf calendar
     * @param rules    the Calendar mod's season lengths
     * @param before   the set in use until now, or null
     */
    public static LeafYears forLevel(LevelReader level, SeasonSettings settings, CalendarRules rules,
                                     @Nullable LeafYears before) {
        PlaceYears source = SeasonsApi.placeYears(level);
        Registry<Biome> biomes = source == null ? null : level.registryAccess().registryOrThrow(Registries.BIOME);
        if (before != null && before.source == source && before.biomes == biomes
                && before.settings.equals(settings) && before.rules.equals(rules)) {
            return before;
        }
        return new LeafYears(settings, rules, source, biomes);
    }

    /**
     * Whether two sets give every biome the same leaf year: made by equal
     * rules and season lengths from the same years of Seasons for the same
     * list of biomes. Two sets by the calendar alone with equal rules are
     * the same; so is a set and itself. Two sets that are the same list
     * their leaf years ({@link #all}) in the same order.
     */
    public boolean sameAs(@Nullable LeafYears other) {
        return other == this || other != null && other.source == source && other.biomes == biomes
                && other.settings.equals(settings) && other.rules.equals(rules);
    }

    /** The rules of the leaf calendar the years were made by. */
    public SeasonSettings settings() {
        return settings;
    }

    /** The season lengths the years were made by. */
    public CalendarRules rules() {
        return rules;
    }

    /** Whether every biome with a winter goes by the calendar's year (Seasons' years were not known). */
    public boolean byCalendar() {
        return byBiome == null;
    }

    /** The calendar's year by these rules. */
    public LeafYear calendarYear() {
        return calendarYear;
    }

    /** Every distinct leaf year of the set, the calendar's first. */
    public List<LeafYear> all() {
        return years;
    }

    /**
     * The leaf year of every biome with a winter, or null if every biome
     * with a winter goes by the calendar's year ({@link #byCalendar}).
     * Unmodifiable in use: nothing may change it.
     */
    @Nullable
    Map<Biome, LeafYear> byBiome() {
        return byBiome;
    }

    /**
     * The leaf year of a biome.
     *
     * @param biome a biome of the side the set was made for
     * @return its leaf year, or null if it has no winter
     */
    @Nullable
    public LeafYear of(Biome biome) {
        if (byBiome == null) {
            return SeasonsApi.hasWinter(biome) ? calendarYear : null;
        }
        return byBiome.get(biome);
    }
}
