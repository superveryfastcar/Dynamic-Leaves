package io.github.superveryfastcar.dynamicleaves.gametest;

import com.dtteam.dynamictrees.api.season.SeasonManager;
import com.dtteam.dynamictrees.systems.season.NormalSeasonManager;
import com.dtteam.dynamictrees.systems.season.SeasonCompatibilityHandler;
import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.DynamicLeavesConfig;
import io.github.superveryfastcar.dynamicleaves.client.DynamicLeavesClientConfig;
import io.github.superveryfastcar.dynamicleaves.world.TreeSeasons;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Test of Dynamic Leaves' in-game settings screen (Mods menu, Dynamic Leaves,
 * Config): every file, section, setting and choice has a readable name there.
 * See {@link SettingsScreenCheck} for exactly what is looked at.
 *
 * <p>All settings take effect at once except {@code seasonSource}, which
 * needs the game to be started again; a second test checks that it is
 * marked so and that the mod keeps to the value it started with.</p>
 */
@GameTestHolder(DynamicLeaves.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SettingsScreenGameTests {

    /** Every settings file of the mod, as NeoForge's settings screen lists them. */
    static final List<SettingsScreenCheck.ConfigFile> FILES = List.of(
            new SettingsScreenCheck.ConfigFile(ModConfig.Type.COMMON, DynamicLeavesConfig.SPEC),
            new SettingsScreenCheck.ConfigFile(ModConfig.Type.CLIENT, DynamicLeavesClientConfig.SPEC));

    private SettingsScreenGameTests() {
    }

    /** Both settings files: the settings screen shows every name, description, choice and number readably. */
    @GameTest(template = "empty", batch = "dynamicleaves_settings_screen")
    public static void settingsScreenShowsReadableNames(GameTestHelper helper) {
        List<String> problems = new ArrayList<>(SettingsScreenCheck.problems(DynamicLeaves.MOD_ID, FILES));
        problems.addAll(SettingsScreenCheck.unlistedFiles(DynamicLeaves.MOD_ID, FILES));
        if (!problems.isEmpty()) {
            helper.fail(SettingsScreenCheck.failureMessage(problems));
        }
        helper.succeed();
    }

    /**
     * {@code seasonSource} is marked as needing a game restart, so the
     * settings screen says so after a change, and the mod really keeps to
     * the value it started with: Dynamic Leaves signed up with Dynamic Trees
     * (or did not) when the game started, and Dynamic Trees cannot take a
     * sign-up back.
     *
     * <p>The test changes the setting the way the settings screen does
     * ({@code set()}) and checks that {@link DynamicLeavesConfig#seasonSource()}
     * still gives the value of the game's start. Then it does what happens
     * before every world starts ({@link TreeSeasons#install}), with another
     * season source in Dynamic Trees' place: if the game started with the
     * setting on, Dynamic Leaves must take its place back, although the
     * screen has just switched the setting off; if the game started with it
     * off, Dynamic Leaves must stay out, although the screen has just
     * switched it on. (With the setting on, a source that Dynamic Trees'
     * own settings name instead is left alone; then there is nothing to
     * take back, and that part is skipped.) The old value and Dynamic
     * Trees' season source are put back at the end. It has a batch of its
     * own, so no other test reads the setting while it is changed.</p>
     */
    @GameTest(template = "empty", batch = "dynamicleaves_settings_restart")
    public static void seasonSourceWaitsForAGameRestart(GameTestHelper helper) {
        if (DynamicLeavesConfig.SEASON_SOURCE.getSpec().restartType() != ModConfigSpec.RestartType.GAME) {
            helper.fail("seasonSource is not marked as needing the game to be restarted");
        }
        boolean atStart = DynamicLeavesConfig.seasonSource();
        boolean before = DynamicLeavesConfig.SEASON_SOURCE.getRaw();
        SeasonManager sourceBefore = SeasonCompatibilityHandler.getSeasonManager();
        try {
            DynamicLeavesConfig.SEASON_SOURCE.set(!before);
            helper.assertTrue(DynamicLeavesConfig.seasonSource() == atStart,
                    "seasonSource() followed a change made while the game runs, but Dynamic Leaves' sign-up with"
                            + " Dynamic Trees cannot change until the game starts again");

            SeasonCompatibilityHandler.setSeasonManager(NormalSeasonManager.NULL.get());
            TreeSeasons.install();
            boolean installed = SeasonCompatibilityHandler.getSeasonManager() instanceof TreeSeasons;
            if (atStart && sourceBefore instanceof TreeSeasons) {
                helper.assertTrue(installed, "before a world starts, Dynamic Leaves did not take its place back as"
                        + " Dynamic Trees' season source after the screen switched the setting off; it must keep to"
                        + " the value of the game's start");
            } else if (!atStart) {
                helper.assertFalse(installed, "before a world starts, Dynamic Leaves made itself Dynamic Trees' season"
                        + " source after the screen switched the setting on; it must keep to the value of the game's"
                        + " start");
            }
        } finally {
            DynamicLeavesConfig.SEASON_SOURCE.set(before);
            SeasonCompatibilityHandler.setSeasonManager(sourceBefore);
        }
        helper.succeed();
    }
}
