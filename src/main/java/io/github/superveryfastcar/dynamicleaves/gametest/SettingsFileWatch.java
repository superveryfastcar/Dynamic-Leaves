package io.github.superveryfastcar.dynamicleaves.gametest;

import io.github.superveryfastcar.dynamicleaves.DynamicLeaves;
import io.github.superveryfastcar.dynamicleaves.DynamicLeavesConfig;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Keeps an eye on NeoForge's file watcher for Dynamic Leaves' settings file,
 * for the one test that writes that file (with the commands,
 * {@link TreeYearGameTests#theRestoreCommandRunsAndStops}).
 *
 * <h2>Why</h2>
 * NeoForge watches every settings file. Some time after the file was last
 * written it reads the file again, on a thread of its own, and tells the
 * mod with the same event as a save ({@code ModConfigEvent.Reloading}); the
 * mod then hands the walkers the file's settings. The watcher waits until
 * the writing has stopped for half a second (night-config's
 * {@code FileWatcher}, as NeoForge uses it), and the test server does not
 * wait between ticks at all, so that can be hundreds of ticks after the
 * test wrote the file. A test that wrote the file and ended at once would
 * leave the reload to land in a later test, and take away the settings
 * that test had handed the walkers in the middle of it. So the test waits
 * for the reload its last write brings ({@link #readBackSince}).
 *
 * <p>Only the reloads that come from another thread than the server's
 * count: a save on the server's thread, as the commands and the tests do
 * it, tells the mod on the spot, and that is not the watcher.</p>
 */
final class SettingsFileWatch {

    /**
     * How long after a write a reload must come to be the one that write
     * brought, in billionths of a second. The watcher reads the file half
     * a second after it noticed the last write, at the earliest. It looks
     * for writes five times a second, so until it has noticed this one, a
     * reload set off by an earlier write can still come; that one comes
     * within a fifth of a second of this write.
     */
    private static final long LATE_ENOUGH = 300_000_000L;

    /** Whether the listener below has been added to the mod's event bus. */
    private static final AtomicBoolean LISTENING = new AtomicBoolean();

    /** When the watcher last told the mod that it read the file, from {@link System#nanoTime}; 0 if never. */
    private static volatile long lastReload;

    private SettingsFileWatch() {
    }

    /**
     * Starts listening, once per game: from then on every reload of the
     * settings file by NeoForge's file watcher is noted. Call it before the
     * test writes the file.
     */
    static void listen() {
        if (LISTENING.compareAndSet(false, true)) {
            Objects.requireNonNull(ModList.get().getModContainerById(DynamicLeaves.MOD_ID).orElseThrow().getEventBus(),
                            "Dynamic Leaves has an event bus")
                    .addListener((ModConfigEvent.Reloading event) -> {
                        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
                        if (event.getConfig().getSpec() == DynamicLeavesConfig.SPEC && (server == null || !server.isSameThread())) {
                            lastReload = System.nanoTime();
                        }
                    });
        }
    }

    /**
     * Whether NeoForge watches the settings files at all. It does unless
     * {@code disableConfigWatcher} is set in {@code config/fml.toml}; then
     * no reload ever comes and there is nothing to wait for.
     */
    static boolean watching() {
        return !FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.DISABLE_CONFIG_WATCHER);
    }

    /**
     * Whether the watcher has read the file back since it was written at
     * the given moment.
     *
     * @param writtenAt when the file was last written, from {@link System#nanoTime}
     */
    static boolean readBackSince(long writtenAt) {
        long reload = lastReload;
        return reload != 0L && reload - writtenAt >= LATE_ENOUGH;
    }
}
