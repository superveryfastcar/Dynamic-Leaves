package io.github.superveryfastcar.dynamicleaves.gametest;

import static io.github.superveryfastcar.dynamicleaves.gametest.DynamicLeavesGameTests.check;

import io.github.superveryfastcar.calendar.api.Calendar;
import io.github.superveryfastcar.calendar.api.CalendarRules;
import io.github.superveryfastcar.calendar.api.Season;
import io.github.superveryfastcar.calendar.api.ServerCalendar;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.DynamicLeavesConfig;
import io.github.superveryfastcar.dynamicleaves.block.BareLeavesBlock;
import io.github.superveryfastcar.dynamicleaves.block.Twins;
import io.github.superveryfastcar.dynamicleaves.season.LeafCalendar;
import io.github.superveryfastcar.dynamicleaves.season.LeafClock;
import io.github.superveryfastcar.dynamicleaves.season.LeafMoment;
import io.github.superveryfastcar.dynamicleaves.season.LeafYear;
import io.github.superveryfastcar.dynamicleaves.season.LeafYears;
import io.github.superveryfastcar.dynamicleaves.season.SeasonSettings;
import io.github.superveryfastcar.dynamicleaves.world.LeafWalker;
import io.github.superveryfastcar.dynamicleaves.world.TreeSeasons;
import io.github.superveryfastcar.dynamicleaves.world.WalkSettings;
import io.github.superveryfastcar.seasons.climate.SeasonClimate;
import io.github.superveryfastcar.seasons.climate.field.ClimateField;
import io.github.superveryfastcar.seasons.climate.field.ClimateSource;
import io.github.superveryfastcar.seasons.climate.field.ClimateTile;
import io.github.superveryfastcar.seasons.api.PlaceYears;
import io.github.superveryfastcar.dynamicleaves.season.LeafStage;
import io.github.superveryfastcar.dynamicleaves.shape.LeafLook;
import io.github.superveryfastcar.seasons.climate.field.TestClimateSource;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Leaves follow the climate of their place when Seasons has a climate by
 * position (Seasons 0.20.0 with Climate Zones; design C1, approved by
 * coolcritter22 on 2026-12-11): two oaks in the same biome, one in a cold
 * place and one in a mild one, are bare on different days.
 *
 * <p>The climate here is Seasons' test climate ({@link TestClimateSource}):
 * a box of land with a made-up climate, laid only for this test. The test
 * gives the server a climate field for its run and takes it away again
 * afterwards, also when it fails. While a field is set every leaf clock
 * of the server goes by position, so the test has a batch of its own.</p>
 */
@GameTestHolder(DynamicLeaves.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ByPositionGameTests {

    /**
     * The test's climate: one box over two chunks side by side, the mean
     * rising eastward by {@link #WARMER_PER_BLOCK} °C a block. A chunk's
     * climate is that of its four corners together, so the western chunk
     * has a mean of 0 °C (a long, hard winter) and the eastern one 12 °C
     * (a short winter), both with a swing of {@link #SWING} °C.
     */
    private static final float WEST_EDGE_MEAN = -6.0F;
    private static final float WARMER_PER_BLOCK = 0.75F;
    private static final float SWING = 11.0F;

    private ByPositionGameTests() {
    }

    /**
     * Two leaf blocks of an oak in plains, in two chunks side by side:
     * the western one in a cold place, the eastern one in a mild place. On a day where the
     * cold place is deep in winter and the mild place still in full leaf:
     * <ul>
     *   <li>the leaf clock has the two places at those moments, though
     *       they share a biome, and a place in no box at the biome's
     *       moment;</li>
     *   <li>the walker makes the cold leaf bare and leaves the mild one
     *       ({@link LeafWalker#walkNow}, by whole sections, so this also
     *       checks that a section is judged by its own chunk);</li>
     *   <li>a leaf coming into either spot is fitted the same way
     *       ({@link LeafWalker#fit});</li>
     *   <li>Dynamic Trees hears that trees rest in the cold place and not
     *       in the mild one ({@link TreeSeasons#placeAt}).</li>
     * </ul>
     * Without a climate by position all of these would go by plains alone,
     * the same in both places.
     *
     * <p>Both chunks are held loaded for the test (as with
     * {@code /forceload}), so that they are in the walker's reach wherever
     * the test stands; the walker hears of that a few ticks later.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_by_position", timeoutTicks = 200)
    public static void leavesFollowThePlace(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerCalendar calendar = Calendar.of(level.getServer());
        CalendarRules rules = calendar.rules();
        SeasonSettings settings = LeafCalendar.serverSettings();
        long today = calendar.date().epochDay();
        int year = calendar.date().year();
        Biome plains = level.registryAccess().registryOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);

        BlockPos cold = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos mild = cold.east(16);
        ChunkPos coldChunk = new ChunkPos(cold);
        ChunkPos mildChunk = new ChunkPos(mild);
        // A place in no box: two chunks west of the cold one.
        BlockPos nowhere = cold.west(32);
        TestClimateSource.Box box = new TestClimateSource.Box(coldChunk.x, coldChunk.z, mildChunk.x, mildChunk.z,
                WEST_EDGE_MEAN, WARMER_PER_BLOCK, 0.0F, SWING, 0.0F, 600.0F);

        level.setChunkForced(coldChunk.x, coldChunk.z, true);
        level.setChunkForced(mildChunk.x, mildChunk.z, true);
        helper.runAfterDelay(20, () -> checkBothPlaces(level, helper, calendar, rules, settings, today, year, plains, cold, mild, nowhere,
                coldChunk, mildChunk, box));
    }

    /**
     * In a player's game the climate of a place comes from the server in
     * tiles, and may come late: until then the place goes by its biome.
     * The leaf look ({@link LeafLook}) keeps what it worked out in
     * memories, for a whole step of the leaf clock; when a tile comes, the
     * places in it must be worked out again at once, with the same clock
     * (Seasons draws those chunks again).
     *
     * <p>Played on the server with the years of a player's game
     * ({@code PlaceYears.of(..., true)} and Seasons' field for the player's
     * game). A leaf block in plains, in a cold climate, on a day the cold
     * place is bare and plains by their biome are in full leaf: in full
     * leaf before the tile, not after it.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_by_position")
    public static void theLookTakesALateClimate(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CalendarRules rules = Calendar.of(level.getServer()).rules();
        SeasonSettings settings = LeafCalendar.serverSettings();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        Biome plains = registry.getOrThrow(Biomes.PLAINS);
        BlockPos spot = helper.absolutePos(new BlockPos(2, 2, 2));
        BareBranchGameTests.fillBiome(level, (spot.getX() - 2) + " " + (spot.getY() - 2) + " " + (spot.getZ() - 2) + " "
                + (spot.getX() + 2) + " " + (spot.getY() + 2) + " " + (spot.getZ() + 2), "minecraft:plains");
        Block leaf = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:oak_leaves"));
        BlockState leafState = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 3);
        // The same cold climate everywhere: mean 0 °C, swing 11 °C.
        ClimateSource coldEverywhere = (x, z, out) -> {
            out[0] = 0.0F;
            out[1] = SWING;
            out[2] = 600.0F;
            return true;
        };
        ClimateTile tile = ClimateTile.build(coldEverywhere, spot.getX() >> ClimateTile.BLOCK_SHIFT, spot.getZ() >> ClimateTile.BLOCK_SHIFT);
        check(SeasonClimate.field(true) == null, "the server has no field for a player's game of its own");
        PlaceYears playersYears = PlaceYears.of(SeasonClimate.localYears(false), true);
        LeafYears years = LeafYears.forTests(settings, rules, playersYears, registry);
        try {
            // The day, found with the tile in place.
            SeasonClimate.setClientByPosition(true);
            SeasonClimate.field(true).put(tile);
            LeafClock clock = null;
            for (long step = 0; step < LeafCalendarGameTests.stepsPerYear(settings, rules) && clock == null; step++) {
                LeafClock maybe = LeafClock.of(years, step);
                LeafMoment there = maybe.moment(plains, spot.getX(), spot.getZ());
                LeafMoment byBiome = maybe.moment(plains);
                if (there != null && there.bare() && !there.changing() && byBiome != null && byBiome.full() && !byBiome.changing()) {
                    clock = maybe;
                }
            }
            check(clock != null, "there is a day on which the cold place is bare and plains by their biome in full leaf");

            // A player's game that has not got the tile yet: a new, empty field.
            SeasonClimate.setClientByPosition(false);
            SeasonClimate.setClientByPosition(true);
            long stampBefore = years.placesStamp();
            LeafLook look = LeafLook.forThread();
            LeafStage before = look.stage(clock, level, leafState, spot.getX(), spot.getY(), spot.getZ());
            check(before == LeafStage.FULL, "without the tile the leaf goes by plains, in full leaf: " + before);

            SeasonClimate.field(true).put(tile);
            check(years.placesStamp() != stampBefore, "the tile changes the places stamp");
            LeafStage after = look.stage(clock, level, leafState, spot.getX(), spot.getY(), spot.getZ());
            check(after != LeafStage.FULL, "with the tile, and the same clock, the leaf goes by its cold place: " + after);
        } finally {
            SeasonClimate.setClientByPosition(false);
        }
        helper.succeed();
    }

    /** The checks of {@link #leavesFollowThePlace}, once both chunks are in the walker's reach. */
    private static void checkBothPlaces(ServerLevel level, GameTestHelper helper, ServerCalendar calendar, CalendarRules rules,
                                        SeasonSettings settings, long today, int year, Biome plains, BlockPos cold, BlockPos mild,
                                        BlockPos nowhere, ChunkPos coldChunk, ChunkPos mildChunk, TestClimateSource.Box box) {
        Block leaf = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("dynamictrees:oak_leaves"));
        BareLeavesBlock bare = Twins.bareOf(leaf);
        check(bare != null, "oak leaves have a bare block");
        BlockState leafState = leaf.defaultBlockState().setValue(LeavesBlock.DISTANCE, 3);
        BlockState bareState = Twins.swap(leafState, bare);

        ClimateField before = SeasonClimate.field(false);
        String[] desertBox = {null};
        TestClimateSource.INSTANCE.add(box);
        SeasonClimate.setServerField(new ClimateField(TestClimateSource.INSTANCE));
        try {
            for (BlockPos spot : new BlockPos[] {cold, mild}) {
                BareBranchGameTests.fillBiome(level, (spot.getX() - 2) + " " + (spot.getY() - 2) + " " + (spot.getZ() - 2) + " "
                        + (spot.getX() + 2) + " " + (spot.getY() + 2) + " " + (spot.getZ() + 2), "minecraft:plains");
            }
            LeafYears years = LeafYears.forLevel(level, settings, rules, null);
            check(years.byPosition(), "with a climate field the server's years go by position");
            LeafYear coldYear = years.at(plains, cold.getX(), cold.getZ());
            LeafYear mildYear = years.at(plains, mild.getX(), mild.getZ());
            check(coldYear != null && mildYear != null && coldYear != mildYear,
                    "the two places in plains have leaf years of their own: " + coldYear + " and " + mildYear);
            check(years.at(plains, coldChunk.getMaxBlockX(), coldChunk.getMaxBlockZ()) == years.at(plains, coldChunk.getMinBlockX(), coldChunk.getMinBlockZ()),
                    "all blocks of a chunk share their place's year");
            check(years.at(plains, nowhere.getX(), nowhere.getZ()) == years.of(plains),
                    "a place in no box keeps the year of its biome");
            Biome snowy = level.registryAccess().registryOrThrow(Registries.BIOME).getOrThrow(Biomes.SNOWY_PLAINS);
            Biome desert = level.registryAccess().registryOrThrow(Registries.BIOME).getOrThrow(Biomes.DESERT);
            check(years.at(snowy, mild.getX(), mild.getZ()) == years.of(snowy) && years.of(snowy) != null,
                    "snowy plains in the mild place keep their own year: snowy biomes stay frozen");
            check(years.at(desert, cold.getX(), cold.getZ()) == null, "a desert in the cold place has no winter and no leaf year");

            // The days on which the cold place is bare and the mild one in full leaf, neither of them changing,
            // and plains by their biome alone in full leaf (so that going by the biome would be caught);
            // the middle one of them, so that the hour of the day cannot matter.
            List<Object[]> days = new ArrayList<>();
            for (Season season : new Season[] {Season.AUTUMN, Season.WINTER, Season.SPRING}) {
                for (int d = 0; d < rules.seasonLength(season); d++) {
                    LeafClock maybe = LeafClock.of(years, LeafCalendarGameTests.stepOn(settings, rules, season, d));
                    LeafMoment there = maybe.moment(plains, cold.getX(), cold.getZ());
                    LeafMoment here = maybe.moment(plains, mild.getX(), mild.getZ());
                    LeafMoment byBiome = maybe.moment(plains);
                    if (there != null && there.bare() && !there.changing() && (here == null || here.full() && !here.changing())
                            && byBiome != null && byBiome.full() && !byBiome.changing()) {
                        days.add(new Object[] {season, d, maybe});
                    }
                }
            }
            Object[] middle = days.isEmpty() ? null : days.get(days.size() / 2);
            Season daySeason = middle == null ? null : (Season) middle[0];
            int day = middle == null ? -1 : (Integer) middle[1];
            LeafClock clock = middle == null ? null : (LeafClock) middle[2];
            check(clock != null, "there is a day on which the cold place is bare and the mild one in full leaf: " + coldYear
                    + " and " + mildYear);
            check(!clock.allFull(), "a clock by position never says that every place is in full leaf");
            check(clock.moment(plains, nowhere.getX(), nowhere.getZ()) == clock.moment(plains),
                    "a place in no box stands where its biome stands");
            check(clock.moment(snowy, mild.getX(), mild.getZ()).bare(), "snowy plains in the mild place are bare");
            check(clock.moment(desert, cold.getX(), cold.getZ()) == null, "a desert in the cold place has no winter");

            // A corner of desert in the cold place's section, away from the leaf: the section then holds two
            // biomes, and the walker must look at its blocks one by one (its "mixed" way), still by the place.
            BlockPos corner = new BlockPos((cold.getX() & 15) < 8 ? coldChunk.getMaxBlockX() - 3 : coldChunk.getMinBlockX(),
                    cold.getY(), (cold.getZ() & 15) < 8 ? coldChunk.getMaxBlockZ() - 3 : coldChunk.getMinBlockZ());
            desertBox[0] = corner.getX() + " " + cold.getY() + " " + corner.getZ() + " " + (corner.getX() + 3) + " " + cold.getY() + " "
                    + (corner.getZ() + 3);
            BareBranchGameTests.fillBiome(level, desertBox[0], "minecraft:desert");

            // The walker, by whole sections.
            level.setBlock(cold, leafState, 2 | 16);
            level.setBlock(mild, leafState, 2 | 16);
            LeafWalker.fixClock(clock);
            LeafWalker.setSettings(new WalkSettings(true, 4096, 65536, 50.0));
            check(LeafWalker.of(level).walkNow(coldChunk) >= 0 && LeafWalker.of(level).walkNow(mildChunk) >= 0,
                    "both chunks are in the walker's reach");
            check(level.getBlockState(cold).getBlock() instanceof BareLeavesBlock,
                    "on " + daySeason + " day " + day + " the walker made the leaf in the cold place bare: " + level.getBlockState(cold));
            check(level.getBlockState(mild).getBlock() == leaf,
                    "and left the leaf in the mild place, in the same biome: " + level.getBlockState(mild));

            // A leaf coming into a spot, one at a time.
            check(LeafWalker.fit(level, cold, leafState) == bareState, "a leaf coming into the cold place comes bare");
            check(LeafWalker.fit(level, mild, bareState) == leafState, "a bare block coming into the mild place comes in leaf");

            // Dynamic Trees: trees rest in their place's winter.
            // The calendar counts the days of a season from 1, the leaf clock's steps from 0.
            calendar.setDate(year, daySeason, day + 1);
            TreeSeasons.Place inCold = TreeSeasons.placeAt(level, cold);
            TreeSeasons.Place inMild = TreeSeasons.placeAt(level, mild);
            check(inCold.winter() && inCold.resting(), "Dynamic Trees hears that it is winter in the cold place: " + inCold);
            check(!inMild.resting(), "and that trees grow in the mild place: " + inMild);
        } finally {
            LeafWalker.fixClock(null);
            LeafWalker.setSettings(DynamicLeavesConfig.walkSettings());
            SeasonClimate.setServerField(before);
            TestClimateSource.INSTANCE.remove(box);
            if (desertBox[0] != null) {
                BareBranchGameTests.fillBiome(level, desertBox[0], "minecraft:plains");
            }
            level.setChunkForced(coldChunk.x, coldChunk.z, false);
            level.setChunkForced(mildChunk.x, mildChunk.z, false);
            calendar.setEpochDay(today);
            level.setBlock(cold, Blocks.AIR.defaultBlockState(), 2 | 16);
            level.setBlock(mild, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
        check(calendar.date().epochDay() == today, "the date is put back");
        helper.succeed();
    }
}
