package io.github.superveryfastcar.dynamicleaves.world;

import com.dtteam.dynamictrees.api.season.ClimateZoneType;
import com.dtteam.dynamictrees.api.season.SeasonGrowthCalculator;
import com.dtteam.dynamictrees.api.season.SeasonManager;
import com.dtteam.dynamictrees.config.DTConfigs;
import com.dtteam.dynamictrees.systems.season.ActiveSeasonGrowthCalculator;
import com.dtteam.dynamictrees.systems.season.SeasonCompatibilityHandler;
import io.github.superveryfastcar.calendar.api.Calendar;
import io.github.superveryfastcar.calendar.api.CalendarDate;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.DynamicLeavesConfig;
import io.github.superveryfastcar.seasons.api.PlaceYear;
import io.github.superveryfastcar.seasons.api.PlaceYears;
import io.github.superveryfastcar.seasons.api.SeasonsApi;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;

/**
 * Tells Dynamic Trees what the season is, so that its trees rest in
 * winter and bear fruit in their season. The season is each place's own,
 * as Seasons works it out, the same one the leaves go by.
 *
 * <h2>What Dynamic Trees asks</h2>
 * Dynamic Trees has one place where a season mod signs in. Whoever is
 * signed in is asked, for a place in the world:
 * <ul>
 *   <li><b>The season</b> as a number from 0 to 4: 0 at the start of
 *       spring, 1 at the start of summer, 2 of autumn, 3 of winter.</li>
 *   <li><b>The climate</b> of the place: whether it has seasons at all,
 *       and what kind of year it has.</li>
 *   <li><b>Three factors</b>, each from 0 to 1: how fast trees grow, how
 *       readily they drop seeds, and how readily they bear fruit. A
 *       factor of 0 means a tree does not grow, drop or bear at all.</li>
 * </ul>
 *
 * <h2>The answers</h2>
 * Every place goes by its own year from Seasons ({@link PlaceYear}): the
 * year cut into the place's local spring, summer, autumn and winter, which
 * may be longer or shorter than the calendar's seasons and need not come
 * at the same time. A taiga's winter is long, a beach has none. The rule
 * itself is {@link #place}:
 * <ul>
 *   <li><b>Where there is no winter</b> ({@link SeasonsApi#hasWinter} false:
 *       deserts, jungles, savannas, and every world but the Overworld), and
 *       where it is summer all year, the place has no seasons: all three
 *       factors are 1 all year and there is no season number, as in a game
 *       without any season mod. Those trees keep their leaves too.</li>
 *   <li><b>Everywhere else</b> the season number is the place's own: the
 *       number of the local season it is in, plus how far through that
 *       stretch of its year it is. In plains, whose seasons are the
 *       calendar's, that is the calendar's own number.</li>
 *   <li><b>In its local winter</b> a tree rests: all three factors are 0.
 *       Nothing grows, no seed falls from a crown by itself, and fruit that
 *       still hangs withers (Dynamic Trees takes fruit away once it is well
 *       out of its season). A sapling does not sprout, by itself or with
 *       bone meal ({@link #saplingsRest}, {@link RestingSaplings}; since
 *       0.8.4). A place without a local winter (a beach) never rests.</li>
 *   <li><b>Where it is winter all year</b> (snowy plains, snowy taiga,
 *       groves) trees grow in the calendar's summer and rest the rest of
 *       the year (coolcritter22, 2026-11-29); there the season number is
 *       the calendar's.</li>
 *   <li><b>In the rest of the year</b> the factors are the ones Dynamic
 *       Trees itself works out from the season number
 *       ({@link ActiveSeasonGrowthCalculator}, its curves for a temperate
 *       year): growth picks up through spring, is at its highest through
 *       summer and falls off through autumn; seeds begin about a third
 *       of the way into summer, few at first, and fall at the full rate
 *       from the end of summer through all of autumn (Dynamic Trees'
 *       default; a tree kind's own seed setting can move it); fruit follows
 *       the growth. They are used as they are, so a tree pack that moves a
 *       tree's fruit or seeds to another part of the year keeps
 *       working.</li>
 * </ul>
 * The setting {@code growthInWinter} switches the rest off; then the curves
 * stand all year. Where Seasons has no year for a place that has a winter
 * (a biome without a climate, or while a player's game has not had the
 * years from the server yet), it goes by the calendar's seasons.
 *
 * <p>Dynamic Trees' cold climate is not used: it shortens the year of
 * growth inside the calendar's year, and a cold place's own year is
 * already short, with a long local winter.</p>
 *
 * <h2>Signing in</h2>
 * Dynamic Trees picks its season source when it reads its own settings
 * file, by the setting {@code preferredSeasonMod} in
 * {@code config/dynamictrees-common.toml}:
 * <ul>
 *   <li>{@code "*"} (the default) or {@code "dynamicleaves"}: Dynamic Leaves
 *       signs in ({@link #install}), before any other season mod Dynamic
 *       Trees may know. With {@code "*"} Dynamic Trees would take whichever
 *       signed in first, a matter of the order the mods are loaded in; the
 *       leaves go by the same years as this, and a tree that rested by
 *       another mod's reckoning would stand bare at the wrong time.</li>
 *   <li>another mod id: that mod's source is left in place, and Dynamic Leaves
 *       says so in the log once.</li>
 *   <li>{@code "!"}: seasons are switched off in Dynamic Trees, and
 *       Dynamic Leaves leaves it so.</li>
 * </ul>
 * Dynamic Leaves' own setting {@code seasonSource} (section {@code trees})
 * keeps it out of this altogether.
 *
 * <h2>Thread rule</h2>
 * Every answer is worked out from the date, the biome and Seasons' years
 * when it is asked, and nothing is stored, so any thread may ask. Dynamic
 * Trees asks while it makes new land, on its worker threads, and in the
 * players' games (the hint on a seed tells which season its tree bears
 * in). A worker thread never makes the server's thread do work for it:
 * see {@link #biomeAt} for how the biome is read away from the server's
 * own thread. Seasons' years may be read from any thread.
 */
public final class TreeSeasons implements SeasonManager {

    /** The number of seasons in a year, which is Dynamic Trees' scale for the season. */
    private static final float SEASONS = 4.0F;

    /** Dynamic Trees' own curves of the year. Holds nothing but the curves. */
    private static final SeasonGrowthCalculator CURVES = new ActiveSeasonGrowthCalculator();

    /** Dynamic Trees' value of {@code preferredSeasonMod} that means "the first season mod there is". */
    private static final String ANY = "*";

    /** Dynamic Trees' value of {@code preferredSeasonMod} that means "no seasons". */
    private static final String NONE = "!";

    /** The season number winter starts at, on Dynamic Trees' scale. */
    private static final float WINTER_START = 3.0F;

    /** The season numbers the calendar's summer runs between, on Dynamic Trees' scale. */
    private static final float SUMMER_START = 1.0F;
    private static final float SUMMER_END = 2.0F;

    /** The highest number within one season: a season's number plus this is the last moment of it. */
    private static final float LAST = 0.999F;

    /** What was last said in the log about signing in, so that it is said once and not every time. */
    @Nullable
    private static volatile String reported;

    // ------------------------------------------------------------------
    // Signing in
    // ------------------------------------------------------------------

    /**
     * Offers Dynamic Leaves to Dynamic Trees as its season source, so that it
     * can be chosen by name ({@code preferredSeasonMod = "dynamicleaves"}) and
     * whenever Dynamic Trees picks a source again. Called once, after the
     * settings files have been read.
     */
    public static void offer() {
        if (DynamicLeavesConfig.seasonSource()) {
            SeasonCompatibilityHandler.registerSeasonManager(DynamicLeaves.MOD_ID, TreeSeasons::new);
        }
    }

    /**
     * Makes Dynamic Leaves the season source of Dynamic Trees, unless its
     * settings say another mod or no seasons at all, or Dynamic Leaves' own
     * setting {@code seasonSource} is off. Called after the settings
     * files have been read and again before a world starts.
     *
     * <p>The setting {@code seasonSource} keeps the value it had when the
     * game started (it needs a game restart, see
     * {@link DynamicLeavesConfig#seasonSource}): Dynamic Leaves cannot hand
     * the season back to Dynamic Trees while the game runs. So the offer
     * made then still stands, and this only puts Dynamic Leaves back in
     * place in case Dynamic Trees picked another source in between.</p>
     */
    public static void install() {
        if (!DynamicLeavesConfig.seasonSource()) {
            say("Dynamic Leaves does not tell Dynamic Trees the season (setting seasonSource is off).");
            return;
        }
        String preferred = preferredSeasonMod();
        if (!ANY.equals(preferred) && !DynamicLeaves.MOD_ID.equals(preferred)) {
            say(NONE.equals(preferred)
                    ? "Dynamic Trees has seasons switched off (preferredSeasonMod = \"!\"), so its trees grow all year."
                    : "Dynamic Trees takes its season from \"" + preferred + "\", so Dynamic Leaves does not tell it the season.");
            return;
        }
        if (!(SeasonCompatibilityHandler.getSeasonManager() instanceof TreeSeasons)) {
            SeasonCompatibilityHandler.setSeasonManager(new TreeSeasons());
        }
        say("Dynamic Leaves tells Dynamic Trees the season of each place: its trees rest in their place's winter"
                + (DynamicLeavesConfig.growthInWinter() ? " (switched off: growthInWinter)" : "")
                + " and bear fruit in season.");
    }

    /**
     * Which season source Dynamic Trees is set to use, or {@link #ANY}
     * while its settings file has not been read.
     */
    private static String preferredSeasonMod() {
        try {
            String value = DTConfigs.COMMON.preferredSeasonMod.get();
            return value == null ? ANY : value;
        } catch (RuntimeException e) {
            // The settings file is not read yet; install() runs again later.
            return ANY;
        }
    }

    /** Writes a line to the log, unless it was the last line written here. */
    private static void say(String message) {
        if (!message.equals(reported)) {
            reported = message;
            DynamicLeaves.LOGGER.info(message);
        }
    }

    // ------------------------------------------------------------------
    // The rule, as arithmetic
    // ------------------------------------------------------------------

    /**
     * Where a place stands in its year at a moment, as Dynamic Trees is
     * told it.
     *
     * @param climate {@link ClimateZoneType#NONE} where the place has no
     *                seasons, else {@link ClimateZoneType#TEMPERATE}
     * @param season  the season number of the place, 0 to just under
     *                {@value #SEASONS} (meaningless where it has no seasons)
     * @param winter  whether the place is in its local winter
     * @param resting whether its trees rest now (unless the setting
     *                {@code growthInWinter} says otherwise): in its local
     *                winter, or where it is winter all year, outside the
     *                calendar's summer
     */
    public record Place(ClimateZoneType climate, float season, boolean winter, boolean resting) {

        /** A place without seasons: its trees grow and bear all year. */
        public static final Place WITHOUT_SEASONS = new Place(ClimateZoneType.NONE, 0.0F, false, false);

        /** Whether the place has seasons at all. */
        public boolean hasSeasons() {
            return climate != ClimateZoneType.NONE;
        }
    }

    /**
     * Where a place stands in its year: the whole rule (see the class
     * notes), without a world, so that it can be checked as it is.
     *
     * @param hasWinter whether Seasons says the place has a winter
     *                  ({@link SeasonsApi#hasWinter})
     * @param year      the place's own year from Seasons, or null to go
     *                  by the calendar's seasons
     * @param calendar  the calendar's season number ({@link #calendarValue}),
     *                  0 to just under {@value #SEASONS}
     */
    public static Place place(boolean hasWinter, @Nullable PlaceYear year, float calendar) {
        if (!hasWinter) {
            return Place.WITHOUT_SEASONS;
        }
        float now = wrap(calendar);
        if (year == null) {
            // The calendar's seasons.
            boolean winter = isWinter(now);
            return new Place(ClimateZoneType.TEMPERATE, now, winter, winter);
        }
        if (year.oneSeason()) {
            if (year.stretches().get(0).season() != Season.WINTER) {
                // Summer all year: no seasons to speak of.
                return Place.WITHOUT_SEASONS;
            }
            // Winter all year: the trees grow in the calendar's summer.
            return new Place(ClimateZoneType.TEMPERATE, now, true, now < SUMMER_START || now >= SUMMER_END);
        }
        // The stretch of the place's year the moment lies in, on the year's
        // phase, where every calendar season is a quarter.
        double phase = now / SEASONS;
        PlaceYear.Stretch stretch = year.stretches().get(year.indexAt(phase));
        double into = (phase - stretch.start()) - Math.floor(phase - stretch.start());
        float through = (float) Math.min(LAST, Math.max(0.0, into / stretch.length()));
        boolean winter = stretch.season() == Season.WINTER;
        return new Place(ClimateZoneType.TEMPERATE, stretch.season().ordinal() + through, winter, winter);
    }

    /**
     * Whether a place has seasons, from its winter and its year alone
     * (what {@link #place} would say at any moment).
     */
    public static ClimateZoneType climate(boolean hasWinter, @Nullable PlaceYear year) {
        if (!hasWinter || year != null && year.oneSeason() && year.stretches().get(0).season() != Season.WINTER) {
            return ClimateZoneType.NONE;
        }
        return ClimateZoneType.TEMPERATE;
    }

    /**
     * One of the three factors, as plain arithmetic: 1 where there are no
     * seasons, 0 where trees rest, else Dynamic Trees' own curve of the
     * year at the place's season number.
     *
     * @param which          which of the three factors
     * @param place          where the place stands in its year ({@link #place})
     * @param growthInWinter the setting: whether trees grow in winter too
     * @param offset         how far this kind of tree's year is shifted
     *                       against the place's, in seasons (a tree pack
     *                       may set this)
     * @return the factor, 0 to 1
     */
    public static float factor(Factor which, Place place, boolean growthInWinter, float offset) {
        if (!place.hasSeasons()) {
            return 1.0F;
        }
        if (!growthInWinter && place.resting()) {
            return 0.0F;
        }
        float shifted = wrap(place.season() + offset);
        return switch (which) {
            case GROWTH -> CURVES.calcGrowthRate(shifted, place.climate());
            case SEEDS -> CURVES.calcSeedDropRate(shifted, place.climate());
            case FRUIT -> CURVES.calcFruitProductionRate(shifted, place.climate());
        };
    }

    /** A season number brought back into the year, 0 to just under {@value #SEASONS}. */
    public static float wrap(float season) {
        float value = season % SEASONS;
        return value < 0.0F ? value + SEASONS : value;
    }

    /**
     * Whether a season number is in winter. The shift of a kind of tree
     * does not count here: a tree rests when its place is in winter, and
     * its shift only moves the curves of the rest of the year.
     */
    public static boolean isWinter(float season) {
        return wrap(season) >= WINTER_START;
    }

    // ------------------------------------------------------------------
    // The rule, in a world
    // ------------------------------------------------------------------

    /**
     * The calendar's season as Dynamic Trees counts it: 0 at the start of
     * spring, 1 of summer, 2 of autumn, 3 of winter, and up to just under
     * 4 at the end of winter. Within a season it moves on evenly, however
     * long that season is. The two mods count the seasons in the same order
     * ({@link Season}), so the season's own number is the whole part and
     * how far it has gone is the rest. Divided by 4 it is the year's phase
     * that Seasons measures its places' years in.
     *
     * @param level any world, on a server or in a player's game
     */
    public static float calendarValue(LevelReader level) {
        Calendar calendar = Calendar.of(level);
        // The date is taken once and the time of day once, and the
        // answer is worked out from those two. Asking the calendar for
        // the season and then for how far it has gone reads the date
        // twice, and a tree asked in the moment of a midnight that ends a
        // season would get the one season's number with the other's
        // progress.
        CalendarDate date = calendar.date();
        double intoSeason = (date.dayOfSeason() - 1 + calendar.dayProgress()) / Math.max(1, date.seasonLength());
        return date.season().ordinal() + (float) Math.min(LAST, Math.max(0.0, intoSeason));
    }

    /**
     * Where a place of a world stands in its year right now.
     *
     * @param level the world
     * @param pos   the foot of the tree
     */
    public static Place placeAt(Level level, BlockPos pos) {
        Biome biome = biomeAt(level, pos);
        if (biome == null || !SeasonsApi.hasWinter(biome)) {
            return Place.WITHOUT_SEASONS;
        }
        return place(true, yearOf(level, biome, pos), calendarValue(level));
    }

    /**
     * The year Seasons has for a place on the side of a world: that of
     * its biome, or with a climate by position that of the place's own
     * climate ({@link PlaceYears#at}). Null if it has none (no climate) or
     * its years are not known yet.
     */
    @Nullable
    private static PlaceYear yearOf(LevelReader level, Biome biome, BlockPos pos) {
        PlaceYears years = SeasonsApi.placeYears(level);
        return years == null ? null : years.at(pos.getX(), pos.getZ(), biome);
    }

    /**
     * The season of a place as Dynamic Trees counts it (see
     * {@link #place}), or null where there are no seasons.
     *
     * @param level any world, on a server or in a player's game
     * @param pos   the place
     */
    @Override
    public Float getSeasonValue(Level level, BlockPos pos) {
        Place place = placeAt(level, pos);
        return place.hasSeasons() ? place.season() : null;
    }

    /**
     * Whether a place has seasons:
     * <ul>
     *   <li>{@link ClimateZoneType#NONE} where there is no winter, or where
     *       it is summer all year: the place has no seasons, and Dynamic
     *       Trees then uses a factor of 1 for everything, all year.</li>
     *   <li>{@link ClimateZoneType#TEMPERATE} everywhere else.</li>
     * </ul>
     * Dynamic Trees' other climates are never used: its cold one (see the
     * class notes), and its tropical and arid ones, which have a wet and a
     * dry season instead of four seasons: those are the places Seasons
     * counts as having no winter.
     *
     * @param level the world, or a part of it being made
     * @param pos   the foot of the tree
     */
    @Override
    public ClimateZoneType getClimate(LevelAccessor level, BlockPos pos) {
        Biome biome = biomeAt(level, pos);
        if (biome == null || !SeasonsApi.hasWinter(biome)) {
            return ClimateZoneType.NONE;
        }
        return climate(true, yearOf(level, biome, pos));
    }

    /**
     * The biome at a place, read the way the game stores it: in cubes of
     * 4 by 4 by 4 blocks, from the chunk the place is in. This is the
     * same reading the leaves themselves go by
     * ({@link io.github.superveryfastcar.dynamicleaves.shape.LeafLook}), so a
     * tree never rests in a wood whose leaves stay, nor the other way
     * round.
     *
     * <h3>Why the thread matters</h3>
     * Reading the stored biome means reading the chunk, and a server
     * hands out a chunk on its own thread only: a worker thread that asks
     * for one is made to wait until the server's thread has time (see
     * {@code ServerChunkCache.getChunk}). Dynamic Trees asks for the
     * climate while it makes new land, on its worker threads, so on a
     * server away from its own thread the biome is worked out from the
     * world's shape instead, without any chunk. That is the same answer
     * for land that is being made, because its biomes are being worked
     * out from that same shape right then.
     *
     * <p>In a player's game and on the server's own thread the stored
     * biome is read, which also gives the right answer where a world has
     * been changed since it was made (a biome brush, another mod).</p>
     */
    @Nullable
    private static Biome biomeAt(LevelAccessor level, BlockPos pos) {
        int cubeX = QuartPos.fromBlock(pos.getX());
        int cubeY = QuartPos.fromBlock(pos.getY());
        int cubeZ = QuartPos.fromBlock(pos.getZ());
        if (level instanceof ServerLevel server && !server.getServer().isSameThread()) {
            return server.getUncachedNoiseBiome(cubeX, cubeY, cubeZ).value();
        }
        return level.getNoiseBiome(cubeX, cubeY, cubeZ).value();
    }

    // ------------------------------------------------------------------
    // The three factors
    // ------------------------------------------------------------------

    /**
     * Whether a sapling that grows into a tree of Dynamic Trees rests now:
     * it does not sprout, by itself or with bone meal (coolcritter22,
     * 2026-12-02: "No, trees rest in winter"). A sapling rests when a tree
     * standing on its spot rests, that is while all of these hold:
     * <ul>
     *   <li>Dynamic Leaves tells Dynamic Trees the season
     *       ({@link #install});</li>
     *   <li>Dynamic Trees lets the season slow its trees at all (its own
     *       setting {@code enableSeasonalGrowthFactor}, on unless changed;
     *       with it off, Dynamic Trees never asks for the season and its
     *       trees grow all winter, so its saplings may too);</li>
     *   <li>the setting {@code growthInWinter} is off;</li>
     *   <li>the place rests now ({@link Place#resting}). The place is that
     *       of the block under the sapling, which becomes the tree's
     *       foot.</li>
     * </ul>
     *
     * @param level the world
     * @param pos   the sapling's spot
     * @return whether the sapling rests now
     */
    public static boolean saplingsRest(Level level, BlockPos pos) {
        return SeasonCompatibilityHandler.getSeasonManager() instanceof TreeSeasons
                && DTConfigs.COMMON.enableSeasonalGrowth.get()
                && !DynamicLeavesConfig.growthInWinter()
                && placeAt(level, pos.below()).resting();
    }

    /**
     * How fast a tree grows, from 0 (not at all) to 1.
     *
     * @param level  the world
     * @param pos    the foot of the tree
     * @param offset how far this kind of tree's year is shifted against
     *               its place's, in seasons (a tree pack may set this)
     */
    @Override
    public float getGrowthFactor(Level level, BlockPos pos, float offset) {
        return factor(Factor.GROWTH, placeAt(level, pos), DynamicLeavesConfig.growthInWinter(), offset);
    }

    /** How readily a tree lets a seed fall by itself, from 0 to 1. */
    @Override
    public float getSeedDropFactor(Level level, BlockPos pos, float offset) {
        return factor(Factor.SEEDS, placeAt(level, pos), DynamicLeavesConfig.growthInWinter(), offset);
    }

    /** How readily a tree bears new fruit, from 0 to 1. */
    @Override
    public float getFruitProductionFactor(Level level, BlockPos pos, float offset) {
        return factor(Factor.FRUIT, placeAt(level, pos), DynamicLeavesConfig.growthInWinter(), offset);
    }

    /** Which of the three factors is wanted. */
    public enum Factor {
        /** How fast a tree grows. */
        GROWTH,
        /** How readily it lets a seed fall by itself. */
        SEEDS,
        /** How readily it bears new fruit. */
        FRUIT
    }

    /**
     * When in its place's year this kind of tree bears most fruit, on the
     * same scale as {@link #getSeasonValue}, or null where there are no
     * seasons. Dynamic Trees uses it for the hint on a seed, which tells
     * the player which season the tree's fruit comes in.
     */
    @Override
    public Float getPeakFruitProductionSeasonValue(Level level, BlockPos pos, float offset) {
        ClimateZoneType climate = getClimate(level, pos);
        Float peak = CURVES.getPeakFruitProductionSeasonValue(climate);
        return peak == null ? null : wrap(peak + offset);
    }

    /**
     * Whether snow melts at a place: not while the place is in its local
     * winter. Snow in this pack is Seasons' business, which lays it and
     * melts it by the temperature of the day; the answer here is only what
     * Dynamic Trees would make of the season, and nothing in Dynamic Trees
     * 1.7.2 asks it.
     */
    @Override
    public boolean shouldSnowMelt(Level level, BlockPos pos) {
        return !placeAt(level, pos).winter();
    }

    // ------------------------------------------------------------------
    // Nothing is stored
    // ------------------------------------------------------------------

    /** Dynamic Trees ticks its season source every tick. Nothing to do: the date is read when it is asked for. */
    @Override
    public void updateTick(Level level, long dayTime) {
    }

    /** Nothing is remembered per world. */
    @Override
    public void flushMappings() {
    }

    /** Nothing is remembered per world. */
    @Override
    public void clearCache(Level level) {
    }
}
